package com.novapay.withdrawals.entity;

import com.novapay.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "withdrawals")
public class Withdrawal extends BaseEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String reference;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "fee_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal feeAmount;

    @Column(name = "total_debit_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalDebit;

    @Column(name = "destination_type", nullable = false, length = 40)
    private String destinationType;

    @Column(name = "destination_summary", nullable = false, length = 255)
    private String destinationMasked;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "reserve_journal_tx_id")
    private UUID reserveJournalTxId;

    @Column(name = "settlement_journal_tx_id")
    private UUID settlementJournalTxId;

    @Column(name = "reversal_journal_tx_id")
    private UUID reversalJournalTxId;

    @PrePersist
    void initId() {
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getWalletId() { return walletId; }
    public void setWalletId(UUID walletId) { this.walletId = walletId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public BigDecimal getFeeAmount() { return feeAmount; }
    public void setFeeAmount(BigDecimal feeAmount) { this.feeAmount = feeAmount; }
    public BigDecimal getTotalDebit() { return totalDebit; }
    public void setTotalDebit(BigDecimal totalDebit) { this.totalDebit = totalDebit; }
    public String getDestinationType() { return destinationType; }
    public void setDestinationType(String destinationType) { this.destinationType = destinationType; }
    public String getDestinationMasked() { return destinationMasked; }
    public void setDestinationMasked(String destinationMasked) { this.destinationMasked = destinationMasked; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public UUID getReserveJournalTxId() { return reserveJournalTxId; }
    public void setReserveJournalTxId(UUID reserveJournalTxId) { this.reserveJournalTxId = reserveJournalTxId; }
    public UUID getSettlementJournalTxId() { return settlementJournalTxId; }
    public void setSettlementJournalTxId(UUID settlementJournalTxId) { this.settlementJournalTxId = settlementJournalTxId; }
    public UUID getReversalJournalTxId() { return reversalJournalTxId; }
    public void setReversalJournalTxId(UUID reversalJournalTxId) { this.reversalJournalTxId = reversalJournalTxId; }
}
