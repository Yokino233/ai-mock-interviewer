package com.softlab.interviewer.service.auth;

/**
 * 当前请求线程的登录用户上下文（由 AuthInterceptor 自动注入与清理）。
 */
public final class AuthContext {

    public static final String DEFAULT_USER_ID = "user-demo";

    private static final ThreadLocal<JwtTokenService.AuthPrincipal> CURRENT = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(JwtTokenService.AuthPrincipal principal) {
        CURRENT.set(principal);
    }

    public static JwtTokenService.AuthPrincipal get() {
        return CURRENT.get();
    }

    public static String getCurrentUserId() {
        JwtTokenService.AuthPrincipal p = CURRENT.get();
        return p != null ? p.userId() : DEFAULT_USER_ID;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
