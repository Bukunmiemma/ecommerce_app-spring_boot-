package com.amazon_backend.order.entity;

public enum AllocationStatus {
    PENDING_PAYMENT,
    AWAITING_DELIVERY,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    REFUND_PENDING,
    REFUNDED
}
