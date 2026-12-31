package com.amazon_backend.wallet.dto;
import com.amazon_backend.wallet.entity.LedgerEntryType;
import com.amazon_backend.wallet.entity.WithdrawalStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class VendorLedgerEntryResponse {

    private Long transactionId;

    private LedgerEntryType entryType;

    private BigDecimal amount;

    private String currencyCode;

    private BigDecimal pendingBalanceAfter;

    private BigDecimal availableBalanceAfter;

    private String description;

    private LocalDateTime createdAt;

    private Long orderId;

    private Long allocationId;

    private Long withdrawalId;

    private WithdrawalStatus withdrawalStatus;

    private String payoutReference;

    public VendorLedgerEntryResponse(
            Long transactionId,
            LedgerEntryType entryType,
            BigDecimal amount,
            String currencyCode,
            BigDecimal pendingBalanceAfter,
            BigDecimal availableBalanceAfter,
            String description,
            LocalDateTime createdAt,
            Long orderId,
            Long allocationId,
            Long withdrawalId,
            WithdrawalStatus withdrawalStatus,
            String payoutReference
    ) {
        this.transactionId = transactionId;
        this.entryType = entryType;
        this.amount = amount;
        this.currencyCode = currencyCode;
        this.pendingBalanceAfter = pendingBalanceAfter;
        this.availableBalanceAfter = availableBalanceAfter;
        this.description = description;
        this.createdAt = createdAt;
        this.orderId = orderId;
        this.allocationId = allocationId;
        this.withdrawalId = withdrawalId;
        this.withdrawalStatus = withdrawalStatus;
        this.payoutReference = payoutReference;
    }

    public Long getTransactionId() {
        return transactionId;
    }

    public LedgerEntryType getEntryType() {
        return entryType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public BigDecimal getPendingBalanceAfter() {
        return pendingBalanceAfter;
    }

    public BigDecimal getAvailableBalanceAfter() {
        return availableBalanceAfter;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getAllocationId() {
        return allocationId;
    }

    public Long getWithdrawalId() {
        return withdrawalId;
    }

    public WithdrawalStatus getWithdrawalStatus() {
        return withdrawalStatus;
    }

    public String getPayoutReference() {
        return payoutReference;
    }
}
