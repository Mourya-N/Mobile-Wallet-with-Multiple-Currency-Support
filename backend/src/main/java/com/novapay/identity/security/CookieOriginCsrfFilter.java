package com.novapay.identity.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.novapay.common.dto.ApiResponse;
import com.novapay.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates Origin/Referer on cookie-authenticated endpoints (/auth/refresh, /auth/logout)
 * to mitigate cross-site request forgery even when SameSite=Lax is used in local dev.
 */
@Component
public class CookieOriginCsrfFilter extends OncePerRequestFilter {

    private final Set<String> allowedOrigins;
    private final ObjectMapper objectMapper;

    public CookieOriginCsrfFilter(
            @Value("${novapay.security.cors.allowed-origins}") String allowedOriginsCsv,
            ObjectMapper objectMapper) {
        this.allowedOrigins = Arrays.stream(allowedOriginsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if ("POST".equalsIgnoreCase(request.getMethod())
                && (path.equals("/api/v1/auth/refresh") || path.equals("/api/v1/auth/logout"))) {
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.isBlank() && !allowedOrigins.contains(origin.trim())) {
                reject(response, "Cross-origin request rejected");
                return;
            }
            if ((origin == null || origin.isBlank())) {
                String referer = request.getHeader("Referer");
                if (referer != null && !referer.isBlank()) {
                    try {
                        URI uri = URI.create(referer);
                        String refOrigin = uri.getScheme() + "://" + uri.getAuthority();
                        if (!allowedOrigins.contains(refOrigin)) {
                            reject(response, "Cross-origin referer rejected");
                            return;
                        }
                    } catch (Exception e) {
                        reject(response, "Invalid referer header");
                        return;
                    }
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(403);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                ApiResponse.error(message, ErrorCode.FORBIDDEN.name())
        ));
    }
}
