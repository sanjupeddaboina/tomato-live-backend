package com.tomato.live.eval.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record EvalActorsRequest(

        @NotNull(message = "Rider count is required")
        @PositiveOrZero(message = "Rider count cannot be negative")
        Integer riders,

        @NotNull(message = "Restaurant count is required")
        @PositiveOrZero(message = "Restaurant count cannot be negative")
        Integer restaurants,

        @NotNull(message = "Customer count is required")
        @PositiveOrZero(message = "Customer count cannot be negative")
        Integer customers,

        @Valid
        @NotNull(message = "Location is required")
        NearLocation near,

        @JsonProperty("rider_capacity")
        @NotNull(message = "Rider capacity is required")
        @Positive(message = "Rider capacity must be greater than zero")
        Integer riderCapacity

) {

    public record NearLocation(

            @NotNull(message = "Latitude is required")
            @DecimalMin(value = "-85.05112878",
                    message = "Latitude is below the supported range")
            @DecimalMax(value = "85.05112878",
                    message = "Latitude exceeds the supported range")
            Double lat,

            @NotNull(message = "Longitude is required")
            @DecimalMin(value = "-180.0",
                    message = "Longitude must be at least -180")
            @DecimalMax(value = "180.0",
                    message = "Longitude must not exceed 180")
            Double lng

    ) {
    }
}