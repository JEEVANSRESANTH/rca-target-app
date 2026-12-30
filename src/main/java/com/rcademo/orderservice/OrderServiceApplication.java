package com.rcademo.orderservice;

import com.rcademo.orderservice.model.Customer;
import com.rcademo.orderservice.model.Product;
import com.rcademo.orderservice.repository.CustomerRepository;
import com.rcademo.orderservice.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class OrderServiceApplication {

    private static final Logger log = LoggerFactory.getLogger(OrderServiceApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }

    @Bean
    CommandLineRunner seedData(CustomerRepository customerRepo, ProductRepository productRepo) {
        return args -> {
            if (customerRepo.count() == 0) {
                Customer c1 = new Customer();
                c1.setName("Alice Johnson");
                c1.setEmail("alice@example.com");
                c1.setCreditLimit(5000.0);
                c1.setAvailableCredit(5000.0);
                customerRepo.save(c1);

                Customer c2 = new Customer();
                c2.setName("Bob Smith");
                c2.setEmail("bob@example.com");
                c2.setCreditLimit(3000.0);
                c2.setAvailableCredit(3000.0);
                customerRepo.save(c2);

                log.info("Seeded 2 customers");
            }

            if (productRepo.count() == 0) {
                Product p1 = new Product();
                p1.setName("Laptop Pro 15");
                p1.setSku("LAPTOP-001");
                p1.setPrice(999.99);
                p1.setStockQuantity(50);
                productRepo.save(p1);

                Product p2 = new Product();
                p2.setName("Wireless Mouse");
                p2.setSku("MOUSE-001");
                p2.setPrice(29.99);
                p2.setStockQuantity(200);
                productRepo.save(p2);

                Product p3 = new Product();
                p3.setName("USB-C Hub");
                p3.setSku("HUB-001");
                p3.setPrice(49.99);
                p3.setStockQuantity(100);
                productRepo.save(p3);

                log.info("Seeded 3 products");
            }
        };
    }
}
