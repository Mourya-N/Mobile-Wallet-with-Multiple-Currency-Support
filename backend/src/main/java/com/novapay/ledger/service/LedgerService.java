package com.novapay.ledger.service;

import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.ledger.entity.JournalEntry;
import com.novapay.ledger.entity.JournalTransaction;
import com.novapay.ledger.entity.LedgerAccount;
import com.novapay.ledger.repository.JournalEntryRepository;
import com.novapay.ledger.repository.JournalTransactionRepository;
import com.novapay.ledger.repository.LedgerAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class LedgerService {

    public record EntryLine(UUID ledgerAccountId, String currency, String direction, BigDecimal amount) {}

    private final LedgerAccountRepository accountRepository;
    private final JournalTransactionRepository journalTxRepository;
    private final JournalEntryRepository journalEntryRepository;

    public LedgerService(
            LedgerAccountRepository accountRepository,
            JournalTransactionRepository journalTxRepository,
            JournalEntryRepository journalEntryRepository) {
        this.accountRepository = accountRepository;
        this.journalTxRepository = journalTxRepository;
        this.journalEntryRepository = journalEntryRepository;
    }

    @Transactional
    public LedgerAccount createAccount(String accountCode, String accountType, UUID ownerUserId, String currency, String name) {
        return accountRepository.findByAccountCode(accountCode).orElseGet(() -> {
            LedgerAccount account = new LedgerAccount();
            account.setAccountCode(accountCode);
            account.setAccountType(accountType);
            account.setOwnerUserId(ownerUserId);
            account.setCurrency(currency);
            account.setName(name);
            return accountRepository.save(account);
        });
    }

    public LedgerAccount getPlatformSettlementAccount(String currency) {
        return accountRepository.findByAccountCode("SYS_CASH_" + currency)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "Platform settlement account missing for " + currency));
    }

    public LedgerAccount getPlatformFeeAccount(String currency) {
        return accountRepository.findByAccountCode("SYS_FEE_" + currency)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "Platform fee account missing for " + currency));
    }

    public LedgerAccount getFxClearingAccount(String currency) {
        return accountRepository.findByAccountCode("SYS_FX_" + currency)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "FX clearing account missing for " + currency));
    }

    public BigDecimal getLiabilityBalance(UUID ledgerAccountId) {
        BigDecimal bal = journalEntryRepository.computeLiabilityBalance(ledgerAccountId);
        return bal != null ? bal : BigDecimal.ZERO;
    }

    /**
     * Posts an atomic, balanced double-entry journal transaction.
     * Enforces:
     * 1. At least 2 entries.
     * 2. Every entry amount > 0.
     * 3. For every currency present, SUM(DEBIT) == SUM(CREDIT).
     */
    @Transactional
    public JournalTransaction postTransaction(
            String reference,
            String transactionType,
            String description,
            UUID createdByUserId,
            UUID reversalOfId,
            List<EntryLine> lines) {
        if (lines == null || lines.size() < 2) {
            throw new BusinessException(ErrorCode.LEDGER_IMBALANCE, "Journal transaction must contain at least two entries");
        }

        Map<String, BigDecimal> debitsByCurrency = new HashMap<>();
        Map<String, BigDecimal> creditsByCurrency = new HashMap<>();

        for (EntryLine line : lines) {
            CurrencyCode cc = CurrencyCode.fromCode(line.currency());
            if (line.amount() == null || line.amount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Journal entry amount must be strictly positive");
            }
            BigDecimal normalized = cc.normalize(line.amount());
            if ("DEBIT".equals(line.direction())) {
                debitsByCurrency.merge(cc.name(), normalized, BigDecimal::add);
            } else if ("CREDIT".equals(line.direction())) {
                creditsByCurrency.merge(cc.name(), normalized, BigDecimal::add);
            } else {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Invalid entry direction: " + line.direction());
            }
        }

        Set<String> allCurrencies = new HashSet<>();
        allCurrencies.addAll(debitsByCurrency.keySet());
        allCurrencies.addAll(creditsByCurrency.keySet());

        for (String currency : allCurrencies) {
            BigDecimal debits = debitsByCurrency.getOrDefault(currency, BigDecimal.ZERO);
            BigDecimal credits = creditsByCurrency.getOrDefault(currency, BigDecimal.ZERO);
            if (debits.compareTo(credits) != 0) {
                throw new BusinessException(
                        ErrorCode.LEDGER_IMBALANCE,
                        "Unbalanced journal transaction for " + currency + ": debits=" + debits + ", credits=" + credits
                );
            }
        }

        JournalTransaction jtx = new JournalTransaction();
        jtx.setReference(reference);
        jtx.setTransactionType(transactionType);
        jtx.setDescription(description);
        jtx.setCreatedByUserId(createdByUserId);
        jtx.setReversalOfId(reversalOfId);
        journalTxRepository.saveAndFlush(jtx);

        List<JournalEntry> entries = lines.stream()
                .map(l -> new JournalEntry(
                        jtx.getId(),
                        l.ledgerAccountId(),
                        CurrencyCode.fromCode(l.currency()).name(),
                        l.direction(),
                        CurrencyCode.fromCode(l.currency()).normalize(l.amount())
                ))
                .toList();
        journalEntryRepository.saveAll(entries);

        return jtx;
    }

    /**
     * Creates a compensating reversal journal transaction by flipping DEBIT <-> CREDIT.
     */
    @Transactional
    public JournalTransaction reverseTransaction(UUID originalJournalTxId, String newReference, String reason, UUID actorUserId) {
        JournalTransaction original = journalTxRepository.findById(originalJournalTxId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Original journal transaction not found"));
        List<JournalEntry> originalEntries = journalEntryRepository.findByJournalTransactionId(originalJournalTxId);
        List<EntryLine> reversedLines = originalEntries.stream()
                .map(e -> new EntryLine(
                        e.getLedgerAccountId(),
                        e.getCurrency(),
                        "DEBIT".equals(e.getDirection()) ? "CREDIT" : "DEBIT",
                        e.getAmount()
                ))
                .toList();
        return postTransaction(
                newReference,
                "REVERSAL",
                "Reversal of " + original.getReference() + ": " + reason,
                actorUserId,
                original.getId(),
                reversedLines
        );
    }
}
