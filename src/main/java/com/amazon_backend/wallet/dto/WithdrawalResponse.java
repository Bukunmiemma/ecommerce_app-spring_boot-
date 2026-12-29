package com.amazon_backend.wallet.dto;
import com.amazon_backend.wallet.entity.WithdrawalStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class WithdrawalResponse {

    private Long withdrawalId;
    private Long storeId;
    private BigDecimal amount;
    private String currencyCode;
    private WithdrawalStatus status;
    private String message;
    private LocalDateTime requestedAt;

    public WithdrawalResponse(
            Long withdrawalId,
            Long storeId,
            BigDecimal amount,
            String currencyCode,
            WithdrawalStatus status,
            String message,
            LocalDateTime requestedAt
    ) {
        this.withdrawalId = withdrawalId;
        this.storeId = storeId;
        this.amount = amount;
        this.currencyCode = currencyCode;
        this.status = status;
        this.message = message;
        this.requestedAt = requestedAt;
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

    public String getMessage() {
        return message;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }
}
