package dev.rodrigoamarilla.orders.order.dto;

import java.math.BigDecimal;
import java.util.UUID;

import dev.rodrigoamarilla.orders.order.OrderItem;

public record OrderLineResponse(
        UUID productId,
        String sku,
        String name,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {

    public static OrderLineResponse from(OrderItem item) {
        return new OrderLineResponse(
                item.getProduct().getId(),
                item.getProduct().getSku(),
                item.getProduct().getName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.lineTotal());
    }
}
