package com.novapay.deposits.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.deposits.service.DepositService;
import com.novapay.deposits.service.DepositService.*;
import com.novapay.identity.security.NovapayUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/deposits")
public class DepositController {

    private final DepositService depositService;

    public DepositController(DepositService depositService) {
        this.depositService = depositService;
    }

    @PostMapping
    public ApiResponse<DepositView> initiate(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InitiateDepositRequest request) {
        return ApiResponse.ok("Deposit order created",
                depositService.initiateDeposit(principal.userId(), idempotencyKey, request));
    }

    @PostMapping("/verify")
    public ApiResponse<DepositView> verify(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody VerifyDepositRequest request) {
        return ApiResponse.ok("Deposit verified and credited",
                depositService.verifyAndCompleteDeposit(principal.userId(), request));
    }
}
