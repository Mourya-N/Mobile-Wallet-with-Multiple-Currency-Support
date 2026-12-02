package com.novapay.identity.security;

import java.util.List;
import java.util.UUID;

public record NovapayUserPrincipal(
        UUID userId,
        String email,
        List<String> roles
) {
    public boolean isAdmin() {
        return roles != null && roles.contains("ROLE_ADMIN");
    }
}
