package com.tomato.live.auth.security;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.common.exception.ForbiddenException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AuthenticatedActorProvider {

    public AuthenticatedActor getCurrentActor() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !authentication.isAuthenticated()) {

            throw new AuthenticationCredentialsNotFoundException(
                    "Valid JWT authentication is required"
            );
        }

        String userId = jwtAuthentication.getToken()
                .getSubject();

        String actorId = jwtAuthentication.getToken()
                .getClaimAsString("actor_id");

        String role = jwtAuthentication.getToken()
                .getClaimAsString("role");

        return new AuthenticatedActor(
                UUID.fromString(userId),
                UUID.fromString(actorId),
                Role.valueOf(role)
        );
    }

    public UUID getCurrentUserId() {

        return getCurrentActor().userId();
    }

    public UUID getCurrentActorId() {

        return getCurrentActor().actorId();
    }

    public Role getCurrentRole() {

        return getCurrentActor().role();
    }

    public boolean hasRole(Role requiredRole) {

        return getCurrentRole() == requiredRole;
    }

    public void requireRole(Role requiredRole) {

        if (!hasRole(requiredRole)) {

            throw new ForbiddenException(
                    "You do not have permission to perform this operation"
            );
        }
    }

    public void requireActorOwnership(UUID resourceActorId) {

        if (!getCurrentActorId().equals(resourceActorId)) {

            throw new ForbiddenException(
                    "You do not have permission to access this resource"
            );
        }
    }
}