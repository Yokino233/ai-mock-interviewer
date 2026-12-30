package com.softlab.interviewer;

import com.fasterxml.jackson.databind.JsonNode;
import com.softlab.interviewer.service.idempotency.InterviewOperations;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.service.auth.JwtTokenService;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.datasource.url=jdbc:h2:mem:idempotency;DB_CLOSE_DELAY=-1;MODE=MySQL",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa",
    "spring.datasource.password=","spring.jpa.hibernate.ddl-auto=update","spring.jpa.open-in-view=false",
    "app.traffic.limit=10000","app.traffic.redis-uri=","server.address=127.0.0.1","app.dashscope.api-key=","app.knowledge-base-dir=../knowledge-base"})
class InterviewConcurrencyTest {
    @DynamicPropertySource static void isolatedMySql(DynamicPropertyRegistry r){
        if(Boolean.getBoolean("probe.traffic")) r.add("app.traffic.redis-uri",()->System.getenv("TEST_REDIS_URI"));
        String port=System.getenv("INTERVIEW_TEST_MYSQL_PORT");
        if(port!=null){
            r.add("spring.datasource.url",()->"jdbc:mysql://127.0.0.1:"+Integer.parseInt(port)+"/interview_lab?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8");
            r.add("spring.datasource.username",()->"lab");
            r.add("spring.datasource.password",()->System.getenv("INTERVIEW_TEST_MYSQL_PASSWORD"));
            r.add("spring.datasource.driver-class-name",()->"com.mysql.cj.jdbc.Driver");
        }
    }
    @TestConfiguration static class TestModel {
        @Bean @Primary CountingModel counter(){return new CountingModel();}
    }
    static class CountingModel extends DashScopeLlmService {
        final AtomicInteger chat=new AtomicInteger(), eval=new AtomicInteger(), embed=new AtomicInteger();
        final ConcurrentLinkedQueue<RuntimeException> failures=new ConcurrentLinkedQueue<>();
        volatile CountDownLatch entered, release;
        volatile boolean live;
        private Optional<String> checked(Optional<String> result){
            assertTrue(result.isPresent() && !result.get().isBlank(),"live provider did not return content");
            return result;
        }
        void delay(){
            try{
                if(entered!=null)entered.countDown();
                if(release!=null)assertTrue(release.await(10,TimeUnit.SECONDS));
                Thread.sleep(200);
            }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            var failure=failures.poll();if(failure!=null)throw failure;
        }
        @Override public boolean isConfigured(){return true;}
        @Override public Optional<List<Double>> embed(String text){int attempt=embed.incrementAndGet();
            if (!live) return Optional.empty();
            assertEquals(1,attempt,"cold document cache or duplicate embedding; aborting");
            var v=super.embed(text);assertTrue(v.isPresent());return v;}
        @Override public Optional<String> chat(String s,String u){
            int n=chat.incrementAndGet();if(live){assertEquals(1,n);return checked(super.chat(s,u));}delay();return Optional.of("点评：确认\n追问：请举例 "+n);
        }
        @Override public Optional<String> evaluateJson(String s,String u){
            int n=eval.incrementAndGet();if(live){assertEquals(1,n);return checked(super.evaluateJson(s,u));}delay();
            return Optional.of("{\"dimensions\":{\"technicalAccuracy\":80},\"strengths\":[\"attempt "+n+"\"]}");
        }
        void reset(){chat.set(0);eval.set(0);embed.set(0);entered=null;release=null;failures.clear();}
    }
    @Autowired ObjectMapper json;
    @Autowired CountingModel model;
    @Autowired JwtTokenService jwt;
    @Autowired JdbcTemplate jdbc;
    @LocalServerPort int port;
    final HttpClient client=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    String token;
    static final int N=Integer.getInteger("probe.workers",8);
    @BeforeEach void setup(){token=tokenFor("candidate");model.reset();}
    String tokenFor(String id){return jwt.issueToken(new JwtTokenService.AuthPrincipal(id,id,id));}
    record Reply(int status,JsonNode body) {}
    Reply call(String path,Object payload){return call(path,payload,token);}
    Reply call(String path,Object payload,String bearer){return call(path,payload,bearer,null);}
    Reply call(String path,Object payload,String bearer,String key){
        try{
            var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/"+path))
                    .timeout(Duration.ofSeconds(45)).header("Authorization","Bearer "+bearer);
            if(key!=null)b.header("Idempotency-Key",key);
            if(payload!=null)b.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
            var r=client.send(b.build(),HttpResponse.BodyHandlers.ofString());
            return new Reply(r.statusCode(),json.readTree(r.body()));
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    String start(){
        var r=call("interviews/start",Map.of("roleCode","java-backend","maxQuestions",1));
        assertEquals(200,r.status,r.toString());return r.body.get("sessionId").asText();
    }
    Map<String,Object> answer(int turn,String text){
        return Map.of("answerText",text,"answerMode","TEXT","audioDurationMs",0,"wordTokens",List.of(),"turnIndex",turn);
    }
    List<Reply> burst(IntFunction<Reply> op)throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(N);var start=new CyclicBarrier(N);
        try{
            List<Future<Reply>> futures=new ArrayList<>();
            for(int i=0;i<N;i++){int j=i;futures.add(pool.submit(()->{start.await(15,TimeUnit.SECONDS);return op.apply(j);}));}
            List<Reply> replies=new ArrayList<>();
            for(var f:futures)replies.add(f.get(50,TimeUnit.SECONDS));
            return replies;
        }finally{pool.shutdownNow();}
    }
    int count(String s,String where){return jdbc.queryForObject("select count(*) from interview_turn where session_id=? and "+where,Integer.class,s);}
    int reports(String s){return jdbc.queryForObject("select count(*) from interview_report where session_id=?",Integer.class,s);}
    long successes(List<Reply> r){return r.stream().filter(x->x.status==200).count();}
    long variants(List<Reply> r){return r.stream().filter(x->x.status==200).distinct().count();}
    void same(List<Reply> replies){
        assertEquals(N,successes(replies),()->replies.stream().filter(x->x.status!=200).findFirst().toString());
        assertEquals(1,variants(replies));
    }
    @Test void simultaneousAnswerAndReport()throws Exception{
        for(int round=1;round<=Integer.getInteger("probe.rounds",1);round++){
            String sid=start(), path="interviews/"+sid;
            model.reset();
            var payload=answer(1,"我要解释并发控制和事务隔离。");
            var answers=burst(i->call(path+"/answer",payload));
            int turns=count(sid,"turn_index=2"),answered=count(sid,"user_answer is not null");
            int c=model.chat.get(),e=model.embed.get();
            var results=burst(i->i%2==0?call(path+"/finish",Map.of()):call("reports/"+sid,null));
            System.out.printf("PROBE round=%d n=%d answersOK=%d answerVariants=%d answered=%d nextRows=%d chat=%d embed=%d reportsOK=%d reportVariants=%d reportRows=%d eval=%d%n",
                    round,N,successes(answers),variants(answers),answered,turns,c,e,successes(results),variants(results),reports(sid),model.eval.get());
            same(answers);same(results);
            assertEquals(1,turns);assertEquals(1,answered);assertEquals(1,c);assertEquals(1,e);
            assertEquals(1,reports(sid));assertEquals(1,model.eval.get());
            assertEquals(answers.get(0),call(path+"/answer",payload));
            assertEquals(results.get(0),call(path+"/finish",Map.of()));
            assertEquals(1,model.chat.get());assertEquals(1,model.eval.get());
        }
    }

    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="probe.live", matches="true")
    void realProviderSmoke()throws Exception{
        String key=System.getenv("DASHSCOPE_API_KEY");
        assertNotNull(key);assertFalse(key.isBlank());
        // Start offline. Explicit live execution requires an already warm document cache.
        String sid=start(),path="interviews/"+sid;
        model.reset();
        org.springframework.test.util.ReflectionTestUtils.setField(model,"apiKey",key);
        model.live=true;
        try{
            var payload=answer(1,"我会先区分并发读写场景，再通过唯一约束避免重复写入。失败时回滚事务，并用并发测试验证最终的数据。");
            var answers=burst(i->call(path+"/answer",payload));
            same(answers);
            var reports=burst(i->i%2==0?call(path+"/finish",Map.of()):call("reports/"+sid,null));
            same(reports);
            assertEquals(answers.get(0),call(path+"/answer",payload));
            assertEquals(reports.get(0),call(path+"/finish",Map.of()));
            assertEquals(1,model.embed.get());assertEquals(1,model.chat.get());assertEquals(1,model.eval.get());
            assertEquals(1,count(sid,"turn_index=2"));assertEquals(1,reports(sid));
            System.out.printf("LIVE n=%d answersOK=%d reportsOK=%d chat=%d embed=%d eval=%d nextRows=1 reportRows=1%n",
                    N,successes(answers),successes(reports),model.chat.get(),model.embed.get(),model.eval.get());
        }finally{
            model.live=false;
            org.springframework.test.util.ReflectionTestUtils.setField(model,"apiKey","");
        }
    }

