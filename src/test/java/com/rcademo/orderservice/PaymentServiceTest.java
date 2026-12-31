package com.rcademo.orderservice;

import com.rcademo.orderservice.exception.PaymentException;
import com.rcademo.orderservice.model.Order;
import com.rcademo.orderservice.model.Payment;
import com.rcademo.orderservice.repository.PaymentRepository;
import com.rcademo.orderservice.service.PaymentGatewayService;
import com.rcademo.orderservice.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests: no Spring context and no database. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository payments;
    @Mock private PaymentGatewayService gateway;

    private PaymentService service;
    private Order order;

    @BeforeEach
    void setUp() {
        service = new PaymentService(payments, gateway);
        order = new Order();
        order.setId(7L);
        order.setTotalAmount(250.0);
    }

    @Test
    void successfulChargeIsRecordedWithItsTransaction() {
        when(payments.findByOrderId(7L)).thenReturn(Optional.empty());
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
        when(gateway.processPayment(eq(250.0), any(), any()))
                .thenReturn(new PaymentGatewayService.PaymentResult(true, "TXN-1", null));

        Payment payment = service.initiatePayment(order, Payment.PaymentMethod.UPI, null);

        assertThat(payment.getStatus()).isEqualTo(Payment.PaymentStatus.SUCCESS);
        assertThat(payment.getTransactionId()).isEqualTo("TXN-1");
        assertThat(payment.getAmount()).isEqualTo(250.0);
    }

    @Test
    void declinedChargeIsReportedToTheCaller() {
        when(payments.findByOrderId(7L)).thenReturn(Optional.empty());
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
        when(gateway.processPayment(any(), any(), any())).thenThrow(new PaymentException("Declined", "DECLINED"));

        assertThatThrownBy(() -> service.initiatePayment(order, Payment.PaymentMethod.CREDIT_CARD, "tok_1"))
                .isInstanceOf(PaymentException.class).hasMessage("Declined");
    }
}
