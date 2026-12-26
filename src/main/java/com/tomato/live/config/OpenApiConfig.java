package com.tomato.live.config;

import com.tomato.live.common.dto.ErrorResponse;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.core.converter.AnnotatedType;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String ERROR_SCHEMA_NAME = "ErrorResponse";

    private static final String ERROR_SCHEMA_REF =
            "#/components/schemas/" + ERROR_SCHEMA_NAME;

    @Bean
    public OpenAPI tomatoLiveOpenAPI() {

        return new OpenAPI()
                .info(new Info()
                        .title("Tomato Live API")
                        .version("1.0.0")
                        .description("""
                                Order Dispatch and Live Tracking Backend.

                                Supports JWT authentication, role-based
                                authorization, order lifecycle management,
                                secure payment webhooks, asynchronous rider
                                dispatch, real-time SSE tracking, dynamic ETA,
                                AI-powered customer support, order batching,
                                surge-aware assignment and rate limiting.
                                """))
                .components(new Components()
                        .addSecuritySchemes(
                                "bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description(
                                                "Enter your JWT access token"
                                        )
                        ));
    }

    @Bean
    public OpenApiCustomizer errorResponseCustomizer() {

        return openApi -> {

            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }

            // Generate the schema from the actual error DTO.
            ResolvedSchema resolvedSchema =
                    ModelConverters.getInstance()
                            .resolveAsResolvedSchema(
                                    new AnnotatedType(ErrorResponse.class)
                                            .resolveAsRef(true)
                            );

            // Register the error schema and referenced schemas.
            resolvedSchema.referencedSchemas.forEach(
                    (name, schema) ->
                            openApi.getComponents()
                                    .addSchemas(name, schema)
            );

            if (openApi.getPaths() == null) {
                return;
            }

            // Standardize documented client and server errors.
            openApi.getPaths().values().forEach(pathItem ->

                    pathItem.readOperations().forEach(operation -> {

                        if (operation.getResponses() == null) {
                            return;
                        }

                        operation.getResponses().forEach(
                                (statusCode, response) -> {

                                    if (!isErrorStatus(statusCode)) {
                                        return;
                                    }

                                    response.setContent(
                                            new Content().addMediaType(
                                                    "application/json",
                                                    new MediaType().schema(
                                                            new Schema<>()
                                                                    .$ref(ERROR_SCHEMA_REF)
                                                    )
                                            )
                                    );
                                }
                        );
                    })
            );
        };
    }

    private boolean isErrorStatus(String statusCode) {

        if (statusCode == null) {
            return false;
        }

        return statusCode.matches("[45][0-9]{2}")
                || "4XX".equals(statusCode)
                || "5XX".equals(statusCode);
    }
}