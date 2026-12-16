package com.softlab.interviewer.service.auth;

import com.softlab.interviewer.entity.UserEntity;
import com.softlab.interviewer.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final JwtTokenService jwtTokenService;

    public AuthService(UserRepository userRepository, JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.jwtTokenService = jwtTokenService;
    }

    /**
     * 启动时自动初始化内置演示账号，方便答辩一键体验。
     */
    @PostConstruct
    public void ensureDemoUser() {
        if (!userRepository.existsByUsername("demo")) {
            UserEntity demo = new UserEntity();
            demo.setId(AuthContext.DEFAULT_USER_ID);
            demo.setUsername("demo");
            demo.setNickname("演示同学");
            demo.setPasswordHash(jwtTokenService.hashPassword(java.util.UUID.randomUUID().toString()));
            demo.setTargetRole("java-backend");
            demo.setCreatedAt(LocalDateTime.now());
            userRepository.save(demo);
            log.info("Initialized default demo account: username=demo");
        }
    }

    public Map<String, Object> register(String username, String password, String nickname, String targetRole) {
        String cleanUser = username == null ? "" : username.trim();
        String cleanPass = password == null ? "" : password.trim();
        String cleanNick = (nickname == null || nickname.isBlank()) ? cleanUser : nickname.trim();

        if (cleanUser.length() < 3 || cleanUser.length() > 32) {
            throw new IllegalArgumentException("用户名长度需在 3–32 位之间");
        }
        if (cleanPass.length() < 6) {
            throw new IllegalArgumentException("密码长度不能少于 6 位");
        }
        if (userRepository.existsByUsername(cleanUser)) {
            throw new IllegalArgumentException("该用户名已被注册，请直接登录或更换用户名");
        }

        UserEntity user = new UserEntity();
        user.setId("user-" + UUID.randomUUID().toString().substring(0, 8));
        user.setUsername(cleanUser);
        user.setNickname(cleanNick);
        user.setPasswordHash(jwtTokenService.hashPassword(cleanPass));
        user.setTargetRole((targetRole == null || targetRole.isBlank()) ? "java-backend" : targetRole.trim());
        user.setCreatedAt(LocalDateTime.now());
        userRepository.save(user);

        return buildAuthPayload(user);
    }

    public Map<String, Object> login(String username, String password) {
        String cleanUser = username == null ? "" : username.trim();
        String cleanPass = password == null ? "" : password.trim();

        UserEntity user = userRepository.findByUsername(cleanUser)
                .orElseThrow(() -> new IllegalArgumentException("用户名或密码错误"));
        if (!jwtTokenService.verifyPassword(cleanPass, user.getPasswordHash())) {
            throw new IllegalArgumentException("用户名或密码错误");
        }
        return buildAuthPayload(user);
    }

    public Map<String, Object> loginDemo() {
        ensureDemoUser();
        UserEntity demo = userRepository.findByUsername("demo")
                .orElseThrow(() -> new IllegalStateException("演示账号初始化失败"));
        return buildAuthPayload(demo);
    }

    public Map<String, Object> getProfile(String userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        return toUserView(user);
    }

    private Map<String, Object> buildAuthPayload(UserEntity user) {
        JwtTokenService.AuthPrincipal principal = new JwtTokenService.AuthPrincipal(
                user.getId(), user.getUsername(), user.getNickname());
        String token = jwtTokenService.issueToken(principal);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("token", token);
        res.put("user", toUserView(user));
        return res;
    }

    private Map<String, Object> toUserView(UserEntity user) {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", user.getId());
        u.put("username", user.getUsername());
        u.put("nickname", user.getNickname());
        u.put("targetRole", user.getTargetRole());
        return u;
    }
}
