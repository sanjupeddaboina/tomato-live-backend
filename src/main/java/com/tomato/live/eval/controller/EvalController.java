package com.tomato.live.eval.controller;

import com.tomato.live.eval.dto.EvalActorsRequest;
import com.tomato.live.eval.dto.EvalActorsResponse;
import com.tomato.live.eval.service.EvalActorService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "tomato.eval",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = false
)
@Tag(
        name = "Evaluation",
        description = "Actor provisioning for automated hackathon evaluation"
)
public class EvalController {

    private final EvalActorService evalActorService;

    @Operation(
            summary = "Provision evaluation actors",
            description = """
                    Creates evaluation customers, restaurants and riders
                    using the requested actor counts and configuration.

                    Returns actor identifiers and authentication tokens
                    for automated workload simulation.

                    This endpoint is available only when
                    tomato.eval.enabled is true (EVAL_ENABLED=true).

                    Responses containing authentication tokens
                    must not be cached.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Evaluation actors provisioned")
    @ApiResponse(responseCode = "400", description = "Invalid provisioning request")
    @PostMapping("/actors")
    public ResponseEntity<EvalActorsResponse> provisionActors(
            @Valid @RequestBody EvalActorsRequest request) {

        EvalActorsResponse response =
                evalActorService.provisionActors(request);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }
}