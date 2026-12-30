package com.rcademo.orderservice;

import com.rcademo.orderservice.dto.CreateOrderRequest;
import com.rcademo.orderservice.model.*;
import com.rcademo.orderservice.repository.*;
import com.rcademo.orderservice.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/** Orders with a valid payment must go through. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrderPaymentTest {

    @Autowired private OrderService orderService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;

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
    void validCardPaymentConfirmsOrder() {
        assertConfirmed(Payment.PaymentMethod.CREDIT_CARD, "tok_visa_4242");
    }

    @Test
    void netBankingPaymentConfirmsOrder() {
        assertConfirmed(Payment.PaymentMethod.NET_BANKING, null);
    }

    private void assertConfirmed(Payment.PaymentMethod method, String cardToken) {
        Order order = orderService.createOrder(new CreateOrderRequest(
                customer.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(product.getId(), 1)),
                method,
                cardToken
        ));
        assertThat(order.getStatus()).isEqualTo(Order.OrderStatus.CONFIRMED);
    }
}
