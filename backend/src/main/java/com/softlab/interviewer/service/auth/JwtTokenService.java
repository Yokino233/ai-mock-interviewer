package com.softlab.interviewer.service.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

/**
 * 零额外依赖的轻量 JWT (HS256) 与 PBKDF2 加盐密码哈希工具。
 */
@Component
public class JwtTokenService {

    private static final long TOKEN_TTL_SECONDS = 7L * 24 * 3600;
    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int KEY_LENGTH = 256;

    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    private final byte[] signingKey;

    public record AuthPrincipal(String userId, String username, String nickname) {
    }

    public JwtTokenService(ObjectMapper objectMapper, @Value("${app.auth.jwt-secret:}") String secret) {
        this.objectMapper = objectMapper;
        if (secret.isBlank()) {
            // One process-local key for unconfigured single-instance demos.
            this.signingKey = new byte[32];
            secureRandom.nextBytes(this.signingKey);
        } else {
            this.signingKey = secret.getBytes(StandardCharsets.UTF_8);
        }
    }

    public String hashPassword(String rawPassword) {
        byte[] salt = new byte[16];
        secureRandom.nextBytes(salt);
        byte[] hash = pbkdf2(rawPassword, salt);
        return Base64.getEncoder().encodeToString(salt) + ":" + Base64.getEncoder().encodeToString(hash);
    }

    public boolean verifyPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || !storedHash.contains(":")) {
            return false;
        }
        String[] parts = storedHash.split(":", 2);
        byte[] salt = Base64.getDecoder().decode(parts[0]);
        byte[] expected = Base64.getDecoder().decode(parts[1]);
        byte[] actual = pbkdf2(rawPassword, salt);
        return MessageDigest.isEqual(expected, actual);
    }

    public String issueToken(AuthPrincipal principal) {
        try {
            String headerJson = objectMapper.writeValueAsString(Map.of("alg", "HS256", "typ", "JWT"));
            long now = Instant.now().getEpochSecond();
            String payloadJson = objectMapper.writeValueAsString(Map.of(
                    "sub", principal.userId(),
                    "username", principal.username(),
                    "nickname", principal.nickname(),
                    "iat", now,
                    "exp", now + TOKEN_TTL_SECONDS
            ));
            String header = base64Url(headerJson.getBytes(StandardCharsets.UTF_8));
            String payload = base64Url(payloadJson.getBytes(StandardCharsets.UTF_8));
            String signingInput = header + "." + payload;
            String signature = base64Url(hmacSha256(signingInput));
            return signingInput + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("签发登录令牌失败", e);
        }
    }

    public Optional<AuthPrincipal> parseToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = hmacSha256(signingInput);
            byte[] actualSig = Base64.getUrlDecoder().decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, actualSig)) {
                return Optional.empty();
            }
            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode node = objectMapper.readTree(payloadBytes);
            long exp = node.path("exp").asLong(0);
            if (exp < Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            String userId = node.path("sub").asText("");
            String username = node.path("username").asText("");
            String nickname = node.path("nickname").asText(username);
            if (userId.isBlank() || username.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(new AuthPrincipal(userId, username, nickname));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private byte[] pbkdf2(String password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH);
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return skf.generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("密码哈希计算失败", e);
        }
    }

    private byte[] hmacSha256(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
