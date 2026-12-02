package com.novapay.deposits.repository;

import com.novapay.deposits.entity.Deposit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DepositRepository extends JpaRepository<Deposit, UUID> {
    Optional<Deposit> findByExternalOrderId(String externalOrderId);
    Page<Deposit> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    Page<Deposit> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);
}
