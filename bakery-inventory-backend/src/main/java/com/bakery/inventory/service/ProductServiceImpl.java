package com.bakery.inventory.service;

import com.bakery.inventory.dto.product.ProductCreateRequest;
import com.bakery.inventory.dto.product.ProductResponse;
import com.bakery.inventory.dto.product.ProductUpdateRequest;
import com.bakery.inventory.dto.productimage.ProductImageResponse;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {
    private static final Logger log = LoggerFactory.getLogger(ProductServiceImpl.class);

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final SupplierRepository supplierRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductImageRepository productImageRepository;
    private final ImageStorageService imageStorageService;
    private final StockHolds stockHolds;
    private final ExpiredStock expiredStock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductResponse createProduct(ProductCreateRequest request, List<MultipartFile> images) throws IOException {
        validateImagesPresent(images);

        Category category = categoryRepository.findById(request.getCategoryId())
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Category not found with id: "
                                                + request.getCategoryId()
                                )
                        );

        Supplier supplier = supplierRepository.findById(request.getSupplierId())
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Supplier not found with id: "
                                                + request.getSupplierId()
                                )
                        );

        if (!Boolean.TRUE.equals(supplier.getIsActive())) {
            throw new BusinessRuleException(
                    "Cannot create product with inactive supplier"
            );
        }

        Product product = new Product();

        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setPrice(request.getPrice());
        product.setCategory(category);
        product.setSupplier(supplier);

        product.setIsActive(true);

        Product savedProduct = productRepository.save(product);

        Inventory inventory = new Inventory();

        inventory.setProduct(savedProduct);
        inventory.setQuantity(0);
        inventory.setMinimumStock(0);

        inventoryRepository.save(inventory);

        List<String> storedImagePaths = new ArrayList<>();

        try {
            for (MultipartFile image : images) {
                String imagePath = imageStorageService.storeImage(image);

                storedImagePaths.add(imagePath);

                ProductImage productImage = new ProductImage();

                productImage.setProduct(savedProduct);
                productImage.setImagePath(imagePath);
                productImage.setIsActive(true);

                productImageRepository.save(productImage);
            }

            return mapToResponse(savedProduct);
        } catch (IOException | RuntimeException exception) {
            cleanupStoredImages(storedImagePaths);
            throw exception;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> searchProducts(Integer categoryId, Boolean active, String name, String text,
                                                Collection<Integer> ids, Pageable pageable) {
        Page<Product> page = ids != null && !ids.isEmpty()
                ? productRepository.findByIdIn(ids, pageable)
                : productRepository.search(categoryId, active, name, SearchText.text(text), SearchText.id(text), pageable);

        return new PageImpl<>(mapToResponses(page.getContent()), pageable, page.getTotalElements());
    }

    @Override
    public ProductResponse getProductById(Integer id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Product not found with id: " + id
                        )
                );

        return mapToResponse(product);
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(Integer id, ProductUpdateRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Product not found with id: " + id
                        )
                );

        Category category = categoryRepository.findById(
                        request.getCategoryId()
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Category not found with id: "
                                        + request.getCategoryId()
                        )
                );

        Integer currentSupplierId = product.getSupplier().getId();
        Integer requestedSupplierId = request.getSupplierId();

        if (!currentSupplierId.equals(requestedSupplierId)) {
            Supplier newSupplier = supplierRepository.findById(requestedSupplierId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Supplier not found with id: "
                                            + requestedSupplierId
                            )
                    );

            if (!Boolean.TRUE.equals(newSupplier.getIsActive())) {
                throw new BusinessRuleException(
                        "Cannot change product to an inactive supplier"
                );
            }

            product.setSupplier(newSupplier);
        }

        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setPrice(request.getPrice());
        product.setCategory(category);

        Product updatedProduct = productRepository.save(product);

        return mapToResponse(updatedProduct);
    }

    @Override
    @Transactional
    public ProductResponse deactivateProduct(Integer id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Product not found with id: " + id
                        )
                );

        product.setIsActive(false);

        Product updatedProduct = productRepository.save(product);

        return mapToResponse(updatedProduct);
    }

    @Override
    @Transactional
    public ProductResponse activateProduct(Integer id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Product not found with id: " + id
                        )
                );

        product.setIsActive(true);

        Product updatedProduct = productRepository.save(product);

        return mapToResponse(updatedProduct);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ProductImageResponse> addProductImages(Integer productId, List<MultipartFile> images) throws IOException {
        Product product = productRepository.findById(productId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Product not found with id: " + productId
                                )
                        );

        validateImagesPresent(images);

        List<ProductImageResponse> responses = new ArrayList<>();

        List<String> storedImagePaths = new ArrayList<>();

        try {
            for (MultipartFile image : images) {
                String imagePath = imageStorageService.storeImage(image);

                storedImagePaths.add(imagePath);

                ProductImage productImage = new ProductImage();

                productImage.setProduct(product);
                productImage.setImagePath(imagePath);
                productImage.setIsActive(true);

                ProductImage savedImage = productImageRepository.save(productImage);

                responses.add(mapToImageResponse(savedImage));
            }

            return responses;
        } catch (IOException | RuntimeException exception) {
            cleanupStoredImages(storedImagePaths);
            throw exception;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeProductImage(Integer productId, Integer imageId) throws IOException {
        Product product = productRepository.findById(productId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Product not found with id: "
                                                + productId
                                )
                        );

        ProductImage productImage = productImageRepository.findById(imageId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Product image not found with id: "
                                                + imageId
                                )
                        );

        if (!productImage.getProduct().getId().equals(product.getId())) {
            throw new BusinessRuleException(
                    "Product image does not belong to product: "
                            + productId
            );
        }

        List<ProductImage> productImages = productImageRepository.findByProductId(productId);

        if (productImages.size() == 1) {
            throw new BusinessRuleException(
                    "Cannot delete the only image of a product"
            );
        }

        String imagePath = productImage.getImagePath();

        productImageRepository.delete(productImage);

        productImageRepository.flush();

        imageStorageService.deleteImage(imagePath);
    }

    private ProductResponse mapToResponse(Product product) {
        return mapToResponses(List.of(product)).getFirst();
    }

    /** Four extra queries for any number of products: their images, inventory rows, expired units and stock holds. */
    private List<ProductResponse> mapToResponses(List<Product> products) {
        if (products.isEmpty()) {
            return List.of();
        }

        List<Integer> productIds = products.stream().map(Product::getId).toList();

        Map<Integer, List<ProductImageResponse>> images = productImageRepository.findByProductIdInOrderByIdAsc(productIds)
                .stream()
                .collect(Collectors.groupingBy(
                        image -> image.getProduct().getId(),
                        Collectors.mapping(this::mapToImageResponse, Collectors.toList())
                ));

        Map<Integer, Inventory> inventories = inventoryRepository.findByProductIdIn(productIds)
                .stream()
                .collect(Collectors.toMap(inventory -> inventory.getProduct().getId(), inventory -> inventory));

        Map<Integer, Integer> expired = expiredStock.expiredByProduct(productIds);
        Map<Integer, Integer> held = stockHolds.heldByProduct(productIds);

        return products.stream()
                .map(product -> {
                    Inventory inventory = inventories.get(product.getId());

                    // Units customers can still buy: stock minus what has expired and what unpaid orders hold.
                    int availableQuantity = inventory == null
                            ? 0
                            : StockHolds.available(inventory, expired.getOrDefault(product.getId(), 0), held.getOrDefault(product.getId(), 0));

                    return new ProductResponse(
                            product.getId(),
                            product.getName(),
                            product.getDescription(),
                            product.getPrice(),
                            product.getCategory().getId(),
                            product.getSupplier().getId(),
                            product.getIsActive(),
                            images.getOrDefault(product.getId(), List.of()),
                            availableQuantity
                    );
                })
                .toList();
    }

    private void cleanupStoredImages(List<String> imagePaths) {
        for (String imagePath : imagePaths) {
            try {
                imageStorageService.deleteImage(imagePath);
            } catch (IOException | RuntimeException cleanupException) {
                log.error("Failed to clean up stored product image: {}", imagePath, cleanupException);
            }
        }
    }

    private ProductImageResponse mapToImageResponse(ProductImage productImage) {
        return new ProductImageResponse(
                productImage.getId(),
                productImage.getProduct().getId(),
                productImage.getImagePath(),
                productImage.getIsActive()
        );
    }

    private void validateImagesPresent(List<MultipartFile> images) {
        if (images == null || images.isEmpty()) {
            throw new BadRequestException(
                    "At least one product image is required"
            );
        }
    }
}