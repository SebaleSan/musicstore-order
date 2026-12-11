package com.duoc.order.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.order.client.AlbumClient;
import com.duoc.order.client.AlbumStock;
import com.duoc.order.dto.OrderItemRequest;
import com.duoc.order.dto.OrderRequest;
import com.duoc.order.dto.OrderResponse;
import com.duoc.order.dto.ShippingDetails;
import com.duoc.order.error.ResourceNotFoundException;
import com.duoc.order.model.OrderItem;
import com.duoc.order.model.PurchaseOrder;
import com.duoc.order.repository.PurchaseOrderRepository;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String REFERENCE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int REFERENCE_LENGTH = 8;

    private final PurchaseOrderRepository orderRepository;
    private final AlbumClient albumClient;
    private final SecureRandom random = new SecureRandom();

    public OrderService(PurchaseOrderRepository orderRepository, AlbumClient albumClient) {
        this.orderRepository = orderRepository;
        this.albumClient = albumClient;
    }

    @Transactional
    public OrderResponse create(String username, String token, OrderRequest request) {
        rejectRepeatedAlbums(request.items());
        Map<Long, AlbumStock> albums = albumClient.decreaseStock(token, request.items()).stream()
                .collect(Collectors.toMap(AlbumStock::idAlbum, Function.identity()));

        ShippingDetails shipping = request.shipping();
        PurchaseOrder order = PurchaseOrder.builder()
                .username(username)
                .orderDate(Instant.now())
                .paymentMethod(request.paymentMethod())
                .paymentReference(newPaymentReference())
                .shippingFullName(shipping.fullName())
                .shippingPhone(shipping.phone())
                .shippingAddress(shipping.address())
                .shippingCity(shipping.city())
                .shippingRegion(shipping.region())
                .build();
        request.items().forEach(item -> order.addItem(toOrderItem(albums.get(item.albumId()), item)));
        order.setTotal(order.getItems().stream().mapToLong(item -> item.getUnitPrice() * item.getQuantity()).sum());

        PurchaseOrder created = orderRepository.save(order);
        log.info("Order created: {} by {}", created.getIdOrder(), username);
        return OrderResponse.from(created);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> findByUsername(String username) {
        return orderRepository.findByUsernameOrderByOrderDateDesc(username).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> findAll() {
        return orderRepository.findAllByOrderByOrderDateDesc().stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse findById(Long id, String username, boolean admin) {
        return orderRepository.findById(id)
                .filter(order -> admin || order.getUsername().equals(username))
                .map(OrderResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado con id: " + id));
    }

    private static void rejectRepeatedAlbums(List<OrderItemRequest> items) {
        Set<Long> seen = new HashSet<>();
        if (!items.stream().allMatch(item -> seen.add(item.albumId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El pedido no puede repetir álbumes");
        }
    }

    private static OrderItem toOrderItem(AlbumStock album, OrderItemRequest item) {
        if (album == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de catálogo no devolvió el álbum " + item.albumId());
        }
        return OrderItem.builder()
                .albumId(album.idAlbum())
                .albumTitle(album.title())
                .artist(album.artist())
                .unitPrice(album.price())
                .quantity(item.quantity())
                .build();
    }

    private String newPaymentReference() {
        StringBuilder reference = new StringBuilder("PAY-");
        for (int i = 0; i < REFERENCE_LENGTH; i++) {
            reference.append(REFERENCE_CHARS.charAt(random.nextInt(REFERENCE_CHARS.length())));
        }
        return reference.toString();
    }
}
