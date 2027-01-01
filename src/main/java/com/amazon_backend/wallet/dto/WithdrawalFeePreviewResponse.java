package com.amazon_backend.wallet.dto;
import java.math.BigDecimal;

public class WithdrawalFeePreviewResponse {

    private final BigDecimal requestedAmount;
    private final BigDecimal transferAmount;
    private final BigDecimal transferFee;
    private final BigDecimal governmentStampDuty;
    private final BigDecimal totalCharges;
    private final BigDecimal totalWalletDebit;
    private final BigDecimal remainingAmount;
    private final String currencyCode;

    public WithdrawalFeePreviewResponse(
            BigDecimal requestedAmount,
            BigDecimal transferAmount,
            BigDecimal transferFee,
            BigDecimal governmentStampDuty,
            BigDecimal totalCharges,
            BigDecimal totalWalletDebit,
            BigDecimal remainingAmount,
            String currencyCode
    ) {
        this.requestedAmount = requestedAmount;
        this.transferAmount = transferAmount;
        this.transferFee = transferFee;
        this.governmentStampDuty = governmentStampDuty;
        this.totalCharges = totalCharges;
        this.totalWalletDebit = totalWalletDebit;
        this.remainingAmount = remainingAmount;
        this.currencyCode = currencyCode;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public BigDecimal getTransferAmount() {
        return transferAmount;
    }

    public BigDecimal getTransferFee() {
        return transferFee;
    }

    public BigDecimal getGovernmentStampDuty() {
        return governmentStampDuty;
    }

    public BigDecimal getTotalCharges() {
        return totalCharges;
    }

    public BigDecimal getTotalWalletDebit() {
        return totalWalletDebit;
    }

    public BigDecimal getRemainingAmount() {
        return remainingAmount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }
}