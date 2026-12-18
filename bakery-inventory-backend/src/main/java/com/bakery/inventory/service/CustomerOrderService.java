package com.bakery.inventory.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.entity.OrderStatus;

import java.util.List;

public interface CustomerOrderService {
    CustomerOrderResponse createOrder(Integer userId, CustomerOrderCreateRequest request);

    /** Staff view: any customer's orders, optionally filtered. */
    Page<CustomerOrderResponse> searchOrders(OrderStatus status, Integer userId, Pageable pageable);

    /** Customer view: own orders, without unfinished checkouts. */
    Page<CustomerOrderResponse> getMyOrders(Integer userId, Pageable pageable);

    CustomerOrderResponse getOrderById(Integer id, Integer requestingUserId, String requestingRole);

    CustomerOrderResponse updateOrderStatus(Integer id, OrderStatus status, String requestingRole);

    CustomerOrderResponse updateOrderStatus(Integer id, OrderStatus status);

    CustomerOrderResponse cancelOrder(Integer id, Integer requestingUserId, String requestingRole);
}