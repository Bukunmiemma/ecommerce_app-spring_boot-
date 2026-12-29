package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.VendorWithdrawal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT w FROM VendorWithdrawal w
        WHERE w.id = :withdrawalId
    """)
    Optional<VendorWithdrawal> findByIdForUpdate(
            @Param("withdrawalId") Long withdrawalId
    );
}