package dev.rodrigoamarilla.orders;

import java.util.List;
import java.util.Map;

import dev.rodrigoamarilla.orders.auth.dto.TokenResponse;
import dev.rodrigoamarilla.orders.order.OrderStatus;
import dev.rodrigoamarilla.orders.order.dto.OrderResponse;
import dev.rodrigoamarilla.orders.product.dto.ProductResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end test against a real PostgreSQL container: Flyway migration, schema validation,
 * authentication, role checks and the order lifecycle all run for real.
 *
 * <p>Skipped automatically when Docker is not available.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.jwt.secret=0123456789012345678901234567890123456789",
                "app.jwt.issuer=orders-api",
                "app.admin.email=admin@orders.test",
                "app.admin.password=AdminPassword123!"
        })
@Testcontainers(disabledWithoutDocker = true)
class OrdersApiE2ETest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private TestRestTemplate rest;

    @Test
    void aCustomerCanOrderAndAnAdminCanMoveTheOrderForward() {
        TokenResponse customer = register("ana@example.com", "AnaPassword123!");
        assertThat(customer.accessToken()).isNotBlank();

        ResponseEntity<String> forbidden = call(HttpMethod.POST, "/api/v1/products",
                Map.of("sku", "KB-001", "name", "Keyboard", "price", 120.00),
                customer.accessToken(), String.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        TokenResponse admin = rest.postForObject("/api/v1/auth/login",
                Map.of("email", "admin@orders.test", "password", "AdminPassword123!"),
                TokenResponse.class);
        assertThat(admin).isNotNull();

        ProductResponse keyboard = call(HttpMethod.POST, "/api/v1/products",
                Map.of("sku", "KB-001", "name", "Keyboard", "price", 120.00),
                admin.accessToken(), ProductResponse.class).getBody();
        assertThat(keyboard).isNotNull();

        OrderResponse order = call(HttpMethod.POST, "/api/v1/orders",
                Map.of("items", List.of(Map.of("productId", keyboard.id().toString(), "quantity", 3))),
                customer.accessToken(), OrderResponse.class).getBody();
        assertThat(order).isNotNull();
        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.total()).isEqualByComparingTo("360.00");

        OrderResponse confirmed = call(HttpMethod.PATCH, "/api/v1/orders/" + order.id() + "/status",
                Map.of("status", "CONFIRMED"),
                admin.accessToken(), OrderResponse.class).getBody();
        assertThat(confirmed).isNotNull();
        assertThat(confirmed.status()).isEqualTo(OrderStatus.CONFIRMED);

        ResponseEntity<String> invalid = call(HttpMethod.PATCH, "/api/v1/orders/" + order.id() + "/status",
                Map.of("status", "DELIVERED"),
                admin.accessToken(), String.class);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(invalid.getBody()).contains("invalid_order_state");
    }

    @Test
    void aRefreshTokenCanOnlyBeUsedOnce() {
        TokenResponse first = register("bruno@example.com", "BrunoPassword123!");

        TokenResponse rotated = call(HttpMethod.POST, "/api/v1/auth/refresh",
                Map.of("refreshToken", first.refreshToken()),
                null, TokenResponse.class).getBody();
        assertThat(rotated).isNotNull();
        assertThat(rotated.refreshToken()).isNotEqualTo(first.refreshToken());

        ResponseEntity<String> reuse = call(HttpMethod.POST, "/api/v1/auth/refresh",
                Map.of("refreshToken", first.refreshToken()),
                null, String.class);
        assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(reuse.getBody()).contains("invalid_refresh_token");
    }

    private TokenResponse register(String email, String password) {
        TokenResponse tokens = rest.postForObject("/api/v1/auth/register",
                Map.of("email", email, "password", password), TokenResponse.class);
        assertThat(tokens).isNotNull();
        return tokens;
    }

    private <T> ResponseEntity<T> call(
            HttpMethod method, String path, Object body, String accessToken, Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (accessToken != null) {
            headers.setBearerAuth(accessToken);
        }
        return rest.exchange(path, method, new HttpEntity<>(body, headers), responseType);
    }
}