    @Test void retriesConflictAndLateDelivery()throws Exception{
        String id=start(),path="interviews/"+id;
        model.reset();
        assertEquals(400,call(path+"/answer",Map.of("answerText","missing")).status);
        assertEquals(409,call(path+"/answer",answer(2,"future")).status);
        var two=burst(i->call(path+"/answer",answer(1,"same-"+(i%2))));
        assertEquals(N/2,successes(two));
        assertEquals(N/2,two.stream().filter(r->r.status==409).count());
        assertEquals(1,variants(two));
        var first=two.stream().filter(x->x.status==200).findFirst().orElseThrow();
        String winning=jdbc.queryForObject("select user_answer from interview_turn where session_id=? and turn_index=1",String.class,id);
        assertEquals(1,model.chat.get());
        // Identical words on the FOLLOW_UP constitute a new answer.
        var last=call(path+"/answer",answer(2,winning));
        assertEquals(200,last.status);
        assertTrue(last.body.path("completed").asBoolean());
        assertEquals(first,call(path+"/answer",answer(1,winning)));
        assertEquals(last,call(path+"/answer",answer(2,winning)));
        assertEquals(2,count(id,"user_answer is not null"));
        assertEquals(2,model.embed.get());
        assertEquals(1,model.chat.get());
        assertEquals(200,call(path+"/finish",Map.of()).status);
        String stranger=tokenFor("someone-else");
        assertEquals(400,call(path+"/answer",answer(1,winning),stranger).status);
        assertEquals(400,call(path+"/finish",Map.of(),stranger).status);
        assertEquals(400,call("reports/"+id,null,stranger).status);
        assertEquals(1,model.eval.get());
    }

