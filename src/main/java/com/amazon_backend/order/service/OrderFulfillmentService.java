package com.amazon_backend.order.service;
import com.amazon_backend.auth.entity.User;
import com.amazon_backend.auth.repository.UserRepository;
import com.amazon_backend.order.dto.OrderFulfillmentResponse;
import com.amazon_backend.order.entity.AllocationStatus;
import com.amazon_backend.order.entity.Order;
import com.amazon_backend.order.entity.OrderStatus;
import com.amazon_backend.order.entity.PaymentStatus;
import com.amazon_backend.order.entity.OrderVendorAllocation;
import com.amazon_backend.order.repositories.OrderRepository;
import com.amazon_backend.store.repositories.StoreRepository;
import com.amazon_backend.wallet.service.VendorWalletService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

//	Handles shipment and delivery business logic
@Service
public class OrderFulfillmentService {

    private final OrderRepository orderRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final VendorWalletService vendorWalletService;

    public OrderFulfillmentService(
            OrderRepository orderRepository,
            StoreRepository storeRepository,
            UserRepository userRepository,
            VendorWalletService vendorWalletService
    ) {
        this.orderRepository = orderRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
        this.vendorWalletService = vendorWalletService;
    }

    /*
     * A store owner can mark only their own allocation
     * as shipped.
     */
    @Transactional
    public OrderFulfillmentResponse markAllocationAsShipped(
            String email,
            Long storeId,
            Long orderId
    ) {

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Order not found"
                ));

        if (order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only paid orders can be shipped"
            );
        }

        /*
         * Verify that the authenticated user owns this store.
         */
        storeRepository.findByIdAndOwnerEmail(storeId, email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "You do not own this store"
                ));

        OrderVendorAllocation allocation =
                order.getVendorAllocations()
                        .stream()
                        .filter(a -> a.getStore().getId()
                                .equals(storeId))
                        .findFirst()
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Store allocation not found for this order"
                                )
                        );

        /*
         * Repeated shipment requests are harmless.
         */
        if (allocation.getStatus() == AllocationStatus.SHIPPED
                || allocation.getStatus() == AllocationStatus.DELIVERED) {

            return new OrderFulfillmentResponse(
                    order.getId(),
                    order.getStatus(),
                    "This allocation has already been shipped"
            );
        }

        if (allocation.getStatus()
                != AllocationStatus.AWAITING_DELIVERY) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This allocation is not ready for shipment"
            );
        }

        allocation.setStatus(AllocationStatus.SHIPPED);

        /*
         * The overall order becomes PROCESSING while
         * at least one vendor is still preparing or shipping.
         */
        boolean allShipped = order.getVendorAllocations()
                .stream()
                .allMatch(a ->
                        a.getStatus() == AllocationStatus.SHIPPED
                                || a.getStatus() == AllocationStatus.DELIVERED
                );

        if (allShipped) {
            order.setStatus(OrderStatus.SHIPPED);
        } else {
            order.setStatus(OrderStatus.PROCESSING);
        }

        orderRepository.save(order);

        String message = allShipped
                ? "All vendors have shipped. The order is ready for delivery confirmation."
                : "Your store allocation has been marked as shipped.";

        return new OrderFulfillmentResponse(
                order.getId(),
                order.getStatus(),
                message
        );
    }

    /*
     * Only the customer who owns the order can confirm
     * delivery and release vendor earnings.
     */
    @Transactional
    public OrderFulfillmentResponse confirmDelivery(
            String email,
            Long orderId
    ) {

        User customer = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Customer account not found"
                ));

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Order not found"
                ));

        if (!order.getUser().getId().equals(customer.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not allowed to confirm this order"
            );
        }

        if (order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This order has not been paid"
            );
        }

        /*
         * Repeated customer confirmation is harmless.
         */
        if (order.getStatus() == OrderStatus.DELIVERED) {
            return new OrderFulfillmentResponse(
                    order.getId(),
                    order.getStatus(),
                    "Delivery has already been confirmed"
            );
        }

        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "All vendors must ship their allocations before delivery can be confirmed"
            );
        }

        if (order.getVendorAllocations().isEmpty()
                || order.getVendorAllocations()
                .stream()
                .anyMatch(a ->
                        a.getStatus() != AllocationStatus.SHIPPED
                )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Not all vendor allocations are ready for delivery confirmation"
            );
        }

        /*
         * Release all vendor earnings.
         *
         * Wallet updates, ledger entries, allocation updates
         * and order status change share this transaction.
         */
        vendorWalletService.releasePendingEarnings(order);

        order.setStatus(OrderStatus.DELIVERED);

        orderRepository.save(order);

        return new OrderFulfillmentResponse(
                order.getId(),
                order.getStatus(),
                "Delivery confirmed. Vendor earnings are now available in their wallets."
        );
    }
}
