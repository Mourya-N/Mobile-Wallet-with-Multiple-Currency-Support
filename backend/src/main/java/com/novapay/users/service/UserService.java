package com.novapay.users.service;

import com.novapay.audit.service.AuditService;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.identity.repository.RefreshTokenRepository;
import com.novapay.users.dto.UserDtos.*;
import com.novapay.users.entity.Role;
import com.novapay.users.entity.User;
import com.novapay.users.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       RefreshTokenRepository refreshTokenRepository,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
    }

    public ProfileResponse getProfile(UUID userId) {
        User user = getActiveOrAnyUser(userId);
        return toProfile(user);
    }

    @Transactional
    public ProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = getActiveOrAnyUser(userId);
        user.setFullName(request.fullName().trim());
        user.setPhoneNumber(request.phoneNumber() != null ? request.phoneNumber().trim() : null);
        user.setProfilePhotoUrl(request.profilePhotoUrl() != null ? request.profilePhotoUrl().trim() : null);
        userRepository.save(user);
        auditService.logSuccess(userId, user.getEmail(), "PROFILE_UPDATED", "USER", userId.toString(), "Profile updated");
        return toProfile(user);
    }

    @Transactional
    public ProfileResponse updatePreferences(UUID userId, UpdatePreferencesRequest request) {
        User user = getActiveOrAnyUser(userId);
        if (request.preferredCurrency() != null) {
            user.setPreferredCurrency(request.preferredCurrency());
        }
        if (request.themePreference() != null) {
            user.setThemePreference(request.themePreference());
        }
        if (request.notifyTransactions() != null) {
            user.setNotifyTransactions(request.notifyTransactions());
        }
        if (request.notifySecurity() != null) {
            user.setNotifySecurity(request.notifySecurity());
        }
        userRepository.save(user);
        return toProfile(user);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = getActiveOrAnyUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            auditService.logFailure(userId, user.getEmail(), "PASSWORD_CHANGE", "USER", userId.toString(), "Invalid current password");
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId);
        auditService.logSuccess(userId, user.getEmail(), "PASSWORD_CHANGED", "USER", userId.toString(), "Password changed and sessions revoked");
    }

    @Transactional
    public void deactivateAccount(UUID userId) {
        User user = getActiveOrAnyUser(userId);
        user.setStatus("DEACTIVATED");
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId);
        auditService.logSuccess(userId, user.getEmail(), "ACCOUNT_DEACTIVATED", "USER", userId.toString(), "User deactivated account");
    }

    public UserLookupResponse lookupByEmail(UUID requesterId, String email) {
        User target = userRepository.findByEmailIgnoreCase(email.trim())
                .filter(u -> "ACTIVE".equals(u.getStatus()))
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Recipient user not found"));
        if (target.getId().equals(requesterId)) {
            throw new BusinessException(ErrorCode.SELF_TRANSFER_NOT_ALLOWED, "Cannot select your own account as recipient");
        }
        return new UserLookupResponse(target.getId(), target.getFullName(), target.getEmail());
    }

    public User getActiveOrAnyUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
    }

    private ProfileResponse toProfile(User user) {
        return new ProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getPreferredCurrency(),
                user.getStatus(),
                user.isEmailVerified(),
                user.isMfaEnabled(),
                user.getProfilePhotoUrl(),
                user.getThemePreference(),
                user.isNotifyTransactions(),
                user.isNotifySecurity(),
                user.getRoles().stream().map(Role::getName).toList(),
                user.getCreatedAt()
        );
    }
}
