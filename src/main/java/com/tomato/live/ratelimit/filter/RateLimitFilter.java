package com.tomato.live.ratelimit.filter;

import com.tomato.live.common.dto.ErrorResponse;
import com.tomato.live.ratelimit.config.RateLimitProperties;
import com.tomato.live.ratelimit.service.RateLimitService;
import com.tomato.live.ratelimit.service.RateLimitService.RateLimitDecision;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Pattern RIDER_LOCATION_PATTERN =
            Pattern.compile("^/api/riders/[^/]+/location$");

    private final RateLimitProperties properties;

    private final RateLimitService rateLimitService;

    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request) {

        String path = request.getServletPath();

        return !properties.enabled()
                || !path.startsWith("/api/")
                || "OPTIONS".equals(request.getMethod())
                || path.equals("/api/payments/webhook")
                || path.startsWith("/api/eval/");
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return true;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        RateLimitRule rule = resolveRule(request);

        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        RateLimitDecision decision;

        try {

            decision = rateLimitService.check(
                    rule.bucket(),
                    rule.identity(),
                    rule.limit(),
                    properties.windowSeconds()
            );

        } catch (DataAccessException | IllegalStateException ex) {

            log.warn(
                    "Rate limiter unavailable. Bucket: {}, exception: {}",
                    rule.bucket(),
                    ex.getClass().getSimpleName()
            );

            if (rule.failClosed()) {

                response.setHeader(
                        HttpHeaders.RETRY_AFTER,
                        "5"
                );

                writeError(
                        request,
                        response,
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "RATE_LIMIT_UNAVAILABLE",
                        "Service temporarily unavailable. "
                                + "Please try again shortly."
                );

                return;
            }

            filterChain.doFilter(request, response);
            return;
        }

        if (!decision.allowed()) {

            response.setHeader(
                    HttpHeaders.RETRY_AFTER,
                    String.valueOf(
                            decision.retryAfterSeconds()
                    )
            );

            writeError(
                    request,
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMIT_EXCEEDED",
                    "Too many requests. Please try again later."
            );

            return;
        }

        filterChain.doFilter(request, response);
    }

    private RateLimitRule resolveRule(
            HttpServletRequest request) {

        String path = request.getServletPath();
        String method = request.getMethod();

        if ("POST".equals(method)
                && "/api/auth/login".equals(path)) {

            return new RateLimitRule(
                    "login",
                    request.getRemoteAddr(),
                    properties.loginLimit(),
                    true
            );
        }

        if ("POST".equals(method)
                && "/api/auth/register".equals(path)) {

            return new RateLimitRule(
                    "registration",
                    request.getRemoteAddr(),
                    properties.registrationLimit(),
                    true
            );
        }

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (!(authentication instanceof
                JwtAuthenticationToken jwtAuthentication)
                || !authentication.isAuthenticated()) {

            return null;
        }

        String userId = UUID.fromString(
                jwtAuthentication.getToken().getSubject()
        ).toString();

        if ("POST".equals(method)
                && "/api/orders".equals(path)) {

            return new RateLimitRule(
                    "order-creation",
                    userId,
                    properties.orderCreationLimit(),
                    false
            );
        }

        if ("POST".equals(method)
                && RIDER_LOCATION_PATTERN.matcher(path).matches()) {

            return new RateLimitRule(
                    "rider-location",
                    userId,
                    properties.riderLocationLimit(),
                    false
            );
        }

        if ("POST".equals(method)
                && "/api/support/ask".equals(path)) {

            return new RateLimitRule(
                    "ai-support",
                    userId,
                    properties.aiSupportLimit(),
                    true
            );
        }

        return new RateLimitRule(
                "default",
                userId,
                properties.defaultLimit(),
                false
        );
    }

    private void writeError(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String code,
            String message) throws IOException {

        ErrorResponse errorResponse = new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                request.getRequestURI(),
                null
        );

        response.setStatus(status.value());

        response.setContentType(
                MediaType.APPLICATION_JSON_VALUE
        );

        response.setCharacterEncoding(
                StandardCharsets.UTF_8.name()
        );

        response.setHeader(
                HttpHeaders.CACHE_CONTROL,
                "no-store"
        );

        objectMapper.writeValue(
                response.getOutputStream(),
                errorResponse
        );
    }

    private record RateLimitRule(
            String bucket,
            String identity,
            int limit,
            boolean failClosed
    ) {
    }
}