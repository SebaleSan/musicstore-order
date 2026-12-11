package com.duoc.order.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
public class ServiceTokenIssuer {

    public static final String SERVICE_NAME = "order-service";
    public static final String SERVICE_ROLE = "ORDER_SERVICE";
    private static final Duration TTL = Duration.ofSeconds(60);

    private final JwtEncoder encoder;
    private final String issuer;

    public ServiceTokenIssuer(JwtEncoder encoder, @Value("${jwt.service-issuer}") String issuer) {
        this.encoder = encoder;
        this.issuer = issuer;
    }

    public String issue() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(SERVICE_NAME)
                .issuedAt(now)
                .expiresAt(now.plus(TTL))
                .claim("roles", List.of(SERVICE_ROLE))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
