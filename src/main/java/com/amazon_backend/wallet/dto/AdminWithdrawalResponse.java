package com.amazon_backend.wallet.dto;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;


public class AdminWithdrawalResponse {

    private Long withdrawalId;
    private Long storeId;
    private BigDecimal amount;
    private String currencyCode;
    private WithdrawalStatus status;
    private String adminNote;
    private String reviewedBy;
    private LocalDateTime requestedAt;
    private LocalDateTime reviewedAt;

    public AdminWithdrawalResponse(
            Long withdrawalId,
            Long storeId,
            BigDecimal amount,
            String currencyCode,
            WithdrawalStatus status,
            String adminNote,
            String reviewedBy,
            LocalDateTime requestedAt,
            LocalDateTime reviewedAt
    ) {
        this.withdrawalId = withdrawalId;
        this.storeId = storeId;
        this.amount = amount;
        this.currencyCode = currencyCode;
        this.status = status;
        this.adminNote = adminNote;
        this.reviewedBy = reviewedBy;
        this.requestedAt = requestedAt;
        this.reviewedAt = reviewedAt;
    }

    public Long getWithdrawalId() {
        return withdrawalId;
    }

    public Long getStoreId() {
        return storeId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public WithdrawalStatus getStatus() {
        return status;
    }

    public String getAdminNote() {
        return adminNote;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }
}