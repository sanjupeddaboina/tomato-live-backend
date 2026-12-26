package com.tomato.live.auth.controller;

import com.tomato.live.auth.dto.AuthResponse;
import com.tomato.live.auth.dto.LoginRequest;
import com.tomato.live.auth.dto.RegisterRequest;
import com.tomato.live.auth.service.AuthService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(
        name = "Authentication",
        description = "Actor registration and JWT authentication"
)
public class AuthController {

    private final AuthService authService;

    @Operation(
            summary = "Register a new actor",
            description = """
                    Registers a customer, restaurant or rider.
                    Public administrator registration is prohibited.
                    Returns authentication details for the registered actor.
                    """
    )
    @ApiResponse(responseCode = "201", description = "Registration successful")
    @ApiResponse(responseCode = "400", description = "Invalid registration request")
    @ApiResponse(responseCode = "403", description = "Registration role is prohibited")
    @ApiResponse(responseCode = "409", description = "Actor already exists")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request) {

        AuthResponse response = authService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @Operation(
            summary = "Authenticate an actor",
            description = """
                    Authenticates an existing actor using credentials
                    and returns a JWT access token.

                    Use the access token in the Authorization header
                    as Bearer <token> for protected endpoints.
                    """
    )
    @ApiResponse(responseCode = "200", description = "Authentication successful")
    @ApiResponse(responseCode = "400", description = "Invalid login request")
    @ApiResponse(responseCode = "401", description = "Authentication failed")
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request) {

        AuthResponse response = authService.login(request);

        return ResponseEntity.ok(response);
    }
}