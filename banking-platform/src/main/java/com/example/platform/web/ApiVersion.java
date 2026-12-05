package com.example.platform.web;

import java.lang.annotation.*;

/**
 * Marks a controller (or individual method) with its API version.
 * When deprecated=true the platform filter adds RFC 8594 headers:
 *   Deprecation: true
 *   Sunset: <date> (if provided)
 *   Link: <docs-url>; rel="deprecation"
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ApiVersion {
    /** Semantic version label, e.g. "v1". */
    String value() default "v1";
    boolean deprecated() default false;
    /** ISO-8601 date after which callers must have migrated, e.g. "2027-06-01". */
    String sunset() default "";
}
