package com.novapay.transactions.repository;

import com.novapay.transactions.entity.FinancialTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface FinancialTransactionRepository extends JpaRepository<FinancialTransaction, UUID> {

    Optional<FinancialTransaction> findByReference(String reference);

    @Query("""
            SELECT t FROM FinancialTransaction t
            WHERE t.userId = :userId
              AND (:type IS NULL OR t.type = :type)
              AND (:status IS NULL OR t.status = :status)
              AND (:currency IS NULL OR t.currency = :currency)
              AND (:search IS NULL OR LOWER(t.reference) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(t.description, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY t.createdAt DESC
            """)
    Page<FinancialTransaction> searchUserTransactions(
            UUID userId,
            String type,
            String status,
            String currency,
            String search,
            Pageable pageable
    );

    Page<FinancialTransaction> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
