package com.amazon_backend.wallet.service;
import com.amazon_backend.store.entity.Store;
import com.amazon_backend.store.repositories.StoreRepository;
import com.amazon_backend.wallet.dto.*;
import com.amazon_backend.wallet.entity.PayoutBankAccount;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import com.amazon_backend.wallet.repository.PayoutBankAccountRepository;
import com.amazon_backend.wallet.repository.VendorWithdrawalRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class VendorPayoutAccountService {

    private final StoreRepository storeRepository;
    private final PayoutBankAccountRepository payoutRepository;
    private final PaystackPayoutService paystackPayoutService;
    private final VendorWithdrawalRepository withdrawalRepository;

    public VendorPayoutAccountService(
            StoreRepository storeRepository,
            PayoutBankAccountRepository payoutRepository,
            PaystackPayoutService paystackPayoutService,
            VendorWithdrawalRepository withdrawalRepository
    ) {
        this.storeRepository = storeRepository;
        this.payoutRepository = payoutRepository;
        this.paystackPayoutService = paystackPayoutService;
        this.withdrawalRepository = withdrawalRepository;
    }

    public List<PayoutBankResponse> getBanks(
            Long storeId,
            String email
    ) {

        getOwnedStore(storeId, email);

        return paystackPayoutService.getNigerianBanks()
                .stream()
                .map(bank -> new PayoutBankResponse(
                        bank.name,
                        bank.code
                ))
                .toList();
    }

    public PayoutAccountVerificationResponse verifyAccount(
            Long storeId,
            String email,
            VerifyPayoutAccountRequest request
    ) {

        getOwnedStore(storeId, email);

        var bank = paystackPayoutService.getBankByCode(
                request.getBankCode()
        );

        String accountName =
                paystackPayoutService.resolveAccount(
                        request.getAccountNumber(),
                        request.getBankCode()
                );

        return new PayoutAccountVerificationResponse(
                bank.code,
                bank.name,
                accountName,
                "Bank account verified. Confirm the account name before saving."
        );
    }

    @Transactional
    public PayoutAccountResponse savePayoutAccount(
            Long storeId,
            String email,
            SavePayoutAccountRequest request
    ) {

        Store store = getOwnedStore(storeId, email);

        var bank = paystackPayoutService.getBankByCode(
                request.getBankCode()
        );

        /*
         * Resolve the account again on the backend.
         *
         * We do not trust an account name supplied by Flutter
         * without independently checking it with Paystack.
         */
        String verifiedAccountName =
                paystackPayoutService.resolveAccount(
                        request.getAccountNumber(),
                        request.getBankCode()
                );

        if (!normalize(verifiedAccountName).equals(
                normalize(request.getConfirmedAccountName())
        )) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Confirmed account name does not match the verified account name"
            );
        }

        /*
         * Create recipient only after successful verification
         * and vendor confirmation.
         */
        String recipientCode =
                paystackPayoutService.createTransferRecipient(
                        verifiedAccountName,
                        request.getAccountNumber(),
                        request.getBankCode()
                );

        PayoutBankAccount payoutAccount =
                payoutRepository.findByStoreIdForUpdate(storeId)
                        .orElse(null);

        if (payoutAccount != null) {

            boolean hasUnresolvedWithdrawals =
                    withdrawalRepository
                            .existsByWalletStoreIdAndStatusIn(
                                    storeId,
                                    List.of(
                                            WithdrawalStatus.PENDING,
                                            WithdrawalStatus.APPROVED,
                                            WithdrawalStatus.PROCESSING,
                                            WithdrawalStatus.FAILED
                                    )
                            );

            if (hasUnresolvedWithdrawals) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Your payout account cannot be changed while you have unresolved withdrawals"
                );
            }

        } else {
            payoutAccount = new PayoutBankAccount();
        }

        payoutAccount.setStore(store);
        payoutAccount.setBankCode(bank.code);
        payoutAccount.setBankName(bank.name);
        payoutAccount.setAccountName(verifiedAccountName);

        String accountNumber = request.getAccountNumber();

        payoutAccount.setAccountNumberLast4(
                accountNumber.substring(accountNumber.length() - 4)
        );

        payoutAccount.setRecipientCode(recipientCode);
        payoutAccount.setCurrencyCode("NGN");
        payoutAccount.setVerifiedAt(LocalDateTime.now());

        payoutAccount = payoutRepository.save(payoutAccount);

        return toResponse(payoutAccount);
    }

    public PayoutAccountResponse getPayoutAccount(
            Long storeId,
            String email
    ) {

        getOwnedStore(storeId, email);

        PayoutBankAccount account = payoutRepository
                .findByStoreId(storeId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "This store has not registered a payout account"
                        )
                );

        return toResponse(account);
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

    private String normalize(String value) {
        return value.trim().replaceAll("\\s+", " ")
                .toUpperCase();
    }

    private PayoutAccountResponse toResponse(
            PayoutBankAccount account
    ) {

        return new PayoutAccountResponse(
                account.getStore().getId(),
                account.getBankName(),
                account.getAccountName(),
                "******" + account.getAccountNumberLast4(),
                account.getCurrencyCode(),
                account.getVerifiedAt()
        );
    }
}