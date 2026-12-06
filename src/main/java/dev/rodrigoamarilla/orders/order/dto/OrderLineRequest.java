package dev.rodrigoamarilla.orders.order.dto;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record OrderLineRequest(@NotNull UUID productId, @Min(1) int quantity) {
}
