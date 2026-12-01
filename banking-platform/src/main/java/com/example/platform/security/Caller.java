package com.example.platform.security;

/**
 * Who is calling, as verified by the gateway (X-User-Id / X-User-Role from the
 * JWT; client copies are stripped there). Declare it as a controller method
 * parameter; a request without identity is answered 401.
 */
public record Caller(Long id, String role) {
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String ROLE_HEADER = "X-User-Role";
    public static final String ADMIN = "ROLE_ADMIN";

    public boolean isAdmin() {
        return ADMIN.equals(role);
    }

    /** True if this caller is the given customer. */
    public boolean is(Long customerId) {
        return id != null && id.equals(customerId);
    }
}
