package com.tomato.live.location.controller;

import com.tomato.live.location.dto.LocationUpdateRequest;
import com.tomato.live.location.service.LocationStore;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import com.tomato.live.common.event.RiderLocationChangedEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
@RequiredArgsConstructor
public class LocationController {

    private final LocationStore locationStore;
    private final ApplicationEventPublisher eventPublisher;

    @PostMapping("/{riderId}/location")
    @PreAuthorize("""
            hasRole('RIDER') and
            #riderId.toString() ==
            authentication.token.claims['actor_id']
            """)
    public ResponseEntity<Void> updateLocation(

            @PathVariable("riderId") UUID riderId,

            @Valid @RequestBody
            LocationUpdateRequest request,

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