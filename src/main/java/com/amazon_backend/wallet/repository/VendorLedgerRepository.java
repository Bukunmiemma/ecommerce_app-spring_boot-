package com.amazon_backend.wallet.repository;
import com.amazon_backend.wallet.entity.VendorLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;


public interface VendorLedgerRepository
        extends JpaRepository<VendorLedgerEntry, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<VendorLedgerEntry> findByIdempotencyKey(
            String idempotencyKey
    );

    List<VendorLedgerEntry>
    findByWalletIdOrderByCreatedAtDesc(Long walletId);

    /*
     * Paginated financial transaction history.
     */
    Page<VendorLedgerEntry>
    findByWalletIdOrderByCreatedAtDescIdDesc(
            Long walletId,
            Pageable pageable
    );

    /*
     * Calculate lifetime earnings recorded as pending credits.
     */
    @Query("""
        SELECT COALESCE(SUM(e.amount), 0)
        FROM VendorLedgerEntry e
        WHERE e.wallet.id = :walletId
        AND e.entryType = :entryType
    """)
    BigDecimal sumAmountByWalletAndEntryType(
            @Param("walletId") Long walletId,
            @Param("entryType") LedgerEntryType entryType
    );
}