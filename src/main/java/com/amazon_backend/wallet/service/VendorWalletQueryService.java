package com.amazon_backend.wallet.service;
import com.amazon_backend.store.repositories.StoreRepository;
import com.amazon_backend.wallet.dto.VendorLedgerEntryResponse;
import com.amazon_backend.wallet.dto.VendorWalletSummaryResponse;
import com.amazon_backend.wallet.dto.VendorWalletTransactionPageResponse;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import com.amazon_backend.wallet.entity.VendorWallet;
import com.amazon_backend.wallet.entity.VendorWithdrawal;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import com.amazon_backend.wallet.repository.VendorLedgerRepository;
import com.amazon_backend.wallet.repository.VendorWalletRepository;
import com.amazon_backend.wallet.repository.VendorWithdrawalRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;


//This is the main financial reporting service.
//It does not modify wallet balances.

@Service
public class VendorWalletQueryService {

    private static final BigDecimal ZERO =
            BigDecimal.ZERO.setScale(2);

    private final StoreRepository storeRepository;

    private final VendorWalletRepository walletRepository;

    private final VendorLedgerRepository ledgerRepository;

    private final VendorWithdrawalRepository withdrawalRepository;

    public VendorWalletQueryService(
            StoreRepository storeRepository,
            VendorWalletRepository walletRepository,
            VendorLedgerRepository ledgerRepository,
            VendorWithdrawalRepository withdrawalRepository
    ) {
        this.storeRepository = storeRepository;
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.withdrawalRepository = withdrawalRepository;
    }

    /*
     * Retrieve the financial summary of a vendor's store.
     */
    @Transactional(readOnly = true)
    public VendorWalletSummaryResponse getWalletSummary(
            Long storeId,
            String email
    ) {

        verifyStoreOwnership(storeId, email);

        VendorWallet wallet = walletRepository
                .findByStoreId(storeId)
                .orElse(null);

        /*
         * A newly created store may not have received
         * its first sale yet.
         */
        if (wallet == null) {

            return new VendorWalletSummaryResponse(
                    storeId,
                    null,
                    "NGN",
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO
            );
        }

        Long walletId = wallet.getId();

        BigDecimal totalEarnings =
                ledgerRepository.sumAmountByWalletAndEntryType(
                        walletId,
                        LedgerEntryType.PENDING_CREDIT
                );

        BigDecimal totalWithdrawn =
                withdrawalRepository.sumAmountByWalletAndStatus(
                        walletId,
                        WithdrawalStatus.PAID
                );

        BigDecimal reservedWithdrawals =
                withdrawalRepository.sumReservedWithdrawals(
                        walletId,
                        List.of(
                                WithdrawalStatus.PAID,
                                WithdrawalStatus.REJECTED
                        )
                );

        return new VendorWalletSummaryResponse(
                storeId,
                walletId,
                wallet.getCurrencyCode(),
                totalEarnings,
                wallet.getPendingBalance(),
                wallet.getAvailableBalance(),
                totalWithdrawn,
                reservedWithdrawals
        );
    }

    /*
     * Retrieve paginated vendor transaction history.
     */
    @Transactional(readOnly = true)
    public VendorWalletTransactionPageResponse getTransactions(
            Long storeId,
            String email,
            int page,
            int size
    ) {

        verifyStoreOwnership(storeId, email);

        if (page < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page number cannot be negative"
            );
        }

        if (size < 1 || size > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and 100"
            );
        }

        VendorWallet wallet = walletRepository
                .findByStoreId(storeId)
                .orElse(null);

        /*
         * Return an empty page for a store without a wallet.
         */
        if (wallet == null) {

            return new VendorWalletTransactionPageResponse(
                    List.of(),
                    page,
                    size,
                    0,
                    0,
                    true,
                    true
            );
        }

        Pageable pageable = PageRequest.of(page, size);

        Page<VendorLedgerEntry> ledgerPage =
                ledgerRepository
                        .findByWalletIdOrderByCreatedAtDescIdDesc(
                                wallet.getId(),
                                pageable
                        );

        List<VendorLedgerEntryResponse> transactions =
                ledgerPage.getContent()
                        .stream()
                        .map(this::toResponse)
                        .toList();

        return new VendorWalletTransactionPageResponse(
                transactions,
                ledgerPage.getNumber(),
                ledgerPage.getSize(),
                ledgerPage.getTotalElements(),
                ledgerPage.getTotalPages(),
                ledgerPage.isFirst(),
                ledgerPage.isLast()
        );
    }

    /*
     * Verify that the authenticated user owns this store.
     */
    private void verifyStoreOwnership(
            Long storeId,
            String email
    ) {

        storeRepository
                .findByIdAndOwnerEmail(storeId, email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "You do not own this store"
                        )
                );
    }

    /*
     * Convert ledger entity to a safe response DTO.
     */
    private VendorLedgerEntryResponse toResponse(
            VendorLedgerEntry entry
    ) {

        Long orderId = null;
        Long allocationId = null;

        if (entry.getAllocation() != null) {

            allocationId = entry.getAllocation().getId();

            if (entry.getAllocation().getOrder() != null) {
                orderId = entry.getAllocation()
                        .getOrder()
                        .getId();
            }
        }

        VendorWithdrawal withdrawal = entry.getWithdrawal();

        Long withdrawalId = null;
        WithdrawalStatus withdrawalStatus = null;
        String payoutReference = null;

        if (withdrawal != null) {

            withdrawalId = withdrawal.getId();

            withdrawalStatus = withdrawal.getStatus();

            payoutReference = withdrawal.getPayoutReference();
        }

        return new VendorLedgerEntryResponse(
                entry.getId(),
                entry.getEntryType(),
                entry.getAmount(),
                entry.getCurrencyCode(),
                entry.getPendingBalanceAfter(),
                entry.getAvailableBalanceAfter(),
                entry.getDescription(),
                entry.getCreatedAt(),
                orderId,
                allocationId,
                withdrawalId,
                withdrawalStatus,
                payoutReference
        );
    }
}