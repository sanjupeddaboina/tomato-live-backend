package com.tomato.live.order.controller;

import com.tomato.live.order.dto.CreateOrderRequest;
import com.tomato.live.order.dto.OrderResponse;
import com.tomato.live.order.dto.UpdateOrderStatusRequest;
import com.tomato.live.order.service.OrderLifecycleService;
import com.tomato.live.order.service.OrderService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Tag(
        name = "Orders",
        description = "Order creation, retrieval and lifecycle management"
)
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private final OrderService orderService;
    private final OrderLifecycleService orderLifecycleService;

    @Operation(
            summary = "Create an order",
            description = """
                    Creates a new order for the authenticated customer.

                    The Idempotency-Key header is required by the
                    application's order creation business rules.

                    Reusing the same key with the same request prevents
                    duplicate order creation.

                    Newly created orders begin in the PLACED state.
                    Successful payment is required before a restaurant
                    can accept an order.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Order created or existing idempotent order returned")
    @ApiResponse(responseCode = "400", description = "Invalid order request or idempotency key")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Customer role required")
    @ApiResponse(responseCode = "404", description = "Referenced resource not found")
    @ApiResponse(responseCode = "409", description = "Idempotency or business conflict")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<OrderResponse> createOrder(

            @Parameter(
                    name = "Idempotency-Key",
                    in = ParameterIn.HEADER,
                    required = true,
                    description = """
                            Unique client-generated key for an order request.
                            Reuse the same key when retrying the same request.
                            """,
                    example = "order-550e8400-e29b-41d4-a716-446655440000"
            )
            @RequestHeader(
                    value = "Idempotency-Key",
                    required = false
            )
            String idempotencyKey,

            @Valid
            @RequestBody
            CreateOrderRequest request) {

        OrderResponse response =
                orderService.createOrder(
                        idempotencyKey,
                        request
                );

        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Get order details",
            description = """
                    Returns the current order details, lifecycle status,
                    payment information and rider assignment information.

                    Access is restricted according to the authenticated
                    actor's role and relationship to the order.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Order details retrieved")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Order access denied")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<OrderResponse> getOrder(

            @Parameter(description = "Order identifier")
            @PathVariable("id") UUID orderId) {

        return ResponseEntity.ok(
                orderLifecycleService.getOrder(orderId)
        );
    }

    @Operation(
            summary = "Update order status",
            description = """
                    Updates an order according to the permitted lifecycle.

                    Normal lifecycle:
                    PLACED -> ACCEPTED -> READY -> PICKED_UP -> DELIVERED.

                    ACCEPTED requires successful payment.

                    Restaurants manage ACCEPTED and READY transitions.
                    Assigned riders manage PICKED_UP and DELIVERED transitions.

                    Cancellation is permitted only according to the
                    applicable actor permissions and lifecycle rules.

                    Paid cancelled orders are marked as requiring a refund.

                    READY orders trigger asynchronous rider dispatch.

                    Batch pickup and delivery sequencing rules apply
                    when a rider is assigned multiple compatible orders.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Order status updated")
    @ApiResponse(responseCode = "400", description = "Invalid status request")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Role or ownership violation")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "409", description = "Invalid transition or business conflict")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @PostMapping("/{id}/status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<OrderResponse> updateStatus(

            @Parameter(description = "Order identifier")
            @PathVariable("id") UUID orderId,

            @Valid
            @RequestBody
            UpdateOrderStatusRequest request) {

        return ResponseEntity.ok(
                orderLifecycleService.updateStatus(
                        orderId,
                        request
                )
        );
    }
}