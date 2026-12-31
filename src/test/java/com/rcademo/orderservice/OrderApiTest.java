package com.rcademo.orderservice;

import com.rcademo.orderservice.model.Customer;
import com.rcademo.orderservice.model.Product;
import com.rcademo.orderservice.repository.CustomerRepository;
import com.rcademo.orderservice.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The HTTP API returns a clear status when an order cannot be placed. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrderApiTest {

    @Autowired private MockMvc mvc;
    @Autowired private CustomerRepository customers;
    @Autowired private ProductRepository products;

    private Long customerId;
    private Long productId;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer();
        customer.setName("Api Customer");
        customer.setEmail("api-" + System.nanoTime() + "@example.com");
        customer.setCreditLimit(1000.0);
        customer.setAvailableCredit(1000.0);
        customerId = customers.save(customer).getId();

        Product product = new Product();
        product.setName("Api Product");
        product.setSku("API-" + System.nanoTime());
        product.setPrice(10.0);
        product.setStockQuantity(3);
        productId = products.save(product).getId();
    }

    @Test
    void failedPaymentReturns402() throws Exception {
        order(1, "\"CREDIT_CARD\"", "\" \"").andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));
    }

    @Test
    void tooLargeOrderReturns409() throws Exception {
        order(99, "\"UPI\"", "null").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_STOCK"));
    }

    private org.springframework.test.web.servlet.ResultActions order(int quantity, String method, String token) throws Exception {
        return mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                {"customerId": %d, "items": [{"productId": %d, "quantity": %d}], "paymentMethod": %s, "cardToken": %s}
                """.formatted(customerId, productId, quantity, method, token)));
    }
}
