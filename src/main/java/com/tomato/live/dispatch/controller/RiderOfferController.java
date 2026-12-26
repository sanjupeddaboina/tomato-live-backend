package com.tomato.live.dispatch.controller;

import com.tomato.live.dispatch.dto.OfferAcceptanceResponse;
import com.tomato.live.dispatch.dto.RiderOffersResponse;
import com.tomato.live.dispatch.service.OfferService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders/{riderId}/offers")
@RequiredArgsConstructor
@PreAuthorize("hasRole('RIDER')")
@Tag(
        name = "Rider Dispatch",
        description = "Asynchronous delivery offers and rider assignment"
)
@SecurityRequirement(name = "bearerAuth")
public class RiderOfferController {

    private final OfferService offerService;

    @Operation(
            summary = "Get active rider offers",
            description = """
                    Returns active delivery offers for the authenticated rider.

                    A rider can only retrieve their own offers.
                    Expired or resolved offers are excluded.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Active offers retrieved")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Role or ownership violation")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @GetMapping
    public ResponseEntity<RiderOffersResponse> getOffers(

            @Parameter(description = "Authenticated rider identifier")
            @PathVariable UUID riderId
    ) {

        return ResponseEntity.ok(
                offerService.getActiveOffers(riderId)
        );
    }

    @Operation(
            summary = "Accept a delivery offer",
            description = """
                    Accepts an active delivery offer belonging to the rider.

                    Assignment is transactionally protected against
                    concurrent acceptance and duplicate rider assignment.

                    Offers expire after the configured timeout.
                    Repeated valid acceptance is idempotent.
                    Rider capacity and batch eligibility rules apply.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Offer accepted successfully")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Role or ownership violation")
    @ApiResponse(responseCode = "404", description = "Offer not found")
    @ApiResponse(responseCode = "409", description = "Offer expired or assignment conflict")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @PostMapping("/{offerId}/accept")
    public ResponseEntity<OfferAcceptanceResponse> acceptOffer(

            @Parameter(description = "Authenticated rider identifier")
            @PathVariable UUID riderId,

            @Parameter(description = "Delivery offer identifier")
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