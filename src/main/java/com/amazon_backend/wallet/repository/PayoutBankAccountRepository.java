package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.PayoutBankAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PayoutBankAccountRepository
        extends JpaRepository<PayoutBankAccount, Long> {

    Optional<PayoutBankAccount> findByStoreId(Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM PayoutBankAccount p
        WHERE p.store.id = :storeId
    """)
    Optional<PayoutBankAccount> findByStoreIdForUpdate(
            @Param("storeId") Long storeId
    );
}