    @Test void failureDoesNotPublishPartialState(){
        String id=start(),path="interviews/"+id;
        model.reset();
        model.failures.add(new IllegalStateException("injected preparation failure"));
        var body=answer(1,"retry");
        assertEquals(409,call(path+"/answer",body).status);
        assertEquals(0,count(id,"user_answer is not null"));
        assertEquals(0,count(id,"turn_index=2"));
        assertEquals(200,call(path+"/answer",body).status);
        model.failures.add(new IllegalStateException("injected report failure"));
        assertEquals(409,call(path+"/finish",Map.of()).status);
        assertEquals(0,reports(id));
        assertEquals("IN_PROGRESS",jdbc.queryForObject("select status from interview_session where id=?",String.class,id));
        var success=call(path+"/finish",Map.of());
        assertEquals(200,success.status);
        assertEquals(success,call("reports/"+id,null));
        assertEquals(2,model.eval.get());
        assertEquals(2,model.chat.get());
    }

    @Test void startAndDemoReplay()throws Exception{
        String key=UUID.randomUUID().toString();
        var payload=Map.of("roleCode","java-backend","resumeText","synthetic interview");
        var results=burst(i->call("interviews/start",payload,token,key));
        same(results);
        assertEquals(1,model.chat.get());
        assertEquals(409,call("interviews/start",Map.of("roleCode","web-frontend"),token,key).status);
        var id=results.get(0).body.get("sessionId").asText();
        var different=call("interviews/start",payload,tokenFor("other"),key);
        assertEquals(200,different.status);assertNotEquals(id,different.body.path("sessionId").asText());
        model.reset();
        var demo=burst(i->call("interviews/"+id+"/demo-answer",null));
        same(demo);assertEquals(1,model.chat.get());
    }

