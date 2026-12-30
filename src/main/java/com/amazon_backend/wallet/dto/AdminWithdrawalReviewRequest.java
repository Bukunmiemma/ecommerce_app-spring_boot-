package com.amazon_backend.wallet.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AdminWithdrawalReviewRequest {

    @NotBlank(message = "A rejection reason is required")
    @Size(max = 500, message = "Reason cannot exceed 500 characters")
    private String reason;

    public AdminWithdrawalReviewRequest() {
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
