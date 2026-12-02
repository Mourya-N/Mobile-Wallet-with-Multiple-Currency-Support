package com.novapay.withdrawals.repository;

import com.novapay.withdrawals.entity.Withdrawal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface WithdrawalRepository extends JpaRepository<Withdrawal, UUID> {
    Page<Withdrawal> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    Page<Withdrawal> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
    Page<Withdrawal> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("SELECT COALESCE(SUM(w.amount), 0) FROM Withdrawal w WHERE w.userId = :userId AND w.status IN ('PENDING','PROCESSING','COMPLETED') AND w.createdAt >= :since")
    BigDecimal sumActiveOrCompletedSince(UUID userId, Instant since);
}
