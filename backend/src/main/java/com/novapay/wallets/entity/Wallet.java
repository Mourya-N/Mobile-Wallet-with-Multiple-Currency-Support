package com.novapay.wallets.entity;

import com.novapay.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "wallets", uniqueConstraints = {
        @UniqueConstraint(name = "uq_wallets_user_currency", columnNames = {"user_id", "currency"})
})
public class Wallet extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "available_ledger_account_id", nullable = false)
    private UUID availableLedgerAccountId;

    @Column(name = "pending_ledger_account_id", nullable = false)
    private UUID pendingLedgerAccountId;

    @Column(nullable = false, length = 30)
    private String status = "ACTIVE";

    @Version
    @Column(nullable = false)
    private long version;

    @PrePersist
    void initId() {
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public UUID getAvailableLedgerAccountId() { return availableLedgerAccountId; }
    public void setAvailableLedgerAccountId(UUID availableLedgerAccountId) { this.availableLedgerAccountId = availableLedgerAccountId; }
    public UUID getPendingLedgerAccountId() { return pendingLedgerAccountId; }
    public void setPendingLedgerAccountId(UUID pendingLedgerAccountId) { this.pendingLedgerAccountId = pendingLedgerAccountId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getVersion() { return version; }
}
