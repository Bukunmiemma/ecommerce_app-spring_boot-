package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface VendorLedgerRepository
        extends JpaRepository<VendorLedgerEntry, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<VendorLedgerEntry> findByIdempotencyKey(
            String idempotencyKey
    );

    List<VendorLedgerEntry>
    findByWalletIdOrderByCreatedAtDesc(Long walletId);
}
