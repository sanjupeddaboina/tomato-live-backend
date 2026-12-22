package com.tomato.live.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email address")
        @Size(max = 255, message = "Invalid email address")
        String email,

        @NotBlank(message = "Password is required")
        @Size(max = 64, message = "Invalid password")
        String password

) {
}