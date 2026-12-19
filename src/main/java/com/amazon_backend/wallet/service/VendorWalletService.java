package com.amazon_backend.wallet.service;
import com.amazon_backend.order.entity.AllocationStatus;
import com.amazon_backend.order.entity.Order;
import com.amazon_backend.order.entity.OrderVendorAllocation;
import com.amazon_backend.store.entity.Store;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import com.amazon_backend.wallet.entity.VendorWallet;
import com.amazon_backend.wallet.repository.VendorLedgerRepository;
import com.amazon_backend.wallet.repository.VendorWalletRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
// Releases pending earnings and records ledger entries


import com.amazon_backend.order.entity.AllocationStatus;
import com.amazon_backend.order.entity.Order;
import com.amazon_backend.order.entity.OrderVendorAllocation;
import com.amazon_backend.store.entity.Store;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import com.amazon_backend.wallet.entity.VendorWallet;
import com.amazon_backend.wallet.repository.VendorLedgerRepository;
import com.amazon_backend.wallet.repository.VendorWalletRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;

@Service
public class VendorWalletService {

    private final VendorWalletRepository walletRepository;
    private final VendorLedgerRepository ledgerRepository;
    private final EntityManager entityManager;

    public VendorWalletService(
            VendorWalletRepository walletRepository,
            VendorLedgerRepository ledgerRepository,
            EntityManager entityManager
    ) {
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.entityManager = entityManager;
    }

    /*
     * Record vendor earnings after successful payment.
     *
     * Earnings remain pending until delivery is confirmed.
     */
    @Transactional
    public void recordPendingEarnings(Order order) {

        for (OrderVendorAllocation allocation
                : order.getVendorAllocations().stream()
                .sorted(Comparator.comparing(
                        a -> a.getStore().getId()
                ))
                .toList()) {

            if (allocation.getStatus()
                    != AllocationStatus.AWAITING_DELIVERY) {
                continue;
            }

            Long storeId = allocation.getStore().getId();

            BigDecimal amount = allocation.getVendorPayable();

            validateAmount(allocation, amount);

            String idempotencyKey =
                    "ALLOCATION-" + allocation.getId()
                            + "-PENDING-CREDIT";

            /*
             * Lock the store to serialize wallet creation
             * and updates for simultaneous orders.
             */
            Store store = entityManager.find(
                    Store.class,
                    storeId,
                    LockModeType.PESSIMISTIC_WRITE
            );

            if (store == null) {
                throw new IllegalStateException(
                        "Store not found: " + storeId
                );
            }

            /*
             * Verify an existing credit instead of blindly
             * skipping it.
             */
            var existingCredit = ledgerRepository
                    .findByIdempotencyKey(idempotencyKey);

            if (existingCredit.isPresent()) {

                validateLedgerEntry(
                        existingCredit.get(),
                        allocation,
                        LedgerEntryType.PENDING_CREDIT,
                        storeId,
                        amount
                );

                continue;
            }

            VendorWallet wallet = walletRepository
                    .findByStoreIdForUpdate(storeId)
                    .orElse(null);

            /*
             * Create wallet if this is the store's first sale.
             */
            if (wallet == null) {

                wallet = new VendorWallet();

                wallet.setStore(store);

                wallet.setCurrencyCode(
                        allocation.getCurrencyCode()
                );

                wallet.setPendingBalance(BigDecimal.ZERO);
                wallet.setAvailableBalance(BigDecimal.ZERO);

                wallet = walletRepository.saveAndFlush(wallet);
            }

            validateWalletCurrency(wallet, allocation);

            /*
             * Credit pending balance only.
             */
            BigDecimal newPendingBalance =
                    wallet.getPendingBalance().add(amount);

            wallet.setPendingBalance(newPendingBalance);

            walletRepository.save(wallet);

            /*
             * Record immutable financial history.
             */
            VendorLedgerEntry entry = new VendorLedgerEntry();

            entry.setWallet(wallet);
            entry.setAllocation(allocation);

            entry.setEntryType(
                    LedgerEntryType.PENDING_CREDIT
            );

            entry.setAmount(amount);

            entry.setPendingBalanceAfter(
                    newPendingBalance
            );

            entry.setAvailableBalanceAfter(
                    wallet.getAvailableBalance()
            );

            entry.setCurrencyCode(
                    allocation.getCurrencyCode()
            );

            entry.setIdempotencyKey(idempotencyKey);

            entry.setDescription(
                    "Pending vendor earnings for order "
                            + order.getId()
            );

            ledgerRepository.save(entry);
        }
    }

