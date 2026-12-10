package com.amazon_backend.order.service;
import com.amazon_backend.auth.entity.User;
import com.amazon_backend.auth.repository.UserRepository;
import com.amazon_backend.cart.entity.Cart;
import com.amazon_backend.cart.entity.CartItem;
import com.amazon_backend.cart.repository.CartItemRepository;
import com.amazon_backend.cart.repository.CartRepository;
import com.amazon_backend.order.dto.OrderItemResponse;
import com.amazon_backend.order.dto.OrderResponse;
import com.amazon_backend.order.entity.Order;
import com.amazon_backend.order.entity.OrderItem;
import com.amazon_backend.order.entity.OrderStatus;
import com.amazon_backend.order.entity.OrderVendorAllocation;
import com.amazon_backend.order.entity.PaymentStatus;
import com.amazon_backend.order.repositories.OrderItemRepository;
import com.amazon_backend.order.repositories.OrderRepository;
import com.amazon_backend.product.entity.Product;
import com.amazon_backend.product.exception.ForbiddenException;
import com.amazon_backend.product.repository.ProductRepository;
import com.amazon_backend.store.entity.Store;
import com.amazon_backend.store.entity.StoreStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderServiceImpl implements OrderService {

    private static final BigDecimal ONE_HUNDRED =
            new BigDecimal("100");

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartRepository cartRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CartItemRepository cartItemRepository;
    private final String currencyCode;

    public OrderServiceImpl(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            CartRepository cartRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            CartItemRepository cartItemRepository,
            @Value("${MARKETPLACE_CURRENCY:NGN}") String currencyCode) {

        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.cartRepository = cartRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.cartItemRepository = cartItemRepository;

        String normalizedCurrency = currencyCode.trim().toUpperCase();

        if (!normalizedCurrency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException(
                    "Marketplace currency must be a valid three-letter currency code"
            );
        }

        this.currencyCode = normalizedCurrency;
    }

    private OrderItemResponse mapToOrderItemResponse(OrderItem item) {

        OrderItemResponse response = new OrderItemResponse();

        response.setOrderItemId(item.getId());
        response.setProductId(item.getProduct().getId());
        response.setProductName(item.getProduct().getName());
        response.setQuantity(item.getQuantity());
        response.setPrice(item.getPrice());
        response.setSubtotal(item.getSubtotal());

        return response;
    }

    private OrderResponse mapToOrderResponse(Order order) {

        OrderResponse response = new OrderResponse();

        response.setOrderId(order.getId());
        response.setStatus(order.getStatus());
        response.setTotalAmount(order.getTotalAmount());
        response.setCreatedAt(order.getCreatedAt());

        List<OrderItemResponse> items = order.getItems()
                .stream()
                .map(this::mapToOrderItemResponse)
                .toList();

        response.setItems(items);

        return response;
    }

    @Override
    @Transactional
    public OrderResponse checkout(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        User lockedUser = userRepository.findByIdForUpdate(user.getId())
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!lockedUser.isEmailVerified()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "Please verify your email before placing an order"
            );
        }

        Cart cart = cartRepository.findByUserIdForUpdate(lockedUser.getId())
                .orElseThrow(() -> new RuntimeException("Cart not found"));

        if (cart.getItems().isEmpty()) {
            throw new IllegalArgumentException("Cart is empty");
        }

        Order order = new Order();

        LocalDateTime now = LocalDateTime.now();

        order.setUser(lockedUser);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.UNPAID);
        order.setCreatedAt(now);
        order.setPaymentExpiresAt(now.plusMinutes(15));
        order.setCurrencyCode(currencyCode);

        BigDecimal totalAmount = BigDecimal.ZERO;

        /*
         * Keep a separate subtotal for each store.
         * The store's commission rate is read during checkout
         * and saved as a historical snapshot in the allocation.
         */
        Map<Long, Store> storesById = new LinkedHashMap<>();
        Map<Long, BigDecimal> subtotalsByStore = new LinkedHashMap<>();

        List<CartItem> cartItems = cart.getItems()
                .stream()
                .sorted(Comparator.comparing(
                        item -> item.getProduct().getId()))
                .toList();

        for (CartItem cartItem : cartItems) {

            Integer quantity = cartItem.getQuantity();

            if (quantity == null || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Invalid quantity in cart"
                );
            }

            Product product = productRepository.findByIdForUpdate(
                            cartItem.getProduct().getId())
                    .orElseThrow(() ->
                            new RuntimeException("Product not found"));

            Store store = product.getStore();

            if (!product.isActive()
                    || store == null
                    || store.getStatus() != StoreStatus.ACTIVE) {

                throw new IllegalArgumentException(
                        "Product or its store is no longer available: "
                                + product.getName()
                );
            }

            if (product.getStockQuantity() == null
                    || product.getStockQuantity() < quantity) {

                throw new IllegalArgumentException(
                        "Insufficient stock for product: "
                                + product.getName()
                                + ". Available stock: "
                                + product.getStockQuantity()
                );
            }

            BigDecimal price = product.getPrice();

            if (price == null
                    || price.compareTo(BigDecimal.ZERO) <= 0) {

                throw new IllegalStateException(
                        "Invalid price configured for product: "
                                + product.getName()
                );
            }

            BigDecimal subtotal = price.multiply(
                    BigDecimal.valueOf(quantity)
            ).setScale(2, RoundingMode.HALF_UP);

            OrderItem orderItem = new OrderItem();

            orderItem.setOrder(order);
            orderItem.setProduct(product);
            orderItem.setQuantity(quantity);
            orderItem.setPrice(price);
            orderItem.setSubtotal(subtotal);

            order.getItems().add(orderItem);

            // Reserve the purchased stock.
            product.setStockQuantity(
                    product.getStockQuantity() - quantity
            );

            totalAmount = totalAmount.add(subtotal);

            Long storeId = store.getId();

            storesById.putIfAbsent(storeId, store);

            subtotalsByStore.merge(
                    storeId,
                    subtotal,
                    BigDecimal::add
            );
        }

        /*
         * Create one financial allocation per store.
         * Commission is calculated only on product subtotal.
         */
        for (Map.Entry<Long, BigDecimal> entry
                : subtotalsByStore.entrySet()) {

            Store store = storesById.get(entry.getKey());

            BigDecimal productSubtotal = entry.getValue()
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal commissionRate = store.getCommissionRate();

            if (commissionRate == null
                    || commissionRate.compareTo(BigDecimal.ZERO) < 0
                    || commissionRate.compareTo(ONE_HUNDRED) > 0) {

                throw new IllegalStateException(
                        "Invalid commission rate configured for store: "
                                + store.getName()
                );
            }

            BigDecimal commissionAmount = productSubtotal
                    .multiply(commissionRate)
                    .divide(
                            ONE_HUNDRED,
                            2,
                            RoundingMode.HALF_UP
                    );

            BigDecimal vendorPayable = productSubtotal
                    .subtract(commissionAmount)
                    .setScale(2, RoundingMode.HALF_UP);

            OrderVendorAllocation allocation =
                    new OrderVendorAllocation();

            allocation.setOrder(order);
            allocation.setStore(store);
            allocation.setProductSubtotal(productSubtotal);

            // Snapshot the commission rate at checkout.
            allocation.setCommissionRate(commissionRate);

            allocation.setCommissionAmount(commissionAmount);
            allocation.setVendorPayable(vendorPayable);
            allocation.setCurrencyCode(order.getCurrencyCode());

            order.getVendorAllocations().add(allocation);
        }

        order.setTotalAmount(
                totalAmount.setScale(2, RoundingMode.HALF_UP)
        );

        // Cascade saves order items and vendor allocations.
        Order savedOrder = orderRepository.save(order);

        // Clear purchased items from the cart.
        cart.getItems().clear();

        cartRepository.save(cart);

        return mapToOrderResponse(savedOrder);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse getOrderById(String email, Long orderId) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found"));

        if (!order.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException(
                    "You are not allowed to view this order"
            );
        }

        return mapToOrderResponse(order);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        List<Order> orders =
                orderRepository.findByUserOrderByCreatedAtDesc(user);

        return orders.stream()
                .map(this::mapToOrderResponse)
                .toList();
    }
}