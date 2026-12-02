package com.novapay.withdrawals.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.common.dto.PageResponse;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.withdrawals.service.WithdrawalService;
import com.novapay.withdrawals.service.WithdrawalService.CreateWithdrawalRequest;
import com.novapay.withdrawals.service.WithdrawalService.WithdrawalView;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/withdrawals")
public class WithdrawalController {

    private final WithdrawalService withdrawalService;

    public WithdrawalController(WithdrawalService withdrawalService) {
        this.withdrawalService = withdrawalService;
    }

    @GetMapping
    public ApiResponse<PageResponse<WithdrawalView>> list(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(withdrawalService.listUserWithdrawals(
                principal.userId(), PageResponse.clampPage(page), PageResponse.clampSize(size)));
    }

    @PostMapping
    public ApiResponse<WithdrawalView> create(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateWithdrawalRequest request) {
        return ApiResponse.ok("Withdrawal submitted",
                withdrawalService.requestWithdrawal(principal.userId(), idempotencyKey, request));
    }
}
