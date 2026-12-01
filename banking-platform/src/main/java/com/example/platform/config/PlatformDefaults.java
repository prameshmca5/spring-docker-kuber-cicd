package com.example.platform.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Defaults every service gets, overridable in its application.yml (they sit
 * last in precedence): resilience for Feign calls (circuit breaker, timeouts)
 * and graceful shutdown.
 */
public class PlatformDefaults implements EnvironmentPostProcessor {
    static final Map<String, Object> DEFAULTS = Map.ofEntries(
            // Feign calls run through a Resilience4j circuit breaker (when the
            // resilience starter is on the classpath): after half of the last 20
            // calls fail, calls fail fast for 10 s instead of piling up.
            Map.entry("spring.cloud.openfeign.circuitbreaker.enabled", "true"),
            Map.entry("spring.cloud.openfeign.circuitbreaker.alphanumeric-ids.enabled", "true"),
            Map.entry("resilience4j.circuitbreaker.configs.default.sliding-window-size", "20"),
            Map.entry("resilience4j.circuitbreaker.configs.default.minimum-number-of-calls", "10"),
            Map.entry("resilience4j.circuitbreaker.configs.default.failure-rate-threshold", "50"),
            Map.entry("resilience4j.circuitbreaker.configs.default.wait-duration-in-open-state", "10s"),
            Map.entry("resilience4j.circuitbreaker.configs.default.permitted-number-of-calls-in-half-open-state", "3"),
            Map.entry("resilience4j.timelimiter.configs.default.timeout-duration", "5s"),
            // Business refusals (404, 409, 422) are answers, not outages: they
            // must not open the circuit.
            Map.entry("resilience4j.circuitbreaker.configs.default.ignore-exceptions[0]", "feign.FeignException$NotFound"),
            Map.entry("resilience4j.circuitbreaker.configs.default.ignore-exceptions[1]", "feign.FeignException$Conflict"),
            Map.entry("resilience4j.circuitbreaker.configs.default.ignore-exceptions[2]", "feign.FeignException$UnprocessableEntity"),
            Map.entry("spring.cloud.openfeign.client.config.default.connect-timeout", "2000"),
            Map.entry("spring.cloud.openfeign.client.config.default.read-timeout", "4000"),
            Map.entry("server.shutdown", "graceful"));

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources().addLast(new MapPropertySource("bankingPlatformDefaults", DEFAULTS));
    }
}
