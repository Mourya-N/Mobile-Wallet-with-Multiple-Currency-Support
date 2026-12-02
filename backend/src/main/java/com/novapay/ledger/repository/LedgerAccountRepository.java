package com.novapay.ledger.repository;

import com.novapay.ledger.entity.LedgerAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccount, UUID> {
    Optional<LedgerAccount> findByAccountCode(String accountCode);
    List<LedgerAccount> findByAccountTypeIn(List<String> accountTypes);
}
