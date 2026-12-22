package com.tomato.live.eval.controller;

import com.tomato.live.eval.dto.EvalActorsRequest;
import com.tomato.live.eval.dto.EvalActorsResponse;
import com.tomato.live.eval.service.EvalActorService;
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
public class EvalController {

    private final EvalActorService evalActorService;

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