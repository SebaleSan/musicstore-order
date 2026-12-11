package com.duoc.order.dto;

import java.time.Instant;
import java.util.List;

import com.duoc.order.model.PaymentMethod;
import com.duoc.order.model.PurchaseOrder;

public record OrderResponse(Long id, String username, Instant orderDate, Long total, PaymentMethod paymentMethod,
                            String paymentReference, ShippingDetails shipping, List<OrderItemResponse> items) {

    public static OrderResponse from(PurchaseOrder order) {
        return new OrderResponse(
                order.getIdOrder(),
                order.getUsername(),
                order.getOrderDate(),
                order.getTotal(),
                order.getPaymentMethod(),
                order.getPaymentReference(),
                new ShippingDetails(
                        order.getShippingFullName(),
                        order.getShippingPhone(),
                        order.getShippingAddress(),
                        order.getShippingCity(),
                        order.getShippingRegion()),
                order.getItems().stream().map(OrderItemResponse::from).toList());
    }
}
