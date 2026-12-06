package dev.rodrigoamarilla.orders.order.dto;

import dev.rodrigoamarilla.orders.order.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull OrderStatus status) {
}
