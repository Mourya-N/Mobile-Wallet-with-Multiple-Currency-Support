package com.novapay.transfers.repository;

import com.novapay.transfers.entity.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {
    @Query("SELECT COALESCE(SUM(t.amount), 0) FROM Transfer t WHERE t.senderUserId = :userId AND t.status = 'COMPLETED' AND t.createdAt >= :since")
    BigDecimal sumCompletedSince(UUID userId, Instant since);
}
