package com.duoc.order.dto;

import com.duoc.order.model.OrderItem;

public record OrderItemResponse(Long albumId, String title, String artist, Long unitPrice, Integer quantity) {

    public static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(
                item.getAlbumId(),
                item.getAlbumTitle(),
                item.getArtist(),
                item.getUnitPrice(),
                item.getQuantity());
    }
}
