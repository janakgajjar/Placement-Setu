package com.placementsetu.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placementsetu.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.regex.Pattern;

/**
 * Universal project-wide in-memory rate limiting filter.
 * Applies tiered rate limiting to EVERY request across the entire /api/v1 platform:
 * 1. Global per-IP rate limit (120 req/min) for all requests.
 * 2. Strict auth rate limit (15 req/min) preventing credential brute-forcing.
 * 3. File & resume processing limit (5 req/min) guarding CPU & AI parsing.
 * 4. General mutation rate limit (40 req/min) for state-changing POST/PUT/PATCH/DELETE.
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    );
    private static final Pattern IPV6_CHARS_PATTERN = Pattern.compile("^[0-9a-fA-F:]+$");

    private final ObjectMapper objectMapper;
    private final List<IpAddressMatcher> trustedProxyMatchers;

    @Autowired
    public RateLimitingFilter(
            ObjectMapper objectMapper,
            @Value("${app.security.trusted-proxies:}") String trustedProxiesConfig) {
        this.objectMapper = objectMapper;
        this.trustedProxyMatchers = parseTrustedProxies(trustedProxiesConfig);
    }

    public RateLimitingFilter(ObjectMapper objectMapper) {
        this(objectMapper, "");
    }

    // Rate limit thresholds (per 1-minute window, configurable via app.rate-limit.* / env vars)
    @Value("${app.rate-limit.global:120}")
    private int globalMaxRequestsPerMinute = 120;

    @Value("${app.rate-limit.mutation:40}")
    private int mutationMaxRequestsPerMinute = 40;

    @Value("${app.rate-limit.auth:15}")
    private int authMaxRequestsPerMinute = 15;

    @Value("${app.rate-limit.resume:5}")
    private int resumeMaxRequestsPerMinute = 5;

    @Value("${app.rate-limit.public:60}")
    private int publicMaxRequestsPerMinute = 60;

    private static final long WINDOW_MS = 60_000L;

    // Thread-safe request timestamp tracking per (IP + action scope)
    private final Map<String, ConcurrentLinkedDeque<Long>> requestHistory = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();
        String method = request.getMethod().toUpperCase();

        // Only enforce rate limits on API routes (/api/v1/*)
        if (path.startsWith("/api/v1/")) {
            String clientIp = resolveClientIp(request);

            // Tier 1: Global Rate Limit (Every request per IP)
            int globalRemaining = getRemainingRequests(clientIp + ":global", globalMaxRequestsPerMinute);
            if (globalRemaining <= 0) {
                sendRateLimitResponse(response, "Global API rate limit exceeded. Maximum " + globalMaxRequestsPerMinute + " requests per minute allowed.", globalMaxRequestsPerMinute);
                return;
            }

            // Tier 2: Specific Sensitive Action Limits
            if (path.startsWith("/api/v1/auth/")) {
                int authRemaining = getRemainingRequests(clientIp + ":auth", authMaxRequestsPerMinute);
                if (authRemaining <= 0) {
                    sendRateLimitResponse(response, "Too many authentication attempts. Please wait 1 minute before trying again.", authMaxRequestsPerMinute);
                    return;
                }
                response.setHeader("X-RateLimit-Limit", String.valueOf(authMaxRequestsPerMinute));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, authRemaining - 1)));
            } else if (path.startsWith("/api/v1/resumes")) {
                int resumeRemaining = getRemainingRequests(clientIp + ":resume", resumeMaxRequestsPerMinute);
                if (resumeRemaining <= 0) {
                    sendRateLimitResponse(response, "Resume upload/parsing rate limit exceeded. Maximum " + resumeMaxRequestsPerMinute + " operations per minute allowed.", resumeMaxRequestsPerMinute);
                    return;
                }
                response.setHeader("X-RateLimit-Limit", String.valueOf(resumeMaxRequestsPerMinute));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, resumeRemaining - 1)));
            } else if (path.startsWith("/api/v1/public/")) {
                int publicRemaining = getRemainingRequests(clientIp + ":public", publicMaxRequestsPerMinute);
                if (publicRemaining <= 0) {
                    sendRateLimitResponse(response, "Public browsing rate limit exceeded. Maximum " + publicMaxRequestsPerMinute + " requests per minute allowed.", publicMaxRequestsPerMinute);
                    return;
                }
                response.setHeader("X-RateLimit-Limit", String.valueOf(publicMaxRequestsPerMinute));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, publicRemaining - 1)));
            } else if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method) || "DELETE".equals(method)) {
                int mutationRemaining = getRemainingRequests(clientIp + ":mutation", mutationMaxRequestsPerMinute);
                if (mutationRemaining <= 0) {
                    sendRateLimitResponse(response, "Mutation rate limit exceeded. Maximum " + mutationMaxRequestsPerMinute + " state-changing requests per minute allowed.", mutationMaxRequestsPerMinute);
                    return;
                }
                response.setHeader("X-RateLimit-Limit", String.valueOf(mutationMaxRequestsPerMinute));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, mutationRemaining - 1)));
            } else {
                response.setHeader("X-RateLimit-Limit", String.valueOf(globalMaxRequestsPerMinute));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, globalRemaining - 1)));
            }

            // Record request hit for global tracker
            recordHit(clientIp + ":global");
            if (path.startsWith("/api/v1/auth/")) recordHit(clientIp + ":auth");
            if (path.startsWith("/api/v1/public/")) recordHit(clientIp + ":public");
            if (path.startsWith("/api/v1/resumes")) recordHit(clientIp + ":resume");
            if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method) || "DELETE".equals(method)) {
                recordHit(clientIp + ":mutation");
            }
        }

        filterChain.doFilter(request, response);
    }

    private int getRemainingRequests(String key, int maxRequests) {
        long now = System.currentTimeMillis();
        long windowStart = now - WINDOW_MS;

        ConcurrentLinkedDeque<Long> timestamps = requestHistory.computeIfAbsent(
                key, k -> new ConcurrentLinkedDeque<>()
        );

        // Evict expired timestamps from the head of the deque
        while (!timestamps.isEmpty() && timestamps.peekFirst() < windowStart) {
            timestamps.pollFirst();
        }

        return maxRequests - timestamps.size();
    }

    private void recordHit(String key) {
        long now = System.currentTimeMillis();
        ConcurrentLinkedDeque<Long> timestamps = requestHistory.computeIfAbsent(
                key, k -> new ConcurrentLinkedDeque<>()
        );
        timestamps.addLast(now);

        // Periodic map cleanup if it grows large
        if (requestHistory.size() > 5000) {
            cleanupOldKeys(now - WINDOW_MS);
        }
    }

    private void cleanupOldKeys(long windowStart) {
        Iterator<Map.Entry<String, ConcurrentLinkedDeque<Long>>> it = requestHistory.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ConcurrentLinkedDeque<Long>> entry = it.next();
            ConcurrentLinkedDeque<Long> dq = entry.getValue();
            if (dq.isEmpty() || dq.peekLast() < windowStart) {
                it.remove();
            }
        }
    }

    String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = normalizeIp(request.getRemoteAddr());
        if (remoteAddr == null) {
            return "unknown";
        }

        // Only trust X-Forwarded-For when the immediate peer is an explicitly configured trusted proxy
        if (trustedProxyMatchers.isEmpty() || !isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }

        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor == null || xForwardedFor.isBlank()) {
            return remoteAddr;
        }

        // Walk right-to-left from closest proxy hop outward; pick first valid non-proxy IP
        String[] hops = xForwardedFor.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String candidate = normalizeIp(hops[i]);
            if (candidate == null || !isValidIpLiteral(candidate)) {
                return remoteAddr;
            }
            if (!isTrustedProxy(candidate)) {
                return candidate;
            }
        }

        return remoteAddr;
    }

    private List<IpAddressMatcher> parseTrustedProxies(String config) {
        if (config == null || config.isBlank()) {
            return List.of();
        }
        List<IpAddressMatcher> matchers = new ArrayList<>();
        for (String entry : config.split(",")) {
            String trimmed = entry.trim();
            if (!trimmed.isEmpty()) {
                matchers.add(new IpAddressMatcher(trimmed));
            }
        }
        return List.copyOf(matchers);
    }

    private boolean isTrustedProxy(String ip) {
        for (IpAddressMatcher matcher : trustedProxyMatchers) {
            if (matcher.matches(ip)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeIp(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean isValidIpLiteral(String candidate) {
        if (IPV4_PATTERN.matcher(candidate).matches()) {
            return true;
        }
        if (candidate.contains(":") && IPV6_CHARS_PATTERN.matcher(candidate).matches()) {
            try {
                InetAddress.getByName(candidate);
                return true;
            } catch (Exception ex) {
                return false;
            }
        }
        return false;
    }

    private void sendRateLimitResponse(HttpServletResponse response, String message, int limit) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", "60");
        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", "0");

        ApiResponse<Void> apiResponse = ApiResponse.error(message);
        response.getWriter().write(objectMapper.writeValueAsString(apiResponse));
    }
}
