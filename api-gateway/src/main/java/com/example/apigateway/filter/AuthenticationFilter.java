package com.example.apigateway.filter;

import com.example.apigateway.util.JwtUtil;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Checks the JWT on secured routes and tells the service who is calling:
 * X-User-Id (the token's userId claim) and X-User-Role. Copies of those
 * headers sent by the client are always removed first, so services can trust
 * them. Services use X-User-Id for ownership checks.
 */
@Component
public class AuthenticationFilter extends AbstractGatewayFilterFactory<AuthenticationFilter.Config> {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLE = "X-User-Role";
    private static final Logger log = LoggerFactory.getLogger(AuthenticationFilter.class);

    @Autowired
    private RouteValidator validator;

    @Autowired
    private JwtUtil jwtUtil;

    public AuthenticationFilter() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return ((exchange, chain) -> {
            if (!validator.isSecured.test(exchange.getRequest())) {
                return chain.filter(withIdentity(exchange, null));
            }
            String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (authHeader == null) {
                log.warn("Missing Authorization header for request: {}", exchange.getRequest().getURI());
                return onError(exchange, HttpStatus.UNAUTHORIZED);
            }
            String token = authHeader.startsWith("Bearer ") ? authHeader.substring(7) : authHeader;
            Claims claims;
            try {
                claims = jwtUtil.validateToken(token);
            } catch (Exception e) {
                log.error("Token validation failed for request: {}. Error: {}", exchange.getRequest().getURI(), e.getMessage());
                return onError(exchange, HttpStatus.UNAUTHORIZED);
            }
            Object userId = claims.get("userId");
            if (userId == null) {
                log.warn("Token without a userId claim for request: {}", exchange.getRequest().getURI());
                return onError(exchange, HttpStatus.UNAUTHORIZED);
            }
            return chain.filter(withIdentity(exchange, claims));
        });
    }

    /** Removes client-sent identity headers; adds the verified ones when claims are given. */
    private ServerWebExchange withIdentity(ServerWebExchange exchange, Claims claims) {
        return exchange.mutate().request(r -> r.headers(h -> {
            h.remove(USER_ID);
            h.remove(USER_ROLE);
            if (claims != null) {
                h.set(USER_ID, String.valueOf(claims.get("userId")));
                h.set(USER_ROLE, String.valueOf(claims.get("role")));
            }
        })).build();
    }

    private Mono<Void> onError(ServerWebExchange exchange, HttpStatus httpStatus) {
        exchange.getResponse().setStatusCode(httpStatus);
        return exchange.getResponse().setComplete();
    }

    public static class Config {
    }
}
