package com.tomato.live.order.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(

        @NotNull
        @JsonProperty("restaurant_id")
        UUID restaurantId,

        @NotEmpty
        @Size(max = 100)
        List<@NotNull @Valid ItemRequest> items,

        @NotNull
        @Valid
        LocationRequest drop

) {

    public record ItemRequest(

            @NotBlank
            @Size(max = 150)
            String name,

            @NotNull
            @Min(1)
            @Max(100)
            Integer quantity,

            @NotNull
            @DecimalMin("0.01")
            @Digits(integer = 10, fraction = 2)
            @JsonProperty("unit_price")
            BigDecimal unitPrice

    ) {
    }

    public record LocationRequest(

            @NotNull
            @DecimalMin("-85.05112878")
            @DecimalMax("85.05112878")
            Double lat,

            @NotNull
            @DecimalMin("-180.0")
            @DecimalMax("180.0")
            Double lng

    ) {
    }
}