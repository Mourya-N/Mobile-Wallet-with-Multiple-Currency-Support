package com.novapay.wallets.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.wallets.dto.WalletDtos.CreateWalletRequest;
import com.novapay.wallets.dto.WalletDtos.WalletView;
import com.novapay.wallets.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    public ApiResponse<List<WalletView>> listWallets(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        return ApiResponse.ok(walletService.listUserWallets(principal.userId()));
    }

    @PostMapping
    public ApiResponse<WalletView> createWallet(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody CreateWalletRequest request) {
        return ApiResponse.ok("Wallet ready", walletService.createOrGetWallet(principal.userId(), request.currency()));
    }

    @GetMapping("/{walletId}")
    public ApiResponse<WalletView> getWallet(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID walletId) {
        return ApiResponse.ok(walletService.getUserWallet(principal.userId(), walletId));
    }
}