    @Test void reportWaitsForRunningAnswer()throws Exception{
        String sid=start(),path="interviews/"+sid;
        model.reset();
        model.entered=new CountDownLatch(1);model.release=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->call(path+"/answer",answer(1,"visible once committed")));
            assertTrue(model.entered.await(5,TimeUnit.SECONDS));
            var finish=pool.submit(()->call(path+"/finish",Map.of()));
            Thread.sleep(150);
            assertFalse(finish.isDone());
            assertEquals(0,count(sid,"user_answer is not null"));
            assertEquals(0,reports(sid));
            model.release.countDown();
            assertEquals(200,first.get(8,TimeUnit.SECONDS).status);
            var report=finish.get(8,TimeUnit.SECONDS);
            assertEquals(200,report.status);
            assertEquals(1,report.body.path("questionReviews").size());
            assertEquals("visible once committed",report.body.path("questionReviews").get(0).path("userAnswer").asText());
            assertEquals(409,call(path+"/answer",answer(2,"late")).status);
        } finally {model.release.countDown();pool.shutdownNow();}
    }

    @Test void independentSessionsProgressInParallel()throws Exception{
        String a=start(),b=start();
        model.reset();
        model.entered=new CountDownLatch(2);model.release=new CountDownLatch(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->call("interviews/"+a+"/answer",answer(1,"test")));
            var second=pool.submit(()->call("interviews/"+b+"/answer",answer(1,"test")));
            assertTrue(model.entered.await(5,TimeUnit.SECONDS),"unrelated interviews blocked");
            model.release.countDown();
            assertEquals(200,first.get(8,TimeUnit.SECONDS).status);assertEquals(200,second.get(8,TimeUnit.SECONDS).status);
            assertEquals(2,model.chat.get());
        } finally {model.release.countDown();pool.shutdownNow();}
    }

    @Autowired jakarta.persistence.EntityManager em;
    @Autowired org.springframework.transaction.PlatformTransactionManager manager;

    @Test void twoIndependentCoordinatorsUseDatabaseFence()throws Exception{
        var a=new InterviewOperations(em,json,manager);
        var b=new InterviewOperations(em,json,manager);
        var calls=new AtomicInteger();
        String key="scope-"+UUID.randomUUID();
        var results=burst(i->{
            String value=(i%2==0?a:b).replayable(key,key,"foo",String.class,()->{
                int n=calls.incrementAndGet();
                try{Thread.sleep(120);}catch(InterruptedException ex){throw new IllegalStateException(ex);}
                return new InterviewOperations.Prepared<>("winner-"+n,()->{});
            });
            return new Reply(200,json.valueToTree(value));
        });
        same(results);assertEquals(1,calls.get());
        // Recreate the coordinator, bypassing all process-local futures.
        assertEquals("winner-1",new InterviewOperations(em,json,manager)
                .replayable(key,key,"foo",String.class,()->{throw new AssertionError("recomputed");}));
    }

    @Test void staleLeaseCannotPublishAndReceiptRollsBackWithBusinessWrite(){
        var gate=new InterviewOperations(em,json,manager);
        String id=UUID.randomUUID().toString();
        String session=start();
        assertThrows(IllegalStateException.class,()->gate.replayable(id,id,"input",String.class,()->{
            jdbc.update("UPDATE interview_lease SET holder='replacement' WHERE scope_id=?",id);
            return new InterviewOperations.Prepared<>("stale",()->fail("stale result must not publish"));
        }));
        jdbc.update("UPDATE interview_lease SET deadline='2000-01-01 00:00:00' WHERE scope_id=?",id);
        assertThrows(IllegalStateException.class,()->gate.replayable(id,id,"input",String.class,
                ()->new InterviewOperations.Prepared<>("bad",()->{
                    jdbc.update("UPDATE interview_session SET status='COMPLETED' WHERE id=?",session);
                    throw new IllegalStateException("rollback");
                })));
        assertEquals("IN_PROGRESS",jdbc.queryForObject("SELECT status FROM interview_session WHERE id=?",String.class,session));
        assertEquals("recovered",gate.replayable(id,id,"input",String.class,
                ()->new InterviewOperations.Prepared<>("recovered",()->{})));
    }

    @Autowired com.softlab.interviewer.service.traffic.TrafficPolicy policy;
    void set(String key,Object value){org.springframework.test.util.ReflectionTestUtils.setField(policy,key,value);}
    @Test void limitAfterReplayAndValidation()throws Exception{
        String sid=start(),path="interviews/"+sid;
        String bucket="test:"+UUID.randomUUID();
        set("ns",bucket);set("limit",1);
        try{
            model.reset();
            assertEquals(409,call(path+"/answer",answer(9,"future")).status);
            var body=answer(1,"same");
            var first=call(path+"/answer",body);
            assertEquals(200,first.status);
            assertEquals(first,call(path+"/answer",body));
            var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/"+path+"/answer"))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(answer(2,"more")))).build();
            var denied=client.send(req,HttpResponse.BodyHandlers.ofString());
            assertEquals(429,denied.statusCode());
            assertTrue(denied.headers().firstValueAsLong("Retry-After").orElse(0)>0);
            assertTrue(denied.headers().firstValue("X-Request-Id").isPresent());
            assertEquals(1,model.chat.get());
            assertEquals(1,count(sid,"user_answer is not null"));
            assertEquals(200,call("interviews/start",Map.of("maxQuestions",1),tokenFor("independent")).status);
        }finally{set("limit",10000);set("ns","regular-test");}
    }

    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="probe.traffic",matches="true")
    void traffic()throws Exception{
        set("limit",10000);
        String sid=start(),path="interviews/"+sid;
        assertEquals(200,call(path+"/answer",answer(1,"示例回答")).status);
        var report=call(path+"/finish",Map.of());
        assertEquals(200,report.status);
        String route="reports/"+sid;
        set("cache",true);
        assertEquals(report,call(route,null));
        assertEquals(400,call(route,null,tokenFor("unauthorized")).status);
        long initial=policy.counters().get("reportHits");
        readBatch(route,report,16,18);
        assertTrue(policy.counters().get("reportHits")>initial);
        set("cache",false);readBatch(route,report,16,18);
        for(int i=0;i<8;i++){
            boolean enabled=(i%4==1||i%4==2);
            set("cache",enabled);
            long before=policy.counters().get("reportHits");
            var result=readBatch(route,report,16,60);
            long delta=policy.counters().get("reportHits")-before;
            assertEquals(enabled?960:0,delta);
            System.out.printf(Locale.ROOT,"PERF run=%d cache=%s n=960 threads=16 hits=%d rps=%.1f p50=%.2f p95=%.2f p99=%.2f%n",
                    i+1,enabled,delta,result[0],result[1],result[2],result[3]);
        }
        set("limit",5);set("windowMs",4000);set("ns","rate:"+UUID.randomUUID());
        long fallback=policy.counters().get("local");
        var requests=burst(i->call("interviews/start",Map.of("maxQuestions",1)));
        long denied=requests.stream().filter(r->r.status==429).count();
        System.out.printf("LIMIT ingress=%d accepted=%d denied=%d local=%d%n",N,successes(requests),denied,policy.counters().get("local")-fallback);
        assertEquals(5,successes(requests));assertEquals(N-5,denied);
        assertEquals(fallback,policy.counters().get("local").longValue());
        Thread.sleep(4200);
        assertEquals(200,call("interviews/start",Map.of("maxQuestions",1)).status);
        policy.shutdown();
        set("cache",true);set("limit",2);set("ns","degrade:"+UUID.randomUUID());
        assertEquals(report,call(route,null));
        assertEquals(200,call("interviews/start",Map.of("maxQuestions",1)).status);
        assertEquals(200,call("interviews/start",Map.of("maxQuestions",1)).status);
        assertEquals(429,call("interviews/start",Map.of("maxQuestions",1)).status);
        set("limit",10000);set("cache",false);set("windowMs",60000);
        System.out.println("PASS expire, cached-owner isolation, offline fallback, local limit, report equality");
    }
    double[] readBatch(String route,Reply expected,int workers,int each)throws Exception{
        var pool=Executors.newFixedThreadPool(workers);
        var barrier=new CyclicBarrier(workers);
        List<Future<List<Long>>> jobs=new ArrayList<>();
        var times=new ArrayList<Long>();
        try {
            long t0=System.nanoTime();
            for(int i=0;i<workers;i++) jobs.add(pool.submit(()->{
                barrier.await(10,TimeUnit.SECONDS);
                var values=new ArrayList<Long>();
                for(int k=0;k<each;k++){
                    long t=System.nanoTime();
                    var response=call(route,null);
                    values.add(System.nanoTime()-t);
                    assertEquals(expected,response);
                }
                return values;
            }));
            for(var job:jobs)times.addAll(job.get(80,TimeUnit.SECONDS));
            double seconds=(System.nanoTime()-t0)/1e9;
            Collections.sort(times);
            return new double[]{times.size()/seconds,times.get(times.size()/2-1)/1e6,
                    times.get((int)Math.ceil(.95*times.size())-1)/1e6,times.get((int)Math.ceil(.99*times.size())-1)/1e6};
        }finally{pool.shutdownNow();}
    }


}
