package com.novapay.exchange.service;

import com.novapay.admin.SystemConfigService;
import com.novapay.audit.service.AuditService;
import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.common.idempotency.IdempotencyService;
import com.novapay.common.outbox.OutboxService;
import com.novapay.common.service.ReferenceGenerator;
import com.novapay.exchange.entity.ExchangeConversion;
import com.novapay.exchange.entity.ExchangeQuote;
import com.novapay.exchange.repository.ExchangeConversionRepository;
import com.novapay.exchange.repository.ExchangeQuoteRepository;
import com.novapay.exchange.service.ExchangeRateService.RateResult;
import com.novapay.ledger.entity.JournalTransaction;
import com.novapay.ledger.entity.LedgerAccount;
import com.novapay.ledger.service.LedgerService;
import com.novapay.ledger.service.LedgerService.EntryLine;
import com.novapay.notifications.service.NotificationService;
import com.novapay.transactions.entity.FinancialTransaction;
import com.novapay.transactions.repository.FinancialTransactionRepository;
import com.novapay.wallets.entity.Wallet;
import com.novapay.wallets.service.WalletService;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ExchangeService {

    public record CreateQuoteRequest(
            @NotBlank @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String sourceCurrency,
            @NotBlank @Pattern(regexp = "USD|EUR|GBP|INR|JPY") String targetCurrency,
            @NotNull @DecimalMin("0.01") BigDecimal sourceAmount
    ) {}

    public record QuoteView(
            UUID id,
            String sourceCurrency,
            String targetCurrency,
            BigDecimal sourceAmount,
            BigDecimal feeAmount,
            BigDecimal netSourceAmount,
            BigDecimal exchangeRate,
            BigDecimal targetAmount,
            String rateSource,
            Instant expiresAt,
            String status
    ) {}

    public record ExecuteConversionRequest(
            @NotNull UUID quoteId
    ) {}

    public record ConversionView(
            UUID id,
            String reference,
            UUID quoteId,
            String sourceCurrency,
            String targetCurrency,
            BigDecimal sourceAmount,
            BigDecimal feeAmount,
            BigDecimal exchangeRate,
            BigDecimal targetAmount,
            String status,
            Instant createdAt
    ) {}

    private final ExchangeQuoteRepository quoteRepository;
    private final ExchangeConversionRepository conversionRepository;
    private final ExchangeRateService rateService;
    private final SystemConfigService configService;
    private final WalletService walletService;
    private final LedgerService ledgerService;
    private final FinancialTransactionRepository finTxRepository;
    private final IdempotencyService idempotencyService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final ReferenceGenerator referenceGenerator;

    public ExchangeService(
            ExchangeQuoteRepository quoteRepository,
            ExchangeConversionRepository conversionRepository,
            ExchangeRateService rateService,
            SystemConfigService configService,
            WalletService walletService,
            LedgerService ledgerService,
            FinancialTransactionRepository finTxRepository,
            IdempotencyService idempotencyService,
            NotificationService notificationService,
            AuditService auditService,
            OutboxService outboxService,
            ReferenceGenerator referenceGenerator) {
        this.quoteRepository = quoteRepository;
        this.conversionRepository = conversionRepository;
        this.rateService = rateService;
        this.configService = configService;
        this.walletService = walletService;
        this.ledgerService = ledgerService;
        this.finTxRepository = finTxRepository;
        this.idempotencyService = idempotencyService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.referenceGenerator = referenceGenerator;
    }

    @Transactional
    public QuoteView createQuote(UUID userId, CreateQuoteRequest request) {
        CurrencyCode src = CurrencyCode.fromCode(request.sourceCurrency());
        CurrencyCode tgt = CurrencyCode.fromCode(request.targetCurrency());
        if (src == tgt) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Source and target currencies must be different");
        }
        src.validatePositive(request.sourceAmount());
        BigDecimal sourceAmount = src.normalize(request.sourceAmount());

        BigDecimal maxUsd = configService.getDecimal("LIMIT_MAX_EXCHANGE_USD_EQUIV", new BigDecimal("50000"));
        BigDecimal usdEquiv = rateService.convertToUsdEquivalent(sourceAmount, src.name());
        if (usdEquiv.compareTo(maxUsd) > 0) {
            throw new BusinessException(ErrorCode.LIMIT_EXCEEDED, "Conversion exceeds maximum single exchange limit");
        }

        BigDecimal feePercent = configService.getDecimal("FEE_FX_PERCENT", new BigDecimal("0.0050"));
        BigDecimal feeAmount = src.normalize(sourceAmount.multiply(feePercent));
        BigDecimal netSource = sourceAmount.subtract(feeAmount);
        if (netSource.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Amount too small after fee deduction");
        }

        RateResult rateResult = rateService.getRate(src.name(), tgt.name());
        BigDecimal targetAmount = tgt.normalize(netSource.multiply(rateResult.rate()));
        if (targetAmount.compareTo(tgt.getMinUnit()) < 0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Converted amount is below minimum unit for " + tgt.name());
        }

        long ttlSeconds = configService.getLong("QUOTE_TTL_SECONDS", 120L);
        ExchangeQuote quote = new ExchangeQuote();
        quote.setUserId(userId);
        quote.setSourceCurrency(src.name());
        quote.setTargetCurrency(tgt.name());
        quote.setSourceAmount(sourceAmount);
        quote.setFeeAmount(feeAmount);
        quote.setNetSourceAmount(netSource);
        quote.setExchangeRate(rateResult.rate());
        quote.setTargetAmount(targetAmount);
        quote.setRateSource(rateResult.source());
        quote.setExpiresAt(Instant.now().plusSeconds(ttlSeconds));
        quote.setStatus("ACTIVE");
        quoteRepository.save(quote);

        return toQuoteView(quote);
    }

    @Transactional
    public ConversionView executeConversion(UUID userId, String idempotencyKey, ExecuteConversionRequest request) {
        return idempotencyService.executeIdempotent(
                userId,
                "FX_CONVERSION",
                idempotencyKey,
                request,
                ConversionView.class,
                () -> {
                    ExchangeQuote quote = quoteRepository.findById(request.quoteId())
                            .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Exchange quote not found"));
                    if (!quote.getUserId().equals(userId)) {
                        throw new BusinessException(ErrorCode.FORBIDDEN, "Quote does not belong to current user");
                    }
                    if (!"ACTIVE".equals(quote.getStatus())) {
                        throw new BusinessException(ErrorCode.INVALID_TRANSACTION_STATE, "Quote has already been used or cancelled");
                    }
                    if (quote.getExpiresAt().isBefore(Instant.now())) {
                        quote.setStatus("EXPIRED");
                        quoteRepository.save(quote);
                        throw new BusinessException(ErrorCode.QUOTE_EXPIRED, "Exchange quote has expired. Please request a new quote.");
                    }

                    Wallet sourceWallet = walletService.getOrCreateWalletEntity(userId, quote.getSourceCurrency());
                    Wallet targetWallet = walletService.getOrCreateWalletEntity(userId, quote.getTargetCurrency());
                    walletService.lockTwoWalletsInOrder(sourceWallet.getId(), targetWallet.getId());

                    BigDecimal available = walletService.getAvailableBalance(sourceWallet);
                    if (available.compareTo(quote.getSourceAmount()) < 0) {
                        throw new BusinessException(ErrorCode.INSUFFICIENT_FUNDS,
                                "Insufficient " + quote.getSourceCurrency() + " balance for conversion");
                    }

                    String reference = referenceGenerator.next("FX");
                    LedgerAccount fxSrcClearing = ledgerService.getFxClearingAccount(quote.getSourceCurrency());
                    LedgerAccount fxTgtClearing = ledgerService.getFxClearingAccount(quote.getTargetCurrency());
                    LedgerAccount feeAccount = ledgerService.getPlatformFeeAccount(quote.getSourceCurrency());

                    List<EntryLine> lines = new ArrayList<>();
                    // Source currency leg
                    lines.add(new EntryLine(sourceWallet.getAvailableLedgerAccountId(), quote.getSourceCurrency(), "DEBIT", quote.getSourceAmount()));
                    lines.add(new EntryLine(fxSrcClearing.getId(), quote.getSourceCurrency(), "CREDIT", quote.getNetSourceAmount()));
                    if (quote.getFeeAmount().compareTo(BigDecimal.ZERO) > 0) {
                        lines.add(new EntryLine(feeAccount.getId(), quote.getSourceCurrency(), "CREDIT", quote.getFeeAmount()));
                    }
                    // Target currency leg
                    lines.add(new EntryLine(fxTgtClearing.getId(), quote.getTargetCurrency(), "DEBIT", quote.getTargetAmount()));
                    lines.add(new EntryLine(targetWallet.getAvailableLedgerAccountId(), quote.getTargetCurrency(), "CREDIT", quote.getTargetAmount()));

                    JournalTransaction jtx = ledgerService.postTransaction(
                            reference,
                            "FX_CONVERSION",
                            "Convert " + quote.getSourceAmount() + " " + quote.getSourceCurrency() + " to " + quote.getTargetAmount() + " " + quote.getTargetCurrency(),
                            userId,
                            null,
                            lines
                    );

                    quote.setStatus("EXECUTED");
                    quoteRepository.save(quote);

                    ExchangeConversion conv = new ExchangeConversion();
                    conv.setReference(reference);
                    conv.setUserId(userId);
                    conv.setQuoteId(quote.getId());
                    conv.setSourceWalletId(sourceWallet.getId());
                    conv.setTargetWalletId(targetWallet.getId());
                    conv.setSourceCurrency(quote.getSourceCurrency());
                    conv.setTargetCurrency(quote.getTargetCurrency());
                    conv.setSourceAmount(quote.getSourceAmount());
                    conv.setFeeAmount(quote.getFeeAmount());
                    conv.setExchangeRate(quote.getExchangeRate());
                    conv.setTargetAmount(quote.getTargetAmount());
                    conv.setStatus("COMPLETED");
                    conv.setJournalTransactionId(jtx.getId());
                    conv.setTargetJournalTransactionId(jtx.getId());
                    conversionRepository.save(conv);

                    FinancialTransaction finTx = new FinancialTransaction();
                    finTx.setReference(reference);
                    finTx.setUserId(userId);
                    finTx.setType("EXCHANGE");
                    finTx.setStatus("COMPLETED");
                    finTx.setCurrency(quote.getSourceCurrency());
                    finTx.setAmount(quote.getSourceAmount());
                    finTx.setFeeAmount(quote.getFeeAmount());
                    finTx.setNetAmount(quote.getNetSourceAmount());
                    finTx.setTargetCurrency(quote.getTargetCurrency());
                    finTx.setTargetAmount(quote.getTargetAmount());
                    finTx.setExchangeRate(quote.getExchangeRate());
                    finTx.setDescription("Converted " + quote.getSourceCurrency() + " to " + quote.getTargetCurrency());
                    finTx.setJournalTransactionId(jtx.getId());
                    finTxRepository.save(finTx);

                    notificationService.notifyUser(
                            userId,
                            "EXCHANGE",
                            "Currency Conversion Completed",
                            "Converted " + quote.getSourceAmount() + " " + quote.getSourceCurrency() + " to " + quote.getTargetAmount() + " " + quote.getTargetCurrency(),
                            reference
                    );
                    auditService.logSuccess(userId, null, "FX_CONVERSION_COMPLETED", "EXCHANGE", reference,
                            "Rate " + quote.getExchangeRate() + " (" + quote.getRateSource() + ")");
                    outboxService.enqueue("EXCHANGE", reference, "CONVERSION_COMPLETED", "novapay.exchange.events",
                            Map.of("reference", reference, "userId", userId.toString(), "sourceCurrency", quote.getSourceCurrency(),
                                    "targetCurrency", quote.getTargetCurrency(), "targetAmount", quote.getTargetAmount()));

                    ConversionView view = new ConversionView(
                            conv.getId(), conv.getReference(), conv.getQuoteId(),
                            conv.getSourceCurrency(), conv.getTargetCurrency(),
                            conv.getSourceAmount(), conv.getFeeAmount(),
                            conv.getExchangeRate(), conv.getTargetAmount(),
                            conv.getStatus(), conv.getCreatedAt()
                    );
                    return new IdempotencyService.IdempotentResult<>(view, reference);
                }
        );
    }

    private QuoteView toQuoteView(ExchangeQuote q) {
        return new QuoteView(
                q.getId(), q.getSourceCurrency(), q.getTargetCurrency(),
                q.getSourceAmount(), q.getFeeAmount(), q.getNetSourceAmount(),
                q.getExchangeRate(), q.getTargetAmount(), q.getRateSource(),
                q.getExpiresAt(), q.getStatus()
        );
    }
}
