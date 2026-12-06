package dev.rodrigoamarilla.orders.order.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.rodrigoamarilla.orders.order.Order;
import dev.rodrigoamarilla.orders.order.OrderStatus;

public record OrderResponse(
        UUID id,
        OrderStatus status,
        BigDecimal total,
        List<OrderLineResponse> items,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getStatus(),
                order.getTotal(),
                order.getItems().stream().map(OrderLineResponse::from).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
