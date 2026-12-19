package com.amazon_backend.order.dto;
import com.amazon_backend.order.entity.OrderStatus;

public class OrderFulfillmentResponse {

    private Long orderId;

    private OrderStatus orderStatus;

    private String message;

    public OrderFulfillmentResponse() {
    }

    public OrderFulfillmentResponse(
            Long orderId,
            OrderStatus orderStatus,
            String message
    ) {
        this.orderId = orderId;
        this.orderStatus = orderStatus;
        this.message = message;
    }

    public Long getOrderId() {
        return orderId;
    }

    public void setOrderId(Long orderId) {
        this.orderId = orderId;
    }

    public OrderStatus getOrderStatus() {
        return orderStatus;
    }

    public void setOrderStatus(OrderStatus orderStatus) {
        this.orderStatus = orderStatus;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}

