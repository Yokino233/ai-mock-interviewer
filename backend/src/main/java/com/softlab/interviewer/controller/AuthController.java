package com.softlab.interviewer.controller;

import com.softlab.interviewer.service.auth.AuthContext;
import com.softlab.interviewer.service.auth.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> body) {
        return authService.register(
                body.get("username"),
                body.get("password"),
                body.get("nickname"),
                body.get("targetRole")
        );
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        return authService.login(body.get("username"), body.get("password"));
    }

    @PostMapping("/demo")
    public Map<String, Object> loginDemo() {
        return authService.loginDemo();
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        return authService.getProfile(AuthContext.getCurrentUserId());
    }
}
