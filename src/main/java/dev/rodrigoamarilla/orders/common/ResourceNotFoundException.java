package dev.rodrigoamarilla.orders.common;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String resource, Object id) {
        super(HttpStatus.NOT_FOUND, "not_found", resource + " " + id + " was not found");
    }
}
