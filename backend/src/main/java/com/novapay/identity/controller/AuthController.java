package com.novapay.identity.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.identity.dto.AuthDtos.*;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.identity.service.AuthService;
import com.novapay.identity.service.AuthService.AuthResult;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String REFRESH_COOKIE_NAME = "novapay_refresh_token";

    private final AuthService authService;
    private final boolean cookieSecure;
    private final String cookieSameSite;
    private final long refreshExpirationMs;

    public AuthController(
            AuthService authService,
            @Value("${novapay.security.cookie.secure:false}") boolean cookieSecure,
            @Value("${novapay.security.cookie.same-site:Lax}") String cookieSameSite,
            @Value("${novapay.security.jwt.refresh-token-expiration-ms}") long refreshExpirationMs) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = cookieSameSite;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    @PostMapping("/register")
    public ApiResponse<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        AuthResult result = authService.register(request, httpReq.getHeader("User-Agent"), extractIp(httpReq));
        setRefreshCookie(httpRes, result.rawRefreshToken());
        return ApiResponse.ok("Account registered successfully", result.response());
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpReq,
            HttpServletResponse httpRes) {
        AuthResult result = authService.login(request, httpReq.getHeader("User-Agent"), extractIp(httpReq));
        if (result.rawRefreshToken() != null) {
            setRefreshCookie(httpRes, result.rawRefreshToken());
        }
        String msg = result.response().mfaRequired() ? "MFA code required" : "Login successful";
        return ApiResponse.ok(msg, result.response());
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthResponse> refresh(HttpServletRequest httpReq, HttpServletResponse httpRes) {
        String rawToken = extractRefreshCookie(httpReq);
        AuthResult result = authService.refresh(rawToken, httpReq.getHeader("User-Agent"), extractIp(httpReq));
        setRefreshCookie(httpRes, result.rawRefreshToken());
        return ApiResponse.ok("Token refreshed", result.response());
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest httpReq, HttpServletResponse httpRes) {
        authService.logout(extractRefreshCookie(httpReq));
        clearRefreshCookie(httpRes);
        return ApiResponse.ok("Logged out successfully", null);
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String devToken = authService.requestPasswordReset(request.email());
        return ApiResponse.ok("If the email exists, password reset instructions have been issued",
                devToken != null ? Map.of("devResetToken", devToken) : Map.of());
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.ok("Password reset successfully", null);
    }

    @PostMapping("/verify-email")
    public ApiResponse<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        authService.verifyEmail(request.token());
        return ApiResponse.ok("Email verified successfully", null);
    }

    @PostMapping("/mfa/enroll")
    public ApiResponse<MfaEnrollResponse> enrollMfa(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        return ApiResponse.ok(authService.enrollMfa(principal.userId()));
    }

    @PostMapping("/mfa/verify")
    public ApiResponse<MfaEnableResponse> verifyMfa(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody MfaVerifyRequest request) {
        return ApiResponse.ok("MFA enabled successfully. Store your recovery codes safely.",
                authService.verifyAndEnableMfa(principal.userId(), request.code()));
    }

    @PostMapping("/mfa/recovery-codes/regenerate")
    public ApiResponse<MfaEnableResponse> regenerateRecoveryCodes(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody MfaVerifyRequest request) {
        return ApiResponse.ok("Recovery codes regenerated",
                authService.regenerateRecoveryCodes(principal.userId(), request.code()));
    }

    @PostMapping("/mfa/disable")
    public ApiResponse<Void> disableMfa(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody MfaVerifyRequest request) {
        authService.disableMfa(principal.userId(), request.code());
        return ApiResponse.ok("MFA disabled successfully", null);
    }

    @GetMapping("/sessions")
    public ApiResponse<List<SessionView>> sessions(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        return ApiResponse.ok(authService.listActiveSessions(principal.userId()));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> revokeSession(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID sessionId) {
        authService.revokeSession(principal.userId(), sessionId);
        return ApiResponse.ok("Session revoked", null);
    }

    private void setRefreshCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/api/v1/auth")
                .maxAge(Duration.ofMillis(refreshExpirationMs))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/api/v1/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie c : request.getCookies()) {
            if (REFRESH_COOKIE_NAME.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    private String extractIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
