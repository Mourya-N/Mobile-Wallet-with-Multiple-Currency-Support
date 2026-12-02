package com.novapay;

import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.deposits.service.DepositService;
import com.novapay.deposits.service.DepositService.DepositView;
import com.novapay.deposits.service.DepositService.InitiateDepositRequest;
import com.novapay.deposits.service.DepositService.VerifyDepositRequest;
import com.novapay.exchange.service.ExchangeService;
import com.novapay.exchange.service.ExchangeService.CreateQuoteRequest;
import com.novapay.exchange.service.ExchangeService.ExecuteConversionRequest;
import com.novapay.identity.dto.AuthDtos.RegisterRequest;
import com.novapay.identity.service.AuthService;
import com.novapay.ledger.service.ReconciliationService;
import com.novapay.ledger.service.ReconciliationService.ReconciliationReport;
import com.novapay.transfers.service.TransferService;
import com.novapay.transfers.service.TransferService.CreateTransferRequest;
import com.novapay.wallets.dto.WalletDtos.WalletView;
import com.novapay.wallets.service.WalletService;
import com.novapay.withdrawals.service.WithdrawalService;
import com.novapay.withdrawals.service.WithdrawalService.CreateWithdrawalRequest;
import com.novapay.withdrawals.service.WithdrawalService.WithdrawalView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class FinancialIntegrityIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private WalletService walletService;
    @Autowired private DepositService depositService;
    @Autowired private TransferService transferService;
    @Autowired private WithdrawalService withdrawalService;
    @Autowired private ExchangeService exchangeService;
    @Autowired private ReconciliationService reconciliationService;

    @Test
    void fullFinancialLifecycleAndConcurrencySafety() throws Exception {
        // 1. Register two users
        var aliceReg = authService.register(
                new RegisterRequest("alice.test@novapay.dev", "StrongPass1!", "Alice Test", null, "USD"),
                "JUnit", "127.0.0.1");
        UUID aliceId = aliceReg.response().user().id();

        var bobReg = authService.register(
                new RegisterRequest("bob.test@novapay.dev", "StrongPass1!", "Bob Test", null, "USD"),
                "JUnit", "127.0.0.1");
        UUID bobId = bobReg.response().user().id();

        // 2. Deposit $1000.00 to Alice with idempotency
        String depKey = "dep-key-" + UUID.randomUUID();
        DepositView dep1 = depositService.initiateDeposit(aliceId, depKey,
                new InitiateDepositRequest("USD", new BigDecimal("1000.00"), null));
        DepositView dep2 = depositService.initiateDeposit(aliceId, depKey,
                new InitiateDepositRequest("USD", new BigDecimal("1000.00"), null));
        assertEquals(dep1.id(), dep2.id());

        // Reusing idempotency key with different payload must fail
        assertThrows(BusinessException.class, () ->
                depositService.initiateDeposit(aliceId, depKey,
                        new InitiateDepositRequest("USD", new BigDecimal("500.00"), null)));

        depositService.verifyAndCompleteDeposit(aliceId,
                new VerifyDepositRequest(dep1.id(), null, null, null, true));

        WalletView aliceUsd = walletService.createOrGetWallet(aliceId, "USD");
        assertEquals(new BigDecimal("1000.00"), aliceUsd.availableBalance());

        // 3. Transfer $250.00 from Alice to Bob (idempotent)
        String trfKey = "trf-key-" + UUID.randomUUID();
        var trfReq = new CreateTransferRequest("bob.test@novapay.dev", "USD", new BigDecimal("250.00"), "Lunch");
        var trf1 = transferService.sendMoney(aliceId, trfKey, trfReq);
        var trf2 = transferService.sendMoney(aliceId, trfKey, trfReq);
        assertEquals(trf1.reference(), trf2.reference());

        assertEquals(new BigDecimal("750.00"), walletService.createOrGetWallet(aliceId, "USD").availableBalance());
        assertEquals(new BigDecimal("250.00"), walletService.createOrGetWallet(bobId, "USD").availableBalance());

        // 4. Withdrawal reserve and reversal restores available balance
        WithdrawalView wdr = withdrawalService.requestWithdrawal(aliceId, "wdr-key-" + UUID.randomUUID(),
                new CreateWithdrawalRequest("USD", new BigDecimal("100.00"), "BANK_ACCOUNT", "ACCT •••• 4242", false));
        WalletView afterReserve = walletService.createOrGetWallet(aliceId, "USD");
        assertEquals(new BigDecimal("649.75"), afterReserve.availableBalance());
        assertEquals(new BigDecimal("100.25"), afterReserve.pendingBalance());

        withdrawalService.failAndReverseWithdrawal(wdr.id(), "Bank rejected", aliceId);
        WalletView afterReverse = walletService.createOrGetWallet(aliceId, "USD");
        assertEquals(new BigDecimal("750.00"), afterReverse.availableBalance());
        assertEquals(new BigDecimal("0.00"), afterReverse.pendingBalance());

        // 5. Currency exchange USD -> EUR
        var quote = exchangeService.createQuote(aliceId, new CreateQuoteRequest("USD", "EUR", new BigDecimal("100.00")));
        var conv = exchangeService.executeConversion(aliceId, "fx-key-" + UUID.randomUUID(),
                new ExecuteConversionRequest(quote.id()));
        assertEquals("COMPLETED", conv.status());
        assertEquals(new BigDecimal("650.00"), walletService.createOrGetWallet(aliceId, "USD").availableBalance());
        assertTrue(walletService.createOrGetWallet(aliceId, "EUR").availableBalance().compareTo(BigDecimal.ZERO) > 0);

        // 6. Concurrent transfers cannot overdraw Bob's $250.00 balance
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            tasks.add(() -> {
                try {
                    transferService.sendMoney(bobId, "conc-" + idx + "-" + UUID.randomUUID(),
                            new CreateTransferRequest("alice.test@novapay.dev", "USD", new BigDecimal("100.00"), "Race " + idx));
                    return true;
                } catch (BusinessException e) {
                    if (e.getErrorCode() == ErrorCode.INSUFFICIENT_FUNDS) {
                        return false;
                    }
                    throw e;
                }
            });
        }
        List<Future<Boolean>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        int succeeded = 0;
        for (Future<Boolean> f : futures) {
            if (f.get()) succeeded++;
        }
        assertEquals(2, succeeded, "Exactly 2 of 4 $100 transfers should succeed from a $250 balance");
        assertEquals(new BigDecimal("50.00"), walletService.createOrGetWallet(bobId, "USD").availableBalance());

        // 7. Ledger reconciliation must report 100% balanced
        ReconciliationReport report = reconciliationService.runReconciliation();
        assertTrue(report.balanced(), "Ledger discrepancies found: " + report.discrepancies());
        assertEquals(0, report.imbalancedTransactionCount());
        assertEquals(0, report.negativeUserAccountCount());
    }
}
