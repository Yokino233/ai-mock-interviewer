package com.softlab.interviewer.service.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.entity.InterviewLease;
import com.softlab.interviewer.entity.InterviewReceipt;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * Authorize the caller before entry. A local future is only a wake-up signal, never a
 * response shared between callers. Work is fenced by a database lease, not a JVM lock.
 */
@Service
public class InterviewOperations {
    private final EntityManager em;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final ConcurrentMap<String, CompletableFuture<Void>> running = new ConcurrentHashMap<>();

    public InterviewOperations(EntityManager em, ObjectMapper json, PlatformTransactionManager manager) {
        this.em = em;
        this.json = json;
        this.tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** All network I/O belongs in preparation. Only database changes belong in save. */
    public record Prepared<T>(T value, Runnable save) {}

    public String fingerprint(Object input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(input)));
        } catch (NoSuchAlgorithmException | JsonProcessingException ex) {
            throw new IllegalStateException("请求摘要生成失败", ex);
        }
    }

    public <T> T replayable(String scope, String key, Object input, Class<T> type, Supplier<Prepared<T>> prepare) {
        String hash = fingerprint(input);
        return execute(scope, () -> {
            var row = em.find(InterviewReceipt.class, key);
            if (row == null) return Optional.empty();
            if (!hash.equals(row.fingerprint())) {
                throw new IllegalStateException("该请求已提交，不能用不同内容覆盖原结果。");
            }
            try {
                return Optional.of(json.readValue(row.resultJson(), type));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("已提交的结果无法读取，请勿重复提交。", ex);
            }
        }, () -> {
            Prepared<T> result = prepare.get();
            return new Prepared<>(result.value(), () -> {
                result.save().run();
                try {
                    em.persist(new InterviewReceipt(key, hash, json.writeValueAsString(result.value())));
                } catch (JsonProcessingException ex) {
                    throw new IllegalStateException("无法保存请求结果", ex);
                }
            });
        });
    }

    public <T> T execute(String scope, Supplier<Optional<T>> read, Supplier<Prepared<T>> prepare) {
        long stop = System.nanoTime() + TimeUnit.SECONDS.toNanos(35);
        while (true) {
            Optional<T> cached = read.get();
            if (cached.isPresent()) return cached.get();
            long remaining = stop - System.nanoTime();
            if (remaining <= 0) throw busy();
            var signal = new CompletableFuture<Void>();
            var other = running.putIfAbsent(scope, signal);
            try {
                if (other != null) {
                    other.get(remaining, TimeUnit.NANOSECONDS);
                    continue;
                }
                String token = UUID.randomUUID().toString();
                if (!claim(scope, token)) {
                    Thread.sleep(100);
                    continue;
                }
                try {
                    // A concurrent operation may have committed since the fast-path lookup.
                    var existing = read.get();
                    if (existing.isPresent()) {
                        tx.executeWithoutResult(s -> release(scope, token));
                        return existing.get();
                    }
                    Prepared<T> work = prepare.get();
                    tx.executeWithoutResult(s -> {
                        // DELETE takes a row lock until commit. A timed-out worker cannot publish
                        // stale data after its successor has taken over.
                        if (release(scope, token) != 1) throw busy();
                        work.save().run();
                    });
                    return work.value();
                } catch (RuntimeException | Error failure) {
                    try {
                        tx.executeWithoutResult(s -> release(scope, token));
                    } catch (RuntimeException cleanup) {
                        failure.addSuppressed(cleanup);
                    }
                    throw failure;
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw busy();
            } catch (ExecutionException | TimeoutException ex) {
                throw busy();
            } finally {
                if (other == null) {
                    running.remove(scope, signal);
                    signal.complete(null);
                }
            }
        }
    }

    private boolean claim(String scope, String token) {
        try {
            return Boolean.TRUE.equals(tx.execute(s -> {
                Instant now = Instant.now();
                if (em.find(InterviewLease.class, scope) != null) {
                    return em.createQuery("update InterviewLease l set l.holder=:token, l.deadline=:expiry " +
                                    "where l.scopeId=:scope and l.deadline < :now")
                            .setParameter("token", token).setParameter("expiry", now.plusSeconds(300))
                            .setParameter("scope", scope).setParameter("now", now).executeUpdate() == 1;
                }
                em.persist(new InterviewLease(scope, token, now.plusSeconds(300)));
                return true;
            }));
        } catch (DataIntegrityViolationException racedInsert) {
            // Simultaneous first claims from separate JVMs race on the primary key.
            Throwable cause = racedInsert.getMostSpecificCause();
            if (!(cause instanceof java.sql.SQLException sql) ||
                    (sql.getErrorCode() != 1062 && !"23505".equals(sql.getSQLState()))) {
                throw racedInsert;
            }
            return false;
        }
    }

    private int release(String scope, String token) {
        return em.createQuery("delete from InterviewLease l where l.scopeId=:scope and l.holder=:token")
                .setParameter("scope",scope).setParameter("token",token).executeUpdate();
    }

    private IllegalStateException busy() {
        return new IllegalStateException("上一次操作尚未完成，请稍后用原请求重试。");
    }
}
