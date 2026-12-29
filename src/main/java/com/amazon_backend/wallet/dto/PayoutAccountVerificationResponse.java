package com.amazon_backend.wallet.dto;

public class PayoutAccountVerificationResponse {

    private String bankCode;
    private String bankName;
    private String accountName;
    private String message;

    public PayoutAccountVerificationResponse(
            String bankCode,
            String bankName,
            String accountName,
            String message
    ) {
        this.bankCode = bankCode;
        this.bankName = bankName;
        this.accountName = accountName;
        this.message = message;
    }

    public String getBankCode() {
        return bankCode;
    }

    public String getBankName() {
        return bankName;
    }

    public String getAccountName() {
        return accountName;
    }

    public String getMessage() {
        return message;
    }
}