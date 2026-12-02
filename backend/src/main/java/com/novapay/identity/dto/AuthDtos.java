package com.novapay.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @Size(max = 30) String phoneNumber,
            @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String preferredCurrency
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            String mfaCode
    ) {}

    public record AuthUserView(
            UUID id,
            String email,
            String fullName,
            String preferredCurrency,
            boolean emailVerified,
            boolean mfaEnabled,
            String themePreference,
            List<String> roles
    ) {}

    public record AuthResponse(
            String accessToken,
            long expiresInSeconds,
            boolean mfaRequired,
            AuthUserView user,
            String devVerificationToken
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank @Email String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}

    public record VerifyEmailRequest(
            @NotBlank String token
    ) {}

    public record MfaEnrollResponse(
            String secret,
            String otpAuthUri
    ) {}

    public record MfaVerifyRequest(
            @NotBlank @Pattern(regexp = "\\d{6}") String code
    ) {}

    public record MfaEnableResponse(
            List<String> recoveryCodes
    ) {}

    public record SessionView(
            UUID id,
            String userAgent,
            String ipAddress,
            Instant createdAt,
            Instant expiresAt
    ) {}
}
