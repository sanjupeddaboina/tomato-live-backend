package com.tomato.live.auth.security;

import com.tomato.live.actor.enums.Role;

import java.util.UUID;

public record AuthenticatedActor(

        UUID userId,

        UUID actorId,

        Role role

) {
}