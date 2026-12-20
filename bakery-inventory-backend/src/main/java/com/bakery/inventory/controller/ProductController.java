package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.product.ProductCreateRequest;
import com.bakery.inventory.dto.product.ProductResponse;
import com.bakery.inventory.dto.product.ProductUpdateRequest;
import com.bakery.inventory.dto.productimage.ProductImageResponse;
import com.bakery.inventory.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Validated
public class ProductController {
    private final ProductService productService;

    @Access.Admin
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestPart("product") ProductCreateRequest request, @RequestPart("images") List<MultipartFile> images) throws IOException {
        ProductResponse response = productService.createProduct(request, images);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    /**
     * All filters optional: {@code name} matches the name only; {@code q} matches the product number, name,
     * description, category or supplier; {@code ids} (e.g. ?ids=1,4,7, at most 100) returns just those products.
     */
    @GetMapping
    public ResponseEntity<PagedModel<ProductResponse>> searchProducts(
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @Size(max = 100, message = "At most 100 product ids") List<Integer> ids,
            @PageableDefault(sort = "id") Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(
                productService.searchProducts(categoryId, active, Paging.search(name), q, ids,
                        Paging.allowSortBy(pageable, "id", "name", "price"))
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getProductById(@Positive(message = "Product ID must be positive") @PathVariable Integer id) {
        return ResponseEntity.ok(
                productService.getProductById(id)
        );
    }

    @Access.Admin
    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> updateProduct(@Positive(message = "Product ID must be positive") @PathVariable Integer id, @Valid @RequestBody ProductUpdateRequest request) {
        return ResponseEntity.ok(
                productService.updateProduct(id, request)
        );
    }

    @Access.Admin
    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<ProductResponse> deactivateProduct(@Positive(message = "Product ID must be positive") @PathVariable Integer id) {
        return ResponseEntity.ok(
                productService.deactivateProduct(id)
        );
    }

    @Access.Admin
    @PatchMapping("/{id}/activate")
    public ResponseEntity<ProductResponse> activateProduct(@Positive(message = "Product ID must be positive") @PathVariable Integer id) {
        return ResponseEntity.ok(
                productService.activateProduct(id)
        );
    }

    @Access.Admin
    @PostMapping(value = "/{productId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<ProductImageResponse>> addProductImages(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @RequestPart("images") List<MultipartFile> images) throws IOException {
        List<ProductImageResponse> responses = productService.addProductImages(productId, images);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(responses);
    }

    @Access.Admin
    @DeleteMapping("/{productId}/images/{imageId}")
    public ResponseEntity<Void> removeProductImage(@Positive(message = "Product ID must be positive") @PathVariable Integer productId, @Positive(message = "Product image ID must be positive") @PathVariable Integer imageId) throws IOException {
        productService.removeProductImage(productId, imageId);

        return ResponseEntity.noContent().build();
    }
}