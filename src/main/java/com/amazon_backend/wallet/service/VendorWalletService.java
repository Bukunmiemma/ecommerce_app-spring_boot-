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
     *
     * This method must execute inside the payment confirmation
     * database transaction.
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

            /*
             * Lock the store first.
             * This serializes wallet creation and updates
             * for simultaneous orders belonging to one store.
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

            String idempotencyKey =
                    "ALLOCATION-" + allocation.getId()
                            + "-PENDING-CREDIT";

            /*
             * Prevent duplicate ledger credits.
             */
            if (ledgerRepository.existsByIdempotencyKey(
                    idempotencyKey)) {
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

            /*
             * Prevent mixing currencies in one wallet.
             */
            if (!wallet.getCurrencyCode().equalsIgnoreCase(
                    allocation.getCurrencyCode())) {

                throw new IllegalStateException(
                        "Wallet currency does not match allocation currency"
                );
            }

            BigDecimal amount = allocation.getVendorPayable();

            if (amount == null
                    || amount.compareTo(BigDecimal.ZERO) <= 0) {

                throw new IllegalStateException(
                        "Invalid vendor payable for allocation "
                                + allocation.getId()
                );
            }

            /*
             * Credit pending balance only.
             * Available balance remains unchanged.
             */
            BigDecimal newPendingBalance =
                    wallet.getPendingBalance().add(amount);

            wallet.setPendingBalance(newPendingBalance);

            walletRepository.save(wallet);

            /*
             * Create immutable financial history.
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
     *
     * This method joins the delivery confirmation transaction.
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

            String idempotencyKey =
                    "ALLOCATION-" + allocation.getId()
                            + "-PENDING-RELEASE";

            /*
             * A previous successful release must never
             * be credited or debited a second time.
             */
            if (ledgerRepository.existsByIdempotencyKey(
                    idempotencyKey)) {

                allocation.setStatus(AllocationStatus.DELIVERED);
                continue;
            }

            if (allocation.getStatus()
                    != AllocationStatus.SHIPPED) {

                throw new IllegalStateException(
                        "Allocation has not been shipped: "
                                + allocation.getId()
                );
            }

            /*
             * Lock the vendor wallet before changing balances.
             */
            VendorWallet wallet = walletRepository
                    .findByStoreIdForUpdate(storeId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Vendor wallet not found for store "
                                    + storeId
                    ));

            if (!wallet.getCurrencyCode().equalsIgnoreCase(
                    allocation.getCurrencyCode())) {

                throw new IllegalStateException(
                        "Wallet currency does not match allocation currency"
                );
            }

            BigDecimal amount = allocation.getVendorPayable();

            if (amount == null
                    || amount.compareTo(BigDecimal.ZERO) <= 0) {

                throw new IllegalStateException(
                        "Invalid vendor payable for allocation "
                                + allocation.getId()
                );
            }

            BigDecimal currentPending =
                    wallet.getPendingBalance();

            if (currentPending.compareTo(amount) < 0) {

                throw new IllegalStateException(
                        "Insufficient pending balance for allocation "
                                + allocation.getId()
                );
            }

            /*
             * Move money from pending to available.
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

            entry.setIdempotencyKey(idempotencyKey);

            entry.setDescription(
                    "Vendor earnings released after delivery confirmation "
                            + "for order "
                            + order.getId()
            );

            ledgerRepository.save(entry);

            /*
             * Mark this vendor allocation as delivered.
             */
            allocation.setStatus(AllocationStatus.DELIVERED);
        }
    }

}
