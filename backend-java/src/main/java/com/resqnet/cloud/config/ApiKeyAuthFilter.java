package com.resqnet.cloud.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Validates x-api-key header for Android offline-sync devices when RESQNET_REQUIRE_API_KEY=true
 * and no Cognito Bearer JWT is already authenticated.
 */
public class ApiKeyAuthFilter extends OncePerRequestFilter {
    private final SecurityProperties props;
    private final SecretsManagerCredentialResolver secretsResolver;

    public ApiKeyAuthFilter(SecurityProperties props, SecretsManagerCredentialResolver secretsResolver) {
        this.props = props;
        this.secretsResolver = secretsResolver;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isOpenEndpoint(path) || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String configuredKey = secretsResolver.resolve("RESQNET_API_KEY", props.apiKey());
        String suppliedKey = request.getHeader("x-api-key");

        if (suppliedKey != null && !configuredKey.isEmpty() && constantTimeEquals(configuredKey, suppliedKey.trim())) {
            var auth = new UsernamePasswordAuthenticationToken(
                "resqnet-device-apikey",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_DEVICE"))
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
            filterChain.doFilter(request, response);
            return;
        }

        String bearer = request.getHeader("Authorization");
        boolean hasBearer = bearer != null && bearer.startsWith("Bearer ") && bearer.length() > 10;

        // Fail-closed when requireApiKey=true (even if configuredKey is missing, reject non-JWT callers)
        if (!props.requireApiKey() || hasBearer) {
            if (!hasBearer && SecurityContextHolder.getContext().getAuthentication() == null) {
                var devAuth = new UsernamePasswordAuthenticationToken(
                    "resqnet-open-mode",
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_DEVICE"))
                );
                SecurityContextHolder.getContext().setAuthentication(devAuth);
            }
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"ok\":false,\"error\":\"INVALID_OR_MISSING_API_KEY\"}");
    }

    private boolean isOpenEndpoint(String uri) {
        return uri.equals("/v1/health")
            || uri.equals("/v1/config")
            || uri.equals("/v1/dashboard")
            || uri.startsWith("/actuator/health")
            || uri.startsWith("/actuator/info");
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
