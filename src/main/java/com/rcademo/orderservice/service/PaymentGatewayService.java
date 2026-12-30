package com.rcademo.orderservice.service;

import com.rcademo.orderservice.exception.PaymentException;
import com.rcademo.orderservice.model.Payment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Simulates an external payment gateway.
 * Contains an intentional bug: cardValidator is never initialized (null),
 * causing a NullPointerException during payment processing.
 * This is the fault scenario for the RCA demonstration.
 */
@Service
public class PaymentGatewayService {

    private static final Logger log = LoggerFactory.getLogger(PaymentGatewayService.class);

    // BUG: cardValidator is never initialized — causes NullPointerException
    private CardValidator cardValidator;

    public PaymentResult processPayment(Double amount, Payment.PaymentMethod method, String cardToken) {
        log.info("Processing payment of {} via {}", amount, method);

        if (method == Payment.PaymentMethod.CREDIT_CARD || method == Payment.PaymentMethod.DEBIT_CARD) {
            log.debug("Validating card token: {}", cardToken);
            // BUG: cardValidator is null — this will throw NullPointerException
            boolean isValid = cardValidator.validate(cardToken);
            if (!isValid) {
                throw new PaymentException("Card validation failed", "CARD_INVALID");
            }
        }

        String transactionId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("Payment successful. Transaction ID: {}", transactionId);
        return new PaymentResult(true, transactionId, null);
    }

    public record PaymentResult(boolean success, String transactionId, String failureReason) {}

    // Inner interface that CardValidator should implement
    public interface CardValidator {
        boolean validate(String cardToken);
    }
}
