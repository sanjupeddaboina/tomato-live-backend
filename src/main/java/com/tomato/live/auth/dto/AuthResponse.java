package com.tomato.live.auth.dto;

import com.tomato.live.actor.enums.Role;

import java.util.UUID;

public record AuthResponse(

        String token,

        String tokenType,

        long expiresIn,

        UUID userId,

        UUID actorId,

        Role role

) {
}