package com.novapay.identity.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.novapay.common.dto.ApiResponse;
import com.novapay.common.exception.ErrorCode;
import com.novapay.identity.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    public RateLimitingFilter(RateLimitService rateLimitService, ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String clientIp = request.getRemoteAddr();

        int limit = -1;
        String bucket = null;

        if (path.startsWith("/api/v1/auth/login")
                || path.startsWith("/api/v1/auth/register")
                || path.startsWith("/api/v1/auth/forgot-password")
                || path.startsWith("/api/v1/auth/reset-password")
                || path.startsWith("/api/v1/auth/verify-email")) {
            limit = 20;
            bucket = "auth:" + clientIp + ":" + path;
        } else if (path.startsWith("/api/v1/auth/mfa") || path.equals("/api/v1/auth/refresh")) {
            limit = 30;
            bucket = "auth-mfa:" + identityOrIp(clientIp) + ":" + path;
        } else if ("POST".equalsIgnoreCase(method) && (
                path.startsWith("/api/v1/transfers")
                        || path.startsWith("/api/v1/withdrawals")
                        || path.startsWith("/api/v1/deposits")
                        || path.startsWith("/api/v1/exchange/quotes")
                        || path.startsWith("/api/v1/exchange/convert")
                        || path.startsWith("/api/v1/beneficiaries"))) {
            limit = 60;
            bucket = "fin:" + identityOrIp(clientIp) + ":" + path;
        } else if (path.startsWith("/api/v1/webhooks/")) {
            limit = 120;
            bucket = "webhook:" + clientIp;
        }

        if (limit > 0 && bucket != null) {
            boolean allowed = rateLimitService.isAllowed(bucket, limit, Duration.ofMinutes(1));
            if (!allowed) {
                response.setStatus(429);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write(objectMapper.writeValueAsString(
                        ApiResponse.error("Too many requests. Please try again later.", ErrorCode.RATE_LIMIT_EXCEEDED.name())
                ));
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private String identityOrIp(String fallbackIp) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof NovapayUserPrincipal principal) {
            return principal.userId().toString();
        }
        return fallbackIp;
    }
}
