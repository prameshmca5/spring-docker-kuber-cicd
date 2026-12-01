package com.example.commonservice;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Master data (countries, cities, types): anyone may read, only administrators may change it.
 * The gateway sets X-User-Id / X-User-Role from the verified JWT (client
 * copies are stripped there). No identity: 401. Not ROLE_ADMIN: 403.
 */
@Component
public class AdminOnlyFilter extends OncePerRequestFilter {
    static final String ADMIN = "ROLE_ADMIN";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/common") || "GET".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getHeader("X-User-Id") == null) {
            reject(response, HttpServletResponse.SC_UNAUTHORIZED, "Sign in required");
        } else if (!ADMIN.equals(request.getHeader("X-User-Role"))) {
            reject(response, HttpServletResponse.SC_FORBIDDEN, "Bank administrators only");
        } else {
            chain.doFilter(request, response);
        }
    }

    private static void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
