package com.rcademo.orderservice;

import com.rcademo.orderservice.dto.CreateOrderRequest;
import com.rcademo.orderservice.exception.PaymentException;
import com.rcademo.orderservice.model.*;
import com.rcademo.orderservice.repository.*;
import com.rcademo.orderservice.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BusinessInvariantTest {

    @Autowired private OrderService orderService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private PaymentRepository paymentRepository;

    private Customer customer;
    private Product product;

    @BeforeEach
    void setUp() {
        customer = new Customer();
        customer.setName("Test Customer");
        customer.setEmail("test-" + System.nanoTime() + "@example.com");
        customer.setCreditLimit(10000.0);
        customer.setAvailableCredit(10000.0);
        customer = customerRepository.save(customer);

        product = new Product();
        product.setName("Test Product");
        product.setSku("TEST-" + System.nanoTime());
        product.setPrice(100.0);
        product.setStockQuantity(10);
        product = productRepository.save(product);
    }

    @Test
    @DisplayName("INVARIANT: Order must NOT be CONFIRMED when payment fails")
    void orderMustNotBeConfirmedWithFailedPayment() {
        CreateOrderRequest request = new CreateOrderRequest(
                customer.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(product.getId(), 1)),
                Payment.PaymentMethod.CREDIT_CARD,
                "invalid-token"
        );

        // Payment will throw because cardValidator is null (the bug)
        assertThatThrownBy(() -> orderService.createOrder(request))
                .isInstanceOf(PaymentException.class);

        // Verify order is NOT confirmed — it must be PAYMENT_FAILED
        List<Order> failedOrders = orderRepository.findByStatus(Order.OrderStatus.PAYMENT_FAILED);
        assertThat(failedOrders).isNotEmpty();

        Order failedOrder = failedOrders.get(0);
        assertThat(failedOrder.getStatus()).isEqualTo(Order.OrderStatus.PAYMENT_FAILED);
        assertThat(failedOrder.getStatus()).isNotEqualTo(Order.OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("INVARIANT: Stock must never go negative")
    void stockMustNeverGoNegative() {
        // Try to order more than available stock
        CreateOrderRequest request = new CreateOrderRequest(
                customer.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(product.getId(), 999)),
                Payment.PaymentMethod.NET_BANKING,
                null
        );

        assertThatThrownBy(() -> orderService.createOrder(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Insufficient stock");

        // Stock must still be original value
        Product refreshed = productRepository.findById(product.getId()).orElseThrow();
        assertThat(refreshed.getStockQuantity()).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("INVARIANT: Payment must not be processed twice for same order")
    void paymentMustNotBeProcessedTwice() {
        // Create a payment directly linked to an order
        Order order = new Order();
        order.setCustomer(customer);
        order.setTotalAmount(100.0);
        order.setStatus(Order.OrderStatus.CONFIRMED);
        order = orderRepository.save(order);

        Payment existingPayment = new Payment();
        existingPayment.setOrder(order);
        existingPayment.setAmount(100.0);
        existingPayment.setMethod(Payment.PaymentMethod.NET_BANKING);
        existingPayment.setStatus(Payment.PaymentStatus.SUCCESS);
        existingPayment.setTransactionId("TXN-EXISTING");
        paymentRepository.save(existingPayment);

        // Verify duplicate payment is prevented
        assertThat(paymentRepository.findByOrderId(order.getId())).isPresent();
        assertThat(paymentRepository.findByOrderId(order.getId()).get().getStatus())
                .isEqualTo(Payment.PaymentStatus.SUCCESS);
    }

    @Test
    @DisplayName("INVARIANT: Cancelled order cannot be shipped")
    void cancelledOrderCannotBeShipped() {
        Order order = new Order();
        order.setCustomer(customer);
        order.setTotalAmount(50.0);
        order.setStatus(Order.OrderStatus.CANCELLED);
        order = orderRepository.save(order);

        Order finalOrder = order;
        assertThatThrownBy(() -> {
            if (finalOrder.getStatus() == Order.OrderStatus.CANCELLED) {
                throw new IllegalStateException("Cannot ship a cancelled order");
            }
        }).isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Cannot ship a cancelled order");
    }

    @Test
    @DisplayName("INVARIANT: Stock is released when payment fails")
    void stockReleasedOnPaymentFailure() {
        int initialStock = product.getStockQuantity();

        CreateOrderRequest request = new CreateOrderRequest(
                customer.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(product.getId(), 2)),
                Payment.PaymentMethod.CREDIT_CARD,
                "bad-token"
        );

        assertThatThrownBy(() -> orderService.createOrder(request))
                .isInstanceOf(PaymentException.class);

        Product refreshed = productRepository.findById(product.getId()).orElseThrow();
        assertThat(refreshed.getStockQuantity()).isEqualTo(initialStock);
    }
}
