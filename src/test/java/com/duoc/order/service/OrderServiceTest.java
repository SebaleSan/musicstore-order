package com.duoc.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.order.client.AlbumClient;
import com.duoc.order.client.AlbumStock;
import com.duoc.order.dto.OrderItemRequest;
import com.duoc.order.dto.OrderRequest;
import com.duoc.order.dto.OrderResponse;
import com.duoc.order.dto.ShippingDetails;
import com.duoc.order.error.ResourceNotFoundException;
import com.duoc.order.model.OrderItem;
import com.duoc.order.model.PaymentMethod;
import com.duoc.order.model.PurchaseOrder;
import com.duoc.order.repository.PurchaseOrderRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("OrderService")
class OrderServiceTest {

    private static final String TOKEN = "user-token";

    @Mock
    private PurchaseOrderRepository orderRepository;

    @Mock
    private AlbumClient albumClient;

    @InjectMocks
    private OrderService orderService;

    @Captor
    private ArgumentCaptor<PurchaseOrder> savedOrder;

    private ShippingDetails shipping;
    private List<OrderItemRequest> items;
    private PurchaseOrder storedOrder;

    @BeforeEach
    void setUp() {
        shipping = new ShippingDetails("Ana Pérez", "912345678", "Av. Siempre Viva 123", "Santiago",
                "Metropolitana de Santiago");
        items = List.of(new OrderItemRequest(3L, 2), new OrderItemRequest(7L, 1));
        storedOrder = PurchaseOrder.builder()
                .idOrder(15L)
                .username("user1")
                .orderDate(Instant.parse("2026-12-08T15:30:00Z"))
                .total(17990L)
                .paymentMethod(PaymentMethod.CARD)
                .paymentReference("PAY-ABCD2345")
                .shippingFullName("Ana Pérez")
                .shippingPhone("912345678")
                .shippingAddress("Av. Siempre Viva 123")
                .shippingCity("Santiago")
                .shippingRegion("Metropolitana de Santiago")
                .build();
        storedOrder.addItem(OrderItem.builder()
                .albumId(3L).albumTitle("Uroboros").artist("Dir en grey").unitPrice(17990L).quantity(1)
                .build());
    }

    @AfterEach
    void tearDown() {
        verifyNoMoreInteractions(orderRepository, albumClient);
    }

    @Test
    @DisplayName("Should create an order with the album prices, the total and a payment reference")
    void shouldCreateOrderWithAlbumPrices() {
        given(albumClient.decreaseStock(TOKEN, items)).willReturn(List.of(
                new AlbumStock(7L, "The Gazette", "Nil", 32990L),
                new AlbumStock(3L, "Dir en grey", "Uroboros", 44990L)));
        given(orderRepository.save(any(PurchaseOrder.class))).willAnswer(invocation -> {
            PurchaseOrder order = invocation.getArgument(0);
            order.setIdOrder(15L);
            return order;
        });

        OrderResponse response = orderService.create("user1", TOKEN,
                new OrderRequest(items, shipping, PaymentMethod.TRANSFER));

        then(albumClient).should().decreaseStock(TOKEN, items);
        then(orderRepository).should().save(savedOrder.capture());
        PurchaseOrder order = savedOrder.getValue();
        assertEquals("user1", order.getUsername());
        assertEquals(2 * 44990L + 32990L, order.getTotal());
        assertEquals(PaymentMethod.TRANSFER, order.getPaymentMethod());
        assertTrue(order.getPaymentReference().matches("PAY-[A-Z2-9]{8}"));
        assertEquals("Metropolitana de Santiago", order.getShippingRegion());
        assertEquals(15L, response.id());
        assertEquals("Uroboros", response.items().get(0).title());
        assertEquals(44990L, response.items().get(0).unitPrice());
        assertEquals(2, response.items().get(0).quantity());
    }

    @Test
    @DisplayName("Should not create an order that repeats an album")
    void shouldNotCreateOrderWithRepeatedAlbums() {
        List<OrderItemRequest> repeated = List.of(new OrderItemRequest(3L, 1), new OrderItemRequest(3L, 2));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> orderService.create("user1", TOKEN, new OrderRequest(repeated, shipping, PaymentMethod.CARD)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    @DisplayName("Should not save the order when the catalog rejects the stock")
    void shouldNotSaveOrderWhenStockIsRejected() {
        given(albumClient.decreaseStock(TOKEN, items))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuficiente"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> orderService.create("user1", TOKEN, new OrderRequest(items, shipping, PaymentMethod.CARD)));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        then(albumClient).should().decreaseStock(TOKEN, items);
    }

    @Test
    @DisplayName("Should list only the orders of the given user")
    void shouldListOrdersOfUser() {
        given(orderRepository.findByUsernameOrderByOrderDateDesc("user1")).willReturn(List.of(storedOrder));

        List<OrderResponse> orders = orderService.findByUsername("user1");

        assertEquals(1, orders.size());
        assertEquals("user1", orders.get(0).username());
        then(orderRepository).should().findByUsernameOrderByOrderDateDesc("user1");
    }

    @Test
    @DisplayName("Should list the orders of every user")
    void shouldListAllOrders() {
        given(orderRepository.findAllByOrderByOrderDateDesc()).willReturn(List.of(storedOrder));

        assertEquals(1, orderService.findAll().size());
        then(orderRepository).should().findAllByOrderByOrderDateDesc();
    }

    @Test
    @DisplayName("Should return an order to its owner")
    void shouldReturnOrderToOwner() {
        given(orderRepository.findById(15L)).willReturn(Optional.of(storedOrder));

        OrderResponse response = orderService.findById(15L, "user1", false);

        assertEquals("PAY-ABCD2345", response.paymentReference());
        then(orderRepository).should().findById(15L);
    }

    @Test
    @DisplayName("Should return any order to an admin")
    void shouldReturnAnyOrderToAdmin() {
        given(orderRepository.findById(15L)).willReturn(Optional.of(storedOrder));

        assertEquals(15L, orderService.findById(15L, "admin", true).id());
        then(orderRepository).should().findById(15L);
    }

    @Test
    @DisplayName("Should not reveal the order of another user")
    void shouldNotRevealOrderOfAnotherUser() {
        given(orderRepository.findById(15L)).willReturn(Optional.of(storedOrder));

        assertThrows(ResourceNotFoundException.class, () -> orderService.findById(15L, "user2", false));
        then(orderRepository).should().findById(15L);
    }

    @Test
    @DisplayName("Should not find an order that does not exist")
    void shouldNotFindUnknownOrder() {
        given(orderRepository.findById(99L)).willReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> orderService.findById(99L, "admin", true));
        then(orderRepository).should().findById(99L);
    }
}
