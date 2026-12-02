package com.novapay.transfers.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.transfers.service.TransferService;
import com.novapay.transfers.service.TransferService.CreateTransferRequest;
import com.novapay.transfers.service.TransferService.TransferView;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    public ApiResponse<TransferView> sendMoney(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request) {
        return ApiResponse.ok("Transfer completed successfully",
                transferService.sendMoney(principal.userId(), idempotencyKey, request));
    }
}
