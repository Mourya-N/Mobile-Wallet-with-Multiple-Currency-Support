package com.novapay.payments.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.payments.entity.PaymentMethod;
import com.novapay.payments.repository.PaymentMethodRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payment-methods")
public class PaymentMethodController {

    public record AddPaymentMethodRequest(
            @NotBlank @Pattern(regexp = "CARD|BANK_ACCOUNT|UPI") String methodType,
            @NotBlank @Size(max = 50) String provider,
            @NotBlank @Size(max = 100) String label,
            @NotBlank @Pattern(regexp = "\\d{4}") String lastFourDigits,
            @Min(1) @Max(12) Integer expiryMonth,
            @Min(2024) @Max(2050) Integer expiryYear,
            boolean isDefault
    ) {}

    public record PaymentMethodView(
            UUID id,
            String methodType,
            String provider,
            String label,
            String maskedIdentifier,
            Integer expiryMonth,
            Integer expiryYear,
            boolean isDefault,
            Instant createdAt
    ) {}

    private final PaymentMethodRepository repository;

    public PaymentMethodController(PaymentMethodRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public ApiResponse<List<PaymentMethodView>> list(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        var list = repository.findByUserIdAndStatusOrderByIsDefaultDescCreatedAtDesc(principal.userId(), "ACTIVE")
                .stream()
                .map(this::toView)
                .toList();
        return ApiResponse.ok(list);
    }

    @PostMapping
    @Transactional
    public ApiResponse<PaymentMethodView> add(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody AddPaymentMethodRequest request) {
        if (request.isDefault()) {
            var existing = repository.findByUserIdAndStatusOrderByIsDefaultDescCreatedAtDesc(principal.userId(), "ACTIVE");
            existing.forEach(pm -> pm.setDefault(false));
            repository.saveAll(existing);
        }

        String masked = switch (request.methodType()) {
            case "CARD" -> "•••• •••• •••• " + request.lastFourDigits();
            case "BANK_ACCOUNT" -> "ACCT •••• " + request.lastFourDigits();
            default -> "UPI •••• " + request.lastFourDigits();
        };

        PaymentMethod pm = new PaymentMethod();
        pm.setUserId(principal.userId());
        pm.setMethodType(request.methodType());
        pm.setProvider(request.provider().trim());
        pm.setLabel(request.label().trim());
        pm.setMaskedIdentifier(masked);
        pm.setExpiryMonth(request.expiryMonth());
        pm.setExpiryYear(request.expiryYear());
        pm.setDefault(request.isDefault());
        pm.setStatus("ACTIVE");
        repository.save(pm);

        return ApiResponse.ok("Payment method added", toView(pm));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<Void> remove(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id) {
        PaymentMethod pm = repository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Payment method not found"));
        if (!pm.getUserId().equals(principal.userId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Access denied");
        }
        pm.setStatus("REMOVED");
        repository.save(pm);
        return ApiResponse.ok("Payment method removed", null);
    }

    private PaymentMethodView toView(PaymentMethod pm) {
        return new PaymentMethodView(
                pm.getId(), pm.getMethodType(), pm.getProvider(), pm.getLabel(),
                pm.getMaskedIdentifier(), pm.getExpiryMonth(), pm.getExpiryYear(),
                pm.isDefault(), pm.getCreatedAt()
        );
    }
}
