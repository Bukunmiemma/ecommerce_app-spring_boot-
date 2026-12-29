package com.amazon_backend.wallet.entity;
import com.amazon_backend.order.entity.OrderVendorAllocation;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "vendor_ledger_entries",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_vendor_ledger_idempotency",
                        columnNames = "idempotency_key"
                )
        },
        indexes = {
                @Index(
                        name = "idx_vendor_ledger_wallet_created",
                        columnList = "wallet_id, created_at"
                )
        }
)
public class VendorLedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wallet_id", nullable = false)
    private VendorWallet wallet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "allocation_id")
    private OrderVendorAllocation allocation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private LedgerEntryType entryType;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal pendingBalanceAfter;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal availableBalanceAfter;

    @Column(nullable = false, length = 3)
    private String currencyCode;

    @Column(nullable = false, unique = true, length = 150)
    private String idempotencyKey;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "withdrawal_id")
    private VendorWithdrawal withdrawal;

    @PrePersist
    public void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
    //This makes ledger records append-only through JPA.
    @PreUpdate
    public void preventUpdate() {
        throw new IllegalStateException(
                "Financial ledger entries cannot be modified"
        );
    }

    @PreRemove
    public void preventDelete() {
        throw new IllegalStateException(
                "Financial ledger entries cannot be deleted"
        );
    }

    public Long getId() { return id; }

    public VendorWallet getWallet() { return wallet; }
    public void setWallet(VendorWallet wallet) { this.wallet = wallet; }

    public OrderVendorAllocation getAllocation() { return allocation; }
    public void setAllocation(OrderVendorAllocation allocation) {
        this.allocation = allocation;
    }

    public LedgerEntryType getEntryType() { return entryType; }
    public void setEntryType(LedgerEntryType entryType) {
        this.entryType = entryType;
    }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public BigDecimal getPendingBalanceAfter() {
        return pendingBalanceAfter;
    }
    public void setPendingBalanceAfter(BigDecimal value) {
        this.pendingBalanceAfter = value;
    }

    public BigDecimal getAvailableBalanceAfter() {
        return availableBalanceAfter;
    }
    public void setAvailableBalanceAfter(BigDecimal value) {
        this.availableBalanceAfter = value;
    }

    public String getCurrencyCode() { return currencyCode; }
    public void setCurrencyCode(String currencyCode) {
        this.currencyCode = currencyCode;
    }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getDescription() { return description; }
    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public VendorWithdrawal getWithdrawal() {
        return withdrawal;
    }

    public void setWithdrawal(VendorWithdrawal withdrawal) {
        this.withdrawal = withdrawal;
    }
}

