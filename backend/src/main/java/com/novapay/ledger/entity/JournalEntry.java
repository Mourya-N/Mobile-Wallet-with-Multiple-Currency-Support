package com.novapay.ledger.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable double-entry journal entry. Never updated or deleted after creation.
 */
@Entity
@Table(name = "journal_entries")
public class JournalEntry {

    @Id
    private UUID id;

    @Column(name = "journal_transaction_id", nullable = false, updatable = false)
    private UUID journalTransactionId;

    @Column(name = "ledger_account_id", nullable = false, updatable = false)
    private UUID ledgerAccountId;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(nullable = false, length = 10, updatable = false)
    private String direction;

    @Column(nullable = false, precision = 19, scale = 4, updatable = false)
    private BigDecimal amount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected JournalEntry() {}

    public JournalEntry(UUID journalTransactionId, UUID ledgerAccountId, String currency, String direction, BigDecimal amount) {
        this.id = UUID.randomUUID();
        this.journalTransactionId = journalTransactionId;
        this.ledgerAccountId = ledgerAccountId;
        this.currency = currency;
        this.direction = direction;
        this.amount = amount;
        this.createdAt = Instant.now();
    }

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getJournalTransactionId() { return journalTransactionId; }
    public UUID getLedgerAccountId() { return ledgerAccountId; }
    public String getCurrency() { return currency; }
    public String getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public Instant getCreatedAt() { return createdAt; }
}
