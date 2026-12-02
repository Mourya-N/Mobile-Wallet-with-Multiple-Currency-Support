package com.novapay.beneficiaries.repository;

import com.novapay.beneficiaries.entity.Beneficiary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BeneficiaryRepository extends JpaRepository<Beneficiary, UUID> {
    List<Beneficiary> findByUserIdOrderByNicknameAsc(UUID userId);
    Optional<Beneficiary> findByUserIdAndEmailIgnoreCase(UUID userId, String email);
}
