package com.tomato.live.support.controller;

import com.tomato.live.support.dto.SupportAskRequest;
import com.tomato.live.support.dto.SupportAskResponse;
import com.tomato.live.support.service.SupportAiService;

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
public class SupportController {

    private final SupportAiService supportAiService;

    @PostMapping("/ask")
    @PreAuthorize("hasRole('CUSTOMER')")
    public SupportAskResponse ask(
            @Valid @RequestBody SupportAskRequest request
    ) {

        return supportAiService.generateAnswer(request);
    }
}