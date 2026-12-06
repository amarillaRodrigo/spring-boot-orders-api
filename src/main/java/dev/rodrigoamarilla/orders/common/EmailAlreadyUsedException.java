package dev.rodrigoamarilla.orders.common;

import org.springframework.http.HttpStatus;

public class EmailAlreadyUsedException extends ApiException {

    public EmailAlreadyUsedException(String email) {
        super(HttpStatus.CONFLICT, "email_already_used", "The email " + email + " is already registered");
    }
}
