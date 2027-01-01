package com.sunsetbeach.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.mapper.UserMapper;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.User;
import com.sunsetbeach.model.UserCreateInput;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.LoginRateLimiter;
import com.sunsetbeach.security.RestAccessDeniedHandler;
import com.sunsetbeach.security.RestAuthEntryPoint;
import com.sunsetbeach.security.SecurityConfig;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.UserService;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Exercises the real login/register/me boundary: bcrypt verification, JWT issuance, and the
 * ADMIN-only rule on /auth/register, all through the actual SecurityConfig + JwtService.
 */
@WebMvcTest(controllers = {AuthController.class})
@Import({SecurityConfig.class, JwtService.class, com.sunsetbeach.security.GuestJwtService.class, RestAuthEntryPoint.class, RestAccessDeniedHandler.class, UserMapper.class, LoginRateLimiter.class, com.sunsetbeach.config.ClockConfig.class})
class AuthControllerTests {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String GUEST_JWT_SECRET = "test-guest-jwt-secret-at-least-32-bytes!!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private UserService userService;

    // SecurityConfig's filter chain now also wires GuestJwtAuthFilter (see that class) - never
    // exercised by this staff-auth suite, but the bean it depends on must still resolve for the
    // context to start.
    @MockitoBean
    private com.sunsetbeach.repository.GuestAccountRepository guestAccountRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt-secret", () -> JWT_SECRET);
        registry.add("app.security.jwt-ttl-days", () -> "7");
        registry.add("app.security.guest-jwt-secret", () -> GUEST_JWT_SECRET);
        registry.add("app.security.guest-jwt-ttl-days", () -> "30");
    }

    /**
     * JwtAuthFilter now re-checks the issuing user's active/tokenVersion against the DB on
     * every request. Tests that need a specific entity (e.g. to assert its email/role in a
     * response) re-stub {@code findById} for that id afterwards - Mockito uses the
     * most-recently-defined matching stub, so that override wins over this generic fallback.
     */
    @BeforeEach
    void stubActiveUserForAnyId() {
        when(userRepository.findById(anyString())).thenAnswer(invocation -> {
            UserEntity entity = new UserEntity();
            entity.setId(invocation.getArgument(0));
            entity.setActive(true);
            return Optional.of(entity);
        });
    }

    private UserEntity managerEntity() {
        UserEntity entity = new UserEntity();
        entity.setId("user-1");
        entity.setEmail("manager@example.com");
        entity.setName(entity.getEmail());
        entity.setPasswordHash(passwordEncoder.encode("correct-password"));
        entity.setRole(Role.MANAGER);
        ReflectionTestUtils.setField(entity, "createdAt", LocalDateTime.now());
        return entity;
    }

    private String managerBearerToken() {
        return "Bearer " + jwtService.issue(new StaffPrincipal("user-1", "manager@example.com", Role.MANAGER));
    }

    @Test
    void login_correctPassword_returnsTokenAndUser() throws Exception {
        when(userRepository.findForLogin("manager@example.com")).thenReturn(Optional.of(managerEntity()));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"manager@example.com\",\"password\":\"correct-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("manager@example.com"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void login_wrongPassword_isUnauthorized() throws Exception {
        when(userRepository.findForLogin("manager@example.com")).thenReturn(Optional.of(managerEntity()));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"manager@example.com\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    @Test
    void login_disabledUser_isUnauthorized() throws Exception {
        UserEntity disabled = managerEntity();
        disabled.setActive(false);
        when(userRepository.findForLogin("manager@example.com")).thenReturn(Optional.of(disabled));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"manager@example.com\",\"password\":\"correct-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    @Test
    void login_unknownEmail_isUnauthorized() throws Exception {
        when(userRepository.findForLogin("nobody@example.com")).thenReturn(Optional.empty());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"whatever1\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_afterFiveFailuresFromSameIpAndEmail_isRateLimited() throws Exception {
        // Distinct email so this test's failures don't share the (ip, email) rate-limit
        // bucket with any other test's failed attempts in this class - the limiter bean
        // is a singleton reused across tests via Spring's test context cache.
        when(userRepository.findForLogin("rate-limited@example.com")).thenReturn(Optional.empty());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"rate-limited@example.com\",\"password\":\"whatever1\"}"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"rate-limited@example.com\",\"password\":\"whatever1\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void me_withValidToken_returnsCurrentUser() throws Exception {
        when(userRepository.findById("user-1")).thenReturn(Optional.of(managerEntity()));

        mockMvc.perform(get("/auth/me").header("Authorization", managerBearerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("manager@example.com"))
                .andExpect(jsonPath("$.role").value("MANAGER"));
    }

    @Test
    void me_withoutToken_isUnauthorized() throws Exception {
        mockMvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void register_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .header("Authorization", managerBearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\",\"password\":\"password1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void register_withAdminToken_delegatesToUserService() throws Exception {
        String adminToken = "Bearer " + jwtService.issue(new StaffPrincipal("admin-1", "admin@example.com", Role.ADMIN));
        User created = new User("user-2", "New Person", Role.MANAGER, true, List.of(), true, OffsetDateTime.now()).email("new@example.com");
        when(userService.create(any(UserCreateInput.class))).thenReturn(created);

        mockMvc.perform(post("/auth/register")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Person\",\"email\":\"new@example.com\",\"password\":\"password1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("new@example.com"));

        verify(userService).create(any(UserCreateInput.class));
    }

    @Test
    void changeOwnPassword_withoutToken_isUnauthorized() throws Exception {
        mockMvc.perform(patch("/auth/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"old\",\"newPassword\":\"a-new-password1\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changeOwnPassword_delegatesToUserServiceAndReturnsFreshToken() throws Exception {
        UserEntity updated = managerEntity();
        updated.setTokenVersion(1);
        when(userService.changeOwnPassword("user-1", "correct-password", "a-new-password1")).thenReturn(updated);

        mockMvc.perform(patch("/auth/password")
                        .header("Authorization", managerBearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"correct-password\",\"newPassword\":\"a-new-password1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("manager@example.com"));

        verify(userService).changeOwnPassword("user-1", "correct-password", "a-new-password1");
    }
}
