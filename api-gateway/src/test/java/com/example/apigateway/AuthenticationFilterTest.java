package com.example.apigateway;

import com.example.apigateway.filter.AuthenticationFilter;
import com.example.apigateway.filter.RouteValidator;
import com.example.apigateway.util.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthenticationFilterTest {

    private static final String SECRET = "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";
    private static final String OTHER_SECRET = "5A7134743777217A25432A462D4A614E645267556B58703273357638792F423F";

    private JwtUtil jwtUtil;
    private GatewayFilter filter;
    private GatewayFilterChain chain;

    private static String token(String secret, long ttlMs) {
        return Jwts.builder().setSubject("alice").claim("userId", 7).claim("role", "ROLE_USER")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + ttlMs))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)), SignatureAlgorithm.HS256)
                .compact();
    }

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        AuthenticationFilter factory = new AuthenticationFilter();
        ReflectionTestUtils.setField(factory, "validator", new RouteValidator());
        ReflectionTestUtils.setField(factory, "jwtUtil", jwtUtil);
        filter = factory.apply(new AuthenticationFilter.Config());
        chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());
    }

    private MockServerWebExchange run(MockServerHttpRequest request) {
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        filter.filter(exchange, chain).block();
        return exchange;
    }

    @Test
    void openEndpointsPassWithoutAToken() {
        for (String path : new String[]{"/api/v1/auth/login", "/api/v1/auth/register", "/eureka/apps", "/actuator/health"}) {
            MockServerWebExchange exchange = run(MockServerHttpRequest.get(path).build());
            assertThat(exchange.getResponse().getStatusCode()).as(path).isNull();
        }
        verify(chain, times(4)).filter(any());
    }

    @Test
    void securedEndpointWithoutAHeaderIs401() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/employees").build());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void securedEndpointWithAValidBearerTokenPasses() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/employees")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(SECRET, 60_000)).build());
        assertThat(exchange.getResponse().getStatusCode()).isNull();
        verify(chain).filter(any());   // a copy carrying the identity headers
    }

    @Test
    void aTokenWithoutTheBearerPrefixIsAlsoAccepted() {
        run(MockServerHttpRequest.get("/api/v1/employees")
                .header(HttpHeaders.AUTHORIZATION, token(SECRET, 60_000)).build());
        verify(chain).filter(any());
    }

    @Test
    void aTokenSignedWithAnotherKeyIs401() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/payments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(OTHER_SECRET, 60_000)).build());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void anExpiredTokenIs401() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/payments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(SECRET, -60_000)).build());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void garbageIs401() {
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/payments")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt").build());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private ServerWebExchange forwarded() {
        ArgumentCaptor<ServerWebExchange> passed = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(passed.capture());
        return passed.getValue();
    }

    @Test
    void forwardsTheVerifiedIdentityAndDropsSpoofedHeaders() {
        run(MockServerHttpRequest.get("/api/v1/accounts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(SECRET, 60_000))
                .header("X-User-Id", "999").header("X-User-Role", "ROLE_ADMIN").build());
        HttpHeaders headers = forwarded().getRequest().getHeaders();
        assertThat(headers.get("X-User-Id")).containsExactly("7");
        assertThat(headers.get("X-User-Role")).containsExactly("ROLE_USER");
    }

    @Test
    void openRoutesNeverCarryAnIdentity() {
        run(MockServerHttpRequest.post("/api/v1/auth/login").header("X-User-Id", "999").header("X-User-Role", "ROLE_ADMIN").build());
        HttpHeaders headers = forwarded().getRequest().getHeaders();
        assertThat(headers.containsKey("X-User-Id")).isFalse();
        assertThat(headers.containsKey("X-User-Role")).isFalse();
    }

    @Test
    void aTokenWithoutAUserIdIs401() {
        String noUser = Jwts.builder().setSubject("alice").setExpiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), SignatureAlgorithm.HS256).compact();
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/accounts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + noUser).build());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void anOpenWordInsideAPathNoLongerSkipsTheCheck() {
        // Used to pass: the old check only looked for "/actuator" anywhere in the path.
        MockServerWebExchange exchange = run(MockServerHttpRequest.get("/api/v1/accounts/actuator").build());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void jwtUtilValidatesDirectly() {
        assertThat(jwtUtil.validateToken(token(SECRET, 60_000)).get("userId")).isEqualTo(7);
        assertThatThrownBy(() -> jwtUtil.validateToken(token(OTHER_SECRET, 60_000))).isInstanceOf(Exception.class);
    }
}
