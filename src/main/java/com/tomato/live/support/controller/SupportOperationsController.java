package com.tomato.live.support.controller;

import com.tomato.live.support.dto.SupportDelayReport;
import com.tomato.live.support.service.SupportOperationsService;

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
public class SupportOperationsController {

    private final SupportOperationsService supportOperationsService;

    @GetMapping("/delays")
    @PreAuthorize("hasRole('ADMIN')")
    public SupportDelayReport getDelayReport(

            @RequestParam("from")
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE_TIME
            )
            Instant from,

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