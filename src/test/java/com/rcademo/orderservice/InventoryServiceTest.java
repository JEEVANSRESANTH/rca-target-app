package com.rcademo.orderservice;

import com.rcademo.orderservice.exception.InsufficientStockException;
import com.rcademo.orderservice.model.Product;
import com.rcademo.orderservice.repository.ProductRepository;
import com.rcademo.orderservice.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Unit tests: no Spring context and no database. */
class InventoryServiceTest {

    private final InventoryService service = new InventoryService(mock(ProductRepository.class));
    private Product product;

    @BeforeEach
    void setUp() {
        product = new Product();
        product.setName("Mouse");
        product.setSku("MOUSE");
        product.setStockQuantity(5);
    }

    @Test
    void reservingTakesUnitsOutOfStock() {
        service.reserveStock(product, 5);
        assertThat(product.getStockQuantity()).isZero();
    }

    @Test
    void reservingTooManyUnitsIsRefused() {
        assertThatThrownBy(() -> service.reserveStock(product, 6)).isInstanceOf(InsufficientStockException.class);
        assertThat(product.getStockQuantity()).isEqualTo(5);
    }

    @Test
    void releasingPutsUnitsBack() {
        service.releaseStock(product, 2);
        assertThat(product.getStockQuantity()).isEqualTo(7);
    }
}
