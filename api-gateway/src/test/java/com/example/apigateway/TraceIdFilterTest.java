package com.example.apigateway;

import com.example.apigateway.filter.TraceIdFilter;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.handler.TracingObservationHandler;
import org.junit.jupiter.api.Test;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    private static MockServerWebExchange exchangeWithTrace(String traceId) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/accounts").build());
        if (traceId != null) {
            TraceContext tc = mock(TraceContext.class);
            when(tc.traceId()).thenReturn(traceId);
            Span span = mock(Span.class);
            when(span.context()).thenReturn(tc);
            TracingObservationHandler.TracingContext tracing = new TracingObservationHandler.TracingContext();
            tracing.setSpan(span);
            ServerRequestObservationContext ctx = new ServerRequestObservationContext(
                    exchange.getRequest(), exchange.getResponse(), exchange.getAttributes());
            ctx.put(TracingObservationHandler.TracingContext.class, tracing);
            exchange.getAttributes().put(ServerRequestObservationContext.CURRENT_OBSERVATION_CONTEXT_ATTRIBUTE, ctx);
        }
        return exchange;
    }

    @Test
    void returnsTheTraceIdToTheCaller() {
        MockServerWebExchange exchange = exchangeWithTrace("4bf92f3577b34da6a3ce929d0e0e4736");
        WebFilterChain chain = ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        assertThat(exchange.getResponse().getHeaders().getFirst("X-Trace-Id")).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }

    @Test
    void worksWithoutATrace() {
        MockServerWebExchange exchange = exchangeWithTrace(null);
        filter.filter(exchange, ex -> Mono.empty()).block();
        assertThat(exchange.getResponse().getHeaders().containsKey("X-Trace-Id")).isFalse();
    }
}
