package com.amazon_backend.order.service;
import com.amazon_backend.order.entity.Order;
import com.amazon_backend.order.entity.OrderStatus;
import com.amazon_backend.order.entity.PaymentStatus;
import com.amazon_backend.order.repositories.OrderRepository;
import com.amazon_backend.payment.entity.Payment;
import com.amazon_backend.payment.repository.PaymentRepository;
import com.amazon_backend.payment.service.PaymentPreparationService;
import com.amazon_backend.payment.service.PaymentServiceImpl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class OrderExpirationScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(OrderExpirationScheduler.class);

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderInventoryService orderInventoryService;
    private final PaymentServiceImpl paymentService;
    private final PaymentPreparationService paymentPreparationService;

    public OrderExpirationScheduler(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            OrderInventoryService orderInventoryService,
            PaymentServiceImpl paymentService,
            PaymentPreparationService paymentPreparationService
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.orderInventoryService = orderInventoryService;
        this.paymentService = paymentService;
        this.paymentPreparationService = paymentPreparationService;
    }

    @Scheduled(fixedDelay = 60000)
    public void expireUnpaidOrders() {

        LocalDateTime now = LocalDateTime.now();

        List<Order> expiredOrders =
                orderRepository
                        .findTop100ByStatusAndPaymentStatusAndPaymentExpiresAtBeforeOrderByPaymentExpiresAtAsc(
                                OrderStatus.PENDING,
                                PaymentStatus.UNPAID,
                                now
                        );

        for (Order order : expiredOrders) {

            try {
                orderInventoryService.restoreReservedStock(
                        order.getId(),
                        null,
                        PaymentStatus.EXPIRED
                );

                log.info(
                        "Expired unpaid order {}",
                        order.getId()
                );

            } catch (Exception exception) {

                log.error(
                        "Could not expire unpaid order {}",
                        order.getId(),
                        exception
                );
            }
        }
    }

    @Scheduled(fixedDelay = 60000)
    public void verifyPendingPayments() {

        LocalDateTime now = LocalDateTime.now();

        List<Payment> payments =
                paymentRepository.findPaymentsDueForVerification(
                        com.amazon_backend.payment.entity.PaymentStatus.PENDING,
                        OrderStatus.PENDING,
                        PaymentStatus.PENDING,
                        now,
                        PageRequest.of(0, 100)
                );

        for (Payment payment : payments) {

            String reference = payment.getReference();

            try {

                /*
                 * Schedule the next attempt before contacting Paystack.
                 * This prevents the same payment from being selected
                 * continuously if Paystack is slow or unavailable.
                 */
                paymentPreparationService.scheduleNextVerification(
                        reference
                );

                paymentService.verifyPaymentForExpiration(reference);

                log.info(
                        "Paystack verification attempted for payment {}",
                        reference
                );

            } catch (Exception exception) {

                log.error(
                        "Payment verification failed for reference {}",
                        reference,
                        exception
                );
            }
        }
    }
}