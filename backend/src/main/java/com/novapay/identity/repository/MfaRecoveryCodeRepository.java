package com.novapay.identity.repository;

import com.novapay.identity.entity.MfaRecoveryCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MfaRecoveryCodeRepository extends JpaRepository<MfaRecoveryCode, UUID> {
    List<MfaRecoveryCode> findByUserIdAndUsedFalse(UUID userId);
    void deleteByUserId(UUID userId);
}
