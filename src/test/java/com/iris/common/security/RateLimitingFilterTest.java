package com.iris.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitingFilterTest {

    private final RateLimitingFilter filter = new RateLimitingFilter(new ObjectMapper().findAndRegisterModules());

    private int loginFrom(String remoteAddr, String forwardedFor) throws Exception {
        var req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) req.addHeader("X-Forwarded-For", forwardedFor);
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }

    @Test
    void spoofedForwardedForHeaderDoesNotBypassTheLimit() throws Exception {
        String ip = "203.0.113.77";
        for (int i = 0; i < 5; i++) {
            assertThat(loginFrom(ip, "10.0.0." + i)).isEqualTo(200);
        }
        // Sixth attempt from the same socket address is limited, whatever header it sends.
        assertThat(loginFrom(ip, "10.9.9.9")).isEqualTo(429);
    }
}
