package com.novapay.transactions.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.common.dto.PageResponse;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.transactions.service.TransactionService;
import com.novapay.transactions.service.TransactionService.TransactionView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @GetMapping
    public ApiResponse<PageResponse<TransactionView>> list(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(transactionService.listUserTransactions(
                principal.userId(), type, status, currency, search,
                PageResponse.clampPage(page), PageResponse.clampSize(size)));
    }

    @GetMapping("/{id}")
    public ApiResponse<TransactionView> getOne(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id) {
        return ApiResponse.ok(transactionService.getTransaction(principal.userId(), id));
    }
}
