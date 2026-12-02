package com.novapay.deposits.service;

import com.novapay.admin.SystemConfigService;
import com.novapay.audit.service.AuditService;
import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.common.idempotency.IdempotencyService;
import com.novapay.common.outbox.OutboxService;
import com.novapay.common.service.ReferenceGenerator;
import com.novapay.deposits.entity.Deposit;
import com.novapay.deposits.repository.DepositRepository;
import com.novapay.exchange.service.ExchangeRateService;
import com.novapay.ledger.entity.JournalTransaction;
import com.novapay.ledger.entity.LedgerAccount;
import com.novapay.ledger.service.LedgerService;
import com.novapay.ledger.service.LedgerService.EntryLine;
import com.novapay.notifications.service.NotificationService;
import com.novapay.payments.service.RazorpayService;
import com.novapay.payments.service.RazorpayService.GatewayOrder;
import com.novapay.transactions.entity.FinancialTransaction;
import com.novapay.transactions.repository.FinancialTransactionRepository;
import com.novapay.wallets.entity.Wallet;
import com.novapay.wallets.service.WalletService;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DepositService {

    public record InitiateDepositRequest(
            @NotBlank @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String currency,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            UUID paymentMethodId
    ) {}

    public record VerifyDepositRequest(
            @NotNull UUID depositId,
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature,
            boolean simulateDevPayment
    ) {}

    public record DepositView(
            UUID id,
            String reference,
            String currency,
            BigDecimal amount,
            BigDecimal feeAmount,
            String provider,
            String externalOrderId,
            String externalPaymentId,
            String status,
            String failureReason,
            Instant createdAt
    ) {}

    private final DepositRepository depositRepository;
    private final WalletService walletService;
    private final LedgerService ledgerService;
    private final FinancialTransactionRepository finTxRepository;
    private final RazorpayService razorpayService;
    private final SystemConfigService configService;
    private final ExchangeRateService rateService;
    private final IdempotencyService idempotencyService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final ReferenceGenerator referenceGenerator;
    private final boolean sandboxMode;

    public DepositService(
            DepositRepository depositRepository,
            WalletService walletService,
            LedgerService ledgerService,
            FinancialTransactionRepository finTxRepository,
            RazorpayService razorpayService,
            SystemConfigService configService,
            ExchangeRateService rateService,
            IdempotencyService idempotencyService,
            NotificationService notificationService,
            AuditService auditService,
            OutboxService outboxService,
            ReferenceGenerator referenceGenerator,
            @Value("${novapay.integrations.razorpay.sandbox-mode:true}") boolean sandboxMode) {
        this.depositRepository = depositRepository;
        this.walletService = walletService;
        this.ledgerService = ledgerService;
        this.finTxRepository = finTxRepository;
        this.razorpayService = razorpayService;
        this.configService = configService;
        this.rateService = rateService;
        this.idempotencyService = idempotencyService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.referenceGenerator = referenceGenerator;
        this.sandboxMode = sandboxMode;
    }

    @Transactional
    public DepositView initiateDeposit(UUID userId, String idempotencyKey, InitiateDepositRequest request) {
        return idempotencyService.executeIdempotent(
                userId,
                "DEPOSIT_INITIATE",
                idempotencyKey,
                request,
                DepositView.class,
                () -> {
                    CurrencyCode cc = CurrencyCode.fromCode(request.currency());
                    cc.validatePositive(request.amount());
                    BigDecimal amount = cc.normalize(request.amount());

                    BigDecimal maxUsd = configService.getDecimal("LIMIT_MAX_DEPOSIT_USD_EQUIV", new BigDecimal("25000"));
                    if (rateService.convertToUsdEquivalent(amount, cc.name()).compareTo(maxUsd) > 0) {
                        throw new BusinessException(ErrorCode.LIMIT_EXCEEDED, "Deposit exceeds maximum single deposit limit");
                    }

                    Wallet wallet = walletService.getOrCreateWalletEntity(userId, cc.name());
                    String reference = referenceGenerator.next("DEP");

                    int multiplier = cc.getScale() == 0 ? 1 : 100;
                    GatewayOrder order = razorpayService.createOrder(reference, amount, cc.name(), multiplier);

                    Deposit deposit = new Deposit();
                    deposit.setReference(reference);
                    deposit.setUserId(userId);
                    deposit.setWalletId(wallet.getId());
                    deposit.setPaymentMethodId(request.paymentMethodId());
                    deposit.setCurrency(cc.name());
                    deposit.setAmount(amount);
                    deposit.setFeeAmount(BigDecimal.ZERO.setScale(cc.getScale()));
                    deposit.setProvider(order.providerMode());
                    deposit.setExternalOrderId(order.orderId());
                    deposit.setStatus("PENDING");
                    depositRepository.save(deposit);

                    FinancialTransaction finTx = new FinancialTransaction();
                    finTx.setReference(reference);
                    finTx.setUserId(userId);
                    finTx.setType("DEPOSIT");
                    finTx.setStatus("PENDING");
                    finTx.setCurrency(cc.name());
                    finTx.setAmount(amount);
                    finTx.setFeeAmount(BigDecimal.ZERO);
                    finTx.setNetAmount(amount);
                    finTx.setDescription("Deposit via " + order.providerMode());
                    finTxRepository.save(finTx);

                    auditService.logSuccess(userId, null, "DEPOSIT_INITIATED", "DEPOSIT", reference,
                            "Order " + order.orderId() + " for " + amount + " " + cc.name());

                    return new IdempotencyService.IdempotentResult<>(toView(deposit), reference);
                }
        );
    }

    @Transactional
    public DepositView verifyAndCompleteDeposit(UUID userId, VerifyDepositRequest request) {
        Deposit deposit = depositRepository.findById(request.depositId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Deposit not found"));
        if (!deposit.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Access denied");
        }
        if ("COMPLETED".equals(deposit.getStatus())) {
            return toView(deposit);
        }
        if (!"PENDING".equals(deposit.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_TRANSACTION_STATE, "Deposit is in state " + deposit.getStatus());
        }

        if (request.simulateDevPayment()) {
            if (!sandboxMode || !"DEV_SIMULATOR".equals(deposit.getProvider())) {
                throw new BusinessException(ErrorCode.PAYMENT_VERIFICATION_FAILED,
                        "Development simulator is only allowed for DEV_SIMULATOR orders in sandbox mode");
            }
            String simPayId = "pay_dev_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
            return settleDeposit(deposit, simPayId);
        }

        if (request.razorpayOrderId() == null || request.razorpayPaymentId() == null || request.razorpaySignature() == null) {
            throw new BusinessException(ErrorCode.PAYMENT_VERIFICATION_FAILED, "Payment signature details are required");
        }
        if (!request.razorpayOrderId().equals(deposit.getExternalOrderId())) {
            throw new BusinessException(ErrorCode.PAYMENT_VERIFICATION_FAILED, "Order ID mismatch");
        }
        if (!razorpayService.verifyPaymentSignature(request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature())) {
            markDepositFailed(deposit, "Invalid Razorpay payment signature");
            throw new BusinessException(ErrorCode.PAYMENT_VERIFICATION_FAILED, "Payment signature verification failed");
        }

        return settleDeposit(deposit, request.razorpayPaymentId());
    }

    @Transactional
    public void handleWebhookPaymentCaptured(String orderId, String paymentId) {
        depositRepository.findByExternalOrderId(orderId).ifPresent(deposit -> {
            if ("PENDING".equals(deposit.getStatus())) {
                settleDeposit(deposit, paymentId);
            }
        });
    }

    @Transactional
    public void handleWebhookPaymentFailed(String orderId, String reason) {
        depositRepository.findByExternalOrderId(orderId).ifPresent(deposit -> {
            if ("PENDING".equals(deposit.getStatus())) {
                markDepositFailed(deposit, reason != null ? reason : "Payment failed at gateway");
            }
        });
    }

    private DepositView settleDeposit(Deposit deposit, String externalPaymentId) {
        Wallet wallet = walletService.lockWalletForUpdate(deposit.getWalletId());
        LedgerAccount settlement = ledgerService.getPlatformSettlementAccount(deposit.getCurrency());

        JournalTransaction jtx = ledgerService.postTransaction(
                deposit.getReference(),
                "DEPOSIT",
                "Wallet deposit via " + deposit.getProvider(),
                deposit.getUserId(),
                null,
                List.of(
                        new EntryLine(settlement.getId(), deposit.getCurrency(), "DEBIT", deposit.getAmount()),
                        new EntryLine(wallet.getAvailableLedgerAccountId(), deposit.getCurrency(), "CREDIT", deposit.getAmount())
                )
        );

        deposit.setExternalPaymentId(externalPaymentId);
        deposit.setStatus("COMPLETED");
        deposit.setJournalTransactionId(jtx.getId());
        depositRepository.save(deposit);

        finTxRepository.findByReference(deposit.getReference()).ifPresent(finTx -> {
            finTx.setStatus("COMPLETED");
            finTx.setJournalTransactionId(jtx.getId());
            finTxRepository.save(finTx);
        });

        notificationService.notifyUser(
                deposit.getUserId(),
                "DEPOSIT",
                "Deposit Credited",
                deposit.getAmount() + " " + deposit.getCurrency() + " has been credited to your wallet.",
                deposit.getReference()
        );
        auditService.logSuccess(deposit.getUserId(), null, "DEPOSIT_COMPLETED", "DEPOSIT", deposit.getReference(),
                "Credited " + deposit.getAmount() + " " + deposit.getCurrency());
        outboxService.enqueue("DEPOSIT", deposit.getReference(), "PAYMENT_COMPLETED", "novapay.payment.events",
                Map.of("reference", deposit.getReference(), "userId", deposit.getUserId().toString(),
                        "amount", deposit.getAmount(), "currency", deposit.getCurrency()));

        return toView(deposit);
    }

    private void markDepositFailed(Deposit deposit, String reason) {
        deposit.setStatus("FAILED");
        deposit.setFailureReason(reason);
        depositRepository.save(deposit);
        finTxRepository.findByReference(deposit.getReference()).ifPresent(finTx -> {
            finTx.setStatus("FAILED");
            finTxRepository.save(finTx);
        });
        notificationService.notifyUser(
                deposit.getUserId(),
                "PAYMENT",
                "Deposit Failed",
                "Your deposit of " + deposit.getAmount() + " " + deposit.getCurrency() + " failed: " + reason,
                deposit.getReference()
        );
    }

    public DepositView toView(Deposit d) {
        return new DepositView(
                d.getId(), d.getReference(), d.getCurrency(), d.getAmount(), d.getFeeAmount(),
                d.getProvider(), d.getExternalOrderId(), d.getExternalPaymentId(),
                d.getStatus(), d.getFailureReason(), d.getCreatedAt()
        );
    }
}
