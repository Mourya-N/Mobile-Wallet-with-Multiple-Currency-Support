package com.novapay.transfers.service;

import com.novapay.admin.SystemConfigService;
import com.novapay.audit.service.AuditService;
import com.novapay.common.domain.CurrencyCode;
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
import com.novapay.transfers.entity.Transfer;
import com.novapay.transfers.repository.TransferRepository;
import com.novapay.users.entity.User;
import com.novapay.users.repository.UserRepository;
import com.novapay.wallets.entity.Wallet;
import com.novapay.wallets.service.WalletService;
import jakarta.validation.constraints.*;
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
public class TransferService {

    public record CreateTransferRequest(
            @NotBlank @Email String recipientEmail,
            @NotBlank @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String currency,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @Size(max = 500) String description
    ) {}

    public record TransferView(
            UUID id,
            String reference,
            UUID senderUserId,
            UUID recipientUserId,
            String recipientEmail,
            String recipientName,
            String currency,
            BigDecimal amount,
            BigDecimal feeAmount,
            String description,
            String status,
            Instant createdAt
    ) {}

    private final TransferRepository transferRepository;
    private final UserRepository userRepository;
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

    public TransferService(
            TransferRepository transferRepository,
            UserRepository userRepository,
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
        this.transferRepository = transferRepository;
        this.userRepository = userRepository;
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
    public TransferView sendMoney(UUID senderId, String idempotencyKey, CreateTransferRequest request) {
        return idempotencyService.executeIdempotent(
                senderId,
                "INTERNAL_TRANSFER",
                idempotencyKey,
                request,
                TransferView.class,
                () -> {
                    CurrencyCode cc = CurrencyCode.fromCode(request.currency());
                    cc.validatePositive(request.amount());
                    BigDecimal amount = cc.normalize(request.amount());

                    User recipient = userRepository.findByEmailIgnoreCase(request.recipientEmail().trim())
                            .filter(u -> "ACTIVE".equals(u.getStatus()))
                            .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Recipient user not found or inactive"));

                    if (recipient.getId().equals(senderId)) {
                        throw new BusinessException(ErrorCode.SELF_TRANSFER_NOT_ALLOWED, "Cannot transfer funds to your own account");
                    }

                    BigDecimal maxSingleUsd = configService.getDecimal("LIMIT_MAX_TRANSFER_USD_EQUIV", new BigDecimal("15000"));
                    BigDecimal usdEquiv = rateService.convertToUsdEquivalent(amount, cc.name());
                    if (usdEquiv.compareTo(maxSingleUsd) > 0) {
                        throw new BusinessException(ErrorCode.LIMIT_EXCEEDED, "Transfer exceeds maximum single transfer limit");
                    }

                    BigDecimal dailyLimitUsd = configService.getDecimal("LIMIT_DAILY_TRANSFER_USD_EQUIV", new BigDecimal("25000"));
                    BigDecimal todayTotal = transferRepository.sumCompletedSince(senderId, Instant.now().minus(24, ChronoUnit.HOURS));
                    if (todayTotal.add(usdEquiv).compareTo(dailyLimitUsd) > 0) {
                        throw new BusinessException(ErrorCode.LIMIT_EXCEEDED, "Transfer exceeds 24-hour transfer limit");
                    }

                    BigDecimal feePercent = configService.getDecimal("FEE_TRANSFER_PERCENT", BigDecimal.ZERO);
                    BigDecimal fee = cc.normalize(amount.multiply(feePercent));
                    BigDecimal totalDebit = amount.add(fee);

                    Wallet senderWallet = walletService.getOrCreateWalletEntity(senderId, cc.name());
                    Wallet recipientWallet = walletService.getOrCreateWalletEntity(recipient.getId(), cc.name());

                    // Deadlock-safe deterministic locking
                    walletService.lockTwoWalletsInOrder(senderWallet.getId(), recipientWallet.getId());

                    BigDecimal available = walletService.getAvailableBalance(senderWallet);
                    if (available.compareTo(totalDebit) < 0) {
                        throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,
                                "Insufficient " + cc.name() + " balance. Available: " + available + ", required: " + totalDebit);
                    }

                    String reference = referenceGenerator.next("TRF");
                    List<EntryLine> lines = new ArrayList<>();
                    lines.add(new EntryLine(senderWallet.getAvailableLedgerAccountId(), cc.name(), "DEBIT", totalDebit));
                    lines.add(new EntryLine(recipientWallet.getAvailableLedgerAccountId(), cc.name(), "CREDIT", amount));
                    if (fee.compareTo(BigDecimal.ZERO) > 0) {
                        lines.add(new EntryLine(ledgerService.getPlatformFeeAccount(cc.name()).getId(), cc.name(), "CREDIT", fee));
                    }

                    JournalTransaction jtx = ledgerService.postTransaction(
                            reference,
                            "TRANSFER",
                            request.description() != null ? request.description().trim() : "Internal P2P transfer",
                            senderId,
                            null,
                            lines
                    );

                    Transfer transfer = new Transfer();
                    transfer.setReference(reference);
                    transfer.setSenderUserId(senderId);
                    transfer.setRecipientUserId(recipient.getId());
                    transfer.setSenderWalletId(senderWallet.getId());
                    transfer.setRecipientWalletId(recipientWallet.getId());
                    transfer.setCurrency(cc.name());
                    transfer.setAmount(amount);
                    transfer.setFeeAmount(fee);
                    transfer.setDescription(request.description() != null ? request.description().trim() : null);
                    transfer.setStatus("COMPLETED");
                    transfer.setJournalTransactionId(jtx.getId());
                    transferRepository.save(transfer);

                    // Record sender & recipient transaction views
                    FinancialTransaction senderTx = new FinancialTransaction();
                    senderTx.setReference(reference);
                    senderTx.setUserId(senderId);
                    senderTx.setCounterpartyUserId(recipient.getId());
                    senderTx.setType("TRANSFER_OUT");
                    senderTx.setStatus("COMPLETED");
                    senderTx.setCurrency(cc.name());
                    senderTx.setAmount(amount);
                    senderTx.setFeeAmount(fee);
                    senderTx.setNetAmount(totalDebit);
                    senderTx.setDescription("Sent to " + recipient.getFullName() + (transfer.getDescription() != null ? " — " + transfer.getDescription() : ""));
                    senderTx.setJournalTransactionId(jtx.getId());
                    finTxRepository.save(senderTx);

                    FinancialTransaction recipientTx = new FinancialTransaction();
                    recipientTx.setReference(reference + "-RCV");
                    recipientTx.setUserId(recipient.getId());
                    recipientTx.setCounterpartyUserId(senderId);
                    recipientTx.setType("TRANSFER_IN");
                    recipientTx.setStatus("COMPLETED");
                    recipientTx.setCurrency(cc.name());
                    recipientTx.setAmount(amount);
                    recipientTx.setFeeAmount(BigDecimal.ZERO);
                    recipientTx.setNetAmount(amount);
                    recipientTx.setDescription("Received" + (transfer.getDescription() != null ? " — " + transfer.getDescription() : ""));
                    recipientTx.setJournalTransactionId(jtx.getId());
                    finTxRepository.save(recipientTx);

                    notificationService.notifyUser(senderId, "TRANSFER", "Transfer Sent",
                            "You sent " + amount + " " + cc.name() + " to " + recipient.getFullName(), reference);
                    notificationService.notifyUser(recipient.getId(), "TRANSFER", "Money Received",
                            "You received " + amount + " " + cc.name(), reference);

                    auditService.logSuccess(senderId, null, "TRANSFER_COMPLETED", "TRANSFER", reference,
                            "Sent " + amount + " " + cc.name() + " to " + recipient.getEmail());
                    outboxService.enqueue("TRANSFER", reference, "TRANSFER_COMPLETED", "novapay.transfer.events",
                            Map.of("reference", reference, "senderId", senderId.toString(),
                                    "recipientId", recipient.getId().toString(), "amount", amount, "currency", cc.name()));

                    TransferView view = new TransferView(
                            transfer.getId(), reference, senderId, recipient.getId(),
                            recipient.getEmail(), recipient.getFullName(),
                            cc.name(), amount, fee, transfer.getDescription(),
                            "COMPLETED", transfer.getCreatedAt()
                    );
                    return new IdempotencyService.IdempotentResult<>(view, reference);
                }
        );
    }
}
