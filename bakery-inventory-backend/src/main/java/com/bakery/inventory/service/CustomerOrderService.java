package com.bakery.inventory.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.entity.OrderStatus;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.bakery.inventory.entity.RoleName;

public interface CustomerOrderService {
    CustomerOrderResponse createOrder(Integer userId, CustomerOrderCreateRequest request);

    /** Staff view: any customer's orders, optionally filtered. */
    /** Empty or null statuses means any status; text is matched as in {@code CustomerOrderRepository.TEXT_FILTER}. */
    Page<CustomerOrderResponse> searchOrders(Collection<OrderStatus> statuses, Integer userId, String text, Pageable pageable);

    /** How many orders of each status match the text; statuses with none are reported as 0. */
    Map<OrderStatus, Long> countOrdersByStatus(String text);

    /** Customer view: own orders, without unfinished checkouts. */
    Page<CustomerOrderResponse> getMyOrders(Integer userId, Pageable pageable);

    CustomerOrderResponse getOrderById(Integer id, Integer requestingUserId, RoleName requestingRole);

    CustomerOrderResponse updateOrderStatus(Integer id, OrderStatus status);

    CustomerOrderResponse cancelOrder(Integer id, Integer requestingUserId, RoleName requestingRole);
}