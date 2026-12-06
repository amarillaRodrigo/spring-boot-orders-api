package dev.rodrigoamarilla.orders.product;

import java.util.UUID;

import dev.rodrigoamarilla.orders.common.ApiException;
import dev.rodrigoamarilla.orders.common.PageResponse;
import dev.rodrigoamarilla.orders.common.ResourceNotFoundException;
import dev.rodrigoamarilla.orders.product.dto.CreateProductRequest;
import dev.rodrigoamarilla.orders.product.dto.ProductResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(Pageable pageable) {
        return PageResponse.from(products.findByActiveTrue(pageable).map(ProductResponse::from));
    }

    @Transactional(readOnly = true)
    public ProductResponse get(UUID id) {
        return ProductResponse.from(find(id));
    }

    @Transactional
    public ProductResponse create(CreateProductRequest request) {
        if (products.findBySkuIgnoreCase(request.sku()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "sku_already_used",
                    "A product with SKU " + request.sku() + " already exists");
        }
        Product product = new Product(request.sku().toUpperCase(), request.name(), request.price());
        return ProductResponse.from(products.save(product));
    }

    @Transactional
    public void deactivate(UUID id) {
        find(id).deactivate();
    }

    private Product find(UUID id) {
        return products.findById(id).orElseThrow(() -> new ResourceNotFoundException("Product", id));
    }
}
