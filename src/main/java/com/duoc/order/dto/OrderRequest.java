package com.duoc.order.dto;

import java.util.List;

import com.duoc.order.model.PaymentMethod;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record OrderRequest(

        @NotEmpty(message = "El pedido debe tener al menos un álbum")
        List<@NotNull(message = "El ítem es obligatorio") @Valid OrderItemRequest> items,

        @NotNull(message = "Los datos de despacho son obligatorios")
        @Valid
        ShippingDetails shipping,

        @NotNull(message = "El método de pago es obligatorio")
        PaymentMethod paymentMethod) {
}
