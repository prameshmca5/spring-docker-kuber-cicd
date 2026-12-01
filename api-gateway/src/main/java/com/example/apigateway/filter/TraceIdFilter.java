package com.example.apigateway.filter;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.handler.TracingObservationHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Returns the request's trace id to the caller (X-Trace-Id) and writes one
 * access-log line per request with that trace, so a request can be followed
 * through every service's logs in Loki (scripts/log-check.sh does exactly that).
 */
@Component
public class TraceIdFilter implements WebFilter, Ordered {
    public static final String HEADER = "X-Trace-Id";
    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String traceId = traceIdOf(exchange);
        if (traceId != null) {
            exchange.getResponse().getHeaders().set(HEADER, traceId);
        }
        long start = System.nanoTime();
        return chain.filter(exchange).doFinally(signal -> {
            if (traceId != null) {
                MDC.put("traceId", traceId);
            }
            try {
                log.info("{} {} -> {} ({} ms)", exchange.getRequest().getMethod(), exchange.getRequest().getURI().getRawPath(),
                        exchange.getResponse().getStatusCode(), (System.nanoTime() - start) / 1_000_000);
            } finally {
                MDC.remove("traceId");
            }
        });
    }

    static String traceIdOf(ServerWebExchange exchange) {
        return ServerRequestObservationContext.findCurrent(exchange.getAttributes())
                .map(ctx -> ctx.<TracingObservationHandler.TracingContext>get(TracingObservationHandler.TracingContext.class))
                .map(TracingObservationHandler.TracingContext::getSpan)
                .map(Span::context)
                .map(c -> c.traceId())
                .orElse(null);
    }
}
