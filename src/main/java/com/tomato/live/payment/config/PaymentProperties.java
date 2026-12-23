package com.tomato.live.payment.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "tomato.payment")
public record PaymentProperties(

        @NotBlank
        String webhookSecret,

        @Positive
        long timestampToleranceSeconds

) {
}