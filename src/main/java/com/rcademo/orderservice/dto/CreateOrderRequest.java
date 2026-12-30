package com.rcademo.orderservice.dto;

import com.rcademo.orderservice.model.Payment;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record CreateOrderRequest(
        @NotNull Long customerId,
        @NotEmpty List<OrderItemRequest> items,
        @NotNull Payment.PaymentMethod paymentMethod,
        String cardToken
) {
    public record OrderItemRequest(
            @NotNull Long productId,
            @NotNull Integer quantity
    ) {}
}
