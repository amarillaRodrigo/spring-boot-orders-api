package dev.rodrigoamarilla.orders.common;

import org.springframework.http.HttpStatus;

/** Same message for unknown email and wrong password, so the endpoint does not leak accounts. */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Invalid email or password");
    }
}