    /*
     * Release pending vendor earnings after the customer
     * confirms delivery of the complete order.
     */
    @Transactional
    public void releasePendingEarnings(Order order) {

        for (OrderVendorAllocation allocation
                : order.getVendorAllocations().stream()
                .sorted(Comparator.comparing(
                        a -> a.getStore().getId()
                ))
                .toList()) {

            Long storeId = allocation.getStore().getId();

            BigDecimal amount = allocation.getVendorPayable();

            validateAmount(allocation, amount);

            String creditKey =
                    "ALLOCATION-" + allocation.getId()
                            + "-PENDING-CREDIT";

            String releaseKey =
                    "ALLOCATION-" + allocation.getId()
                            + "-PENDING-RELEASE";

            /*
             * Check whether this allocation has already
             * been released.
             */
            var existingRelease = ledgerRepository
                    .findByIdempotencyKey(releaseKey);

            if (existingRelease.isPresent()) {

                validateLedgerEntry(
                        existingRelease.get(),
                        allocation,
                        LedgerEntryType.PENDING_RELEASE,
                        storeId,
                        amount
                );

                allocation.setStatus(AllocationStatus.DELIVERED);

                continue;
            }

            /*
             * Only shipped allocations can be released.
             */
            if (allocation.getStatus()
                    != AllocationStatus.SHIPPED) {

                throw new IllegalStateException(
                        "Allocation has not been shipped: "
                                + allocation.getId()
                );
            }

            /*
             * The original pending credit must exist.
             * We must never release money that was not
             * previously recorded as pending earnings.
             */
            VendorLedgerEntry pendingCredit = ledgerRepository
                    .findByIdempotencyKey(creditKey)
                    .orElseThrow(() -> new IllegalStateException(
                            "Pending credit ledger entry not found "
                                    + "for allocation "
                                    + allocation.getId()
                    ));

            validateLedgerEntry(
                    pendingCredit,
                    allocation,
                    LedgerEntryType.PENDING_CREDIT,
                    storeId,
                    amount
            );

            /*
             * Lock the vendor wallet before changing balances.
             */
            VendorWallet wallet = walletRepository
                    .findByStoreIdForUpdate(storeId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Vendor wallet not found for store "
                                    + storeId
                    ));

            validateWalletCurrency(wallet, allocation);

            BigDecimal currentPending =
                    wallet.getPendingBalance();

            if (currentPending.compareTo(amount) < 0) {

                throw new IllegalStateException(
                        "Insufficient pending balance for allocation "
                                + allocation.getId()
                );
            }

            /*
             * Move earnings from pending to available.
             */
            BigDecimal newPending =
                    currentPending.subtract(amount);

            BigDecimal newAvailable =
                    wallet.getAvailableBalance().add(amount);

            wallet.setPendingBalance(newPending);
            wallet.setAvailableBalance(newAvailable);

            walletRepository.save(wallet);

            /*
             * Record the release in the immutable ledger.
             */
            VendorLedgerEntry entry = new VendorLedgerEntry();

            entry.setWallet(wallet);
            entry.setAllocation(allocation);

            entry.setEntryType(
                    LedgerEntryType.PENDING_RELEASE
            );

            entry.setAmount(amount);

            entry.setPendingBalanceAfter(newPending);

            entry.setAvailableBalanceAfter(newAvailable);

            entry.setCurrencyCode(
                    allocation.getCurrencyCode()
            );

            entry.setIdempotencyKey(releaseKey);

            entry.setDescription(
                    "Vendor earnings released after delivery "
                            + "confirmation for order "
                            + order.getId()
            );

            ledgerRepository.save(entry);

            allocation.setStatus(AllocationStatus.DELIVERED);
        }
    }

    /*
     * Validate the amount associated with an allocation.
     */
    private void validateAmount(
            OrderVendorAllocation allocation,
            BigDecimal amount
    ) {

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalStateException(
                    "Invalid vendor payable for allocation "
                            + allocation.getId()
            );
        }
    }

    /*
     * Ensure a wallet cannot contain multiple currencies.
     */
    private void validateWalletCurrency(
            VendorWallet wallet,
            OrderVendorAllocation allocation
    ) {

        if (wallet.getCurrencyCode() == null
                || allocation.getCurrencyCode() == null
                || !wallet.getCurrencyCode().equalsIgnoreCase(
                allocation.getCurrencyCode()
        )) {

            throw new IllegalStateException(
                    "Wallet currency does not match allocation currency"
            );
        }
    }

    /*
     * Verify that a ledger entry genuinely belongs to
     * the expected allocation, store, amount and currency.
     */
    private void validateLedgerEntry(
            VendorLedgerEntry entry,
            OrderVendorAllocation allocation,
            LedgerEntryType expectedType,
            Long expectedStoreId,
            BigDecimal expectedAmount
    ) {

        if (entry.getAllocation() == null
                || !entry.getAllocation().getId()
                .equals(allocation.getId())) {

            throw new IllegalStateException(
                    "Ledger allocation mismatch for allocation "
                            + allocation.getId()
            );
        }

        if (entry.getWallet() == null
                || entry.getWallet().getStore() == null
                || !entry.getWallet().getStore().getId()
                .equals(expectedStoreId)) {

            throw new IllegalStateException(
                    "Ledger wallet does not belong to the expected store"
            );
        }

        if (entry.getEntryType() != expectedType) {

            throw new IllegalStateException(
                    "Unexpected ledger entry type for allocation "
                            + allocation.getId()
            );
        }

        if (entry.getAmount() == null
                || entry.getAmount().compareTo(expectedAmount) != 0) {

            throw new IllegalStateException(
                    "Ledger amount does not match allocation "
                            + allocation.getId()
            );
        }

        if (entry.getCurrencyCode() == null
                || !entry.getCurrencyCode().equalsIgnoreCase(
                allocation.getCurrencyCode()
        )) {

            throw new IllegalStateException(
                    "Ledger currency does not match allocation "
                            + allocation.getId()
            );
        }
    }
}