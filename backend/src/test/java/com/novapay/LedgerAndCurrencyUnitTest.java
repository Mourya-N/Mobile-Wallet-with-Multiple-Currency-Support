package com.novapay;

import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.identity.service.TotpService;
import com.novapay.ledger.repository.JournalEntryRepository;
import com.novapay.ledger.repository.JournalTransactionRepository;
import com.novapay.ledger.repository.LedgerAccountRepository;
import com.novapay.ledger.service.LedgerService;
import com.novapay.ledger.service.LedgerService.EntryLine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LedgerAndCurrencyUnitTest {

    @Test
    void currencyPrecisionRulesAreEnforced() {
        assertEquals(0, CurrencyCode.JPY.getScale());
        assertEquals(new BigDecimal("100"), CurrencyCode.JPY.normalize(new BigDecimal("100.49")));

        assertEquals(2, CurrencyCode.USD.getScale());
        assertEquals(new BigDecimal("12.34"), CurrencyCode.USD.normalize(new BigDecimal("12.344")));
        assertEquals(new BigDecimal("83.46"), CurrencyCode.INR.normalize(new BigDecimal("83.455")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> CurrencyCode.USD.validatePositive(new BigDecimal("0.00")));
        assertEquals(ErrorCode.VALIDATION_ERROR, ex.getErrorCode());
    }

    @Test
    void totpGenerationAndVerificationWorks() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        String code = totp.generateCurrentCode(secret);
        assertTrue(code.matches("\\d{6}"));
        assertTrue(totp.verifyCode(secret, code));
        assertFalse(totp.verifyCode(secret, "000000".equals(code) ? "111111" : "000000"));
    }

    @Test
    void ledgerRejectsImbalancedEntries() {
        LedgerService ledgerService = new LedgerService(null, null, null);
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();

        BusinessException ex = assertThrows(BusinessException.class, () ->
                ledgerService.postTransaction(
                        "REF-TEST-1",
                        "TRANSFER",
                        "Imbalanced test",
                        UUID.randomUUID(),
                        null,
                        List.of(
                                new EntryLine(a1, "USD", "DEBIT", new BigDecimal("100.00")),
                                new EntryLine(a2, "USD", "CREDIT", new BigDecimal("99.00"))
                        )
                )
        );
        assertEquals(ErrorCode.LEDGER_IMBALANCE, ex.getErrorCode());
    }
}
