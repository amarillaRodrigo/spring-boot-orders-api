package dev.rodrigoamarilla.orders.common;

import org.springframework.http.HttpStatus;

public class ProductInactiveException extends ApiException {

    public ProductInactiveException(String sku) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "product_inactive", "Product " + sku + " is not available for new orders");
    }
}
