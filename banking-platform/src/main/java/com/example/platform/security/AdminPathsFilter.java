package com.example.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Admin-only paths from configuration (platform.security.admin-paths: every
 * method; platform.security.admin-write-paths: everything but GET). No
 * identity: 401. Not ROLE_ADMIN: 403. Replaces the per-service copies.
 */
public class AdminPathsFilter extends OncePerRequestFilter {
    private final List<String> adminPaths;
    private final List<String> adminWritePaths;

    public AdminPathsFilter(List<String> adminPaths, List<String> adminWritePaths) {
        this.adminPaths = List.copyOf(adminPaths);
        this.adminWritePaths = List.copyOf(adminWritePaths);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        boolean all = adminPaths.stream().anyMatch(path::startsWith);
        boolean writes = !"GET".equals(request.getMethod()) && adminWritePaths.stream().anyMatch(path::startsWith);
        return !(all || writes);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getHeader(Caller.USER_ID_HEADER) == null) {
            reject(response, HttpServletResponse.SC_UNAUTHORIZED, "Sign in required");
        } else if (!Caller.ADMIN.equals(request.getHeader(Caller.ROLE_HEADER))) {
            reject(response, HttpServletResponse.SC_FORBIDDEN, "Bank administrators only");
        } else {
            chain.doFilter(request, response);
        }
    }

    private static void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"status\":" + status + ",\"message\":\"" + message + "\"}");
    }
}
