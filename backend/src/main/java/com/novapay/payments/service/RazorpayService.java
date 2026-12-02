package com.novapay.payments.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
public class RazorpayService {

    private static final Logger log = LoggerFactory.getLogger(RazorpayService.class);

    public record GatewayOrder(String orderId, String providerMode, String publicKeyId) {}

    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final boolean sandboxMode;
    private final RestClient restClient;

    public RazorpayService(
            @Value("${novapay.integrations.razorpay.key-id:}") String keyId,
            @Value("${novapay.integrations.razorpay.key-secret:}") String keySecret,
            @Value("${novapay.integrations.razorpay.webhook-secret:}") String webhookSecret,
            @Value("${novapay.integrations.razorpay.sandbox-mode:true}") boolean sandboxMode) {
        this.keyId = keyId != null ? keyId.trim() : "";
        this.keySecret = keySecret != null ? keySecret.trim() : "";
        this.webhookSecret = webhookSecret != null ? webhookSecret.trim() : "";
        this.sandboxMode = sandboxMode;
        this.restClient = RestClient.builder().baseUrl("https://api.razorpay.com/v1").build();
    }

    public boolean isConfigured() {
        return !keyId.isBlank() && !keySecret.isBlank();
    }

    @SuppressWarnings("unchecked")
    public GatewayOrder createOrder(String receiptRef, BigDecimal amount, String currency, int minorUnitsMultiplier) {
        if (!isConfigured()) {
            if (!sandboxMode) {
                throw new IllegalStateException("Razorpay credentials not configured and sandbox mode is disabled");
            }
            return new GatewayOrder(
                    "order_dev_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14),
                    "DEV_SIMULATOR",
                    "rzp_test_dev_simulator"
            );
        }

        long amountMinor = amount.multiply(BigDecimal.valueOf(minorUnitsMultiplier)).longValueExact();
        String basicAuth = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
        try {
            Map<String, Object> response = restClient.post()
                    .uri("/orders")
                    .header("Authorization", "Basic " + basicAuth)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "amount", amountMinor,
                            "currency", currency,
                            "receipt", receiptRef
                    ))
                    .retrieve()
                    .body(Map.class);
            String orderId = response != null && response.get("id") != null
                    ? response.get("id").toString()
                    : "order_" + receiptRef;
            return new GatewayOrder(orderId, "RAZORPAY_SANDBOX", keyId);
        } catch (Exception e) {
            log.error("Razorpay order creation failed", e);
            if (sandboxMode) {
                return new GatewayOrder(
                        "order_dev_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14),
                        "DEV_SIMULATOR",
                        "rzp_test_dev_simulator"
                );
            }
            throw new IllegalStateException("Failed to create Razorpay order", e);
        }
    }

    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        if (!isConfigured()) {
            return false;
        }
        String payload = orderId + "|" + paymentId;
        String expected = hmacSha256Hex(payload, keySecret);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }

    public boolean verifyWebhookSignature(String rawBody, String signatureHeader) {
        if (webhookSecret.isBlank() || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String expected = hmacSha256Hex(rawBody, webhookSecret);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signatureHeader.getBytes(StandardCharsets.UTF_8));
    }

    private String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 failed", e);
        }
    }
}
