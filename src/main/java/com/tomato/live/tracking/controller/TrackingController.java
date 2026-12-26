package com.tomato.live.tracking.controller;

import com.tomato.live.tracking.service.TrackingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Tag(
        name = "Live Order Tracking",
        description = "Real-time order tracking through Server-Sent Events"
)
@SecurityRequirement(name = "bearerAuth")
public class TrackingController {

    private final TrackingService trackingService;

    @Operation(
            summary = "Subscribe to live order tracking",
            description = """
                    Opens a persistent Server-Sent Events (SSE)
                    connection for the requested order.

                    The response content type is text/event-stream.

                    The stream provides an initial tracking snapshot
                    followed by relevant order and rider location updates.

                    Tracking information includes:
                    - Current order status
                    - Assigned rider identifier
                    - Rider location when available
                    - Restaurant location
                    - Delivery location
                    - Estimated delivery time
                    - Promised delivery time

                    ETA is recalculated using current order status,
                    rider location and applicable batch delivery routes.

                    Heartbeats maintain the connection during inactivity.

                    The stream closes when the order reaches a
                    terminal state such as DELIVERED or CANCELLED,
                    or when the connection times out.

                    Customers can track only their own orders.
                    Administrators can access order tracking.

                    Clients must supply a valid JWT in the
                    Authorization header.

                    Use an SSE-compatible HTTP client or curl with
                    buffering disabled for continuous tracking.
                    Swagger UI may wait for the stream to close
                    instead of displaying events incrementally.
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "Live tracking event stream established",
            content = @Content(
                    mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    schema = @Schema(
                            type = "string",
                            description = """
                                    Server-Sent Events stream containing
                                    JSON tracking data and heartbeats.
                                    """
                    )
            )
    )
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Role or order ownership violation")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @GetMapping(
            value = "/{orderId}/track",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<SseEmitter> trackOrder(

            @Parameter(
                    description = "Identifier of the order to track",
                    required = true
            )
            @PathVariable UUID orderId
    ) {

        SseEmitter emitter =
                trackingService.subscribe(orderId);

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .header(
                        "Cache-Control",
                        "no-cache, no-transform"
                )
                .header(
                        "X-Accel-Buffering",
                        "no"
                )
                .body(emitter);
    }
}