package com.rcademo.orderservice.service;

import com.rcademo.orderservice.exception.PaymentException;
import com.rcademo.orderservice.model.Order;
import com.rcademo.orderservice.model.Payment;
import com.rcademo.orderservice.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentGatewayService gatewayService;

    public PaymentService(PaymentRepository paymentRepository, PaymentGatewayService gatewayService) {
        this.paymentRepository = paymentRepository;
        this.gatewayService = gatewayService;
    }

    @Transactional
    public Payment initiatePayment(Order order, Payment.PaymentMethod method, String cardToken) {
        log.info("Initiating payment for order {} amount={}", order.getId(), order.getTotalAmount());

        // Check for duplicate payment
        paymentRepository.findByOrderId(order.getId()).ifPresent(existing -> {
            if (existing.getStatus() == Payment.PaymentStatus.SUCCESS) {
                throw new PaymentException(
                        "Payment already processed for order " + order.getId(),
                        "DUPLICATE_PAYMENT"
                );
            }
        });

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setMethod(method);
        payment.setStatus(Payment.PaymentStatus.PROCESSING);
        payment = paymentRepository.save(payment);

        try {
            PaymentGatewayService.PaymentResult result =
                    gatewayService.processPayment(order.getTotalAmount(), method, cardToken);

            payment.setStatus(Payment.PaymentStatus.SUCCESS);
            payment.setTransactionId(result.transactionId());
            payment.setProcessedAt(LocalDateTime.now());
            log.info("Payment SUCCESS for order {} txn={}", order.getId(), result.transactionId());

        } catch (NullPointerException e) {
            // This is the bug being demonstrated - NPE from uninitialized cardValidator
            log.error("CRITICAL: NullPointerException in payment gateway for order {}: {}",
                    order.getId(), e.getMessage(), e);
            payment.setStatus(Payment.PaymentStatus.FAILED);
            payment.setFailureReason("Internal gateway error: " + e.getClass().getSimpleName());
            paymentRepository.save(payment);
            throw new PaymentException(
                    "Payment gateway internal error for order " + order.getId(),
                    "GATEWAY_NPE",
                    e
            );
        } catch (PaymentException e) {
            payment.setStatus(Payment.PaymentStatus.FAILED);
            payment.setFailureReason(e.getMessage());
            paymentRepository.save(payment);
            throw e;
        }

        return paymentRepository.save(payment);
    }
}
