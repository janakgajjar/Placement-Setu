package com.placementsetu.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitingFilterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void requestWithoutXForwardedFor_usesRemoteAddr() {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/stats");
        request.setRemoteAddr("203.0.113.45");

        assertThat(filter.resolveClientIp(request)).isEqualTo("203.0.113.45");
    }

    @Test
    void spoofedXForwardedForFromUntrustedSource_isIgnored() {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("203.0.113.45");
        request.addHeader("X-Forwarded-For", "198.51.100.99");

        assertThat(filter.resolveClientIp(request)).isEqualTo("203.0.113.45");
    }

    @Test
    void forwardedIpFromTrustedProxy_isAccepted() {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper, "10.0.0.1");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "198.51.100.25");

        assertThat(filter.resolveClientIp(request)).isEqualTo("198.51.100.25");
    }

    @Test
    void malformedForwardedIpFromTrustedProxy_isRejectedSafely() {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper, "10.0.0.1");

        for (String malformed : new String[]{"evil.example.com", "999.999.999.999", "198.51.100.1<script>", "unknown"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/drives");
            request.setRemoteAddr("10.0.0.1");
            request.addHeader("X-Forwarded-For", malformed);

            assertThat(filter.resolveClientIp(request)).isEqualTo("10.0.0.1");
        }
    }

    @Test
    void multipleForwardedIps_walkedRightToLeftAcrossTrustedProxyChain() {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper, "10.0.0.0/24");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("10.0.0.5");
        // Client spoofed 1.1.1.1 on the left; real client IP seen by edge proxy is 198.51.100.77
        request.addHeader("X-Forwarded-For", "1.1.1.1, 198.51.100.77, 10.0.0.2");

        assertThat(filter.resolveClientIp(request)).isEqualTo("198.51.100.77");
    }

    @Test
    void spoofedXForwardedForHeaders_cannotBypassAuthRateLimit() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper);

        for (int i = 1; i <= 15; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.50");
            req.addHeader("X-Forwarded-For", "198.51.100." + i);
            MockHttpServletResponse res = new MockHttpServletResponse();
            FilterChain chain = new MockFilterChain();

            filter.doFilter(req, res, chain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // 16th attempt with a brand-new spoofed X-Forwarded-For must still be rate-limited
        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.setRemoteAddr("203.0.113.50");
        blockedReq.addHeader("X-Forwarded-For", "198.51.100.250");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();

        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    void resumeRateLimitThreshold_remainsFivePerMinute() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter(objectMapper);

        for (int i = 1; i <= 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/resumes/upload");
            req.setRemoteAddr("203.0.113.80");
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest sixth = new MockHttpServletRequest("POST", "/api/v1/resumes/upload");
        sixth.setRemoteAddr("203.0.113.80");
        MockHttpServletResponse sixthRes = new MockHttpServletResponse();

        filter.doFilter(sixth, sixthRes, new MockFilterChain());
        assertThat(sixthRes.getStatus()).isEqualTo(429);
    }
}
