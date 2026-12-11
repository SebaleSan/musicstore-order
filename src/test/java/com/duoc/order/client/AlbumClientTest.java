package com.duoc.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.order.dto.OrderItemRequest;
import com.duoc.order.error.ResourceNotFoundException;
import com.duoc.order.security.ServiceTokenIssuer;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

@DisplayName("AlbumClient")
class AlbumClientTest {

    private static final String URL = "http://album" + AlbumClient.STOCK_PATH;
    private static final SecretKey KEY = new SecretKeySpec(
            "test-secret-with-at-least-32-bytes!!".getBytes(StandardCharsets.UTF_8), "HmacSHA256");

    private MockRestServiceServer server;
    private AlbumClient albumClient;
    private List<OrderItemRequest> items;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        ServiceTokenIssuer serviceTokens = new ServiceTokenIssuer(
                new NimbusJwtEncoder(new ImmutableSecret<>(KEY)), "musicstore-order");
        albumClient = new AlbumClient(builder, "http://album", serviceTokens);
        items = List.of(new OrderItemRequest(3L, 2));
    }

    @AfterEach
    void tearDown() {
        server.verify();
    }

    @Test
    @DisplayName("Should call the catalog with a short-lived order service token, not a customer token")
    void shouldDecreaseStockWithServiceToken() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> {
                    String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
                    assertTrue(header != null && header.startsWith("Bearer "));
                    Jwt token = NimbusJwtDecoder.withSecretKey(KEY).macAlgorithm(MacAlgorithm.HS256).build()
                            .decode(header.substring("Bearer ".length()));
                    assertEquals("musicstore-order", token.getClaimAsString("iss"));
                    assertEquals(ServiceTokenIssuer.SERVICE_NAME, token.getSubject());
                    assertEquals(List.of(ServiceTokenIssuer.SERVICE_ROLE), token.getClaimAsStringList("roles"));
                    assertTrue(Duration.between(token.getIssuedAt(), token.getExpiresAt()).toSeconds() <= 60);
                })
                .andExpect(content().json("{\"items\":[{\"albumId\":3,\"quantity\":2}]}"))
                .andRespond(withSuccess("[{\"idAlbum\":3,\"artist\":\"Dir en grey\",\"title\":\"Uroboros\","
                        + "\"year\":2008,\"genre\":\"Progressive Metal\",\"price\":44990,\"stock\":10}]",
                        MediaType.APPLICATION_JSON));

        List<AlbumStock> albums = albumClient.decreaseStock(items);

        assertEquals(List.of(new AlbumStock(3L, "Dir en grey", "Uroboros", 44990L)), albums);
    }

    @Test
    @DisplayName("Should report not found when the album does not exist")
    void shouldReportUnknownAlbum() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":404,\"message\":\"Álbum no encontrado con id: 3\",\"path\":\"/x\"}"));

        ResourceNotFoundException error = assertThrows(ResourceNotFoundException.class,
                () -> albumClient.decreaseStock(items));

        assertEquals("Álbum no encontrado con id: 3", error.getMessage());
    }

    @Test
    @DisplayName("Should report a conflict when the stock is not enough")
    void shouldReportInsufficientStock() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":409,\"message\":\"Stock insuficiente para Uroboros\",\"path\":\"/x\"}"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> albumClient.decreaseStock(items));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Stock insuficiente para Uroboros", error.getReason());
    }

    @Test
    @DisplayName("Should report the catalog as unavailable when it fails")
    void shouldReportCatalogFailure() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> albumClient.decreaseStock(items));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }

    @Test
    @DisplayName("Should report the catalog as unavailable when it cannot be reached")
    void shouldReportUnreachableCatalog() {
        server.expect(requestTo(URL)).andRespond(withException(new IOException("Connection refused")));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> albumClient.decreaseStock(items));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }
}
