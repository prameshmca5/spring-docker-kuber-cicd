package com.example.platform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** platform.* settings of a service. */
@ConfigurationProperties("platform")
public class PlatformProperties {
    private final Security security = new Security();

    public Security getSecurity() { return security; }

    public static class Security {
        /** Path prefixes only ROLE_ADMIN may use (any method). */
        private List<String> adminPaths = new ArrayList<>();
        /** Path prefixes everyone may read (GET) but only ROLE_ADMIN may change. */
        private List<String> adminWritePaths = new ArrayList<>();

        public List<String> getAdminPaths() { return adminPaths; }
        public void setAdminPaths(List<String> adminPaths) { this.adminPaths = adminPaths; }
        public List<String> getAdminWritePaths() { return adminWritePaths; }
        public void setAdminWritePaths(List<String> adminWritePaths) { this.adminWritePaths = adminWritePaths; }
    }
}
