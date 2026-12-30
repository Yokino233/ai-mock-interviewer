package com.softlab.interviewer.service.traffic;

import com.softlab.interviewer.service.auth.AuthContext;
import io.lettuce.core.*;
import io.lettuce.core.api.StatefulRedisConnection;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;

/** Charge fresh AI work only, after request replay and validation. Never hold a DB transaction here. */
@Service
public class TrafficPolicy {
    private static final Logger log = LoggerFactory.getLogger(TrafficPolicy.class);
    // Redis TIME avoids per-node clock skew. The expiry covers exactly the last accepted item.
    private static final String WINDOW = """
        redis.replicate_commands()
        local t = redis.call('TIME')
        local now = t[1]*1000 + math.floor(t[2]/1000)
        local span = tonumber(ARGV[1])
        redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now-span)
        if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[2]) then
          local first = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
          return math.max(1, tonumber(first[2])+span-now)
        end
        redis.call('ZADD', KEYS[1], now, ARGV[3])
        redis.call('PEXPIRE', KEYS[1], span)
        return 0
        """;

    @Value("${app.traffic.redis-uri:}") private String uri;
    @Value("${app.traffic.limit:30}") private int limit;
    @Value("${app.traffic.window-ms:60000}") private int windowMs;
    @Value("${app.traffic.report-cache:false}") private boolean cache;
    @Value("${app.traffic.namespace:zhimian:v1}") private String ns;
    private final Map<String, ArrayDeque<Long>> local = new LinkedHashMap<>(64,0.75f,true);
    private final LongAdder accepted = new LongAdder(), rejected = new LongAdder(), fallback = new LongAdder();
    private final LongAdder hits = new LongAdder(), misses = new LongAdder();
    private final AtomicLong retryAfter = new AtomicLong();
    private volatile StatefulRedisConnection<String,String> conn;
    private RedisClient client;

    @jakarta.annotation.PostConstruct
    void validate() {
        if (windowMs <= 0 || limit < 0) throw new IllegalArgumentException("Invalid AI traffic window or limit");
    }

    public void admit() {
        if (limit <= 0) return;
        String bucket = ns + ":limit:" + AuthContext.getCurrentUserId();
        long wait = redis(c -> c.sync().<Long>eval(WINDOW, ScriptOutputType.INTEGER,
                new String[]{bucket}, String.valueOf(windowMs), String.valueOf(limit),
                UUID.randomUUID().toString())).orElseGet(() -> localWait(bucket));
        if (wait > 0) {
            rejected.increment();
            throw new TooManyRequests((wait+999)/1000);
        }
        accepted.increment();
    }

    private synchronized long localWait(String bucket) {
        fallback.increment();
        long now=System.nanoTime()/1_000_000;
        var times=local.computeIfAbsent(bucket,k->new ArrayDeque<>());
        if(local.size()>4096) local.remove(local.keySet().iterator().next());
        while(!times.isEmpty() && times.peekFirst() <= now-windowMs) times.removeFirst();
        if(times.size()>=limit) return Math.max(1,times.peekFirst()+windowMs-now);
        times.addLast(now);
        return 0;
    }

    // Only immutable reports, keyed by user + session, after the service has checked ownership.
    private String key(String id) { return ns+":report:"+AuthContext.getCurrentUserId()+":"+id; }
    public Optional<String> readReport(String id) {
        if(!cache) return Optional.empty();
        var result=redis(c->c.sync().get(key(id)));
        if(result.isPresent()) hits.increment(); else misses.increment();
        return result;
    }
    public void rememberReport(String id,String body) {
        if(cache && body.length()<=128*1024)
            redis(c->c.sync().setex(key(id),240+ThreadLocalRandom.current().nextInt(61),body));
    }
    public Map<String,Long> counters() {
        return Map.of("admitted",accepted.sum(),"rejected",rejected.sum(),"local",fallback.sum(),
                "reportHits",hits.sum(),"reportMisses",misses.sum());
    }
    private <T> Optional<T> redis(Function<StatefulRedisConnection<String,String>,T> operation) {
        if(uri.isBlank() || System.currentTimeMillis()<retryAfter.get()) return Optional.empty();
        try {
            var c=connection();
            if(c==null || !c.isOpen()) return Optional.empty();
            return Optional.ofNullable(operation.apply(c));
        } catch(RedisException e) {
            long now=System.currentTimeMillis();
            if(retryAfter.getAndSet(now+5000)<=now) log.warn("redis_fallback cause={}",e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
    private synchronized StatefulRedisConnection<String,String> connection() {
        if(conn!=null) return conn;
        if(System.currentTimeMillis()<retryAfter.get()) return null;
        if(client==null) {
            RedisURI endpoint=RedisURI.create(uri);
            endpoint.setTimeout(Duration.ofMillis(500));
            client=RedisClient.create(endpoint);
            client.setOptions(ClientOptions.builder().socketOptions(SocketOptions.builder()
                .connectTimeout(Duration.ofMillis(450)).build())
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS).build());
        }
        conn=client.connect();
        return conn;
    }
    @PreDestroy public synchronized void shutdown(){
        if(conn!=null) conn.close();
        if(client!=null) client.shutdown();
    }
    public static final class TooManyRequests extends RuntimeException{
        public final long seconds;
        public TooManyRequests(long seconds){super("请求过于频繁，请稍后重试。");this.seconds=seconds;}
    }
}
