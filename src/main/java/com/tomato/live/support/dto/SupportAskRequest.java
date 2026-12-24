package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SupportAskRequest(

        @NotBlank(message = "Question is required")
        @Size(max = 1000,
                message = "Question must not exceed 1000 characters")
        String question,

        @JsonProperty("order_id")
        UUID orderId

) {
}