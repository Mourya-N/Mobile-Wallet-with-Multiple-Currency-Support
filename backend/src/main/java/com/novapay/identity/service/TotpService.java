package com.novapay.identity.service;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;

/**
 * RFC 6238 TOTP implementation using HmacSHA1 with 6-digit codes and 30-second steps.
 */
@Service
public class TotpService {

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int TIME_STEP_SECONDS = 30;
    private static final int DIGITS = 6;
    private final SecureRandom secureRandom = new SecureRandom();

    public String generateSecret() {
        byte[] bytes = new byte[20];
        secureRandom.nextBytes(bytes);
        return base32Encode(bytes);
    }

    public String buildOtpAuthUri(String email, String secret) {
        String issuer = URLEncoder.encode("NOVAPAY", StandardCharsets.UTF_8);
        String account = URLEncoder.encode(email, StandardCharsets.UTF_8);
        return "otpauth://totp/" + issuer + ":" + account + "?secret=" + secret + "&issuer=" + issuer + "&digits=6&period=30";
    }

    public boolean verifyCode(String base32Secret, String code) {
        return verifyCodeWithBucket(base32Secret, code, null).isPresent();
    }

    /**
     * Verifies a 6-digit TOTP code and enforces replay protection against lastUsedBucket.
     * Returns the matched time bucket if valid and strictly newer than lastUsedBucket.
     */
    public java.util.OptionalLong verifyCodeWithBucket(String base32Secret, String code, Long lastUsedBucket) {
        if (base32Secret == null || code == null || !code.matches("\\d{6}")) {
            return java.util.OptionalLong.empty();
        }
        long currentBucket = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
        for (long offset = -1; offset <= 1; offset++) {
            long candidateBucket = currentBucket + offset;
            if (lastUsedBucket != null && candidateBucket <= lastUsedBucket) {
                continue;
            }
            String candidate = generateCodeForBucket(base32Secret, candidateBucket);
            if (java.security.MessageDigest.isEqual(
                    candidate.getBytes(StandardCharsets.UTF_8),
                    code.getBytes(StandardCharsets.UTF_8))) {
                return java.util.OptionalLong.of(candidateBucket);
            }
        }
        return java.util.OptionalLong.empty();
    }

    public String generateCurrentCode(String base32Secret) {
        long currentBucket = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
        return generateCodeForBucket(base32Secret, currentBucket);
    }

    private String generateCodeForBucket(String base32Secret, long bucket) {
        try {
            byte[] key = base32Decode(base32Secret);
            byte[] data = ByteBuffer.allocate(8).putLong(bucket).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % (int) Math.pow(10, DIGITS);
            return String.format("%0" + DIGITS + "d", otp);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate TOTP", e);
        }
    }

    private String base32Encode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                sb.append(BASE32_ALPHABET.charAt(index));
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            sb.append(BASE32_ALPHABET.charAt(index));
        }
        return sb.toString();
    }

    private byte[] base32Decode(String input) {
        String normalized = input.trim().toUpperCase().replace("=", "");
        ByteBuffer out = ByteBuffer.allocate(normalized.length() * 5 / 8 + 1);
        int buffer = 0;
        int bitsLeft = 0;
        int count = 0;
        for (char c : normalized.toCharArray()) {
            int val = BASE32_ALPHABET.indexOf(c);
            if (val < 0) continue;
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out.put((byte) ((buffer >> (bitsLeft - 8)) & 0xFF));
                bitsLeft -= 8;
                count++;
            }
        }
        byte[] result = new byte[count];
        out.flip();
        out.get(result);
        return result;
    }
}

