package com.novapay.users.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class UserDtos {

    private UserDtos() {}

    public record ProfileResponse(
            UUID id,
            String email,
            String fullName,
            String phoneNumber,
            String preferredCurrency,
            String status,
            boolean emailVerified,
            boolean mfaEnabled,
            String profilePhotoUrl,
            String themePreference,
            boolean notifyTransactions,
            boolean notifySecurity,
            List<String> roles,
            Instant createdAt
    ) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @Size(max = 30) String phoneNumber,
            @Size(max = 500) String profilePhotoUrl
    ) {}

    public record UpdatePreferencesRequest(
            @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String preferredCurrency,
            @Pattern(regexp = "light|dark") String themePreference,
            Boolean notifyTransactions,
            Boolean notifySecurity
    ) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}

    public record UserLookupResponse(
            UUID id,
            String fullName,
            String email
    ) {}
}
