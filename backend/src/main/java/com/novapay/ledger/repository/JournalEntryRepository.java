package com.novapay.ledger.repository;

import com.novapay.ledger.entity.JournalEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID> {

    List<JournalEntry> findByJournalTransactionId(UUID journalTransactionId);

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE -e.amount END), 0)
            FROM JournalEntry e
            WHERE e.ledgerAccountId = :ledgerAccountId
            """)
    BigDecimal computeLiabilityBalance(UUID ledgerAccountId);

    @Query("""
            SELECT e.journalTransactionId, e.currency,
                   SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE 0 END),
                   SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE 0 END)
            FROM JournalEntry e
            GROUP BY e.journalTransactionId, e.currency
            HAVING SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount ELSE 0 END)
                <> SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount ELSE 0 END)
            """)
    List<Object[]> findImbalancedTransactions();
}
