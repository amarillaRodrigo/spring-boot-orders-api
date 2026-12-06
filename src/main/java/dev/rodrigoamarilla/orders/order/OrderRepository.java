package dev.rodrigoamarilla.orders.order;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Page<Order> findByCustomerId(UUID customerId, Pageable pageable);

    @Query("""
            select distinct o from Order o
            left join fetch o.items item
            left join fetch item.product
            where o.id = :id
            """)
    Optional<Order> findWithItemsById(@Param("id") UUID id);
}
