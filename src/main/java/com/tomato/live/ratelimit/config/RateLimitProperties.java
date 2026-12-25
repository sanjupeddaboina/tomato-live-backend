package com.tomato.live.ratelimit.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "tomato.rate-limit")
public record RateLimitProperties(

        boolean enabled,

        @Min(1)
        int windowSeconds,

        @Min(1)
        int loginLimit,

        @Min(1)
        int registrationLimit,

        @Min(1)
        int orderCreationLimit,

        @Min(1)
        int riderLocationLimit,

        @Min(1)
        int aiSupportLimit,

        @Min(1)
        int defaultLimit

) {
}