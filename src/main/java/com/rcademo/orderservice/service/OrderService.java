package com.rcademo.orderservice.service;

import com.rcademo.orderservice.dto.CreateOrderRequest;
import com.rcademo.orderservice.exception.PaymentException;
import com.rcademo.orderservice.model.*;
import com.rcademo.orderservice.repository.CustomerRepository;
import com.rcademo.orderservice.repository.OrderRepository;
import com.rcademo.orderservice.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final PaymentService paymentService;
    private final InventoryService inventoryService;

    public OrderService(OrderRepository orderRepository,
                        CustomerRepository customerRepository,
                        ProductRepository productRepository,
                        PaymentService paymentService,
                        InventoryService inventoryService) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.paymentService = paymentService;
        this.inventoryService = inventoryService;
    }

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        log.info("Creating order for customer {}", request.customerId());

        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new IllegalArgumentException("Customer not found: " + request.customerId()));

        Order order = new Order();
        order.setCustomer(customer);
        order.setStatus(Order.OrderStatus.PENDING);

        List<OrderItem> items = new ArrayList<>();
        double total = 0.0;

        for (CreateOrderRequest.OrderItemRequest itemReq : request.items()) {
            Product product = productRepository.findById(itemReq.productId())
                    .orElseThrow(() -> new IllegalArgumentException("Product not found: " + itemReq.productId()));

            inventoryService.reserveStock(product, itemReq.quantity());

            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(itemReq.quantity());
            item.setUnitPrice(product.getPrice());
            item.setSubtotal(product.getPrice() * itemReq.quantity());
            items.add(item);
            total += item.getSubtotal();
        }

        order.setTotalAmount(total);
        order.setItems(items);
        order = orderRepository.save(order);

        log.info("Order {} created with total={}, processing payment", order.getId(), total);
        order.setStatus(Order.OrderStatus.PAYMENT_PROCESSING);
        order = orderRepository.save(order);

        try {
            paymentService.initiatePayment(order, request.paymentMethod(), request.cardToken());
            // Business invariant enforced here: order confirmed ONLY after successful payment
            order.setStatus(Order.OrderStatus.CONFIRMED);
            order = orderRepository.save(order);
            log.info("Order {} CONFIRMED after successful payment", order.getId());
        } catch (PaymentException e) {
            log.error("Payment failed for order {}: {}", order.getId(), e.getMessage());
            order.setStatus(Order.OrderStatus.PAYMENT_FAILED);
            order = orderRepository.save(order);
            // Release reserved stock on payment failure
            for (OrderItem item : items) {
                inventoryService.releaseStock(item.getProduct(), item.getQuantity());
            }
            throw e;
        }

        return order;
    }

    public Order getOrder(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
    }

    public List<Order> getCustomerOrders(Long customerId) {
        return orderRepository.findByCustomerId(customerId);
    }

    @Transactional
    public Order shipOrder(Long orderId) {
        Order order = getOrder(orderId);

        // Business invariant: only a paid, confirmed order can be shipped
        if (order.getStatus() != Order.OrderStatus.CONFIRMED) {
            throw new IllegalStateException("Cannot ship an order in status " + order.getStatus());
        }

        order.setStatus(Order.OrderStatus.SHIPPED);
        return orderRepository.save(order);
    }

    @Transactional
    public Order cancelOrder(Long orderId) {
        Order order = getOrder(orderId);

        if (order.getStatus() == Order.OrderStatus.SHIPPED ||
                order.getStatus() == Order.OrderStatus.DELIVERED) {
            throw new IllegalStateException("Cannot cancel order that has been shipped or delivered");
        }

        if (order.getStatus() == Order.OrderStatus.CANCELLED) {
            throw new IllegalStateException("Order is already cancelled");
        }

        // Release stock back
        if (order.getItems() != null) {
            for (OrderItem item : order.getItems()) {
                inventoryService.releaseStock(item.getProduct(), item.getQuantity());
            }
        }

        order.setStatus(Order.OrderStatus.CANCELLED);
        return orderRepository.save(order);
    }
}
