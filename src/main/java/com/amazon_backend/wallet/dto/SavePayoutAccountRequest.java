package com.amazon_backend.wallet.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class SavePayoutAccountRequest {

    @NotBlank(message = "Bank code is required")
    private String bankCode;

    @NotBlank(message = "Account number is required")
    @Pattern(
            regexp = "^[0-9]{10}$",
            message = "Account number must contain 10 digits"
    )
    private String accountNumber;

    @NotBlank(message = "Account name confirmation is required")
    private String confirmedAccountName;

    public String getBankCode() {
        return bankCode;
    }

    public void setBankCode(String bankCode) {
        this.bankCode = bankCode;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber;
    }

    public String getConfirmedAccountName() {
        return confirmedAccountName;
    }

    public void setConfirmedAccountName(String confirmedAccountName) {
        this.confirmedAccountName = confirmedAccountName;
    }
}