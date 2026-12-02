package com.novapay.ledger.service;

import com.novapay.ledger.entity.LedgerAccount;
import com.novapay.ledger.repository.JournalEntryRepository;
import com.novapay.ledger.repository.JournalTransactionRepository;
import com.novapay.ledger.repository.LedgerAccountRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class ReconciliationService {

    public record ReconciliationReport(
            boolean balanced,
            long totalJournalTransactions,
            int imbalancedTransactionCount,
            int negativeUserAccountCount,
            List<String> discrepancies,
            Instant checkedAt
    ) {}

    private final JournalTransactionRepository journalTxRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final LedgerAccountRepository accountRepository;

    public ReconciliationService(
            JournalTransactionRepository journalTxRepository,
            JournalEntryRepository journalEntryRepository,
            LedgerAccountRepository accountRepository) {
        this.journalTxRepository = journalTxRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.accountRepository = accountRepository;
    }

    public ReconciliationReport runReconciliation() {
        List<String> discrepancies = new ArrayList<>();

        List<Object[]> imbalanced = journalEntryRepository.findImbalancedTransactions();
        for (Object[] row : imbalanced) {
            discrepancies.add("Imbalanced journal tx " + row[0] + " (" + row[1] + "): debits=" + row[2] + ", credits=" + row[3]);
        }

        List<LedgerAccount> userAccounts = accountRepository.findByAccountTypeIn(
                List.of("USER_LIABILITY_AVAILABLE", "USER_LIABILITY_PENDING")
        );
        int negativeCount = 0;
        for (LedgerAccount account : userAccounts) {
            BigDecimal bal = journalEntryRepository.computeLiabilityBalance(account.getId());
            if (bal != null && bal.compareTo(BigDecimal.ZERO) < 0) {
                negativeCount++;
                discrepancies.add("Negative balance on user account " + account.getAccountCode() + ": " + bal);
            }
        }

        boolean balanced = imbalanced.isEmpty() && negativeCount == 0;
        return new ReconciliationReport(
                balanced,
                journalTxRepository.count(),
                imbalanced.size(),
                negativeCount,
                discrepancies,
                Instant.now()
        );
    }
}
