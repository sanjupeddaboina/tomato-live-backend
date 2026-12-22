package com.tomato.live.eval;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tomato.eval")
public record EvalProperties(
        boolean enabled
) {
}