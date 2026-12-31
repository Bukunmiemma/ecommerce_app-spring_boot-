package com.amazon_backend.wallet.dto;
import java.math.BigDecimal;

public class VendorWalletSummaryResponse {

    private Long storeId;
    private Long walletId;
    private String currencyCode;
    private BigDecimal totalEarnings;
    private BigDecimal pendingBalance;
    private BigDecimal availableBalance;
    private BigDecimal totalWithdrawn;
    private BigDecimal reservedWithdrawals;

    public VendorWalletSummaryResponse(
            Long storeId,
            Long walletId,
            String currencyCode,
            BigDecimal totalEarnings,
            BigDecimal pendingBalance,
            BigDecimal availableBalance,
            BigDecimal totalWithdrawn,
            BigDecimal reservedWithdrawals
    ) {
        this.storeId = storeId;
        this.walletId = walletId;
        this.currencyCode = currencyCode;
        this.totalEarnings = totalEarnings;
        this.pendingBalance = pendingBalance;
        this.availableBalance = availableBalance;
        this.totalWithdrawn = totalWithdrawn;
        this.reservedWithdrawals = reservedWithdrawals;
    }

    public Long getStoreId() {
        return storeId;
    }

    public Long getWalletId() {
        return walletId;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public BigDecimal getTotalEarnings() {
        return totalEarnings;
    }

    public BigDecimal getPendingBalance() {
        return pendingBalance;
    }

    public BigDecimal getAvailableBalance() {
        return availableBalance;
    }

    public BigDecimal getTotalWithdrawn() {
        return totalWithdrawn;
    }

    public BigDecimal getReservedWithdrawals() {
        return reservedWithdrawals;
    }
}