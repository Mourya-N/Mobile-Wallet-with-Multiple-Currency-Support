package com.novapay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novapay.common.config.ProductionSafetyValidator;
import com.novapay.identity.service.JwtService;
import com.novapay.identity.service.TotpService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAdversarialTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TotpService totpService;
    @Value("${novapay.security.jwt.secret}") private String jwtSecret;

    @Test
    void rejectsForgedUnsignedWrongAudienceAndExpiredJwts() throws Exception {
        // 1. Unsigned alg=none token
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes());
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"sub\":\"" + UUID.randomUUID() + "\",\"iss\":\"novapay-api\",\"aud\":\"novapay-web\",\"typ\":\"access\"}").getBytes());
        mockMvc.perform(get("/api/v1/wallets").header("Authorization", "Bearer " + header + "." + payload + "."))
                .andExpect(status().isUnauthorized());

        // 2. Wrong audience token signed with valid key
        byte[] keyBytes = MessageDigest.getInstance("SHA-256").digest(jwtSecret.getBytes(StandardCharsets.UTF_8));
        SecretKey key = Keys.hmacShaKeyFor(keyBytes);
        String wrongAud = Jwts.builder()
                .issuer(JwtService.ISSUER)
                .audience().add("other-app").and()
                .subject(UUID.randomUUID().toString())
                .claim("typ", JwtService.TOKEN_TYPE_ACCESS)
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        mockMvc.perform(get("/api/v1/wallets").header("Authorization", "Bearer " + wrongAud))
                .andExpect(status().isUnauthorized());

        // 3. Expired token
        String expired = Jwts.builder()
                .issuer(JwtService.ISSUER)
                .audience().add(JwtService.AUDIENCE).and()
                .subject(UUID.randomUUID().toString())
                .claim("typ", JwtService.TOKEN_TYPE_ACCESS)
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        mockMvc.perform(get("/api/v1/wallets").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWeakPasswordAndEnforcesTotpReplayProtectionAndSingleUseRecoveryCodes() throws Exception {
        // Weak password rejected
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"weak@novapay.dev","password":"Password123","fullName":"Weak User","preferredCurrency":"USD"}
                                """))
                .andExpect(status().isBadRequest());

        // Register valid user
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"mfa.adv@novapay.dev","password":"StrongPass99!","fullName":"MFA Adv","preferredCurrency":"USD"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // Enroll MFA
        MvcResult enrollRes = mockMvc.perform(post("/api/v1/auth/mfa/enroll")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String secret = objectMapper.readTree(enrollRes.getResponse().getContentAsString())
                .path("data").path("secret").asText();

        // Verify & Enable MFA -> returns 8 recovery codes
        String totpCode = totpService.generateCurrentCode(secret);
        MvcResult verifyRes = mockMvc.perform(post("/api/v1/auth/mfa/verify")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + totpCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recoveryCodes.length()").value(8))
                .andReturn();
        String recoveryCode0 = objectMapper.readTree(verifyRes.getResponse().getContentAsString())
                .path("data").path("recoveryCodes").get(0).asText();

        // Replaying the exact same TOTP code within the same 30s bucket MUST be rejected
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mfa.adv@novapay.dev\",\"password\":\"StrongPass99!\",\"mfaCode\":\"" + totpCode + "\"}"))
                .andExpect(status().isUnauthorized());

        // Single-use recovery code succeeds once
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mfa.adv@novapay.dev\",\"password\":\"StrongPass99!\",\"mfaCode\":\"" + recoveryCode0 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Reusing the same recovery code MUST fail
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mfa.adv@novapay.dev\",\"password\":\"StrongPass99!\",\"mfaCode\":\"" + recoveryCode0 + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsCrossOriginCookieRefreshAndForgedWebhooksAndClampsPagination() throws Exception {
        // Cross-origin refresh rejected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", "https://evil.attacker.example"))
                .andExpect(status().isForbidden());

        // Forged Razorpay webhook rejected
        mockMvc.perform(post("/api/v1/webhooks/razorpay")
                        .header("X-Razorpay-Signature", "forged-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isBadRequest());

        // Sensitive actuator endpoints require admin
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        // Register user & verify pagination clamping
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"clamp@novapay.dev","password":"StrongPass99!","fullName":"Clamp User","preferredCurrency":"USD"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/transactions?page=-5&size=999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(100));
    }

    @Test
    void productionSafetyValidatorBlocksInsecureDefaults() {
        ProductionSafetyValidator insecure = new ProductionSafetyValidator(
                "novapay-dev-only-super-secret",
                "novapay-dev-32byte-aes-key",
                false,
                "http://localhost:5173",
                true,
                "",
                true,
                true
        );
        List<String> violations = insecure.validate();
        assertEquals(8, violations.size());
        assertThrows(IllegalStateException.class, () -> insecure.run(null));

        ProductionSafetyValidator secure = new ProductionSafetyValidator(
                "prod-unique-random-jwt-signing-key-64-chars-minimum-1234567890",
                "prod-unique-random-aes-encryption-key-64-chars-minimum-1234567",
                true,
                "https://wallet.novapay.com",
                false,
                "whsec_live_super_secret",
                false,
                false
        );
        assertTrue(secure.validate().isEmpty());
        assertDoesNotThrow(() -> secure.run(null));
    }
}
