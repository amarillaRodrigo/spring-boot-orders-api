package dev.rodrigoamarilla.orders.order.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import dev.rodrigoamarilla.orders.order.Order;
import dev.rodrigoamarilla.orders.order.OrderStatus;

/** List view: no line items, so listing orders never triggers an N+1 query. */
public record OrderSummaryResponse(UUID id, OrderStatus status, BigDecimal total, Instant createdAt) {

    public static OrderSummaryResponse from(Order order) {
        return new OrderSummaryResponse(order.getId(), order.getStatus(), order.getTotal(), order.getCreatedAt());
    }
}
