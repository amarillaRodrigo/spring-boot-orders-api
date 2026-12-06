package dev.rodrigoamarilla.orders.order;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.rodrigoamarilla.orders.common.InvalidOrderStateException;
import dev.rodrigoamarilla.orders.common.ProductInactiveException;
import dev.rodrigoamarilla.orders.common.ResourceNotFoundException;
import dev.rodrigoamarilla.orders.order.dto.CreateOrderRequest;
import dev.rodrigoamarilla.orders.order.dto.OrderLineRequest;
import dev.rodrigoamarilla.orders.order.dto.OrderResponse;
import dev.rodrigoamarilla.orders.product.Product;
import dev.rodrigoamarilla.orders.product.ProductRepository;
import dev.rodrigoamarilla.orders.user.Role;
import dev.rodrigoamarilla.orders.user.User;
import dev.rodrigoamarilla.orders.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orders;

    @Mock
    private ProductRepository products;

    @Mock
    private UserRepository users;

    private OrderService orderService;
    private User customer;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orders, products, users);
        customer = new User("ana@example.com", "bcrypt-hash", Role.CUSTOMER);
    }

    @Test
    void createCalculatesTheTotalFromTheCurrentPrices() {
        UUID customerId = UUID.randomUUID();
        UUID keyboardId = UUID.randomUUID();
        UUID mouseId = UUID.randomUUID();
        Product keyboard = new Product("KB-001", "Keyboard", new BigDecimal("120.00"));
        Product mouse = new Product("MS-001", "Mouse", new BigDecimal("35.50"));

        when(users.findById(customerId)).thenReturn(Optional.of(customer));
        when(products.findById(keyboardId)).thenReturn(Optional.of(keyboard));
        when(products.findById(mouseId)).thenReturn(Optional.of(mouse));
        when(orders.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse response = orderService.create(customerId, new CreateOrderRequest(List.of(
                new OrderLineRequest(keyboardId, 2),
                new OrderLineRequest(mouseId, 1))));

        assertThat(response.items()).hasSize(2);
        assertThat(response.total()).isEqualByComparingTo("275.50");
        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void createRejectsAProductThatIsNoLongerAvailable() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Product product = new Product("KB-001", "Keyboard", new BigDecimal("120.00"));
        product.deactivate();

        when(users.findById(customerId)).thenReturn(Optional.of(customer));
        when(products.findById(productId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> orderService.create(customerId,
                new CreateOrderRequest(List.of(new OrderLineRequest(productId, 1)))))
                .isInstanceOf(ProductInactiveException.class);

        verify(orders, never()).save(any());
    }

    @Test
    void createRejectsAnUnknownCustomer() {
        UUID customerId = UUID.randomUUID();
        when(users.findById(customerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.create(customerId,
                new CreateOrderRequest(List.of(new OrderLineRequest(UUID.randomUUID(), 1)))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateStatusRejectsATransitionThatSkipsSteps() {
        UUID orderId = UUID.randomUUID();
        Order order = new Order(customer);
        when(orders.findWithItemsById(orderId)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.updateStatus(orderId, OrderStatus.DELIVERED))
                .isInstanceOf(InvalidOrderStateException.class);
    }

    @Test
    void updateStatusAcceptsAnAllowedTransition() {
        UUID orderId = UUID.randomUUID();
        Order order = new Order(customer);
        when(orders.findWithItemsById(orderId)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.updateStatus(orderId, OrderStatus.CONFIRMED);

        assertThat(response.status()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void getHidesAnOrderThatBelongsToAnotherCustomer() {
        UUID orderId = UUID.randomUUID();
        Order order = new Order(customer);
        when(orders.findWithItemsById(orderId)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.get(UUID.randomUUID(), false, orderId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getLetsAnAdminReadAnyOrder() {
        UUID orderId = UUID.randomUUID();
        Order order = new Order(customer);
        when(orders.findWithItemsById(orderId)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.get(UUID.randomUUID(), true, orderId);

        assertThat(response.id()).isNull();
        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
    }
}
