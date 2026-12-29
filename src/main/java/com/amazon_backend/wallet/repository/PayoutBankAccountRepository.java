
package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.PayoutBankAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PayoutBankAccountRepository
        extends JpaRepository<PayoutBankAccount, Long> {

    Optional<PayoutBankAccount> findByStoreId(Long storeId);
}
