package com.minecraft.backend.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SameOriginFilterTest {

    private final SameOriginFilter filter = new SameOriginFilter();

    private static MockHttpServletRequest post(String host, String... headers) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/servers/paper/stop");
        request.addHeader("Host", host);
        for (int i = 0; i < headers.length; i += 2) {
            request.addHeader(headers[i], headers[i + 1]);
        }
        return request;
    }

    private int status(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return chain.getRequest() == null ? response.getStatus() : 200;
    }

    @Test
    void letsThePanelsOwnPageThrough() throws Exception {
        assertThat(status(post("localhost:4200", "Sec-Fetch-Site", "same-origin"))).isEqualTo(200);
        assertThat(status(post("localhost:4200", "Origin", "http://localhost:4200"))).isEqualTo(200);
        // Behind nginx: $host has no port
        assertThat(status(post("192.168.0.10", "Origin", "http://192.168.0.10:4200"))).isEqualTo(200);
    }

    @Test
    void letsRequestsWithoutABrowserThrough() throws Exception {
        assertThat(status(post("localhost:4200"))).isEqualTo(200);
    }

    @Test
    void refusesOtherSites() throws Exception {
        assertThat(status(post("localhost:4200", "Sec-Fetch-Site", "cross-site"))).isEqualTo(403);
        assertThat(status(post("localhost:4200", "Sec-Fetch-Site", "same-site"))).isEqualTo(403);
        assertThat(status(post("localhost:4200", "Origin", "https://evil.example"))).isEqualTo(403);
        assertThat(status(post("localhost:4200", "Origin", "http://localhost:3000"))).isEqualTo(403);
        assertThat(status(post("localhost:4200", "Origin", "null"))).isEqualTo(403);
    }

    @Test
    void prefersTheForwardedHost() throws Exception {
        assertThat(status(post("backend:8080", "X-Forwarded-Host", "panel.lan:4200",
                "Origin", "http://panel.lan:4200"))).isEqualTo(200);
    }

    @Test
    void keepsReadsOpen() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/servers");
        request.addHeader("Sec-Fetch-Site", "cross-site");

        assertThat(status(request)).isEqualTo(200);
    }
}
