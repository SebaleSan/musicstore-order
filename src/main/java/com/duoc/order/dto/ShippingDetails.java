package com.duoc.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ShippingDetails(

        @NotBlank(message = "El nombre es obligatorio")
        @Size(min = 3, max = 100, message = "El nombre debe tener entre 3 y 100 caracteres")
        String fullName,

        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "9\\d{8}", message = "El teléfono debe tener 9 dígitos y comenzar con 9")
        String phone,

        @NotBlank(message = "La dirección es obligatoria")
        @Size(min = 5, max = 150, message = "La dirección debe tener entre 5 y 150 caracteres")
        String address,

        @NotBlank(message = "La comuna es obligatoria")
        @Size(min = 3, max = 60, message = "La comuna debe tener entre 3 y 60 caracteres")
        String city,

        @NotBlank(message = "La región es obligatoria")
        @Pattern(regexp = ShippingDetails.REGIONS, message = "La región no es válida")
        String region) {

    public static final String REGIONS = "Arica y Parinacota|Tarapacá|Antofagasta|Atacama|Coquimbo|Valparaíso"
            + "|Metropolitana de Santiago|Libertador General Bernardo O'Higgins|Maule|Ñuble|Biobío"
            + "|La Araucanía|Los Ríos|Los Lagos|Aysén del General Carlos Ibáñez del Campo"
            + "|Magallanes y de la Antártica Chilena";

    public ShippingDetails {
        fullName = trim(fullName);
        phone = trim(phone);
        address = trim(address);
        city = trim(city);
        region = trim(region);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
