package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.VendorWallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface VendorWalletRepository
        extends JpaRepository<VendorWallet, Long> {

    Optional<VendorWallet> findByStoreId(Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT w FROM VendorWallet w
        WHERE w.store.id = :storeId
    """)
    Optional<VendorWallet> findByStoreIdForUpdate(
            @Param("storeId") Long storeId
    );
}
