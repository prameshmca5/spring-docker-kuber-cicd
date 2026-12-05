package com.example.authservice;

import com.example.authservice.config.SecurityConfig;
import com.example.authservice.controller.AuthController;
import com.example.authservice.entity.User;
import com.example.authservice.repository.UserRepository;
import com.example.authservice.service.UserDetailsServiceImpl;
import com.example.authservice.util.JwtUtils;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The web layer with the real SecurityConfig, BCrypt and JWT signing; only the
 * database (UserRepository) is mocked.
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, UserDetailsServiceImpl.class, JwtUtils.class})
@TestPropertySource(properties = {
        "jwt.secret=" + AuthControllerTest.SECRET,
        "jwt.expiration=60000",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class AuthControllerTest {

    static final String SECRET = "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PasswordEncoder encoder;

    @MockBean
    private UserRepository userRepository;

    private User alice() {
        User u = new User("alice", "alice@example.com", encoder.encode("secret1"), "ROLE_USER");
        u.setId(7L);
        return u;
    }

    @Test
    void loginWithTheRightPasswordReturnsASignedJwt() throws Exception {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice()));

        MvcResult result = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"secret1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("Bearer"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("ROLE_USER"))
                .andReturn();

        String token = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        Claims claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
                .build().parseClaimsJws(token).getBody();
        assertThat(claims.getSubject()).isEqualTo("alice");
        assertThat(claims.get("userId", Long.class)).isEqualTo(7L);
        assertThat(claims.get("role", String.class)).isEqualTo("ROLE_USER");
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void loginWithAWrongPasswordIsRejected() throws Exception {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice()));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"wrong\"}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void loginForAnUnknownUserIsRejected() throws Exception {
        when(userRepository.findByUsername("nobody")).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"x\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void loginWithBlankFieldsIsABadRequest() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userRepository);
    }

    @Test
    void registerStoresAHashedPasswordWithTheUserRole() throws Exception {
        when(userRepository.existsByUsername("bob")).thenReturn(false);
        when(userRepository.existsByEmail("bob@example.com")).thenReturn(false);

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"email\":\"bob@example.com\",\"password\":\"secret1\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string("User registered successfully!"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("bob");
        assertThat(saved.getValue().getEmail()).isEqualTo("bob@example.com");
        assertThat(saved.getValue().getRole()).isEqualTo("ROLE_USER");
        assertThat(saved.getValue().getPassword()).isNotEqualTo("secret1");
        assertThat(encoder.matches("secret1", saved.getValue().getPassword())).isTrue();
    }

    @Test
    void registerRejectsATakenUsername() throws Exception {
        when(userRepository.existsByUsername("bob")).thenReturn(true);

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"email\":\"bob@example.com\",\"password\":\"secret1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Error: Username is already taken!"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerRejectsATakenEmail() throws Exception {
        when(userRepository.existsByUsername("bob")).thenReturn(false);
        when(userRepository.existsByEmail("bob@example.com")).thenReturn(true);

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"email\":\"bob@example.com\",\"password\":\"secret1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Error: Email is already in use!"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void registerValidatesTheBody() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"b\",\"email\":\"not-an-email\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(userRepository);
    }

    @Test
    void otherEndpointsNeedAuthentication() throws Exception {
        mvc.perform(get("/api/v1/users")).andExpect(status().isForbidden());
    }
}
