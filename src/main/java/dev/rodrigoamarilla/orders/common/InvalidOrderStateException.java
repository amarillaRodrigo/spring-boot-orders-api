package dev.rodrigoamarilla.orders.common;

import org.springframework.http.HttpStatus;

public class InvalidOrderStateException extends ApiException {

    public InvalidOrderStateException(Object current, Object requested) {
        super(HttpStatus.CONFLICT, "invalid_order_state",
                "An order in state " + current + " cannot move to " + requested);
    }
}
