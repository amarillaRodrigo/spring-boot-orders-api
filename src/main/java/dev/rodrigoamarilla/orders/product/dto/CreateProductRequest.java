package dev.rodrigoamarilla.orders.product.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateProductRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Z0-9-]{3,40}$", message = "sku must be 3-40 characters of A-Z, 0-9 or '-'")
        String sku,

        @NotBlank @Size(min = 3, max = 160) String name,

        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price) {
}
