package com.novapay.wallets.service;

import com.novapay.audit.service.AuditService;
import com.novapay.common.domain.CurrencyCode;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.ledger.entity.LedgerAccount;
import com.novapay.ledger.service.LedgerService;
import com.novapay.wallets.dto.WalletDtos.WalletView;
import com.novapay.wallets.entity.Wallet;
import com.novapay.wallets.repository.WalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final LedgerService ledgerService;
    private final AuditService auditService;

    public WalletService(WalletRepository walletRepository, LedgerService ledgerService, AuditService auditService) {
        this.walletRepository = walletRepository;
        this.ledgerService = ledgerService;
        this.auditService = auditService;
    }

    @Transactional
    public WalletView createOrGetWallet(UUID userId, String currencyCode) {
        CurrencyCode cc = CurrencyCode.fromCode(currencyCode);
        Wallet wallet = getOrCreateWalletEntity(userId, cc.name());
        return toView(wallet);
    }

    @Transactional
    public Wallet getOrCreateWalletEntity(UUID userId, String currencyCode) {
        CurrencyCode cc = CurrencyCode.fromCode(currencyCode);
        return walletRepository.findByUserIdAndCurrency(userId, cc.name()).orElseGet(() -> {
            LedgerAccount availAccount = ledgerService.createAccount(
                    "USER_AVAIL_" + userId + "_" + cc.name(),
                    "USER_LIABILITY_AVAILABLE",
                    userId,
                    cc.name(),
                    "User Available Wallet " + cc.name()
            );
            LedgerAccount pendAccount = ledgerService.createAccount(
                    "USER_PEND_" + userId + "_" + cc.name(),
                    "USER_LIABILITY_PENDING",
                    userId,
                    cc.name(),
                    "User Pending Wallet " + cc.name()
            );
            Wallet wallet = new Wallet();
            wallet.setUserId(userId);
            wallet.setCurrency(cc.name());
            wallet.setAvailableLedgerAccountId(availAccount.getId());
            wallet.setPendingLedgerAccountId(pendAccount.getId());
            wallet.setStatus("ACTIVE");
            Wallet saved = walletRepository.save(wallet);
            auditService.logSuccess(userId, null, "WALLET_CREATED", "WALLET", saved.getId().toString(),
                    "Created " + cc.name() + " wallet");
            return saved;
        });
    }

    public List<WalletView> listUserWallets(UUID userId) {
        return walletRepository.findByUserIdOrderByCurrencyAsc(userId).stream()
                .map(this::toView)
                .toList();
    }

    public WalletView getUserWallet(UUID userId, UUID walletId) {
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Wallet not found"));
        if (!wallet.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "You do not have access to this wallet");
        }
        return toView(wallet);
    }

    @Transactional
    public Wallet lockWalletForUpdate(UUID walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Wallet not found"));
    }

    /**
     * Locks two wallets in deterministic UUID order to prevent deadlocks.
     */
    @Transactional
    public void lockTwoWalletsInOrder(UUID firstId, UUID secondId) {
        if (firstId.equals(secondId)) {
            lockWalletForUpdate(firstId);
            return;
        }
        if (firstId.compareTo(secondId) < 0) {
            lockWalletForUpdate(firstId);
            lockWalletForUpdate(secondId);
        } else {
            lockWalletForUpdate(secondId);
            lockWalletForUpdate(firstId);
        }
    }

    public BigDecimal getAvailableBalance(Wallet wallet) {
        CurrencyCode cc = CurrencyCode.fromCode(wallet.getCurrency());
        return cc.normalize(ledgerService.getLiabilityBalance(wallet.getAvailableLedgerAccountId()));
    }

    public BigDecimal getPendingBalance(Wallet wallet) {
        CurrencyCode cc = CurrencyCode.fromCode(wallet.getCurrency());
        return cc.normalize(ledgerService.getLiabilityBalance(wallet.getPendingLedgerAccountId()));
    }

    public WalletView toView(Wallet wallet) {
        CurrencyCode cc = CurrencyCode.fromCode(wallet.getCurrency());
        BigDecimal available = getAvailableBalance(wallet);
        BigDecimal pending = getPendingBalance(wallet);
        return new WalletView(
                wallet.getId(),
                wallet.getUserId(),
                wallet.getCurrency(),
                cc.getSymbol(),
                available,
                pending,
                available.add(pending),
                wallet.getStatus(),
                wallet.getCreatedAt()
        );
    }
}
