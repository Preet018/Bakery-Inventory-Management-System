package com.bakery.inventory.controller;

import com.bakery.inventory.security.Access;
import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.customerorder.CustomerOrderStatusUpdateRequest;
import com.bakery.inventory.entity.OrderStatus;
import com.bakery.inventory.security.CustomUserDetails;
import com.bakery.inventory.service.CustomerOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Validated
public class CustomerOrderController {
    private final CustomerOrderService customerOrderService;

    @Access.Customer
    @PostMapping
    public ResponseEntity<CustomerOrderResponse> createOrder(Authentication authentication, @Valid @RequestBody CustomerOrderCreateRequest request) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        CustomerOrderResponse response = customerOrderService.createOrder(userDetails.getUserId(), request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    private static final String[] ORDER_SORTS = {"id", "createdAt", "totalAmount", "orderStatus"};

    /**
     * Every customer's orders. All filters are optional: {@code status} may repeat (?status=PLACED&status=PENDING_PAYMENT),
     * and {@code q} matches the order number, customer, phone, delivery address or a product in the order.
     */
    @Access.Staff
    @GetMapping
    public ResponseEntity<PagedModel<CustomerOrderResponse>> searchOrders(
            @RequestParam(required = false) List<OrderStatus> status,
            @RequestParam(required = false) @Positive(message = "User ID must be positive") Integer userId,
            @RequestParam(required = false) String q,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(new PagedModel<>(
                customerOrderService.searchOrders(status, userId, q, Paging.allowSortBy(pageable, ORDER_SORTS))
        ));
    }

    /** Orders per status matching the same {@code q} as the list, for the back office's status tabs. */
    @Access.Staff
    @GetMapping("/status-counts")
    public ResponseEntity<Map<OrderStatus, Long>> countOrdersByStatus(@RequestParam(required = false) String q) {
        return ResponseEntity.ok(customerOrderService.countOrdersByStatus(q));
    }

    /** The signed-in customer's own orders; no user id in the URL, so nobody can ask for someone else's. */
    @Access.Customer
    @GetMapping("/me")
    public ResponseEntity<PagedModel<CustomerOrderResponse>> getMyOrders(
            Authentication authentication,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        return ResponseEntity.ok(new PagedModel<>(
                customerOrderService.getMyOrders(userDetails.getUserId(), Paging.allowSortBy(pageable, ORDER_SORTS))
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerOrderResponse> getOrderById(Authentication authentication, @Positive(message = "Order ID must be positive") @PathVariable Integer id) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        return ResponseEntity.ok(
                customerOrderService.getOrderById(id, userDetails.getUserId(), userDetails.getRole())
        );
    }

    @Access.InventoryManager
    @PatchMapping("/{id}/status")
    public ResponseEntity<CustomerOrderResponse> updateOrderStatus(
            @Positive(message = "Order ID must be positive") @PathVariable Integer id,
            @Valid @RequestBody CustomerOrderStatusUpdateRequest request) {
        return ResponseEntity.ok(
                customerOrderService.updateOrderStatus(id, request.getStatus())
        );
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<CustomerOrderResponse> cancelOrder(Authentication authentication, @Positive(message = "Order ID must be positive") @PathVariable Integer id) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        return ResponseEntity.ok(
                customerOrderService.cancelOrder(id, userDetails.getUserId(), userDetails.getRole())
        );
    }
}