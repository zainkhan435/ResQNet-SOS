package com.resqnet.cloud.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simple sliding-minute token bucket protecting write and AI endpoints from abuse.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    private static final int GENERAL_RPM = 180;
    private static final int AI_RPM = 20;

    private record WindowCounter(long minuteBucket, AtomicInteger count) {}

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.startsWith("/actuator") || uri.equals("/v1/health")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAi = uri.startsWith("/v1/ai");
        int limit = isAi ? AI_RPM : GENERAL_RPM;
        long bucket = Instant.now().getEpochSecond() / 60L;
        String clientIp = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        String key = clientIp + (isAi ? ":ai" : ":api");

        WindowCounter current = counters.compute(key, (k, existing) -> {
            if (existing == null || existing.minuteBucket() != bucket) {
                return new WindowCounter(bucket, new AtomicInteger(1));
            }
            existing.count().incrementAndGet();
            return existing;
        });

        if (counters.size() > 1000) {
            counters.entrySet().removeIf(e -> e.getValue().minuteBucket() < bucket - 2);
        }

        if (current.count().get() > limit) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"ok\":false,\"error\":\"RATE_LIMIT_EXCEEDED\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
