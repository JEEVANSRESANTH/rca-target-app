package com.rcademo.orderservice.service;

import com.rcademo.orderservice.exception.InsufficientStockException;
import com.rcademo.orderservice.model.Product;
import com.rcademo.orderservice.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final ProductRepository productRepository;

    public InventoryService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional
    public void reserveStock(Product product, int quantity) {
        log.debug("Reserving {} units of product {}", quantity, product.getSku());

        if (product.getStockQuantity() < quantity) {
            throw new InsufficientStockException(product.getName(), quantity, product.getStockQuantity());
        }

        int newStock = product.getStockQuantity() - quantity;
        // Business invariant: stock must never go negative
        if (newStock < 0) {
            throw new IllegalStateException(
                    "Stock cannot become negative for product: " + product.getSku()
            );
        }

        product.setStockQuantity(newStock);
        productRepository.save(product);
        log.info("Reserved {} units of {}. Remaining stock: {}", quantity, product.getSku(), newStock);
    }

    @Transactional
    public void releaseStock(Product product, int quantity) {
        log.debug("Releasing {} units of product {} back to inventory", quantity, product.getSku());
        product.setStockQuantity(product.getStockQuantity() + quantity);
        productRepository.save(product);
        log.info("Released {} units of {}. New stock: {}", quantity, product.getSku(), product.getStockQuantity());
    }
}
