package com.novapay.wallets.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class WalletDtos {

    private WalletDtos() {}

    public record CreateWalletRequest(
            @NotBlank @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String currency
    ) {}

    public record WalletView(
            UUID id,
            UUID userId,
            String currency,
            String symbol,
            BigDecimal availableBalance,
            BigDecimal pendingBalance,
            BigDecimal totalBalance,
            String status,
            Instant createdAt
    ) {}
}
