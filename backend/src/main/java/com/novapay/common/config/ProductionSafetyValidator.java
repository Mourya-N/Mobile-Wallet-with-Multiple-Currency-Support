package com.novapay.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Production startup guardrail: refuses to boot under the 'prod' profile if any
 * development fallback, weak/default secret, or insecure web setting is active.
 */
@Component
@Profile("prod")
public class ProductionSafetyValidator implements ApplicationRunner {

    private final String jwtSecret;
    private final String encryptionKey;
    private final boolean cookieSecure;
    private final String corsOrigins;
    private final boolean razorpaySandbox;
    private final String razorpayWebhookSecret;
    private final boolean fixerAllowDevFallback;
    private final boolean docsEnabled;

    public ProductionSafetyValidator(
            @Value("${novapay.security.jwt.secret}") String jwtSecret,
            @Value("${novapay.security.encryption-key}") String encryptionKey,
            @Value("${novapay.security.cookie.secure}") boolean cookieSecure,
            @Value("${novapay.security.cors.allowed-origins}") String corsOrigins,
            @Value("${novapay.integrations.razorpay.sandbox-mode}") boolean razorpaySandbox,
            @Value("${novapay.integrations.razorpay.webhook-secret:}") String razorpayWebhookSecret,
            @Value("${novapay.integrations.fixer.allow-dev-fallback}") boolean fixerAllowDevFallback,
            @Value("${novapay.docs.enabled:false}") boolean docsEnabled) {
        this.jwtSecret = jwtSecret;
        this.encryptionKey = encryptionKey;
        this.cookieSecure = cookieSecure;
        this.corsOrigins = corsOrigins;
        this.razorpaySandbox = razorpaySandbox;
        this.razorpayWebhookSecret = razorpayWebhookSecret;
        this.fixerAllowDevFallback = fixerAllowDevFallback;
        this.docsEnabled = docsEnabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> violations = validate();
        if (!violations.isEmpty()) {
            throw new IllegalStateException(
                    "NOVAPAY production startup blocked due to insecure configuration: " + String.join("; ", violations)
            );
        }
    }

    public List<String> validate() {
        List<String> violations = new ArrayList<>();
        if (jwtSecret == null || jwtSecret.length() < 32 || jwtSecret.contains("dev-only") || jwtSecret.contains("change-me")) {
            violations.add("JWT_SECRET must be a unique >= 32-char production secret");
        }
        if (encryptionKey == null || encryptionKey.length() < 32 || encryptionKey.contains("dev-32byte") || encryptionKey.contains("change-me")) {
            violations.add("APP_ENCRYPTION_KEY must be a unique >= 32-char production secret");
        }
        if (!cookieSecure) {
            violations.add("COOKIE_SECURE must be true in production");
        }
        if (corsOrigins == null || corsOrigins.isBlank() || corsOrigins.contains("*") || corsOrigins.contains("localhost")) {
            violations.add("CORS_ALLOWED_ORIGINS must not contain wildcards or localhost in production");
        }
        if (razorpaySandbox) {
            violations.add("RAZORPAY_SANDBOX_MODE must be false in production");
        }
        if (razorpayWebhookSecret == null || razorpayWebhookSecret.isBlank()) {
            violations.add("RAZORPAY_WEBHOOK_SECRET is required in production");
        }
        if (fixerAllowDevFallback) {
            violations.add("FIXER_ALLOW_DEV_FALLBACK must be false in production");
        }
        if (docsEnabled) {
            violations.add("OpenAPI/Swagger UI must be disabled in production");
        }
        return violations;
    }
}
