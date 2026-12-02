package com.novapay.common.domain;

import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;

public enum CurrencyCode {
    USD(2, "$", "US Dollar"),
    EUR(2, "€", "Euro"),
    GBP(2, "£", "British Pound"),
    INR(2, "₹", "Indian Rupee"),
    JPY(0, "¥", "Japanese Yen");

    private final int scale;
    private final String symbol;
    private final String displayName;

    CurrencyCode(int scale, String symbol, String displayName) {
        this.scale = scale;
        this.symbol = symbol;
        this.displayName = displayName;
    }

    public int getScale() {
        return scale;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getMinUnit() {
        return BigDecimal.ONE.movePointLeft(this.scale);
    }

    public BigDecimal normalize(BigDecimal amount) {
        if (amount == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Amount is required");
        }
        return amount.setScale(this.scale, RoundingMode.HALF_EVEN);
    }

    public void validatePositive(BigDecimal amount) {
        BigDecimal normalized = normalize(amount);
        if (normalized.compareTo(getMinUnit()) < 0) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Amount must be at least " + getMinUnit() + " " + name()
            );
        }
    }

    public static CurrencyCode fromCode(String code) {
        return fromString(code);
    }

    public static CurrencyCode fromString(String code) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_CURRENCY, "Currency code is required");
        }
        return Arrays.stream(values())
                .filter(c -> c.name().equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.UNSUPPORTED_CURRENCY,
                        "Unsupported currency: " + code
                ));
    }
}
