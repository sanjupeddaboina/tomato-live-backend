package com.tomato.live.location.controller;

import com.tomato.live.location.dto.LocationUpdateRequest;
import com.tomato.live.location.service.LocationStore;
import com.tomato.live.common.event.RiderLocationChangedEvent;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
@RequiredArgsConstructor
@Tag(
        name = "Rider Location",
        description = "Real-time rider location and availability updates"
)
@SecurityRequirement(name = "bearerAuth")
public class LocationController {

    private final LocationStore locationStore;
    private final ApplicationEventPublisher eventPublisher;

    @Operation(
            summary = "Update rider location",
            description = """
                    Updates the authenticated rider's geographic location.

                    Location information is maintained in Redis and used
                    for nearby rider discovery, asynchronous dispatch,
                    online availability and dynamic delivery ETA.

                    Riders should send location updates every 5 seconds.
                    Riders become unavailable after the configured
                    inactivity timeout, which defaults to 60 seconds.

                    A rider can update only their own location.
                    """
    )
    @ApiResponse(responseCode = "204", description = "Location updated successfully")
    @ApiResponse(responseCode = "400", description = "Invalid location coordinates")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Role or ownership violation")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @PostMapping("/{riderId}/location")
    @PreAuthorize("""
            hasRole('RIDER') and
            #riderId.toString() ==
            authentication.token.claims['actor_id']
            """)
    public ResponseEntity<Void> updateLocation(

            @Parameter(description = "Authenticated rider identifier")
            @PathVariable("riderId") UUID riderId,

            @Valid @RequestBody
            LocationUpdateRequest request,

            @Parameter(hidden = true)
            JwtAuthenticationToken authentication
    ) {

        locationStore.updateLocation(
                riderId,
                request.lat(),
                request.lng()
        );

        eventPublisher.publishEvent(
                new RiderLocationChangedEvent(riderId)
        );

        return ResponseEntity.noContent().build();
    }
}