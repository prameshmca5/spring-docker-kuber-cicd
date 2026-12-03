package com.example.platform.web;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;

/**
 * Adds Deprecation / Sunset / API-Version response headers when a controller
 * or method carries {@link ApiVersion}. Runs after the handler is resolved.
 */
public class ApiVersionFilter extends GenericFilter {

    private final RequestMappingHandlerMapping handlerMapping;

    public ApiVersionFilter(RequestMappingHandlerMapping handlerMapping) {
        this.handlerMapping = handlerMapping;
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest  httpReq = (HttpServletRequest)  req;
        HttpServletResponse httpRes = (HttpServletResponse) res;
        try {
            HandlerExecutionChain exec = handlerMapping.getHandler(httpReq);
            if (exec != null && exec.getHandler() instanceof HandlerMethod method) {
                ApiVersion ann = method.getMethodAnnotation(ApiVersion.class);
                if (ann == null) ann = method.getBeanType().getAnnotation(ApiVersion.class);
                if (ann != null) {
                    httpRes.setHeader("API-Version", ann.value());
                    if (ann.deprecated()) {
                        httpRes.setHeader("Deprecation", "true");
                        if (!ann.sunset().isEmpty()) httpRes.setHeader("Sunset", ann.sunset());
                    }
                }
            }
        } catch (Exception ignored) { /* handler not found — let the chain produce the 404 */ }
        chain.doFilter(req, res);
    }
}
