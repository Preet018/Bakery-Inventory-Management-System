package com.bakery.inventory.service;

import com.bakery.inventory.dto.customerorder.CustomerOrderCreateRequest;
import com.bakery.inventory.dto.customerorder.CustomerOrderResponse;
import com.bakery.inventory.dto.orderitem.OrderItemRequest;
import com.bakery.inventory.dto.orderitem.OrderItemResponse;
import com.bakery.inventory.dto.payment.PaymentResponse;
import com.bakery.inventory.entity.*;
import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.BusinessRuleException;
import com.bakery.inventory.exception.InsufficientStockException;
import com.bakery.inventory.exception.ResourceNotFoundException;
import com.bakery.inventory.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerOrderServiceImpl implements CustomerOrderService {
        private final CustomerOrderRepository customerOrderRepository;
        private final OrderItemRepository orderItemRepository;
        private final UserAccountRepository userAccountRepository;
        private final ProductRepository productRepository;
        private final SavedAddressRepository savedAddressRepository;

        private final InventoryRepository inventoryRepository;
        private final StockHolds stockHolds;
        private final ExpiredStock expiredStock;
        private final InventoryService inventoryService;
        private final PaymentService paymentService;
        private final ApplicationEventPublisher eventPublisher;
        private final Clock clock;

        @Value("${bakery.inventory.reservation-ttl-minutes:15}")
        private int holdMinutes = 15;

        @Override
        @Transactional
        public CustomerOrderResponse createOrder(Integer userId, CustomerOrderCreateRequest request) {
                UserAccount user = userAccountRepository.findById(userId)
                                .orElseThrow(() ->
                                        new ResourceNotFoundException(
                                                "User not found with id: " + userId
                                        )
                                );

                if (!user.getRole().is(RoleName.CUSTOMER)) {
                    throw new BusinessRuleException(
                            "Only customers can create orders."
                    );
                }

                if (request.getItems() == null || request.getItems().isEmpty()) {
                        throw new BadRequestException(
                                "Order must contain at least one item"
                        );
                }

                CustomerOrder order = new CustomerOrder();

                order.setUser(user);
                order.setContact(request.getContact());

                SavedAddress savedAddress = savedAddressRepository
                        .findByIdAndUserId(
                                request.getSavedAddressId(),
                                userId
                        )
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Saved address not found for user with id: " + userId
                                )
                        );

                order.setSavedAddress(savedAddress);

                order.setDeliveryAddress(savedAddress.getAddressLine());
                order.setDeliveryLandmark(savedAddress.getLandmark());
                order.setDeliveryCity(savedAddress.getCity());
                order.setDeliveryState(savedAddress.getState());
                order.setDeliveryPostalCode(savedAddress.getPostalCode());

                order.setDeliveryLatitude(savedAddress.getLatitude());
                order.setDeliveryLongitude(savedAddress.getLongitude());
                order.setDeliveryPlaceId(savedAddress.getPlaceId());

                order.setOrderStatus(OrderStatus.PENDING_PAYMENT);

                Instant now = clock.instant();

                order.setCreatedAt(now);
                order.setUpdatedAt(now);
                order.setExpiresAt(now.plus(Duration.ofMinutes(holdMinutes)));
                order.setTotalAmount(BigDecimal.ZERO);

                CustomerOrder savedOrder = customerOrderRepository.save(order);

                BigDecimal totalAmount = BigDecimal.ZERO;

                List<OrderItem> orderItems = new ArrayList<>();

                // Same product listed twice becomes one line. Ascending product id gives every checkout
                // (and payment confirmation) the same lock order, so they can't deadlock.
                Map<Integer, Integer> quantities = new TreeMap<>();
                for (OrderItemRequest itemRequest : request.getItems()) {
                        if (itemRequest.getQuantity() == null || itemRequest.getQuantity() <= 0) {
                                throw new BadRequestException(
                                        "Quantity must be greater than zero"
                                );
                        }
                        quantities.merge(itemRequest.getProductId(), itemRequest.getQuantity(), Integer::sum);
                }

                for (Map.Entry<Integer, Integer> line : quantities.entrySet()) {
                        Integer productId = line.getKey();
                        int quantity = line.getValue();

                        Product product = productRepository.findById(productId)
                                        .orElseThrow(() ->
                                                new ResourceNotFoundException(
                                                        "Product not found with id: " + productId
                                                )
                                        );

                        if (!Boolean.TRUE.equals(product.getIsActive())) {
                                throw new BusinessRuleException(
                                        "Product is inactive with id: " + product.getId()
                                );
                        }

                        // The row lock makes concurrent checkouts of this product wait, so the hold sum below
                        // already includes every order that got here first.
                        Inventory inventory = inventoryRepository.findByProductIdForUpdate(productId)
                                        .orElseThrow(() ->
                                                new ResourceNotFoundException(
                                                        "Inventory not found for product id: " + productId
                                                )
                                        );

                        if (quantity > StockHolds.available(inventory, expiredStock.expired(productId), stockHolds.held(productId))) {
                                throw new InsufficientStockException(
                                        "Insufficient available stock for product id: " + productId
                                );
                        }

                        BigDecimal unitPrice = product.getPrice();

                        BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity));

                        OrderItem orderItem = new OrderItem();

                        orderItem.setOrder(savedOrder);
                        orderItem.setProduct(product);
                        orderItem.setQuantity(quantity);
                        orderItem.setUnitPrice(unitPrice);
                        orderItem.setSubtotal(subtotal);

                        orderItems.add(orderItem);

                        totalAmount = totalAmount.add(subtotal);
                }

                orderItemRepository.saveAll(orderItems);

                savedOrder.setTotalAmount(totalAmount);
                savedOrder.setUpdatedAt(clock.instant());

                CustomerOrder updatedOrder = customerOrderRepository.save(savedOrder);

                PaymentResponse paymentResponse =
                        paymentService.createPayment(
                                updatedOrder.getId(),
                                request.getPaymentMethod(),
                                totalAmount
                        );

                return mapToResponse(updatedOrder, paymentResponse);
        }

        @Override
        @Transactional(readOnly = true)
        public Page<CustomerOrderResponse> searchOrders(Collection<OrderStatus> statuses, Integer userId, String text, Pageable pageable) {
                Collection<OrderStatus> wanted = statuses == null || statuses.isEmpty() ? EnumSet.allOf(OrderStatus.class) : statuses;

                return mapPage(customerOrderRepository.search(
                        wanted, userId, true, SearchText.text(text), SearchText.id(text), pageable
                ));
        }

        @Override
        @Transactional(readOnly = true)
        public Map<OrderStatus, Long> countOrdersByStatus(String text) {
                Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
                for (OrderStatus status : OrderStatus.values()) {
                        counts.put(status, 0L);
                }

                customerOrderRepository.countByStatusMatching(SearchText.text(text), SearchText.id(text))
                        .forEach(row -> counts.put(row.getStatus(), row.getCount()));

                return counts;
        }

        @Override
        @Transactional(readOnly = true)
        public Page<CustomerOrderResponse> getMyOrders(Integer userId, Pageable pageable) {
                return mapPage(customerOrderRepository.search(
                        EnumSet.allOf(OrderStatus.class), userId, false, null, null, pageable
                ));
        }

        @Override
        @Transactional(readOnly = true)
        public CustomerOrderResponse getOrderById(Integer id, Integer requestingUserId, RoleName requestingRole) {
                CustomerOrder order = customerOrderRepository.findById(id)
                                .orElseThrow(() ->
                                        new ResourceNotFoundException(
                                                "Order not found with id: " + id
                                        )
                                );

                if (!requestingRole.isStaff() && !order.getUser().getId().equals(requestingUserId)) {
                    throw new AccessDeniedException(
                            "You are not authorized to access this order."
                    );
                }

                return mapToResponse(order);
        }

        // Only inventory managers reach this: see @Access.InventoryManager on the controller.
        @Override
        @Transactional
        public CustomerOrderResponse updateOrderStatus(Integer id, OrderStatus newStatus) {
                // Locked, so an order being cancelled at the same moment can't be moved on as well.
                CustomerOrder order = customerOrderRepository.findByIdForUpdate(id)
                                .orElseThrow(() ->
                                         new ResourceNotFoundException(
                                                 "Order not found with id: " + id
                                         )
                                );

                OrderStatus currentStatus = order.getOrderStatus();

                if (!isValidStatusTransition(currentStatus, newStatus)) {
                    throw new BusinessRuleException(
                            "Invalid order status transition: " + currentStatus + " -> " + newStatus
                    );
                }

                order.setOrderStatus(newStatus);
                order.setUpdatedAt(clock.instant());

                CustomerOrder updatedOrder = customerOrderRepository.save(order);

                if (newStatus == OrderStatus.CONFIRMED) {
                        eventPublisher.publishEvent(new OrderEmail(id, OrderEmail.Type.CONFIRMED));
                } else if (newStatus == OrderStatus.READY) {
                        eventPublisher.publishEvent(new OrderEmail(id, OrderEmail.Type.READY));
                }

                return mapToResponse(updatedOrder);
        }

        @Override
        @Transactional
        public CustomerOrderResponse cancelOrder(Integer id, Integer requestingUserId, RoleName requestingRole) {
                CustomerOrder order = customerOrderRepository.findByIdForUpdate(id)
                                .orElseThrow(() ->
                                        new ResourceNotFoundException(
                                                 "Order not found with id: " + id
                                         )
                                );

                if (!requestingRole.isStaff() && !order.getUser().getId().equals(requestingUserId)) {
                    throw new AccessDeniedException(
                            "You are not authorized to cancel this order."
                    );
                }

                // Allow cancellation for PENDING_PAYMENT, PLACED, and CONFIRMED orders before fulfillment processing begins
                if (order.getOrderStatus() != OrderStatus.PENDING_PAYMENT && order.getOrderStatus() != OrderStatus.PLACED && order.getOrderStatus() != OrderStatus.CONFIRMED) {
                    throw new BusinessRuleException(
                            "Only pending, placed, or confirmed orders can be cancelled before kitchen processing begins"
                    );
                }

                // A paid order's stock was already deducted, so it goes back; an unpaid order's hold just ends.
                if (order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) {
                        inventoryService.restockCancelledOrder(order);
                }

                order.setOrderStatus(OrderStatus.CANCELLED);
                order.setUpdatedAt(clock.instant());

                Payment payment = order.getPayment();

                // The Razorpay refund runs after this commits, so a refund can't happen for a cancellation
                // that then fails to save. Until it completes the payment shows REQUIRES_REFUND.
                if (payment != null && payment.getPaymentStatus() == PaymentStatus.PAID) {
                        payment.setPaymentStatus(PaymentStatus.REQUIRES_REFUND);
                        payment.setUpdatedAt(clock.instant());
                        eventPublisher.publishEvent(new RefundRequestedEvent(order.getId(), OrderEmail.Type.CANCELLED));
                }

                return mapToResponse(customerOrderRepository.save(order));
        }

        private boolean isValidStatusTransition(OrderStatus currentStatus, OrderStatus newStatus) {
                // PENDING_PAYMENT is left out on purpose: only a paid (PLACED) order can be confirmed.
                if (currentStatus == OrderStatus.PLACED) {
                        return newStatus == OrderStatus.CONFIRMED;
                }

                if (currentStatus == OrderStatus.CONFIRMED) {
                        return newStatus == OrderStatus.PROCESSING;
                }

                if (currentStatus == OrderStatus.PROCESSING) {
                        return newStatus == OrderStatus.READY;
                }

                if (currentStatus == OrderStatus.READY) {
                        return newStatus == OrderStatus.DELIVERED;
                }

                return false;
        }

        private CustomerOrderResponse mapToResponse(CustomerOrder order) {
                return mapToResponses(List.of(order)).getFirst();
        }

        // The createOrder path passes its own payment response because it carries the Razorpay key id.
        private CustomerOrderResponse mapToResponse(CustomerOrder order, PaymentResponse paymentResponse) {
                return toResponse(order, paymentResponse, itemsByOrder(List.of(order)).getOrDefault(order.getId(), List.of()));
        }

        private Page<CustomerOrderResponse> mapPage(Page<CustomerOrder> page) {
                return new PageImpl<>(mapToResponses(page.getContent()), page.getPageable(), page.getTotalElements());
        }

        /** Maps orders with one extra query for all their items (and product names), whatever the number of orders. */
        private List<CustomerOrderResponse> mapToResponses(List<CustomerOrder> orders) {
                if (orders.isEmpty()) {
                        return List.of();
                }

                Map<Integer, List<OrderItemResponse>> items = itemsByOrder(orders);

                return orders.stream()
                                .map(order -> toResponse(order, toPaymentResponse(order.getPayment()), items.getOrDefault(order.getId(), List.of())))
                                .toList();
        }

        private Map<Integer, List<OrderItemResponse>> itemsByOrder(List<CustomerOrder> orders) {
                return orderItemRepository.findWithProductByOrderIdIn(orders.stream().map(CustomerOrder::getId).toList())
                                .stream()
                                .collect(Collectors.groupingBy(
                                                item -> item.getOrder().getId(),
                                                Collectors.mapping(this::mapOrderItemToResponse, Collectors.toList())
                                ));
        }

        private PaymentResponse toPaymentResponse(Payment payment) {
                if (payment == null) {
                        return null;
                }

                return new PaymentResponse(
                                payment.getId(),
                                payment.getOrder().getId(),
                                payment.getPaymentMethod(),
                                payment.getPaymentStatus(),
                                payment.getProvider(),
                                payment.getProviderOrderId(),
                                payment.getProviderPaymentId(),
                                null,
                                payment.getAmount(),
                                payment.getCurrency(),
                                payment.getCreatedAt(),
                                payment.getUpdatedAt()
                );
        }

        private CustomerOrderResponse toResponse(CustomerOrder order, PaymentResponse paymentResponse, List<OrderItemResponse> items) {
                return new CustomerOrderResponse(
                                order.getId(),
                                order.getUser().getId(),
                                order.getUser().getUsername(),
                                order.getContact(),
                                order.getTotalAmount(),
                                order.getSavedAddress() != null ? order.getSavedAddress().getId() : null,
                                order.getDeliveryAddress(),
                                order.getDeliveryLandmark(),
                                order.getDeliveryCity(),
                                order.getDeliveryState(),
                                order.getDeliveryPostalCode(),
                                order.getDeliveryLatitude(),
                                order.getDeliveryLongitude(),
                                order.getDeliveryPlaceId(),
                                order.getOrderStatus(),
                                order.getCreatedAt(),
                                order.getUpdatedAt(),
                                items,
                                paymentResponse,
                                order.getExpiresAt()
                );
        }

        private OrderItemResponse mapOrderItemToResponse(OrderItem orderItem) {
                return new OrderItemResponse(
                                orderItem.getId(),
                                orderItem.getProduct().getId(),
                                orderItem.getProduct().getName(),
                                orderItem.getQuantity(),
                                orderItem.getUnitPrice(),
                                orderItem.getSubtotal()
                );
        }
}
