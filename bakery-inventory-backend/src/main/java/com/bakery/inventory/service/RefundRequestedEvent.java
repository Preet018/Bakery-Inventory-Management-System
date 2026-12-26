package com.bakery.inventory.service;

/**
 * Published when an order's captured payment must be returned; handled after the transaction commits.
 *
 * @param reason the email that explains it to the customer
 */
public record RefundRequestedEvent(Integer orderId, OrderEmail.Type reason) {
}
