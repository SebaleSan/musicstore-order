package com.duoc.order.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AlbumStock(Long idAlbum, String artist, String title, Long price) {
}
