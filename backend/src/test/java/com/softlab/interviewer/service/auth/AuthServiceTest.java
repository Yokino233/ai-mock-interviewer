package com.softlab.interviewer.service.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:test_auth_db;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.knowledge-base-dir=../knowledge-base",
        "app.dashscope.api-key="
})
class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Test
    void shouldRegisterLoginVerifyJwtAndRejectWrongPassword() {
        Map<String, Object> reg = authService.register("alice2026", "pass1234", "爱丽丝", "java-backend");
        String token = (String) reg.get("token");
        assertNotNull(token);

        Optional<JwtTokenService.AuthPrincipal> parsed = jwtTokenService.parseToken(token);
        assertTrue(parsed.isPresent());
        assertEquals("alice2026", parsed.get().username());
        assertEquals("爱丽丝", parsed.get().nickname());

        Map<String, Object> loggedIn = authService.login("alice2026", "pass1234");
        assertNotNull(loggedIn.get("token"));

        assertThrows(IllegalArgumentException.class, () -> authService.login("alice2026", "wrongpass"));

        Map<String, Object> demo = authService.loginDemo();
        assertNotNull(demo.get("token"));
    }
}
