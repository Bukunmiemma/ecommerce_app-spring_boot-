package com.amazon_backend.wallet.service;
import com.amazon_backend.auth.entity.Role;
import com.amazon_backend.auth.entity.User;
import com.amazon_backend.auth.repository.UserRepository;
import com.amazon_backend.wallet.dto.AdminWithdrawalPayoutRequest;
import com.amazon_backend.wallet.dto.AdminWithdrawalResponse;
import com.amazon_backend.wallet.dto.AdminWithdrawalReviewRequest;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import com.amazon_backend.wallet.entity.VendorWallet;
import com.amazon_backend.wallet.entity.VendorWithdrawal;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import com.amazon_backend.wallet.repository.VendorLedgerRepository;
import com.amazon_backend.wallet.repository.VendorWalletRepository;
import com.amazon_backend.wallet.repository.VendorWithdrawalRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AdminWithdrawalService {

    private final VendorWithdrawalRepository withdrawalRepository;
    private final VendorWalletRepository walletRepository;
    private final VendorLedgerRepository ledgerRepository;
    private final UserRepository userRepository;

    public AdminWithdrawalService(
            VendorWithdrawalRepository withdrawalRepository,
            VendorWalletRepository walletRepository,
            VendorLedgerRepository ledgerRepository,
            UserRepository userRepository
    ) {
        this.withdrawalRepository = withdrawalRepository;
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.userRepository = userRepository;
    }

    /*
     * Retrieve pending withdrawal requests.
     */
    @Transactional(readOnly = true)
    public List<AdminWithdrawalResponse> getPendingWithdrawals() {

        return withdrawalRepository
                .findByStatusOrderByRequestedAtAsc(
                        WithdrawalStatus.PENDING
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /*
     * Retrieve all withdrawal requests.
     */
    @Transactional(readOnly = true)
    public List<AdminWithdrawalResponse> getAllWithdrawals() {

        return withdrawalRepository
                .findAllByOrderByRequestedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /*
     * Approve a vendor withdrawal.
     *
     * Approval does not transfer money.
     * The amount remains reserved until payout processing.
     */
    @Transactional
    public AdminWithdrawalResponse approveWithdrawal(
            Long withdrawalId,
            String adminEmail
    ) {

        User admin = getAdmin(adminEmail);

        VendorWithdrawal withdrawal = withdrawalRepository
                .findByIdForUpdate(withdrawalId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Withdrawal request not found"
                        )
                );

        /*
         * Make repeated approval requests safe.
         */
        if (withdrawal.getStatus() == WithdrawalStatus.APPROVED) {
            return toResponse(withdrawal);
        }

        if (withdrawal.getStatus() != WithdrawalStatus.PENDING) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending withdrawals can be approved"
            );
        }

        withdrawal.setStatus(WithdrawalStatus.APPROVED);
        withdrawal.setReviewedBy(admin);
        withdrawal.setReviewedAt(LocalDateTime.now());
        withdrawal.setAdminNote("Withdrawal approved");

        withdrawalRepository.save(withdrawal);

        return toResponse(withdrawal);
    }

    /*
     * Reject a vendor withdrawal and restore reserved funds.
     */
    @Transactional
    public AdminWithdrawalResponse rejectWithdrawal(
            Long withdrawalId,
            String adminEmail,
            AdminWithdrawalReviewRequest request
    ) {

        User admin = getAdmin(adminEmail);

        VendorWithdrawal withdrawal = withdrawalRepository
                .findByIdForUpdate(withdrawalId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Withdrawal request not found"
                        )
                );

        /*
         * Repeated rejection must not refund the same
         * withdrawal more than once.
         */
        if (withdrawal.getStatus() == WithdrawalStatus.REJECTED) {
            return toResponse(withdrawal);
        }

        if (withdrawal.getStatus() != WithdrawalStatus.PENDING) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending withdrawals can be rejected"
            );
        }

        VendorWallet wallet = walletRepository
                .findByStoreIdForUpdate(
                        withdrawal.getWallet().getStore().getId()
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Vendor wallet not found"
                        )
                );

        /*
         * Validate withdrawal and wallet consistency.
         */
        if (!wallet.getId().equals(
                withdrawal.getWallet().getId()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Withdrawal wallet mismatch"
            );
        }

        if (!wallet.getCurrencyCode().equalsIgnoreCase(
                withdrawal.getCurrencyCode()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Withdrawal currency does not match wallet currency"
            );
        }

        /*
         * Ensure the reversal has not already been recorded.
         */
        String reversalKey =
                "WITHDRAWAL-" + withdrawal.getId() + "-REVERSAL";

        if (ledgerRepository.existsByIdempotencyKey(reversalKey)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Withdrawal reversal already exists"
            );
        }

        BigDecimal amount = withdrawal.getAmount();

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid withdrawal amount"
            );
        }

        /*
         * Restore the reserved money to available balance.
         */
        BigDecimal restoredAvailableBalance =
                wallet.getAvailableBalance().add(amount);

        wallet.setAvailableBalance(restoredAvailableBalance);

        walletRepository.save(wallet);

        /*
         * Record immutable financial reversal.
         */
        VendorLedgerEntry reversal = new VendorLedgerEntry();

        reversal.setWallet(wallet);
        reversal.setWithdrawal(withdrawal);

        reversal.setEntryType(
                LedgerEntryType.WITHDRAWAL_REVERSAL
        );

        reversal.setAmount(amount);

        reversal.setPendingBalanceAfter(
                wallet.getPendingBalance()
        );

        reversal.setAvailableBalanceAfter(
                restoredAvailableBalance
        );

        reversal.setCurrencyCode(
                wallet.getCurrencyCode()
        );

        reversal.setIdempotencyKey(reversalKey);

        reversal.setDescription(
                "Reserved withdrawal funds returned after rejection. "
                        + "Withdrawal ID: " + withdrawal.getId()
        );

        ledgerRepository.save(reversal);

        /*
         * Update withdrawal review information.
         */
        withdrawal.setStatus(WithdrawalStatus.REJECTED);
        withdrawal.setReviewedBy(admin);
        withdrawal.setReviewedAt(LocalDateTime.now());
        withdrawal.setAdminNote(request.getReason().trim());

        withdrawalRepository.save(withdrawal);

        return toResponse(withdrawal);
    }

    /*
     * Ensure the authenticated administrator exists
     * and has the ADMIN role.
     */
    private User getAdmin(String email) {

        User admin = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Administrator account not found"
                        )
                );

        if (admin.getRole() != Role.ADMIN) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator access required"
            );
        }

        return admin;
    }

    /*
     * Convert withdrawal entity to response DTO.
     */
    /*
     * Convert withdrawal entity to response DTO.
     */
    private AdminWithdrawalResponse toResponse(
            VendorWithdrawal withdrawal
    ) {

        Long storeId = withdrawal.getWallet()
                .getStore()
                .getId();

        String reviewedBy = withdrawal.getReviewedBy() != null
                ? withdrawal.getReviewedBy().getEmail()
                : null;

        String processedBy = withdrawal.getProcessedBy() != null
                ? withdrawal.getProcessedBy().getEmail()
                : null;

        return new AdminWithdrawalResponse(
                withdrawal.getId(),
                storeId,
                withdrawal.getAmount(),
                withdrawal.getCurrencyCode(),
                withdrawal.getStatus(),
                withdrawal.getAdminNote(),
                reviewedBy,
                withdrawal.getRequestedAt(),
                withdrawal.getReviewedAt(),
                withdrawal.getPayoutReference(),
                processedBy,
                withdrawal.getProcessedAt()
        );
    }
    /*
     * Confirm an already completed external bank payout.
     *
     * This method does not deduct wallet funds again.
     * Funds were already reserved when withdrawal was requested.
     */
    @Transactional
    public AdminWithdrawalResponse markWithdrawalAsPaid(
            Long withdrawalId,
            String adminEmail,
            AdminWithdrawalPayoutRequest request
    ) {

        User admin = getAdmin(adminEmail);

        VendorWithdrawal withdrawal = withdrawalRepository
                .findByIdForUpdate(withdrawalId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Withdrawal request not found"
                        )
                );

        String payoutReference =
                request.getPayoutReference().trim();

        /*
         * Make an identical retry safe.
         */
        if (withdrawal.getStatus() == WithdrawalStatus.PAID) {

            if (payoutReference.equals(
                    withdrawal.getPayoutReference()
            )) {
                return toResponse(withdrawal);
            }

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Withdrawal has already been paid using another payout reference"
            );
        }

        /*
         * Only approved withdrawals can be paid.
         */
        if (withdrawal.getStatus() != WithdrawalStatus.APPROVED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only approved withdrawals can be marked as paid"
            );
        }

        /*
         * Prevent reuse of payout references.
         */
        if (withdrawalRepository
                .existsByPayoutReferenceAndIdNot(
                        payoutReference,
                        withdrawalId
                )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This payout reference has already been used"
            );
        }

        /*
         * Record payout information.
         */
        withdrawal.setPayoutReference(payoutReference);

        withdrawal.setProcessedBy(admin);

        withdrawal.setProcessedAt(
                LocalDateTime.now()
        );

        withdrawal.setStatus(
                WithdrawalStatus.PAID
        );

        withdrawalRepository.save(withdrawal);

        return toResponse(withdrawal);
    }
}

//- Retrieving pending withdrawals.
//- Retrieving all withdrawals.
//- Approving requests.
//- Rejecting requests.
//- Reversing reserved funds.
//- Recording administrator details.
//- Preventing duplicate financial reversals.