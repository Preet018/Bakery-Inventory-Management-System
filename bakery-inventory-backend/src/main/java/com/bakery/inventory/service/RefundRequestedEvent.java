package com.bakery.inventory.service;

/** Published when an order's captured payment must be returned; handled after the transaction commits. */
public record RefundRequestedEvent(Integer orderId) {
}
