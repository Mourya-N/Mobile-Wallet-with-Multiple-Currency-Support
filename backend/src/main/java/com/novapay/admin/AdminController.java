package com.novapay.admin;

import com.novapay.audit.entity.AuditLog;
import com.novapay.audit.repository.AuditLogRepository;
import com.novapay.audit.service.AuditService;
import com.novapay.common.dto.ApiResponse;
import com.novapay.common.dto.PageResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.deposits.repository.DepositRepository;
import com.novapay.deposits.service.DepositService;
import com.novapay.deposits.service.DepositService.DepositView;
import com.novapay.exchange.service.ExchangeRateService;
import com.novapay.exchange.service.ExchangeRateService.RateResult;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.ledger.service.ReconciliationService;
import com.novapay.ledger.service.ReconciliationService.ReconciliationReport;
import com.novapay.transactions.repository.FinancialTransactionRepository;
import com.novapay.transactions.service.TransactionService;
import com.novapay.transactions.service.TransactionService.TransactionView;
import com.novapay.users.entity.Role;
import com.novapay.users.entity.User;
import com.novapay.users.repository.UserRepository;
import com.novapay.withdrawals.repository.WithdrawalRepository;
import com.novapay.withdrawals.service.WithdrawalService;
import com.novapay.withdrawals.service.WithdrawalService.WithdrawalView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    public record AdminUserView(
            UUID id,
            String email,
            String fullName,
            String preferredCurrency,
            String status,
            boolean mfaEnabled,
            List<String> roles,
            Instant createdAt
    ) {}

    public record UpdateUserStatusRequest(@NotBlank String status) {}
    public record UpdateConfigRequest(@NotBlank String value) {}
    public record UpdateRateRequest(@NotBlank String baseCurrency, @NotBlank String targetCurrency, @NotNull @DecimalMin("0.000001") BigDecimal rate) {}
    public record FailWithdrawalRequest(@NotBlank String reason) {}

    private final UserRepository userRepository;
    private final FinancialTransactionRepository finTxRepository;
    private final TransactionService transactionService;
    private final DepositRepository depositRepository;
    private final DepositService depositService;
    private final WithdrawalRepository withdrawalRepository;
    private final WithdrawalService withdrawalService;
    private final ReconciliationService reconciliationService;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final SystemConfigService configService;
    private final ExchangeRateService rateService;

    public AdminController(
            UserRepository userRepository,
            FinancialTransactionRepository finTxRepository,
            TransactionService transactionService,
            DepositRepository depositRepository,
            DepositService depositService,
            WithdrawalRepository withdrawalRepository,
            WithdrawalService withdrawalService,
            ReconciliationService reconciliationService,
            AuditLogRepository auditLogRepository,
            AuditService auditService,
            SystemConfigService configService,
            ExchangeRateService rateService) {
        this.userRepository = userRepository;
        this.finTxRepository = finTxRepository;
        this.transactionService = transactionService;
        this.depositRepository = depositRepository;
        this.depositService = depositService;
        this.withdrawalRepository = withdrawalRepository;
        this.withdrawalService = withdrawalService;
        this.reconciliationService = reconciliationService;
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
        this.configService = configService;
        this.rateService = rateService;
    }

    @GetMapping("/users")
    public ApiResponse<PageResponse<AdminUserView>> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size));
        var users = (search == null || search.isBlank())
                ? userRepository.findAll(pageable)
                : userRepository.findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(search.trim(), search.trim(), pageable);
        return ApiResponse.ok(PageResponse.from(users.map(u -> new AdminUserView(
                u.getId(), u.getEmail(), u.getFullName(), u.getPreferredCurrency(),
                u.getStatus(), u.isMfaEnabled(), u.getRoles().stream().map(Role::getName).toList(), u.getCreatedAt()
        ))));
    }

    @PatchMapping("/users/{userId}/status")
    @Transactional
    public ApiResponse<Void> updateUserStatus(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        String status = request.status().toUpperCase();
        if (!List.of("ACTIVE", "SUSPENDED", "DEACTIVATED").contains(status)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Invalid status: " + status);
        }
        user.setStatus(status);
        userRepository.save(user);
        auditService.logSuccess(principal.userId(), principal.email(), "ADMIN_USER_STATUS", "USER", userId.toString(), "Set status to " + status);
        return ApiResponse.ok("User status updated", null);
    }

    @GetMapping("/transactions")
    public ApiResponse<PageResponse<TransactionView>> listTransactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(
                finTxRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size))).map(transactionService::toView)
        ));
    }

    @GetMapping("/failed-deposits")
    public ApiResponse<PageResponse<DepositView>> listFailedDeposits(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(PageResponse.from(
                depositRepository.findByStatusOrderByCreatedAtDesc("FAILED", PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size))).map(depositService::toView)
        ));
    }

    @GetMapping("/withdrawals")
    public ApiResponse<PageResponse<WithdrawalView>> listWithdrawals(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size));
        var p = (status == null || status.isBlank())
                ? withdrawalRepository.findAllByOrderByCreatedAtDesc(pageable)
                : withdrawalRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase(), pageable);
        return ApiResponse.ok(PageResponse.from(p.map(withdrawalService::toView)));
    }

    @PostMapping("/withdrawals/{id}/approve")
    public ApiResponse<WithdrawalView> approveWithdrawal(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id) {
        return ApiResponse.ok("Withdrawal settled", withdrawalService.completeWithdrawal(id, principal.userId()));
    }

    @PostMapping("/withdrawals/{id}/reject")
    public ApiResponse<WithdrawalView> rejectWithdrawal(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody FailWithdrawalRequest request) {
        return ApiResponse.ok("Withdrawal rejected and funds restored",
                withdrawalService.failAndReverseWithdrawal(id, request.reason(), principal.userId()));
    }

    @GetMapping("/reconciliation")
    public ApiResponse<ReconciliationReport> reconcile(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        ReconciliationReport report = reconciliationService.runReconciliation();
        auditService.logSuccess(principal.userId(), principal.email(), "ADMIN_RECONCILIATION", "LEDGER", "ALL",
                "Balanced=" + report.balanced() + ", txCount=" + report.totalJournalTransactions());
        return ApiResponse.ok(report);
    }

    @GetMapping("/audit-logs")
    public ApiResponse<PageResponse<AuditLog>> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        return ApiResponse.ok(PageResponse.from(auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size)))));
    }

    @GetMapping("/configs")
    public ApiResponse<List<SystemConfig>> listConfigs() {
        return ApiResponse.ok(configService.findAll());
    }

    @PutMapping("/configs/{key}")
    public ApiResponse<SystemConfig> updateConfig(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable String key,
            @Valid @RequestBody UpdateConfigRequest request) {
        SystemConfig updated = configService.update(key, request.value());
        auditService.logSuccess(principal.userId(), principal.email(), "ADMIN_CONFIG_UPDATE", "CONFIG", key, "Value=" + request.value());
        return ApiResponse.ok("Configuration updated", updated);
    }

    @PutMapping("/exchange-rates")
    public ApiResponse<RateResult> updateRate(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @Valid @RequestBody UpdateRateRequest request) {
        RateResult res = rateService.updateRateOverride(request.baseCurrency(), request.targetCurrency(), request.rate());
        auditService.logSuccess(principal.userId(), principal.email(), "ADMIN_RATE_OVERRIDE", "EXCHANGE_RATE",
                request.baseCurrency() + "_" + request.targetCurrency(), "Rate=" + request.rate());
        return ApiResponse.ok("Exchange rate updated", res);
    }
}
