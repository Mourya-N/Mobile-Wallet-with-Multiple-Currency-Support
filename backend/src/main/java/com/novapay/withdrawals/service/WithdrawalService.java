package com.novapay.withdrawals.service;

import com.novapay.admin.SystemConfigService;
import com.novapay.audit.service.AuditService;
import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.dto.PageResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.common.idempotency.IdempotencyService;
import com.novapay.common.outbox.OutboxService;
import com.novapay.common.service.ReferenceGenerator;
import com.novapay.exchange.service.ExchangeRateService;
import com.novapay.ledger.entity.JournalTransaction;
import com.novapay.ledger.service.LedgerService;
import com.novapay.ledger.service.LedgerService.EntryLine;
import com.novapay.notifications.service.NotificationService;
import com.novapay.transactions.entity.FinancialTransaction;
import com.novapay.transactions.repository.FinancialTransactionRepository;
import com.novapay.wallets.entity.Wallet;
import com.novapay.wallets.service.WalletService;
import com.novapay.withdrawals.entity.Withdrawal;
import com.novapay.withdrawals.repository.WithdrawalRepository;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WithdrawalService {

    public record CreateWithdrawalRequest(
            @NotBlank @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String currency,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Pattern(regexp = "BANK_ACCOUNT|UPI|CARD") String destinationType,
            @NotBlank @Size(max = 128) String destinationMasked,
            boolean autoSettleDev
    ) {}

    public record WithdrawalView(
            UUID id,
            String reference,
            String currency,
            BigDecimal amount,
            BigDecimal feeAmount,
            BigDecimal totalDebit,
            String destinationType,
            String destinationMasked,
            String status,
            String failureReason,
            Instant createdAt
    ) {}

    private final WithdrawalRepository withdrawalRepository;
    private final WalletService walletService;
    private final LedgerService ledgerService;
    private final FinancialTransactionRepository finTxRepository;
    private final SystemConfigService configService;
    private final ExchangeRateService rateService;
    private final IdempotencyService idempotencyService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final ReferenceGenerator referenceGenerator;

    public WithdrawalService(
            WithdrawalRepository withdrawalRepository,
            WalletService walletService,
            LedgerService ledgerService,
            FinancialTransactionRepository finTxRepository,
            SystemConfigService configService,
            ExchangeRateService rateService,
            IdempotencyService idempotencyService,
            NotificationService notificationService,
            AuditService auditService,
            OutboxService outboxService,
            ReferenceGenerator referenceGenerator) {
        this.withdrawalRepository = withdrawalRepository;
        this.walletService = walletService;
        this.ledgerService = ledgerService;
        this.finTxRepository = finTxRepository;
        this.configService = configService;
        this.rateService = rateService;
        this.idempotencyService = idempotencyService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.referenceGenerator = referenceGenerator;
    }

    @Transactional
    public WithdrawalView requestWithdrawal(UUID userId, String idempotencyKey, CreateWithdrawalRequest request) {
        return idempotencyService.executeIdempotent(
                userId,
                "WITHDRAWAL_REQUEST",
                idempotencyKey,
                request,
                WithdrawalView.class,
                () -> {
                    CurrencyCode cc = CurrencyCode.fromCode(request.currency());
                    cc.validatePositive(request.amount());
                    BigDecimal amount = cc.normalize(request.amount());

                    BigDecimal maxSingleUsd = configService.getDecimal("LIMIT_MAX_WITHDRAWAL_USD_EQUIV", new BigDecimal("10000"));
                    BigDecimal usdEquiv = rateService.convertToUsdEquivalent(amount, cc.name());
                    if (usdEquiv.compareTo(maxSingleUsd) > 0) {
                        throw new BusinessException(ErrorCode.LIMIT_EXCEEDED, "Withdrawal exceeds maximum single withdrawal limit");
                    }

                    BigDecimal dailyLimitUsd = configService.getDecimal("LIMIT_DAILY_WITHDRAWAL_USD_EQUIV", new BigDecimal("15000"));
                    BigDecimal todayTotal = withdrawalRepository.sumActiveOrCompletedSince(userId, Instant.now().minus(24, ChronoUnit.HOURS));
                    if (todayTotal.add(usdEquiv).compareTo(dailyLimitUsd) > 0) {
                        throw new BusinessException(ErrorCode.LIMIT_EXCEEDED, "Withdrawal exceeds 24-hour withdrawal limit");
                    }

                    BigDecimal feePercent = configService.getDecimal("FEE_WITHDRAWAL_PERCENT", new BigDecimal("0.0025"));
                    BigDecimal fee = cc.normalize(amount.multiply(feePercent));
                    BigDecimal totalDebit = amount.add(fee);

                    Wallet wallet = walletService.getOrCreateWalletEntity(userId, cc.name());
                    walletService.lockWalletForUpdate(wallet.getId());

                    BigDecimal available = walletService.getAvailableBalance(wallet);
                    if (available.compareTo(totalDebit) < 0) {
                        throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,
                                "Insufficient available balance. Available: " + available + ", required: " + totalDebit);
                    }

                    String reference = referenceGenerator.next("WDR");
                    JournalTransaction reserveTx = ledgerService.postTransaction(
                            reference + "-RSV",
                            "WITHDRAWAL_RESERVE",
                            "Reserve funds for withdrawal " + reference,
                            userId,
                            null,
                            List.of(
                                    new EntryLine(wallet.getAvailableLedgerAccountId(), cc.name(), "DEBIT", totalDebit),
                                    new EntryLine(wallet.getPendingLedgerAccountId(), cc.name(), "CREDIT", totalDebit)
                            )
                    );

                    Withdrawal w = new Withdrawal();
                    w.setReference(reference);
                    w.setUserId(userId);
                    w.setWalletId(wallet.getId());
                    w.setCurrency(cc.name());
                    w.setAmount(amount);
                    w.setFeeAmount(fee);
                    w.setTotalDebit(totalDebit);
                    w.setDestinationType(request.destinationType());
                    w.setDestinationMasked(request.destinationMasked().trim());
                    w.setStatus("PENDING");
                    w.setReserveJournalTxId(reserveTx.getId());
                    withdrawalRepository.save(w);

                    FinancialTransaction finTx = new FinancialTransaction();
                    finTx.setReference(reference);
                    finTx.setUserId(userId);
                    finTx.setType("WITHDRAWAL");
                    finTx.setStatus("PENDING");
                    finTx.setCurrency(cc.name());
                    finTx.setAmount(amount);
                    finTx.setFeeAmount(fee);
                    finTx.setNetAmount(totalDebit);
                    finTx.setDescription("Withdrawal to " + w.getDestinationMasked());
                    finTx.setJournalTransactionId(reserveTx.getId());
                    finTxRepository.save(finTx);

                    auditService.logSuccess(userId, null, "WITHDRAWAL_REQUESTED", "WITHDRAWAL", reference,
                            "Requested " + amount + " " + cc.name() + " (fee " + fee + ")");
                    outboxService.enqueue("WITHDRAWAL", reference, "WITHDRAWAL_REQUESTED", "novapay.withdrawal.events",
                            Map.of("reference", reference, "userId", userId.toString(), "amount", amount, "currency", cc.name()));

                    if (request.autoSettleDev()) {
                        WithdrawalView settled = completeWithdrawal(w.getId(), userId);
                        return new IdempotencyService.IdempotentResult<>(settled, reference);
                    }

                    notificationService.notifyUser(userId, "WITHDRAWAL", "Withdrawal Requested",
                            "Your withdrawal of " + amount + " " + cc.name() + " is pending processing.", reference);

                    return new IdempotencyService.IdempotentResult<>(toView(w), reference);
                }
        );
    }

    @Transactional
    public WithdrawalView markProcessing(UUID withdrawalId, UUID actorUserId) {
        Withdrawal w = withdrawalRepository.findById(withdrawalId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Withdrawal not found"));
        if (!"PENDING".equals(w.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_TRANSACTION_STATE, "Only PENDING withdrawals can move to PROCESSING");
        }
        w.setStatus("PROCESSING");
        withdrawalRepository.save(w);
        finTxRepository.findByReference(w.getReference()).ifPresent(tx -> {
            tx.setStatus("PROCESSING");
            finTxRepository.save(tx);
        });
        auditService.logSuccess(actorUserId, null, "WITHDRAWAL_PROCESSING", "WITHDRAWAL", w.getReference(), "Marked processing");
        return toView(w);
    }

    @Transactional
    public WithdrawalView completeWithdrawal(UUID withdrawalId, UUID actorUserId) {
        Withdrawal w = withdrawalRepository.findById(withdrawalId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Withdrawal not found"));
        if (!"PENDING".equals(w.getStatus()) && !"PROCESSING".equals(w.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_TRANSACTION_STATE, "Cannot complete withdrawal in state " + w.getStatus());
        }

        Wallet wallet = walletService.lockWalletForUpdate(w.getWalletId());
        List<EntryLine> lines = new ArrayList<>();
        lines.add(new EntryLine(wallet.getPendingLedgerAccountId(), w.getCurrency(), "DEBIT", w.getTotalDebit()));
        lines.add(new EntryLine(ledgerService.getPlatformSettlementAccount(w.getCurrency()).getId(), w.getCurrency(), "CREDIT", w.getAmount()));
        if (w.getFeeAmount().compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new EntryLine(ledgerService.getPlatformFeeAccount(w.getCurrency()).getId(), w.getCurrency(), "CREDIT", w.getFeeAmount()));
        }

        JournalTransaction settleTx = ledgerService.postTransaction(
                w.getReference() + "-STL",
                "WITHDRAWAL_SETTLE",
                "Settle withdrawal " + w.getReference(),
                actorUserId,
                null,
                lines
        );

        w.setStatus("COMPLETED");
        w.setSettlementJournalTxId(settleTx.getId());
        withdrawalRepository.save(w);

        finTxRepository.findByReference(w.getReference()).ifPresent(tx -> {
            tx.setStatus("COMPLETED");
            tx.setJournalTransactionId(settleTx.getId());
            finTxRepository.save(tx);
        });

        notificationService.notifyUser(w.getUserId(), "WITHDRAWAL", "Withdrawal Completed",
                "Your withdrawal of " + w.getAmount() + " " + w.getCurrency() + " has been completed.", w.getReference());
        auditService.logSuccess(actorUserId, null, "WITHDRAWAL_COMPLETED", "WITHDRAWAL", w.getReference(), "Withdrawal settled");
        outboxService.enqueue("WITHDRAWAL", w.getReference(), "WITHDRAWAL_COMPLETED", "novapay.withdrawal.events",
                Map.of("reference", w.getReference(), "userId", w.getUserId().toString(), "amount", w.getAmount(), "currency", w.getCurrency()));

        return toView(w);
    }

    @Transactional
    public WithdrawalView failAndReverseWithdrawal(UUID withdrawalId, String reason, UUID actorUserId) {
        Withdrawal w = withdrawalRepository.findById(withdrawalId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Withdrawal not found"));
        if (!"PENDING".equals(w.getStatus()) && !"PROCESSING".equals(w.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_TRANSACTION_STATE, "Cannot reverse withdrawal in state " + w.getStatus());
        }

        Wallet wallet = walletService.lockWalletForUpdate(w.getWalletId());
        JournalTransaction reversalTx = ledgerService.postTransaction(
                w.getReference() + "-REV",
                "WITHDRAWAL_REVERSAL",
                "Restore reserved funds for failed withdrawal " + w.getReference() + ": " + reason,
                actorUserId,
                w.getReserveJournalTxId(),
                List.of(
                        new EntryLine(wallet.getPendingLedgerAccountId(), w.getCurrency(), "DEBIT", w.getTotalDebit()),
                        new EntryLine(wallet.getAvailableLedgerAccountId(), w.getCurrency(), "CREDIT", w.getTotalDebit())
                )
        );

        w.setStatus("REVERSED");
        w.setFailureReason(reason);
        w.setReversalJournalTxId(reversalTx.getId());
        withdrawalRepository.save(w);

        finTxRepository.findByReference(w.getReference()).ifPresent(tx -> {
            tx.setStatus("REVERSED");
            tx.setDescription("Withdrawal reversed: " + reason);
            finTxRepository.save(tx);
        });

        notificationService.notifyUser(w.getUserId(), "WITHDRAWAL", "Withdrawal Reversed",
                "Your withdrawal of " + w.getAmount() + " " + w.getCurrency() + " failed and funds were restored: " + reason, w.getReference());
        auditService.logSuccess(actorUserId, null, "WITHDRAWAL_REVERSED", "WITHDRAWAL", w.getReference(), reason);

        return toView(w);
    }

    public PageResponse<WithdrawalView> listUserWithdrawals(UUID userId, int page, int size) {
        return PageResponse.from(
                withdrawalRepository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size))
                        .map(this::toView)
        );
    }

    public WithdrawalView toView(Withdrawal w) {
        return new WithdrawalView(
                w.getId(), w.getReference(), w.getCurrency(), w.getAmount(),
                w.getFeeAmount(), w.getTotalDebit(), w.getDestinationType(),
                w.getDestinationMasked(), w.getStatus(), w.getFailureReason(), w.getCreatedAt()
        );
    }
}
