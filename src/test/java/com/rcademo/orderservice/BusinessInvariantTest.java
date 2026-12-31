package com.rcademo.orderservice;

import com.rcademo.orderservice.dto.CreateOrderRequest;
import com.rcademo.orderservice.exception.PaymentException;
import com.rcademo.orderservice.model.*;
import com.rcademo.orderservice.repository.*;
import com.rcademo.orderservice.service.OrderService;
import com.rcademo.orderservice.service.PaymentService;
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
    @Autowired private PaymentService paymentService;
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
        // A blank card token can never be charged, whatever the validator does
        assertThatThrownBy(() -> orderService.createOrder(cardOrder(1, " ")))
                .isInstanceOf(PaymentException.class);

        List<Order> orders = orderRepository.findByCustomerId(customer.getId());
        assertThat(orders).isNotEmpty();
        assertThat(orders).allMatch(o -> o.getStatus() == Order.OrderStatus.PAYMENT_FAILED);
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
        Order order = savedOrder(Order.OrderStatus.PAYMENT_PROCESSING);
        Payment first = paymentService.initiatePayment(order, Payment.PaymentMethod.NET_BANKING, null);
        assertThat(first.getStatus()).isEqualTo(Payment.PaymentStatus.SUCCESS);

        assertThatThrownBy(() -> paymentService.initiatePayment(order, Payment.PaymentMethod.NET_BANKING, null))
                .isInstanceOfSatisfying(PaymentException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo("DUPLICATE_PAYMENT"));

        // The original payment is still the only one
        assertThat(paymentRepository.findByOrderId(order.getId()))
                .get().extracting(Payment::getTransactionId).isEqualTo(first.getTransactionId());
    }

    @Test
    @DisplayName("INVARIANT: Cancelled order cannot be shipped")
    void cancelledOrderCannotBeShipped() {
        Order order = savedOrder(Order.OrderStatus.CONFIRMED);
        orderService.cancelOrder(order.getId());

        assertThatThrownBy(() -> orderService.shipOrder(order.getId()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(orderService.getOrder(order.getId()).getStatus()).isEqualTo(Order.OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("INVARIANT: Stock is released when payment fails")
    void stockReleasedOnPaymentFailure() {
        int initialStock = product.getStockQuantity();

        assertThatThrownBy(() -> orderService.createOrder(cardOrder(2, " ")))
                .isInstanceOf(PaymentException.class);

        Product refreshed = productRepository.findById(product.getId()).orElseThrow();
        assertThat(refreshed.getStockQuantity()).isEqualTo(initialStock);
    }

    @Test
    @DisplayName("INVARIANT: Only a paid order can be shipped")
    void unpaidOrderCannotBeShipped() {
        for (Order.OrderStatus unpaid : List.of(Order.OrderStatus.PENDING,
                Order.OrderStatus.PAYMENT_PROCESSING, Order.OrderStatus.PAYMENT_FAILED)) {
            Order order = savedOrder(unpaid);
            assertThatThrownBy(() -> orderService.shipOrder(order.getId()))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(orderService.getOrder(order.getId()).getStatus()).isEqualTo(unpaid);
        }
    }

    @Test
    @DisplayName("INVARIANT: A failed payment is never recorded as successful")
    void failedPaymentStaysFailed() {
        assertThatThrownBy(() -> orderService.createOrder(cardOrder(1, " ")))
                .isInstanceOf(PaymentException.class);

        Order order = orderRepository.findByCustomerId(customer.getId()).get(0);
        Payment payment = paymentRepository.findByOrderId(order.getId()).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(Payment.PaymentStatus.FAILED);
        assertThat(payment.getTransactionId()).isNull();
    }

    @Test
    @DisplayName("INVARIANT: An order belongs only to the customer who placed it")
    void orderBelongsToItsCustomer() {
        Customer other = new Customer();
        other.setName("Other Customer");
        other.setEmail("other-" + System.nanoTime() + "@example.com");
        other.setCreditLimit(100.0);
        other.setAvailableCredit(100.0);
        other = customerRepository.save(other);

        Order order = orderService.createOrder(netBankingOrder(1));

        assertThat(order.getCustomer().getId()).isEqualTo(customer.getId());
        assertThat(orderService.getCustomerOrders(customer.getId())).extracting(Order::getId).contains(order.getId());
        assertThat(orderService.getCustomerOrders(other.getId())).isEmpty();
    }

    @Test
    @DisplayName("INVARIANT: The amount charged equals the price of the order")
    void amountChargedMatchesOrder() {
        Order order = orderService.createOrder(netBankingOrder(3));

        Payment payment = paymentRepository.findByOrderId(order.getId()).orElseThrow();
        assertThat(order.getTotalAmount()).isEqualTo(300.0);
        assertThat(payment.getAmount()).isEqualTo(300.0);
    }

    private CreateOrderRequest netBankingOrder(int quantity) {
        return new CreateOrderRequest(
                customer.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(product.getId(), quantity)),
                Payment.PaymentMethod.NET_BANKING,
                null
        );
    }

    private CreateOrderRequest cardOrder(int quantity, String cardToken) {
        return new CreateOrderRequest(
                customer.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(product.getId(), quantity)),
                Payment.PaymentMethod.CREDIT_CARD,
                cardToken
        );
    }

    private Order savedOrder(Order.OrderStatus status) {
        Order order = new Order();
        order.setCustomer(customer);
        order.setTotalAmount(100.0);
        order.setStatus(status);
        return orderRepository.save(order);
    }
}
