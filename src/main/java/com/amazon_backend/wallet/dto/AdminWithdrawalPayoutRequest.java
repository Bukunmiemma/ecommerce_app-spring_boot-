package com.amazon_backend.wallet.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


public class AdminWithdrawalPayoutRequest {

    @NotBlank(message = "Payout reference is required")
    @Size(
            max = 150,
            message = "Payout reference cannot exceed 150 characters"
    )
    private String payoutReference;

    public AdminWithdrawalPayoutRequest() {
    }

    public String getPayoutReference() {
        return payoutReference;
    }

    public void setPayoutReference(String payoutReference) {
        this.payoutReference = payoutReference;
    }
}