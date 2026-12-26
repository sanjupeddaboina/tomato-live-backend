package com.tomato.live.support.controller;

import com.tomato.live.support.dto.SupportAskRequest;
import com.tomato.live.support.dto.SupportAskResponse;
import com.tomato.live.support.service.SupportAiService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
@RequiredArgsConstructor
@Tag(
        name = "AI Customer Support",
        description = "Order-aware AI assistance and delivery delay explanations"
)
@SecurityRequirement(name = "bearerAuth")
public class SupportController {

    private final SupportAiService supportAiService;

    @Operation(
            summary = "Ask a question about an order",
            description = """
                    Provides AI-assisted customer support using verified
                    order information.

                    Supported questions include:
                    - Where is my order?
                    - Why is my order late?

                    The AI uses backend tool calls to retrieve actual
                    order status, delivery information and delay evidence.

                    Responses are grounded in verified order data rather
                    than invented delivery statuses.

                    Customers can access only their own orders.

                    When sufficient delay evidence is unavailable,
                    the delay reason may be classified as UNKNOWN.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Support response generated")
    @ApiResponse(responseCode = "400", description = "Invalid support request")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Role or order ownership violation")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "429", description = "AI support rate limit exceeded")
    @PostMapping("/ask")
    @PreAuthorize("hasRole('CUSTOMER')")
    public SupportAskResponse ask(
            @Valid @RequestBody SupportAskRequest request
    ) {

        return supportAiService.generateAnswer(request);
    }
}