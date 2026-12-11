package com.duoc.order.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.order.dto.OrderItemResponse;
import com.duoc.order.dto.OrderRequest;
import com.duoc.order.dto.OrderResponse;
import com.duoc.order.dto.ShippingDetails;
import com.duoc.order.model.PaymentMethod;
import com.duoc.order.security.JwtConfig;
import com.duoc.order.security.SecurityConfig;
import com.duoc.order.service.OrderService;

@WebMvcTest(controllers = OrderController.class, properties = {
        "jwt.secret=test-secret-with-at-least-32-bytes!!",
        "jwt.issuer=musicstore-user"
})
@Import({SecurityConfig.class, JwtConfig.class})
@DisplayName("Order endpoints")
class OrderControllerTest {

    private static final String VALID_ORDER = """
            {
              "items": [{ "albumId": 3, "quantity": 2 }],
              "shipping": {
                "fullName": "  Ana Pérez  ",
                "phone": " 912345678 ",
                "address": "  Av. Siempre Viva 123 ",
                "city": " Santiago ",
                "region": "Metropolitana de Santiago"
              },
              "paymentMethod": "CARD"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    private RequestPostProcessor userToken;
    private RequestPostProcessor adminToken;
    private OrderResponse order;

    @BeforeEach
    void setUp() {
        userToken = jwt().jwt(token -> token.subject("user1").tokenValue("user-token"))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
        adminToken = jwt().jwt(token -> token.subject("admin"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        order = new OrderResponse(15L, "user1", Instant.parse("2026-12-08T15:30:00Z"), 89980L, PaymentMethod.CARD,
                "PAY-ABCD2345",
                new ShippingDetails("Ana Pérez", "912345678", "Av. Siempre Viva 123", "Santiago",
                        "Metropolitana de Santiago"),
                List.of(new OrderItemResponse(3L, "Uroboros", "Dir en grey", 44990L, 2)));
    }

    @AfterEach
    void tearDown() {
        verifyNoMoreInteractions(orderService);
    }

    @Test
    @DisplayName("Should create the order for the token owner with the shipping fields trimmed")
    void shouldCreateOrderForTokenOwner() throws Exception {
        given(orderService.create(eq("user1"), eq("user-token"), any(OrderRequest.class))).willReturn(order);

        mockMvc.perform(post("/api/orders").with(userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ORDER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(15))
                .andExpect(jsonPath("$.total").value(89980))
                .andExpect(jsonPath("$.items[0].title").value("Uroboros"));

        ArgumentCaptor<OrderRequest> request = ArgumentCaptor.forClass(OrderRequest.class);
        then(orderService).should().create(eq("user1"), eq("user-token"), request.capture());
        ShippingDetails shipping = request.getValue().shipping();
        assertEquals("Ana Pérez", shipping.fullName());
        assertEquals("912345678", shipping.phone());
        assertEquals("Av. Siempre Viva 123", shipping.address());
        assertEquals("Santiago", shipping.city());
    }

    @Test
    @DisplayName("Should not accept shipping fields that are too short once trimmed")
    void shouldNotAcceptFieldsShortAfterTrim() throws Exception {
        String body = VALID_ORDER.replace("  Ana Pérez  ", "  Al     ").replace(" Santiago ", "     ");

        mockMvc.perform(post("/api/orders").with(userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['shipping.fullName']").exists())
                .andExpect(jsonPath("$.fields['shipping.city']").exists());
    }

    @Test
    @DisplayName("Should not accept an order without items, with a bad phone or an unknown region")
    void shouldNotAcceptInvalidOrder() throws Exception {
        String body = VALID_ORDER.replace("[{ \"albumId\": 3, \"quantity\": 2 }]", "[]")
                .replace(" 912345678 ", "812345678")
                .replace("Metropolitana de Santiago", "Mendoza");

        mockMvc.perform(post("/api/orders").with(userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Solicitud inválida"))
                .andExpect(jsonPath("$.fields.items").value("El pedido debe tener al menos un álbum"))
                .andExpect(jsonPath("$.fields['shipping.phone']").exists())
                .andExpect(jsonPath("$.fields['shipping.region']").value("La región no es válida"));
    }

    @Test
    @DisplayName("Should not accept a quantity lower than one")
    void shouldNotAcceptZeroQuantity() throws Exception {
        String body = VALID_ORDER.replace("\"quantity\": 2", "\"quantity\": 0");

        mockMvc.perform(post("/api/orders").with(userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['items[0].quantity']").value("La cantidad debe ser al menos 1"));
    }

    @Test
    @DisplayName("Should return the conflict message when the stock is not enough")
    void shouldReturnConflictWhenStockIsNotEnough() throws Exception {
        given(orderService.create(eq("user1"), eq("user-token"), any(OrderRequest.class)))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuficiente para Uroboros"));

        mockMvc.perform(post("/api/orders").with(userToken)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ORDER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Stock insuficiente para Uroboros"));

        then(orderService).should().create(eq("user1"), eq("user-token"), any(OrderRequest.class));
    }

    @Test
    @DisplayName("Should not let an admin place an order")
    void shouldNotLetAdminPlaceOrder() throws Exception {
        mockMvc.perform(post("/api/orders").with(adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ORDER))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should not place an order without a token")
    void shouldNotPlaceOrderWithoutToken() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(VALID_ORDER))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should list the orders of the token owner")
    void shouldListOrdersOfTokenOwner() throws Exception {
        given(orderService.findByUsername("user1")).willReturn(List.of(order));

        mockMvc.perform(get("/api/orders/mine").with(userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].paymentReference").value("PAY-ABCD2345"));

        then(orderService).should().findByUsername("user1");
    }

    @Test
    @DisplayName("Should let an admin list every order")
    void shouldLetAdminListAllOrders() throws Exception {
        given(orderService.findAll()).willReturn(List.of(order));

        mockMvc.perform(get("/api/orders").with(adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("user1"));

        then(orderService).should().findAll();
    }

    @Test
    @DisplayName("Should not let a user list every order")
    void shouldNotLetUserListAllOrders() throws Exception {
        mockMvc.perform(get("/api/orders").with(userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should look up a single order as its owner")
    void shouldLookUpOrderAsOwner() throws Exception {
        given(orderService.findById(15L, "user1", false)).willReturn(order);

        mockMvc.perform(get("/api/orders/15").with(userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shipping.city").value("Santiago"));

        then(orderService).should().findById(15L, "user1", false);
    }

    @Test
    @DisplayName("Should look up a single order as admin")
    void shouldLookUpOrderAsAdmin() throws Exception {
        given(orderService.findById(15L, "admin", true)).willReturn(order);

        mockMvc.perform(get("/api/orders/15").with(adminToken))
                .andExpect(status().isOk());

        then(orderService).should().findById(15L, "admin", true);
    }
}
