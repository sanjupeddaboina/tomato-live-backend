package com.tomato.live.support.controller;

import com.tomato.live.support.dto.SupportDelayReport;
import com.tomato.live.support.service.SupportOperationsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import lombok.RequiredArgsConstructor;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/support")
@RequiredArgsConstructor
@Tag(
        name = "Support Operations",
        description = "Administrative delivery delay analysis and reporting"
)
@SecurityRequirement(name = "bearerAuth")
public class SupportOperationsController {

    private final SupportOperationsService supportOperationsService;

    @Operation(
            summary = "Get delivery delay report",
            description = """
                    Returns operational delay analysis for the requested
                    date and time range.

                    Delay classifications are derived from actual
                    order information and recorded operational evidence.

                    This endpoint helps administrators understand
                    delivery delays and identify operational bottlenecks.

                    Only authenticated administrators can access
                    this endpoint.

                    Supply timestamps in ISO-8601 format.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Delay report retrieved")
    @ApiResponse(responseCode = "400", description = "Invalid date or time range")
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
    @ApiResponse(responseCode = "403", description = "Administrator role required")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @GetMapping("/delays")
    @PreAuthorize("hasRole('ADMIN')")
    public SupportDelayReport getDelayReport(

            @Parameter(
                    description = "Start timestamp of the reporting period",
                    required = true,
                    example = "2026-12-01T00:00:00Z"
            )
            @RequestParam("from")
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE_TIME
            )
            Instant from,

            @Parameter(
                    description = "End timestamp of the reporting period",
                    required = true,
                    example = "2026-12-27T00:00:00Z"
            )
            @RequestParam("to")
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE_TIME
            )
            Instant to
    ) {

        return supportOperationsService.getDelayReport(
                from,
                to
        );
    }
}