package com.amazon_backend.wallet.dto;
import java.time.LocalDateTime;

public class PayoutAccountResponse {

    private Long storeId;
    private String bankName;
    private String accountName;
    private String maskedAccountNumber;
    private String currencyCode;
    private LocalDateTime verifiedAt;

    public PayoutAccountResponse(
            Long storeId,
            String bankName,
            String accountName,
            String maskedAccountNumber,
            String currencyCode,
            LocalDateTime verifiedAt
    ) {
        this.storeId = storeId;
        this.bankName = bankName;
        this.accountName = accountName;
        this.maskedAccountNumber = maskedAccountNumber;
        this.currencyCode = currencyCode;
        this.verifiedAt = verifiedAt;
    }

    public Long getStoreId() {
        return storeId;
    }

    public String getBankName() {
        return bankName;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getMaskedAccountNumber() {
        return maskedAccountNumber;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }
}