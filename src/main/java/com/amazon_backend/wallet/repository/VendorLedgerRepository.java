package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VendorLedgerRepository
        extends JpaRepository<VendorLedgerEntry, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<VendorLedgerEntry>
    findByWalletIdOrderByCreatedAtDesc(Long walletId);
}
