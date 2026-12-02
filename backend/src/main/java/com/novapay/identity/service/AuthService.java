package com.novapay.identity.service;

import com.novapay.audit.service.AuditService;
import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.common.security.AesEncryptionService;
import com.novapay.identity.dto.AuthDtos.*;
import com.novapay.identity.entity.EmailVerificationToken;
import com.novapay.identity.entity.MfaRecoveryCode;
import com.novapay.identity.entity.MfaSecret;
import com.novapay.identity.entity.PasswordResetToken;
import com.novapay.identity.entity.RefreshToken;
import com.novapay.identity.repository.EmailVerificationTokenRepository;
import com.novapay.identity.repository.MfaRecoveryCodeRepository;
import com.novapay.identity.repository.MfaSecretRepository;
import com.novapay.identity.repository.PasswordResetTokenRepository;
import com.novapay.identity.repository.RefreshTokenRepository;
import com.novapay.users.entity.Role;
import com.novapay.users.entity.User;
import com.novapay.users.repository.RoleRepository;
import com.novapay.users.repository.UserRepository;
import com.novapay.wallets.service.WalletService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_DURATION_MINUTES = 15;
    private static final java.util.Set<String> COMMON_WEAK_PASSWORDS = java.util.Set.of(
            "password", "password123", "12345678", "123456789", "qwerty123", "letmein123", "admin123", "welcome123"
    );

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final MfaSecretRepository mfaSecretRepository;
    private final MfaRecoveryCodeRepository mfaRecoveryCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TotpService totpService;
    private final AesEncryptionService aesEncryptionService;
    private final AuditService auditService;
    private final WalletService walletService;
    private final long refreshTokenExpirationMs;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            MfaSecretRepository mfaSecretRepository,
            MfaRecoveryCodeRepository mfaRecoveryCodeRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TotpService totpService,
            AesEncryptionService aesEncryptionService,
            AuditService auditService,
            WalletService walletService,
            @Value("${novapay.security.jwt.refresh-token-expiration-ms}") long refreshTokenExpirationMs) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.mfaSecretRepository = mfaSecretRepository;
        this.mfaRecoveryCodeRepository = mfaRecoveryCodeRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.totpService = totpService;
        this.aesEncryptionService = aesEncryptionService;
        this.auditService = auditService;
        this.walletService = walletService;
        this.refreshTokenExpirationMs = refreshTokenExpirationMs;
    }

    public record AuthResult(AuthResponse response, String rawRefreshToken) {}

    @Transactional
    public AuthResult register(RegisterRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        validatePasswordStrength(request.password());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "An account with this email already exists");
        }

        Role userRole = roleRepository.findByName("ROLE_USER")
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "Default role not seeded"));

        String currency = request.preferredCurrency() != null
                ? CurrencyCode.fromCode(request.preferredCurrency()).name()
                : "USD";

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhoneNumber(request.phoneNumber() != null ? request.phoneNumber().trim() : null);
        user.setPreferredCurrency(currency);
        user.setStatus("ACTIVE");
        user.setEmailVerified(false);
        user.getRoles().add(userRole);
        userRepository.save(user);
        walletService.getOrCreateWalletEntity(user.getId(), currency);

        String rawVerifyToken = generateOpaqueToken();
        EmailVerificationToken verifyToken = new EmailVerificationToken();
        verifyToken.setUserId(user.getId());
        verifyToken.setTokenHash(sha256(rawVerifyToken));
        verifyToken.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        emailVerificationTokenRepository.save(verifyToken);

        String rawRefreshToken = issueRefreshToken(user.getId(), UUID.randomUUID(), userAgent, ipAddress);
        String accessToken = jwtService.generateAccessToken(user);

        auditService.logSuccess(user.getId(), user.getEmail(), "USER_REGISTERED", "USER", user.getId().toString(),
                "Registered with preferred currency " + currency);

        AuthResponse response = new AuthResponse(
                accessToken,
                jwtService.getAccessTokenExpirationSeconds(),
                false,
                toUserView(user),
                rawVerifyToken
        );
        return new AuthResult(response, rawRefreshToken);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public AuthResult login(LoginRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> {
                    auditService.logFailure(null, normalizedEmail, "LOGIN", "USER", normalizedEmail, "Unknown email");
                    return new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
                });

        if (!"ACTIVE".equals(user.getStatus())) {
            auditService.logFailure(user.getId(), user.getEmail(), "LOGIN", "USER", user.getId().toString(), "Account inactive: " + user.getStatus());
            throw new BusinessException(ErrorCode.ACCOUNT_INACTIVE, "Account is " + user.getStatus().toLowerCase());
        }

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            auditService.logFailure(user.getId(), user.getEmail(), "LOGIN", "USER", user.getId().toString(), "Account temporarily locked");
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED, "Account temporarily locked due to too many failed attempts");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(Instant.now().plus(LOCK_DURATION_MINUTES, ChronoUnit.MINUTES));
            }
            userRepository.save(user);
            auditService.logFailure(user.getId(), user.getEmail(), "LOGIN", "USER", user.getId().toString(), "Invalid password");
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        if (user.isMfaEnabled()) {
            if (request.mfaCode() == null || request.mfaCode().isBlank()) {
                return new AuthResult(
                        new AuthResponse(null, 0, true, null, null),
                        null
                );
            }
            MfaSecret mfaSecret = mfaSecretRepository.findByUserId(user.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "MFA configuration missing"));
            String submitted = request.mfaCode().trim();
            String secret = aesEncryptionService.decrypt(mfaSecret.getEncryptedSecret());
            var matchedBucket = totpService.verifyCodeWithBucket(secret, submitted, mfaSecret.getLastUsedBucket());
            if (matchedBucket.isPresent()) {
                mfaSecret.setLastUsedBucket(matchedBucket.getAsLong());
                mfaSecretRepository.save(mfaSecret);
            } else if (!consumeRecoveryCode(user.getId(), submitted)) {
                auditService.logFailure(user.getId(), user.getEmail(), "LOGIN_MFA", "USER", user.getId().toString(), "Invalid or replayed MFA code");
                throw new BusinessException(ErrorCode.INVALID_MFA_CODE, "Invalid or already used MFA code");
            }
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        String rawRefreshToken = issueRefreshToken(user.getId(), UUID.randomUUID(), userAgent, ipAddress);
        String accessToken = jwtService.generateAccessToken(user);

        auditService.logSuccess(user.getId(), user.getEmail(), "LOGIN_SUCCESS", "USER", user.getId().toString(),
                "Login from " + ipAddress);

        return new AuthResult(
                new AuthResponse(accessToken, jwtService.getAccessTokenExpirationSeconds(), false, toUserView(user), null),
                rawRefreshToken
        );
    }

    @Transactional
    public AuthResult refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Refresh token is missing");
        }

        String hash = sha256(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid refresh token"));

        // Reuse detection: if a revoked token is presented again, revoke the entire token family
        if (existing.isRevoked()) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId());
            auditService.logFailure(existing.getUserId(), null, "REFRESH_TOKEN_REUSE", "SESSION",
                    existing.getFamilyId().toString(), "Revoked token family due to reuse attempt");
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Refresh token reuse detected. Please log in again.");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Refresh token has expired");
        }

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "User not found"));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_INACTIVE, "Account is not active");
        }

        existing.setRevoked(true);
        String nextRawToken = generateOpaqueToken();
        RefreshToken replacement = new RefreshToken();
        replacement.setUserId(user.getId());
        replacement.setFamilyId(existing.getFamilyId());
        replacement.setTokenHash(sha256(nextRawToken));
        replacement.setExpiresAt(Instant.now().plusMillis(refreshTokenExpirationMs));
        replacement.setUserAgent(truncate(userAgent, 500));
        replacement.setIpAddress(truncate(ipAddress, 64));
        refreshTokenRepository.save(replacement);

        existing.setReplacedByTokenId(replacement.getId());
        refreshTokenRepository.save(existing);

        String accessToken = jwtService.generateAccessToken(user);
        return new AuthResult(
                new AuthResponse(accessToken, jwtService.getAccessTokenExpirationSeconds(), false, toUserView(user), null),
                nextRawToken
        );
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(sha256(rawRefreshToken)).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            auditService.logSuccess(token.getUserId(), null, "LOGOUT", "SESSION", token.getId().toString(), "User logged out");
        });
    }

    @Transactional
    public String requestPasswordReset(String email) {
        var userOpt = userRepository.findByEmailIgnoreCase(email.trim());
        if (userOpt.isEmpty()) {
            // Do not reveal whether email exists
            return null;
        }
        User user = userOpt.get();
        String rawToken = generateOpaqueToken();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUserId(user.getId());
        resetToken.setTokenHash(sha256(rawToken));
        resetToken.setExpiresAt(Instant.now().plus(30, ChronoUnit.MINUTES));
        passwordResetTokenRepository.save(resetToken);

        auditService.logSuccess(user.getId(), user.getEmail(), "PASSWORD_RESET_REQUESTED", "USER", user.getId().toString(), "Password reset token issued");
        return rawToken;
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHash(sha256(request.token()))
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid or expired reset token"));
        if (token.isUsed() || token.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid or expired reset token");
        }
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        validatePasswordStrength(request.newPassword());

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        token.setUsed(true);
        passwordResetTokenRepository.save(token);
        refreshTokenRepository.revokeAllForUser(user.getId());

        auditService.logSuccess(user.getId(), user.getEmail(), "PASSWORD_RESET_COMPLETED", "USER", user.getId().toString(), "Password reset completed");
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        EmailVerificationToken token = emailVerificationTokenRepository.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid or expired verification token"));
        if (token.isUsed() || token.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "Invalid or expired verification token");
        }
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        user.setEmailVerified(true);
        userRepository.save(user);

        token.setUsed(true);
        emailVerificationTokenRepository.save(token);
        auditService.logSuccess(user.getId(), user.getEmail(), "EMAIL_VERIFIED", "USER", user.getId().toString(), "Email verified");
    }

    @Transactional
    public MfaEnrollResponse enrollMfa(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        String secret = totpService.generateSecret();
        MfaSecret entity = mfaSecretRepository.findByUserId(userId).orElseGet(MfaSecret::new);
        entity.setUserId(userId);
        entity.setEncryptedSecret(aesEncryptionService.encrypt(secret));
        entity.setVerified(false);
        mfaSecretRepository.save(entity);

        auditService.logSuccess(userId, user.getEmail(), "MFA_ENROLL_INITIATED", "USER", userId.toString(), "MFA enrollment initiated");
        return new MfaEnrollResponse(secret, totpService.buildOtpAuthUri(user.getEmail(), secret));
    }

    @Transactional
    public MfaEnableResponse verifyAndEnableMfa(UUID userId, String code) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        MfaSecret mfaSecret = mfaSecretRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "MFA enrollment not found"));
        String secret = aesEncryptionService.decrypt(mfaSecret.getEncryptedSecret());
        var matchedBucket = totpService.verifyCodeWithBucket(secret, code, mfaSecret.getLastUsedBucket());
        if (matchedBucket.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_MFA_CODE, "Invalid TOTP verification code");
        }
        mfaSecret.setVerified(true);
        mfaSecret.setLastUsedBucket(matchedBucket.getAsLong());
        mfaSecretRepository.save(mfaSecret);
        user.setMfaEnabled(true);
        userRepository.save(user);
        List<String> recoveryCodes = generateAndStoreRecoveryCodes(userId);
        auditService.logSuccess(userId, user.getEmail(), "MFA_ENABLED", "USER", userId.toString(), "TOTP MFA enabled with recovery codes");
        return new MfaEnableResponse(recoveryCodes);
    }

    @Transactional
    public MfaEnableResponse regenerateRecoveryCodes(UUID userId, String code) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        if (!user.isMfaEnabled()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "MFA must be enabled to regenerate recovery codes");
        }
        MfaSecret mfaSecret = mfaSecretRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "MFA is not configured"));
        String secret = aesEncryptionService.decrypt(mfaSecret.getEncryptedSecret());
        var matchedBucket = totpService.verifyCodeWithBucket(secret, code, mfaSecret.getLastUsedBucket());
        if (matchedBucket.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_MFA_CODE, "Invalid TOTP verification code");
        }
        mfaSecret.setLastUsedBucket(matchedBucket.getAsLong());
        mfaSecretRepository.save(mfaSecret);
        List<String> recoveryCodes = generateAndStoreRecoveryCodes(userId);
        auditService.logSuccess(userId, user.getEmail(), "MFA_RECOVERY_REGENERATED", "USER", userId.toString(), "MFA recovery codes regenerated");
        return new MfaEnableResponse(recoveryCodes);
    }

    @Transactional
    public void disableMfa(UUID userId, String code) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        MfaSecret mfaSecret = mfaSecretRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "MFA is not configured"));
        String secret = aesEncryptionService.decrypt(mfaSecret.getEncryptedSecret());
        var matchedBucket = totpService.verifyCodeWithBucket(secret, code, mfaSecret.getLastUsedBucket());
        if (matchedBucket.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_MFA_CODE, "Invalid TOTP verification code");
        }
        user.setMfaEnabled(false);
        userRepository.save(user);
        mfaRecoveryCodeRepository.deleteByUserId(userId);
        mfaSecretRepository.delete(mfaSecret);
        auditService.logSuccess(userId, user.getEmail(), "MFA_DISABLED", "USER", userId.toString(), "TOTP MFA disabled");
    }

    private List<String> generateAndStoreRecoveryCodes(UUID userId) {
        mfaRecoveryCodeRepository.deleteByUserId(userId);
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        List<String> plainCodes = new java.util.ArrayList<>(8);
        List<MfaRecoveryCode> entities = new java.util.ArrayList<>(8);
        for (int i = 0; i < 8; i++) {
            StringBuilder sb = new StringBuilder();
            for (int c = 0; c < 12; c++) {
                if (c > 0 && c % 4 == 0) sb.append('-');
                sb.append(alphabet.charAt(secureRandom.nextInt(alphabet.length())));
            }
            String plain = sb.toString();
            plainCodes.add(plain);
            MfaRecoveryCode entity = new MfaRecoveryCode();
            entity.setUserId(userId);
            entity.setCodeHash(sha256(plain));
            entities.add(entity);
        }
        mfaRecoveryCodeRepository.saveAll(entities);
        return plainCodes;
    }

    private boolean consumeRecoveryCode(UUID userId, String submittedCode) {
        String normalized = submittedCode.trim().toUpperCase();
        String hash = sha256(normalized);
        List<MfaRecoveryCode> activeCodes = mfaRecoveryCodeRepository.findByUserIdAndUsedFalse(userId);
        for (MfaRecoveryCode rc : activeCodes) {
            if (MessageDigest.isEqual(
                    rc.getCodeHash().getBytes(StandardCharsets.UTF_8),
                    hash.getBytes(StandardCharsets.UTF_8))) {
                rc.setUsed(true);
                rc.setUsedAt(Instant.now());
                mfaRecoveryCodeRepository.save(rc);
                auditService.logSuccess(userId, null, "MFA_RECOVERY_CODE_USED", "USER", userId.toString(), "Single-use MFA recovery code consumed");
                return true;
            }
        }
        return false;
    }

    private void validatePasswordStrength(String password) {
        if (password == null || password.length() < 8 || password.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Password must be between 8 and 100 characters");
        }
        if (COMMON_WEAK_PASSWORDS.contains(password.toLowerCase())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Password is too common. Please choose a stronger password");
        }
    }

    public List<SessionView> listActiveSessions(UUID userId) {
        return refreshTokenRepository
                .findByUserIdAndRevokedFalseAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now())
                .stream()
                .map(t -> new SessionView(t.getId(), t.getUserAgent(), t.getIpAddress(), t.getCreatedAt(), t.getExpiresAt()))
                .toList();
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        RefreshToken token = refreshTokenRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Session not found"));
        if (!token.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Cannot revoke another user's session");
        }
        token.setRevoked(true);
        refreshTokenRepository.save(token);
        auditService.logSuccess(userId, null, "SESSION_REVOKED", "SESSION", sessionId.toString(), "Session revoked");
    }

    private String issueRefreshToken(UUID userId, UUID familyId, String userAgent, String ipAddress) {
        String rawToken = generateOpaqueToken();
        RefreshToken token = new RefreshToken();
        token.setUserId(userId);
        token.setFamilyId(familyId);
        token.setTokenHash(sha256(rawToken));
        token.setExpiresAt(Instant.now().plusMillis(refreshTokenExpirationMs));
        token.setUserAgent(truncate(userAgent, 500));
        token.setIpAddress(truncate(ipAddress, 64));
        refreshTokenRepository.save(token);
        return rawToken;
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private AuthUserView toUserView(User user) {
        return new AuthUserView(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPreferredCurrency(),
                user.isEmailVerified(),
                user.isMfaEnabled(),
                user.getThemePreference(),
                user.getRoles().stream().map(Role::getName).toList()
        );
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }
}
