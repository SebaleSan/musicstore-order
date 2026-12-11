package com.duoc.order.client;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.order.dto.OrderItemRequest;
import com.duoc.order.error.ErrorResponse;
import com.duoc.order.error.ResourceNotFoundException;
import com.duoc.order.security.ServiceTokenIssuer;

@Component
public class AlbumClient {

    static final String STOCK_PATH = "/api/albums/stock/decrease";
    static final String UNAVAILABLE = "El servicio de catálogo no está disponible";

    private final RestClient client;
    private final ServiceTokenIssuer serviceTokens;

    @Autowired
    public AlbumClient(@Value("${app.albums.url}") String albumsUrl, ServiceTokenIssuer serviceTokens) {
        this(RestClient.builder().requestFactory(timeouts()), albumsUrl, serviceTokens);
    }

    AlbumClient(RestClient.Builder builder, String albumsUrl, ServiceTokenIssuer serviceTokens) {
        this.client = builder.baseUrl(albumsUrl).build();
        this.serviceTokens = serviceTokens;
    }

    public List<AlbumStock> decreaseStock(List<OrderItemRequest> items) {
        try {
            List<AlbumStock> albums = client.post()
                    .uri(STOCK_PATH)
                    .headers(headers -> headers.setBearerAuth(serviceTokens.issue()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("items", items))
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<AlbumStock>>() {
                    });
            if (albums == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
            }
            return albums;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException(messageOf(ex, "Álbum no encontrado"));
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, messageOf(ex, "Stock insuficiente"));
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE, ex);
        }
    }

    private static String messageOf(HttpClientErrorException ex, String fallback) {
        try {
            ErrorResponse body = ex.getResponseBodyAs(ErrorResponse.class);
            return body == null || body.message() == null ? fallback : body.message();
        } catch (RuntimeException unreadable) {
            return fallback;
        }
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return requestFactory;
    }
}
