package com.softlab.interviewer.config;

import com.softlab.interviewer.service.auth.AuthContext;
import com.softlab.interviewer.service.auth.JwtTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * 轻量 JWT 鉴权拦截器：
 * - 解析 Authorization: Bearer <token> 并注入 AuthContext；
 * - 对需要用户身份的面试/报告接口校验登录态，未登录返回 401 JSON；
 * - 公开接口（登录注册、健康检查、题库、演示报告等）直接放行。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtTokenService jwtTokenService;

    public AuthInterceptor(JwtTokenService jwtTokenService) {
        this.jwtTokenService = jwtTokenService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            Optional<JwtTokenService.AuthPrincipal> principal = jwtTokenService.parseToken(token);
            principal.ifPresent(AuthContext::set);
        }

        String path = request.getRequestURI();
        if (requiresAuth(path) && AuthContext.get() == null) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\":\"请先登录账号后再使用此功能\"}");
            return false;
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }

    private boolean requiresAuth(String path) {
        if (path == null) return false;
        if (path.startsWith("/api/auth/me")) return true;
        if (path.startsWith("/api/interviews")) return true;
        if (path.startsWith("/api/growth")) return true;
        if (path.equals("/api/reports")) return true;
        if (path.startsWith("/api/reports/") && !path.equalsIgnoreCase("/api/reports/demo")) return true;
        return false;
    }
}
