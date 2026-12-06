package dev.rodrigoamarilla.orders.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.rodrigoamarilla.orders.config.SecurityConfig;
import dev.rodrigoamarilla.orders.order.dto.OrderResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "app.jwt.secret=0123456789012345678901234567890123456789",
        "app.jwt.issuer=orders-api"
})
class OrderControllerTest {

    private static final String CUSTOMER_ID = "11111111-1111-1111-1111-111111111111";
    private static final String PRODUCT_ID = "22222222-2222-2222-2222-222222222222";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void customersCanPlaceAnOrder() throws Exception {
        when(orderService.create(any(), any())).thenReturn(new OrderResponse(
                UUID.randomUUID(),
                OrderStatus.PENDING,
                new BigDecimal("240.00"),
                List.of(),
                Instant.now(),
                Instant.now()));

        mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(token -> token.subject(CUSTOMER_ID).claim("roles", List.of("CUSTOMER"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":2}]}
                                """.formatted(PRODUCT_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.total").value(240.00));
    }

    @Test
    void anEmptyOrderReturnsValidationErrors() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(token -> token.subject(CUSTOMER_ID).claim("roles", List.of("CUSTOMER"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.errors.items").exists());

        verifyNoInteractions(orderService);
    }

    @Test
    void onlyAdminsCanChangeTheStatus() throws Exception {
        mockMvc.perform(patch("/api/v1/orders/{id}/status", UUID.randomUUID())
                        .with(jwt().jwt(token -> token.subject(CUSTOMER_ID).claim("roles", List.of("CUSTOMER"))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"CONFIRMED"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        verifyNoInteractions(orderService);
    }
}
