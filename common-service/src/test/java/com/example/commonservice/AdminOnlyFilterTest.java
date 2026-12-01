package com.example.commonservice;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class AdminOnlyFilterTest {

    private MockHttpServletResponse call(String method, String path, String userId, String role) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (userId != null) request.addHeader("X-User-Id", userId);
        if (role != null) request.addHeader("X-User-Role", role);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new AdminOnlyFilter().doFilter(request, response, chain);
        if (chain.getRequest() != null) response.setStatus(299);   // reached the controller
        return response;
    }

    @Test
    void adminsGetThrough() throws Exception {
        assertThat(call("POST", "/api/common/countries", "1", "ROLE_ADMIN").getStatus()).isEqualTo(299);
    }

    @Test
    void customersAreForbidden() throws Exception {
        MockHttpServletResponse r = call("POST", "/api/common/countries", "7", "ROLE_USER");
        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getContentAsString()).isEqualTo("{\"message\":\"Bank administrators only\"}");
    }

    @Test
    void requestsWithoutIdentityAreUnauthorized() throws Exception {
        assertThat(call("POST", "/api/common/countries", null, "ROLE_ADMIN").getStatus()).isEqualTo(401);
    }

    @Test
    void otherPathsAreNotChecked() throws Exception {
        assertThat(call("GET", "/actuator/health", null, null).getStatus()).isEqualTo(299);
    }

    @Test
    void everyoneMayReadMasterData() throws Exception {
        assertThat(call("GET", "/api/common/countries", "7", "ROLE_USER").getStatus()).isEqualTo(299);
    }
}
