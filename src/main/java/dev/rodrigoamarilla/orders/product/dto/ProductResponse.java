package dev.rodrigoamarilla.orders.product.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import dev.rodrigoamarilla.orders.product.Product;

public record ProductResponse(UUID id, String sku, String name, BigDecimal price, boolean active, Instant createdAt) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getPrice(),
                product.isActive(),
                product.getCreatedAt());
    }
}
