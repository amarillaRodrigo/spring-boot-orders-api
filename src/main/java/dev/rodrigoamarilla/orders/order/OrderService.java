package dev.rodrigoamarilla.orders.order;

import java.util.UUID;

import dev.rodrigoamarilla.orders.common.PageResponse;
import dev.rodrigoamarilla.orders.common.ProductInactiveException;
import dev.rodrigoamarilla.orders.common.ResourceNotFoundException;
import dev.rodrigoamarilla.orders.order.dto.CreateOrderRequest;
import dev.rodrigoamarilla.orders.order.dto.OrderLineRequest;
import dev.rodrigoamarilla.orders.order.dto.OrderResponse;
import dev.rodrigoamarilla.orders.order.dto.OrderSummaryResponse;
import dev.rodrigoamarilla.orders.product.Product;
import dev.rodrigoamarilla.orders.product.ProductRepository;
import dev.rodrigoamarilla.orders.user.User;
import dev.rodrigoamarilla.orders.user.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRepository orders;
    private final ProductRepository products;
    private final UserRepository users;

    public OrderService(OrderRepository orders, ProductRepository products, UserRepository users) {
        this.orders = orders;
        this.products = products;
        this.users = users;
    }

    @Transactional
    public OrderResponse create(UUID customerId, CreateOrderRequest request) {
        User customer = users.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("User", customerId));

        Order order = new Order(customer);
        for (OrderLineRequest line : request.items()) {
            Product product = products.findById(line.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product", line.productId()));
            if (!product.isActive()) {
                throw new ProductInactiveException(product.getSku());
            }
            order.addItem(product, line.quantity());
        }
        return OrderResponse.from(orders.save(order));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> list(UUID requesterId, boolean admin, Pageable pageable) {
        var page = admin
                ? orders.findAll(pageable)
                : orders.findByCustomerId(requesterId, pageable);
        return PageResponse.from(page.map(OrderSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(UUID requesterId, boolean admin, UUID orderId) {
        Order order = orders.findWithItemsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        if (!admin && !requesterId.equals(order.getCustomer().getId())) {
            // Same response as a missing order: a customer cannot probe other customers' order ids.
            throw new ResourceNotFoundException("Order", orderId);
        }
        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse updateStatus(UUID orderId, OrderStatus status) {
        Order order = orders.findWithItemsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        order.changeStatus(status);
        return OrderResponse.from(order);
    }
}
