package com.amazon_backend.payment.service;

import com.amazon_backend.auth.entity.User;
import com.amazon_backend.auth.repository.UserRepository;

import com.amazon_backend.order.entity.AllocationStatus;
import com.amazon_backend.order.entity.Order;
import com.amazon_backend.order.entity.OrderStatus;
import com.amazon_backend.order.repositories.OrderRepository;
import com.amazon_backend.order.service.OrderInventoryService;

import com.amazon_backend.payment.dto.PaymentPreparationResult;
import com.amazon_backend.payment.entity.Payment;
import com.amazon_backend.payment.entity.PaymentStatus;
import com.amazon_backend.payment.repository.PaymentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import com.amazon_backend.wallet.service.VendorWalletService;

@Service
public class PaymentPreparationService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final OrderInventoryService orderInventoryService;
    private final VendorWalletService vendorWalletService;

    public PaymentPreparationService(
            PaymentRepository paymentRepository,
            OrderRepository orderRepository,
            UserRepository userRepository,
            OrderInventoryService orderInventoryService,
            VendorWalletService vendorWalletService
    ) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.orderInventoryService = orderInventoryService;
        this.vendorWalletService = vendorWalletService;
    }


    // 1. PREPARE PAYMENT

    @Transactional
    public PaymentPreparationResult preparePayment(
            String email,
            Long orderId
    ) {

        // Find user.
        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new RuntimeException("User not found")
                );

        // Always lock order first.
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new RuntimeException("Order not found")
                );

        // Verify ownership.
        if (order.getUser() == null
                || !order.getUser().getId().equals(user.getId())) {

            throw new RuntimeException(
                    "You are not authorized to pay for this order"
            );
        }

        // Only pending orders can receive payment.
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new RuntimeException(
                    "This order is no longer available for payment"
            );
        }

        // Only UNPAID and PENDING payment states are acceptable.
        if (order.getPaymentStatus()
                != com.amazon_backend.order.entity.PaymentStatus.UNPAID
                && order.getPaymentStatus()
                != com.amazon_backend.order.entity.PaymentStatus.PENDING) {

            throw new RuntimeException(
                    "This order cannot accept another payment"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        // Check payment deadline.
        if (order.getPaymentExpiresAt() == null
                || !order.getPaymentExpiresAt().isAfter(now)) {

            throw new RuntimeException(
                    "Payment window for this order has expired"
            );
        }

        // Validate order amount.
        BigDecimal amount = order.getTotalAmount();

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new RuntimeException(
                    "Invalid order payment amount"
            );
        }

        // Nigeria-first payment configuration.
        String currency = "NGN";

        // Lock existing payment, if available.
        Payment payment = paymentRepository
                .findByOrderIdForUpdate(order.getId())
                .orElse(null);


        // -----------------------------------------------------
        // EXISTING PAYMENT
        // -----------------------------------------------------

        if (payment != null) {

            // A successful payment cannot be reused.
            if (payment.getStatus() == PaymentStatus.SUCCESS) {
                throw new RuntimeException(
                        "This order has already been paid for"
                );
            }

            // Failed or cancelled payment attempts cannot be reused.
            if (payment.getStatus() == PaymentStatus.FAILED
                    || payment.getStatus() == PaymentStatus.CANCELLED) {

                throw new RuntimeException(
                        "This payment attempt cannot be reused"
                );
            }

            if (payment.getStatus() != PaymentStatus.PENDING) {
                throw new RuntimeException(
                        "Payment is not in a valid initialization state"
                );
            }

            // Verify payment amount.
            if (payment.getAmount() == null
                    || payment.getAmount().compareTo(amount) != 0) {

                throw new RuntimeException(
                        "Payment amount does not match order amount"
                );
            }

            // Verify currency.
            if (payment.getCurrency() == null
                    || !currency.equalsIgnoreCase(payment.getCurrency())) {

                throw new RuntimeException(
                        "Payment currency mismatch"
                );
            }

            // Verify order and payment references.
            if (order.getPaymentReference() == null
                    || !order.getPaymentReference()
                    .equals(payment.getReference())) {

                throw new RuntimeException(
                        "Order and payment reference mismatch"
                );
            }

            /*
             * If authorization details already exist,
             * reuse the existing checkout session.
             */
            boolean authorizationExists =
                    payment.getAuthorizationUrl() != null
                            && !payment.getAuthorizationUrl().isBlank()
                            && payment.getAccessCode() != null
                            && !payment.getAccessCode().isBlank();

            if (authorizationExists) {

                return buildResult(
                        payment,
                        user.getEmail(),
                        payment.getAuthorizationUrl(),
                        payment.getAccessCode(),
                        null
                );
            }

            /*
             * Check whether another request owns
             * the initialization lease.
             */

            String existingToken =
                    payment.getInitializationLeaseToken();

            LocalDateTime leaseUntil =
                    payment.getInitializationLeaseUntil();

            boolean activeLease =
                    existingToken != null
                            && !existingToken.isBlank()
                            && leaseUntil != null
                            && leaseUntil.isAfter(now);

            if (activeLease) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Payment initialization is already in progress. Please retry shortly."
                );
            }

            /*
             * Previous lease has expired or does not exist.
             * Acquire a completely new lease.
             */

            String newLeaseToken = UUID.randomUUID().toString();

            payment.setInitializationLeaseToken(newLeaseToken);

            payment.setInitializationLeaseUntil(
                    now.plusMinutes(2)
            );

            payment.setUpdatedAt(now);

            paymentRepository.saveAndFlush(payment);

            return buildResult(
                    payment,
                    user.getEmail(),
                    null,
                    null,
                    newLeaseToken
            );
        }


        // -----------------------------------------------------
        // NEW PAYMENT
        // -----------------------------------------------------

        Payment newPayment = new Payment();

        newPayment.setOrder(order);

        String reference =
                "ORDER-" + order.getId() + "-" + UUID.randomUUID();

        newPayment.setReference(reference);

        newPayment.setIdempotencyKey(
                UUID.randomUUID().toString()
        );

        newPayment.setAmount(amount);

        newPayment.setCurrency(currency);

        newPayment.setStatus(PaymentStatus.PENDING);

        newPayment.setCreatedAt(now);

        newPayment.setUpdatedAt(now);

        newPayment.setNextVerificationAt(now.plusMinutes(1));
        newPayment.setVerificationAttempts(0);

        // Acquire initialization lease.
        String leaseToken = UUID.randomUUID().toString();

        newPayment.setInitializationLeaseToken(leaseToken);

        newPayment.setInitializationLeaseUntil(
                now.plusMinutes(2)
        );

        // Persist payment.
        paymentRepository.saveAndFlush(newPayment);

        // Update order.
        order.setPaymentReference(reference);

        order.setPaymentStatus(
                com.amazon_backend.order.entity.PaymentStatus.PENDING
        );

        orderRepository.save(order);

        return buildResult(
                newPayment,
                user.getEmail(),
                null,
                null,
                leaseToken
        );
    }


    // =========================================================
    // 2. SAVE PAYSTACK AUTHORIZATION DETAILS
    // =========================================================

    @Transactional
    public void saveAuthorizationDetails(
            String reference,
            String leaseToken,
            String authorizationUrl,
            String accessCode
    ) {

        if (reference == null || reference.isBlank()) {
            throw new RuntimeException(
                    "Payment reference is required"
            );
        }

        if (leaseToken == null || leaseToken.isBlank()) {
            throw new RuntimeException(
                    "Initialization lease token is required"
            );
        }

        if (authorizationUrl == null || authorizationUrl.isBlank()) {
            throw new RuntimeException(
                    "Paystack authorization URL is required"
            );
        }

        if (accessCode == null || accessCode.isBlank()) {
            throw new RuntimeException(
                    "Paystack access code is required"
            );
        }

        Payment payment = paymentRepository
                .findByReferenceForUpdate(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new RuntimeException(
                    "Payment is no longer awaiting initialization"
            );
        }

        // Validate lease ownership.
        String currentToken =
                payment.getInitializationLeaseToken();

        if (currentToken == null
                || !currentToken.equals(leaseToken)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Payment initialization lease is no longer valid"
            );
        }

        // Validate lease expiration.
        LocalDateTime now = LocalDateTime.now();

        LocalDateTime leaseUntil =
                payment.getInitializationLeaseUntil();

        if (leaseUntil == null || !leaseUntil.isAfter(now)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Payment initialization lease has expired"
            );
        }

        // Save Paystack authorization details.
        payment.setAuthorizationUrl(authorizationUrl);

        payment.setAccessCode(accessCode);

        payment.setUpdatedAt(now);

        // Release lease.
        payment.setInitializationLeaseToken(null);

        payment.setInitializationLeaseUntil(null);

        paymentRepository.save(payment);
    }



    // 3. CONFIRM SUCCESSFUL PAYMENT

    @Transactional
    public void confirmSuccessfulPayment(
            String email,
            String reference,
            long amountInKobo,
            String currency,
            String customerEmail
    ) {

        Payment initialPayment = paymentRepository
                .findByReference(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        Long orderId = initialPayment.getOrder().getId();

        // Lock order first.
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new RuntimeException("Order not found")
                );

        // Lock payment second.
        Payment payment = paymentRepository
                .findByReferenceForUpdate(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        validatePaymentDetails(
                order,
                payment,
                email,
                reference,
                amountInKobo,
                currency,
                customerEmail
        );

        // Duplicate successful confirmation.
        if (payment.getStatus() == PaymentStatus.SUCCESS) {

            if (order.getStatus() == OrderStatus.CONFIRMED
                    && order.getPaymentStatus()
                    == com.amazon_backend.order.entity.PaymentStatus.PAID) {

                return;
            }

            throw new RuntimeException(
                    "Payment is successful but order state is inconsistent"
            );
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new RuntimeException(
                    "Payment is not in a confirmable state"
            );
        }

        if (order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus()
                != com.amazon_backend.order.entity.PaymentStatus.PENDING) {

            throw new RuntimeException(
                    "Order is no longer awaiting payment"
            );
        }

        if (!reference.equals(order.getPaymentReference())) {
            throw new RuntimeException(
                    "Order payment reference mismatch"
            );
        }

        // Confirm payment.
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setUpdatedAt(LocalDateTime.now());

// Confirm order.
        order.setPaymentStatus(
                com.amazon_backend.order.entity.PaymentStatus.PAID
        );

        order.setStatus(OrderStatus.CONFIRMED);

// Update all vendor allocations.
        order.getVendorAllocations().forEach(allocation ->
                allocation.setStatus(AllocationStatus.AWAITING_DELIVERY)
        );
        // Record vendor earnings as pending.
        //connecting the wallet system we just created to your existing Paystack payment system.
        vendorWalletService.recordPendingEarnings(order);

// Release any remaining initialization lease.
        clearInitializationLease(payment);

        paymentRepository.save(payment);
        orderRepository.save(order);
    }


    // 4. CONFIRM FAILED PAYMENT

    @Transactional
    public void confirmFailedPayment(
            String email,
            String reference,
            long amountInKobo,
            String currency,
            String customerEmail
    ) {

        Payment initialPayment = paymentRepository
                .findByReference(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        Long orderId = initialPayment.getOrder().getId();

        // Lock order first.
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new RuntimeException("Order not found")
                );

        // Lock payment second.
        Payment payment = paymentRepository
                .findByReferenceForUpdate(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        validatePaymentDetails(
                order,
                payment,
                email,
                reference,
                amountInKobo,
                currency,
                customerEmail
        );

        // Handle duplicate failure confirmation.
        if (payment.getStatus() == PaymentStatus.FAILED) {

            if (order.getStatus() == OrderStatus.CANCELLED
                    && order.getPaymentStatus()
                    == com.amazon_backend.order.entity.PaymentStatus.FAILED) {

                return;
            }

            throw new RuntimeException(
                    "Failed payment has an inconsistent order state"
            );
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new RuntimeException(
                    "Payment cannot be marked as failed"
            );
        }

        if (order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus()
                != com.amazon_backend.order.entity.PaymentStatus.PENDING) {

            throw new RuntimeException(
                    "Order is no longer awaiting payment"
            );
        }

        if (!reference.equals(order.getPaymentReference())) {
            throw new RuntimeException(
                    "Order payment reference mismatch"
            );
        }

        // Restore reserved inventory.
        boolean restored = orderInventoryService.restoreReservedStock(
                orderId,
                reference,
                com.amazon_backend.order.entity.PaymentStatus.FAILED
        );

        if (!restored) {
            throw new RuntimeException(
                    "Unable to restore inventory for failed payment"
            );
        }

        // Cancel vendor allocations because payment failed.
        order.getVendorAllocations().forEach(allocation ->
                allocation.setStatus(AllocationStatus.CANCELLED)
        );

        // Update payment.
        payment.setStatus(PaymentStatus.FAILED);
        payment.setUpdatedAt(LocalDateTime.now());

        // Release initialization lease.
        clearInitializationLease(payment);

        paymentRepository.save(payment);
    }


    // 5. CONFIRM EXPIRED PAYMENT

    @Transactional
    public void confirmExpiredPayment(
            String email,
            String reference,
            long amountInKobo,
            String currency,
            String customerEmail
    ) {

        Payment initialPayment = paymentRepository
                .findByReference(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        Long orderId = initialPayment.getOrder().getId();

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new RuntimeException("Order not found")
                );

        Payment payment = paymentRepository
                .findByReferenceForUpdate(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        validatePaymentDetails(
                order,
                payment,
                email,
                reference,
                amountInKobo,
                currency,
                customerEmail
        );

        // Duplicate expiration confirmation.
        if (payment.getStatus() == PaymentStatus.FAILED) {

            if (order.getStatus() == OrderStatus.CANCELLED
                    && order.getPaymentStatus()
                    == com.amazon_backend.order.entity.PaymentStatus.EXPIRED) {

                return;
            }

            throw new RuntimeException(
                    "Expired payment has an inconsistent order state"
            );
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new RuntimeException(
                    "Payment cannot be marked as expired"
            );
        }

        if (order.getStatus() != OrderStatus.PENDING
                || order.getPaymentStatus()
                != com.amazon_backend.order.entity.PaymentStatus.PENDING) {

            throw new RuntimeException(
                    "Order is no longer awaiting payment"
            );
        }

        if (!reference.equals(order.getPaymentReference())) {
            throw new RuntimeException(
                    "Order payment reference mismatch"
            );
        }

        // The application deadline must actually have passed.
        if (order.getPaymentExpiresAt() == null
                || order.getPaymentExpiresAt()
                .isAfter(LocalDateTime.now())) {

            throw new RuntimeException(
                    "Order payment deadline has not expired"
            );
        }

        // Restore inventory.
        boolean restored = orderInventoryService.restoreReservedStock(
                orderId,
                reference,
                com.amazon_backend.order.entity.PaymentStatus.EXPIRED
        );

        if (!restored) {
            throw new RuntimeException(
                    "Unable to restore inventory for expired payment"
            );
        }

        /*
         * The existing PaymentStatus enum has no EXPIRED value.
         * Therefore:
         *
         * Payment status = FAILED
         * Order payment status = EXPIRED
         */
        // Cancel vendor allocations because payment expired.
        order.getVendorAllocations().forEach(allocation ->
                allocation.setStatus(AllocationStatus.CANCELLED)
        );

        payment.setStatus(PaymentStatus.FAILED);

        payment.setUpdatedAt(LocalDateTime.now());

        clearInitializationLease(payment);

        paymentRepository.save(payment);
    }


    // 6. COMMON PAYMENT VALIDATION

    private void validatePaymentDetails(
            Order order,
            Payment payment,
            String email,
            String reference,
            long amountInKobo,
            String currency,
            String customerEmail
    ) {

        // Verify order owner.
        if (email == null
                || email.isBlank()
                || order.getUser() == null
                || order.getUser().getEmail() == null
                || !order.getUser().getEmail()
                .equalsIgnoreCase(email)) {

            throw new RuntimeException(
                    "Payment order ownership verification failed"
            );
        }

        // Verify transaction reference.
        if (reference == null
                || !reference.equals(payment.getReference())) {

            throw new RuntimeException(
                    "Payment reference mismatch"
            );
        }

        // Verify amount.
        if (payment.getAmount() == null
                || payment.getAmount()
                .multiply(BigDecimal.valueOf(100))
                .longValueExact() != amountInKobo) {

            throw new RuntimeException(
                    "Payment amount mismatch"
            );
        }

        // Verify currency.
        if (currency == null
                || payment.getCurrency() == null
                || !payment.getCurrency()
                .equalsIgnoreCase(currency)) {

            throw new RuntimeException(
                    "Payment currency mismatch"
            );
        }

        // Verify Paystack customer email.
        if (customerEmail == null
                || customerEmail.isBlank()
                || order.getUser().getEmail() == null
                || !order.getUser().getEmail()
                .equalsIgnoreCase(customerEmail)) {

            throw new RuntimeException(
                    "Paystack customer email mismatch"
            );
        }
    }


    // =========================================================
    // 7. CLEAR INITIALIZATION LEASE
    // =========================================================

    private void clearInitializationLease(Payment payment) {

        payment.setInitializationLeaseToken(null);

        payment.setInitializationLeaseUntil(null);
    }


    // =========================================================
    // 8. BUILD PAYMENT PREPARATION RESULT
    // =========================================================

    private PaymentPreparationResult buildResult(
            Payment payment,
            String email,
            String authorizationUrl,
            String accessCode,
            String leaseToken
    ) {

        return new PaymentPreparationResult(
                payment.getPaymentId(),
                payment.getReference(),
                email,
                payment.getCurrency(),
                payment.getAmount(),
                authorizationUrl,
                accessCode,
                leaseToken
        );
    }


    @Transactional
    public void scheduleNextVerification(String reference) {

        Payment payment = paymentRepository
                .findByReferenceForUpdate(reference)
                .orElseThrow(() ->
                        new RuntimeException("Payment not found")
                );

        // Do not schedule completed payments.
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return;
        }

        int attempts = payment.getVerificationAttempts() + 1;

        // Exponential-style retry intervals, capped at 60 minutes.
        long[] retryIntervals = {1, 5, 15, 30, 60};

        int index = Math.min(
                attempts - 1,
                retryIntervals.length - 1
        );

        payment.setVerificationAttempts(attempts);

        payment.setNextVerificationAt(
                LocalDateTime.now().plusMinutes(retryIntervals[index])
        );

        payment.setUpdatedAt(LocalDateTime.now());

        paymentRepository.save(payment);
    }
}