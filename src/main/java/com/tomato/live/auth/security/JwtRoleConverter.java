package com.tomato.live.auth.security;

import com.tomato.live.actor.enums.Role;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;

@Component
public class JwtRoleConverter
        implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {

        Object roleClaim = jwt.getClaims().get("role");

        if (!(roleClaim instanceof String role)
                || role.isBlank()) {

            return List.of();
        }

        try {

            Role validRole = Role.valueOf(role);

            return List.of(
                    new SimpleGrantedAuthority(
                            "ROLE_" + validRole.name()
                    )
            );

        } catch (IllegalArgumentException ex) {

            return List.of();
        }
    }
}