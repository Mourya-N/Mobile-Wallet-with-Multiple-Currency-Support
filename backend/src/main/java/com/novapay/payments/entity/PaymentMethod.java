package com.novapay.payments.entity;

import com.novapay.common.entity.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "payment_methods")
public class PaymentMethod extends BaseEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "method_type", nullable = false, length = 30)
    private String methodType;

    @Column(name = "provider_name", nullable = false, length = 100)
    private String provider;

    @Column(name = "holder_name", nullable = false, length = 150)
    private String label;

    @Column(name = "masked_identifier", nullable = false, length = 64)
    private String maskedIdentifier;

    @Column(name = "expiry_month")
    private Integer expiryMonth;

    @Column(name = "expiry_year")
    private Integer expiryYear;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault = false;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @PrePersist
    void initId() {
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getMethodType() { return methodType; }
    public void setMethodType(String methodType) { this.methodType = methodType; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getMaskedIdentifier() { return maskedIdentifier; }
    public void setMaskedIdentifier(String maskedIdentifier) { this.maskedIdentifier = maskedIdentifier; }
    public Integer getExpiryMonth() { return expiryMonth; }
    public void setExpiryMonth(Integer expiryMonth) { this.expiryMonth = expiryMonth; }
    public Integer getExpiryYear() { return expiryYear; }
    public void setExpiryYear(Integer expiryYear) { this.expiryYear = expiryYear; }
    public boolean isDefault() { return isDefault; }
    public void setDefault(boolean aDefault) { isDefault = aDefault; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
