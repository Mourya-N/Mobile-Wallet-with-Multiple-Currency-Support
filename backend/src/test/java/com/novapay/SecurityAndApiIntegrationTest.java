package com.novapay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novapay.users.entity.Role;
import com.novapay.users.entity.User;
import com.novapay.users.repository.RoleRepository;
import com.novapay.users.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void authRbacIdorAndHealthEndpointsWork() throws Exception {
        // 1. Health endpoint is public
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 2. Unauthenticated access to wallets returns 401
        mockMvc.perform(get("/api/v1/wallets"))
                .andExpect(status().isUnauthorized());

        // 3. Register User A
        MvcResult regA = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"seca@novapay.dev","password":"Password123!","fullName":"Sec User A","preferredCurrency":"USD"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        JsonNode nodeA = objectMapper.readTree(regA.getResponse().getContentAsString());
        String tokenA = nodeA.path("data").path("accessToken").asText();
        var refreshCookieA = regA.getResponse().getCookie("novapay_refresh_token");
        assertNotNull(refreshCookieA);
        assertTrue(refreshCookieA.isHttpOnly());

        // Refresh token rotation works
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        assertNotNull(refreshRes.getResponse().getCookie("novapay_refresh_token"));

        // Reusing old refresh token triggers reuse detection (401)
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookieA))
                .andExpect(status().isUnauthorized());

        // Get User A's USD wallet ID
        MvcResult walletsA = mockMvc.perform(get("/api/v1/wallets")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        String walletAId = objectMapper.readTree(walletsA.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();

        // 4. Register User B and verify IDOR protection against User A's wallet
        MvcResult regB = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"secb@novapay.dev","password":"Password123!","fullName":"Sec User B","preferredCurrency":"USD"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String tokenB = objectMapper.readTree(regB.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/wallets/" + walletAId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // 5. Standard user cannot access admin endpoints
        mockMvc.perform(get("/api/v1/admin/reconciliation")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // 6. Admin user can access reconciliation
        Role adminRole = roleRepository.findByName("ROLE_ADMIN").orElseThrow();
        Role userRole = roleRepository.findByName("ROLE_USER").orElseThrow();
        User admin = new User();
        admin.setEmail("secadmin@novapay.dev");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        admin.setFullName("Sec Admin");
        admin.setPreferredCurrency("USD");
        admin.setStatus("ACTIVE");
        admin.getRoles().add(userRole);
        admin.getRoles().add(adminRole);
        userRepository.save(admin);

        MvcResult loginAdmin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"secadmin@novapay.dev","password":"AdminPass123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(loginAdmin.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/admin/reconciliation")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.balanced").value(true));
    }
}
