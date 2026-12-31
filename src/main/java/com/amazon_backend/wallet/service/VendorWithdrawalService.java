package com.amazon_backend.wallet.service;
import com.amazon_backend.store.entity.Store;
import com.amazon_backend.store.repositories.StoreRepository;
import com.amazon_backend.wallet.dto.WithdrawalRequest;
import com.amazon_backend.wallet.dto.WithdrawalResponse;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import com.amazon_backend.wallet.entity.PayoutBankAccount;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import com.amazon_backend.wallet.entity.VendorWallet;
import com.amazon_backend.wallet.entity.VendorWithdrawal;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import com.amazon_backend.wallet.repository.PayoutBankAccountRepository;
import com.amazon_backend.wallet.repository.VendorLedgerRepository;
import com.amazon_backend.wallet.repository.VendorWalletRepository;
import com.amazon_backend.wallet.repository.VendorWithdrawalRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;

@Service
public class VendorWithdrawalService {

    private final StoreRepository storeRepository;
    private final VendorWalletRepository walletRepository;
    private final VendorWithdrawalRepository withdrawalRepository;
    private final VendorLedgerRepository ledgerRepository;
    private final PayoutBankAccountRepository payoutAccountRepository;

    public VendorWithdrawalService(
            StoreRepository storeRepository,
            VendorWalletRepository walletRepository,
            VendorWithdrawalRepository withdrawalRepository,
            VendorLedgerRepository ledgerRepository,
            PayoutBankAccountRepository payoutAccountRepository
    ) {
        this.storeRepository = storeRepository;
        this.walletRepository = walletRepository;
        this.withdrawalRepository = withdrawalRepository;
        this.ledgerRepository = ledgerRepository;
        this.payoutAccountRepository = payoutAccountRepository;
    }

    /*
     * Vendor submits a withdrawal request.
     *
     * The requested amount is immediately reserved
     * by deducting it from the available wallet balance.
     */
    @Transactional
    public WithdrawalResponse requestWithdrawal(
            Long storeId,
            String email,
            WithdrawalRequest request,
            String idempotencyKey
    ) {

        validateIdempotencyKey(idempotencyKey);

        Store store = getOwnedStore(storeId, email);

        /*
         * A verified payout destination must exist
         * before the vendor can request withdrawal.
         */
        PayoutBankAccount payoutAccount = payoutAccountRepository
                .findByStoreIdForUpdate(storeId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Register a verified payout bank account first"
                        )
                );

        /*
         * Lock wallet to prevent concurrent withdrawals
         * from spending the same available balance.
         */
        VendorWallet wallet = walletRepository
                .findByStoreIdForUpdate(storeId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Vendor wallet not found"
                        )
                );

        /*
         * Idempotency check.
         *
         * Repeated requests with the same key must not
         * create multiple withdrawals.
         */
        var existingWithdrawal = withdrawalRepository
                .findByIdempotencyKey(idempotencyKey);

        if (existingWithdrawal.isPresent()) {

            VendorWithdrawal existing = existingWithdrawal.get();

            if (!existing.getWallet().getId().equals(wallet.getId())
                    || existing.getAmount().compareTo(
                    request.getAmount()
            ) != 0) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Idempotency key has already been used for another request"
                );
            }

            return toResponse(
                    existing,
                    "This withdrawal request has already been submitted"
            );
        }

        BigDecimal amount = request.getAmount();

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Withdrawal amount must be greater than zero"
            );
        }

        if (!"NGN".equalsIgnoreCase(wallet.getCurrencyCode())
                || !wallet.getCurrencyCode().equalsIgnoreCase(
                payoutAccount.getCurrencyCode()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wallet and payout account currencies do not match"
            );
        }

        BigDecimal availableBalance = wallet.getAvailableBalance();

        if (availableBalance == null
                || availableBalance.compareTo(amount) < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Insufficient available wallet balance"
            );
        }

        /*
         * Reserve the requested amount.
         */
        BigDecimal newAvailableBalance =
                availableBalance.subtract(amount);

        wallet.setAvailableBalance(newAvailableBalance);

        walletRepository.save(wallet);

        /*
         * Create withdrawal record.
         */
        VendorWithdrawal withdrawal = new VendorWithdrawal();

        withdrawal.setWallet(wallet);
        withdrawal.setAmount(amount);
        withdrawal.setCurrencyCode(wallet.getCurrencyCode());
        withdrawal.setStatus(WithdrawalStatus.PENDING);
        withdrawal.setIdempotencyKey(idempotencyKey);

        withdrawal = withdrawalRepository.saveAndFlush(withdrawal);

        /*
         * Record the wallet deduction in the immutable ledger.
         */
        VendorLedgerEntry ledgerEntry = new VendorLedgerEntry();

        ledgerEntry.setWallet(wallet);
        ledgerEntry.setWithdrawal(withdrawal);

        ledgerEntry.setEntryType(
                LedgerEntryType.WITHDRAWAL_DEBIT
        );

        ledgerEntry.setAmount(amount);

        ledgerEntry.setPendingBalanceAfter(
                wallet.getPendingBalance()
        );

        ledgerEntry.setAvailableBalanceAfter(
                newAvailableBalance
        );

        ledgerEntry.setCurrencyCode(
                wallet.getCurrencyCode()
        );

        ledgerEntry.setIdempotencyKey(
                "WITHDRAWAL-" + withdrawal.getId() + "-DEBIT"
        );

        ledgerEntry.setDescription(
                "Available balance reserved for vendor withdrawal "
                        + withdrawal.getId()
        );

        ledgerRepository.save(ledgerEntry);

        return toResponse(
                withdrawal,
                "Withdrawal request submitted successfully. "
                        + "Your funds are reserved pending admin review."
        );
    }

    /*
     * Retrieve withdrawal history for a particular store.
     */
    @Transactional(readOnly = true)
    public List<WithdrawalResponse> getWithdrawalHistory(
            Long storeId,
            String email
    ) {

        getOwnedStore(storeId, email);

        return withdrawalRepository
                .findByStoreIdAndOwnerEmail(storeId, email)
                .stream()
                .map(withdrawal -> toResponse(
                        withdrawal,
                        "Withdrawal request history"
                ))
                .toList();
    }

    private Store getOwnedStore(Long storeId, String email) {

        return storeRepository
                .findByIdAndOwnerEmail(storeId, email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "You do not own this store"
                        )
                );
    }

    private void validateIdempotencyKey(String key) {

        if (key == null
                || key.isBlank()
                || key.length() > 150) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid Idempotency-Key header is required"
            );
        }
    }

    private WithdrawalResponse toResponse(
            VendorWithdrawal withdrawal,
            String message
    ) {

        return new WithdrawalResponse(
                withdrawal.getId(),
                withdrawal.getWallet().getStore().getId(),
                withdrawal.getAmount(),
                withdrawal.getCurrencyCode(),
                withdrawal.getStatus(),
                message,
                withdrawal.getRequestedAt()
        );
    }
}
