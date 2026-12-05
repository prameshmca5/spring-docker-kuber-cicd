package com.example.platform;

import com.example.platform.security.AdminPathsFilter;
import com.example.platform.security.Caller;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.web.BankingException;
import com.example.platform.web.PlatformExceptionHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.TimeoutException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlatformWebTest {

    record Body(@NotBlank(message = "name is required") String name) {
    }

    @RestController
    static class Demo {
        @GetMapping("/me") String me(Caller caller) { return caller.id() + " " + caller.isAdmin() + " " + caller.is(7L); }
        @GetMapping("/missing") void missing() { throw new BankingException.NotFound("Account 9 not found"); }
        @GetMapping("/forbidden") void forbidden() { throw new BankingException.Forbidden("Not yours"); }
        @GetMapping("/conflict") void conflict() { throw new BankingException.Conflict("Already exists"); }
        @GetMapping("/rule") void rule() { throw new BankingException.RuleViolation("Transfer blocked", List.of("Daily limit exceeded", "New payee")); }
        @GetMapping("/down") void down() { throw new BankingException.DependencyUnavailable("Ledger unavailable"); }
        @GetMapping("/timeout") void timeout() { throw new IllegalStateException("wrapped", new TimeoutException("slow")); }
        @GetMapping("/boom") void boom() { throw new IllegalStateException("bug"); }
        @GetMapping("/status") void status() { throw new ResponseStatusException(org.springframework.http.HttpStatus.GONE, "Gone away"); }
        @GetMapping("/header") String header(@RequestHeader("X-User-Id") Long id, @RequestHeader("X-Other") String o) { return "ok"; }
        @GetMapping("/typed") String typed(@RequestParam Long n) { return "ok"; }
        @PostMapping("/body") String body(@Valid @RequestBody Body body) { return "ok"; }
        @GetMapping("/admin/x") String admin() { return "admin"; }
        @GetMapping("/master") String readMaster() { return "read"; }
        @PostMapping("/master") String writeMaster() { return "write"; }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new Demo())
                .setControllerAdvice(new PlatformExceptionHandler())
                .setCustomArgumentResolvers(new CallerArgumentResolver())
                .addFilters(new AdminPathsFilter(List.of("/admin"), List.of("/master")))
                .build();
    }

    @Test
    void callerComesFromTheGatewayHeaders() throws Exception {
        mvc.perform(get("/me").header("X-User-Id", "7").header("X-User-Role", "ROLE_ADMIN"))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string("7 true true"));
        mvc.perform(get("/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Sign in required"));
        mvc.perform(get("/me").header("X-User-Id", "abc")).andExpect(status().isUnauthorized());
        mvc.perform(get("/me").header("X-User-Id", " ")).andExpect(status().isUnauthorized());
    }

    @Test
    void businessExceptionsMapToTheirStatus() throws Exception {
        MDC.put("traceId", "abc123");
        try {
            mvc.perform(get("/missing")).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.error").value("Not Found"))
                    .andExpect(jsonPath("$.message").value("Account 9 not found"))
                    .andExpect(jsonPath("$.path").value("/missing"))
                    .andExpect(jsonPath("$.traceId").value("abc123"))
                    .andExpect(jsonPath("$.details").doesNotExist());
        } finally {
            MDC.remove("traceId");
        }
        mvc.perform(get("/forbidden")).andExpect(status().isForbidden());
        mvc.perform(get("/conflict")).andExpect(status().isConflict());
        mvc.perform(get("/rule")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.details[1]").value("New payee"));
        mvc.perform(get("/down")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/status")).andExpect(status().isGone()).andExpect(jsonPath("$.message").value("Gone away"));
    }

    @Test
    void frameworkErrorsAreReadable() throws Exception {
        mvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0]").value("name is required"));
        mvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Malformed request"));
        mvc.perform(get("/typed").param("n", "x")).andExpect(status().isBadRequest());
        mvc.perform(get("/header")).andExpect(status().isUnauthorized());
        mvc.perform(get("/header").header("X-User-Id", "1")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Missing header X-Other"));
    }

    @Test
    void springRequestErrorsKeepTheirStatus() throws Exception {
        mvc.perform(post("/me").header("X-User-Id", "7")).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
        mvc.perform(post("/body").contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/nothing-here")).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void dependencyFailuresAre503AndBugs500() throws Exception {
        mvc.perform(get("/timeout")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/boom")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Unexpected error. Quote the trace id when reporting it."));
    }

    @Test
    void adminPathsNeedTheAdminRole() throws Exception {
        mvc.perform(get("/admin/x")).andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/x").header("X-User-Id", "7").header("X-User-Role", "ROLE_USER"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("Bank administrators only"));
        mvc.perform(get("/admin/x").header("X-User-Id", "1").header("X-User-Role", "ROLE_ADMIN")).andExpect(status().isOk());
        mvc.perform(get("/master").header("X-User-Id", "7").header("X-User-Role", "ROLE_USER")).andExpect(status().isOk());
        mvc.perform(post("/master").header("X-User-Id", "7").header("X-User-Role", "ROLE_USER")).andExpect(status().isForbidden());
        mvc.perform(post("/master").header("X-User-Id", "1").header("X-User-Role", "ROLE_ADMIN")).andExpect(status().isOk());
    }
}
