package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.VendorWithdrawal;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface VendorWithdrawalRepository
        extends JpaRepository<VendorWithdrawal, Long> {

    Optional<VendorWithdrawal> findByIdempotencyKey(
            String idempotencyKey
    );

    List<VendorWithdrawal>
    findByWalletStoreOwnerEmailOrderByRequestedAtDesc(
            String email
    );

    List<VendorWithdrawal>
    findByStatusOrderByRequestedAtAsc(
            WithdrawalStatus status
    );

    Optional<VendorWithdrawal>
    findByIdAndWalletStoreOwnerEmail(
            Long withdrawalId,
            String email
    );

    @Query("""
        SELECT w
        FROM VendorWithdrawal w
        WHERE w.wallet.store.id = :storeId
        AND w.wallet.store.owner.email = :email
        ORDER BY w.requestedAt DESC
    """)
    List<VendorWithdrawal> findByStoreIdAndOwnerEmail(
            @Param("storeId") Long storeId,
            @Param("email") String email
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT w FROM VendorWithdrawal w
        WHERE w.id = :withdrawalId
    """)
    Optional<VendorWithdrawal> findByIdForUpdate(
            @Param("withdrawalId") Long withdrawalId
    );

    boolean existsByPayoutReferenceAndIdNot(
            String payoutReference,
            Long withdrawalId
    );

    List<VendorWithdrawal> findAllByOrderByRequestedAtDesc();

    /*
     * Total amount successfully paid to the vendor.
     */
    @Query("""
        SELECT COALESCE(SUM(w.amount), 0)
        FROM VendorWithdrawal w
        WHERE w.wallet.id = :walletId
        AND w.status = :status
    """)
    BigDecimal sumAmountByWalletAndStatus(
            @Param("walletId") Long walletId,
            @Param("status") WithdrawalStatus status
    );

    /*
     * Funds still reserved for withdrawals.
     *
     * REJECTED withdrawals have been reversed.
     * PAID withdrawals have already been paid.
     * Other statuses remain reserved.
     */
    @Query("""
        SELECT COALESCE(SUM(w.amount), 0)
        FROM VendorWithdrawal w
        WHERE w.wallet.id = :walletId
        AND w.status NOT IN :excludedStatuses
    """)
    BigDecimal sumReservedWithdrawals(
            @Param("walletId") Long walletId,
            @Param("excludedStatuses")
            List<WithdrawalStatus> excludedStatuses
    );

    boolean existsByWalletStoreIdAndStatusIn(
            Long storeId,
            List<WithdrawalStatus> statuses
    );
}