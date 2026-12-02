package com.novapay.transactions.service;

import com.novapay.common.dto.PageResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.transactions.entity.FinancialTransaction;
import com.novapay.transactions.repository.FinancialTransactionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class TransactionService {

    public record TransactionView(
            UUID id,
            String reference,
            String type,
            String status,
            String currency,
            BigDecimal amount,
            BigDecimal feeAmount,
            BigDecimal netAmount,
            String targetCurrency,
            BigDecimal targetAmount,
            BigDecimal exchangeRate,
            String description,
            UUID journalTransactionId,
            Instant createdAt,
            Instant updatedAt
    ) {}

    private final FinancialTransactionRepository repository;

    public TransactionService(FinancialTransactionRepository repository) {
        this.repository = repository;
    }

    public PageResponse<TransactionView> listUserTransactions(
            UUID userId,
            String type,
            String status,
            String currency,
            String search,
            int page,
            int size) {
        String normType = blankToNull(type);
        String normStatus = blankToNull(status);
        String normCurrency = blankToNull(currency);
        String normSearch = blankToNull(search);

        var result = repository.searchUserTransactions(
                        userId, normType, normStatus, normCurrency, normSearch, PageRequest.of(page, size))
                .map(this::toView);
        return PageResponse.from(result);
    }

    public TransactionView getTransaction(UUID userId, UUID transactionId) {
        FinancialTransaction tx = repository.findById(transactionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Transaction not found"));
        if (!tx.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "You do not have access to this transaction");
        }
        return toView(tx);
    }

    public TransactionView toView(FinancialTransaction tx) {
        return new TransactionView(
                tx.getId(),
                tx.getReference(),
                tx.getType(),
                tx.getStatus(),
                tx.getCurrency(),
                tx.getAmount(),
                tx.getFeeAmount(),
                tx.getNetAmount(),
                tx.getTargetCurrency(),
                tx.getTargetAmount(),
                tx.getExchangeRate(),
                tx.getDescription(),
                tx.getJournalTransactionId(),
                tx.getCreatedAt(),
                tx.getUpdatedAt()
        );
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }
}
