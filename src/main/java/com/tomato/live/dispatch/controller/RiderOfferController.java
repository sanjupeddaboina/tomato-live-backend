package com.tomato.live.dispatch.controller;

import com.tomato.live.dispatch.dto.OfferAcceptanceResponse;
import com.tomato.live.dispatch.dto.RiderOffersResponse;
import com.tomato.live.dispatch.service.OfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders/{riderId}/offers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('RIDER')")
public class RiderOfferController {

    private final OfferService offerService;

    @GetMapping
    public ResponseEntity<RiderOffersResponse> getOffers(
            @PathVariable UUID riderId
    ) {

        return ResponseEntity.ok(
                offerService.getActiveOffers(riderId)
        );
    }

    @PostMapping("/{offerId}/accept")
    public ResponseEntity<OfferAcceptanceResponse> acceptOffer(
            @PathVariable UUID riderId,
            @PathVariable UUID offerId
    ) {

        return ResponseEntity.ok(
                offerService.acceptOffer(
                        riderId,
                        offerId
                )
        );
    }
}