package com.sunsetbeach.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.Room;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.RestAccessDeniedHandler;
import com.sunsetbeach.security.RestAuthEntryPoint;
import com.sunsetbeach.security.SecurityConfig;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.AvailabilityService;
import com.sunsetbeach.service.PricingService;
import com.sunsetbeach.service.RoomImageService;
import com.sunsetbeach.service.RoomService;
import com.sunsetbeach.service.UserService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies the auth boundary between staff-only reads, ADMIN-only reads, and public/unauthenticated
 * reads (including real file serving from {@code app.uploads.root}) added alongside the new
 * GET endpoints. Slices in RoomController/UserController/PublicController plus the real security
 * chain (SecurityConfig, JwtService) so 401/403/200 boundaries are exercised for real; only the
 * service layer below the controllers is mocked (RoomImageService is real, backed by a temp
 * directory, so the file-serving 200/404 cases hit an actual filesystem lookup).
 */
@WebMvcTest(controllers = {RoomController.class, UserController.class, PublicController.class})
@Import({SecurityConfig.class, JwtService.class, com.sunsetbeach.security.GuestJwtService.class, RestAuthEntryPoint.class, RestAccessDeniedHandler.class, RoomImageService.class,
        com.sunsetbeach.security.PublicQuoteRateLimiter.class, com.sunsetbeach.security.ContactRateLimiter.class})
class PublicAndStaffAccessTests {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String GUEST_JWT_SECRET = "test-guest-jwt-secret-at-least-32-bytes!!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    // PublicController's quote endpoint (GET /public/rooms/{id}/quote) - not exercised here, but
    // the slice's context needs the bean to start.
    @MockitoBean
    private com.sunsetbeach.service.BookingService bookingService;

    @MockitoBean
    private com.sunsetbeach.service.EmailService emailService;

    @MockitoBean
    private RoomService roomService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private PricingService pricingService;

    @MockitoBean
    private AvailabilityService availabilityService;

    // JwtAuthFilter now re-checks the issuing user's active/tokenVersion against the DB on every
    // request - see PosRoleHierarchyTests for the same setup and why one stub (id "user-1") is enough.
    @MockitoBean
    private UserRepository userRepository;

    // SecurityConfig's filter chain now also wires GuestJwtAuthFilter (see that class) - never
    // exercised by this staff/public suite, but the bean it depends on must still resolve for the
    // context to start.
    @MockitoBean
    private com.sunsetbeach.repository.GuestAccountRepository guestAccountRepository;

    @TempDir
    static Path uploadsRoot;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt-secret", () -> JWT_SECRET);
        registry.add("app.security.jwt-ttl-days", () -> "7");
        registry.add("app.security.guest-jwt-secret", () -> GUEST_JWT_SECRET);
        registry.add("app.security.guest-jwt-ttl-days", () -> "30");
        registry.add("app.uploads.root", () -> uploadsRoot.toString());
    }

    @BeforeEach
    void setUpUploadedFile() throws IOException {
        Path roomDir = uploadsRoot.resolve("rooms").resolve("room-1");
        Files.createDirectories(roomDir);
        Files.writeString(roomDir.resolve("photo.jpg"), "fake-jpeg-bytes");

        UserEntity entity = new UserEntity();
        entity.setId("user-1");
        entity.setEmail("manager@example.com");
        entity.setName(entity.getEmail());
        entity.setActive(true);
        when(userRepository.findById("user-1")).thenReturn(Optional.of(entity));
    }

    private String managerBearerToken() {
        return "Bearer " + jwtService.issue(new StaffPrincipal("user-1", "manager@example.com", Role.MANAGER));
    }

    @Test
    void publicRoomsList_withoutToken_isOk() throws Exception {
        when(roomService.list()).thenReturn(List.of(sampleRoom()));
        mockMvc.perform(get("/public/rooms")).andExpect(status().isOk());
    }

    /** One test, because the limiter's bucket is shared by the whole class: a lost message is never reported as sent. */
    @Test
    void contactMessage_saysWhetherItWasSent_andIsLimitedPerAddress() throws Exception {
        String body = "{\"name\":\" Ann \",\"email\":\"ann@example.com\",\"message\":\"Hello\"}";
        when(emailService.sendContactMessage("Ann", "ann@example.com", "Hello")).thenReturn(true, false);

        mockMvc.perform(contact("{\"name\":\" \",\"email\":\"ann@example.com\",\"message\":\"Hello\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(contact("{\"name\":\"Ann\",\"email\":\"nobody\",\"message\":\"Hello\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(contact(body)).andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(contact(body)).andExpect(status().isServiceUnavailable());
        }
        mockMvc.perform(contact(body)).andExpect(status().isTooManyRequests());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder contact(String body) {
        return post("/public/contact").contentType("application/json").content(body);
    }

    /**
     * The container re-dispatches a sendError() to /error as an ERROR-type request; before that
     * dispatch was permitted, a malformed body reached an authenticated manager as "401
     * Unauthorized" - which the admin UI reads as an expired session.
     */
    @Test
    void malformedJsonBody_fromAnAuthenticatedStaffer_isA400_notA401() throws Exception {
        mockMvc.perform(post("/rooms")
                        .header("Authorization", managerBearerToken())
                        .contentType("application/json")
                        .content("{bad"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void integerOverflowInBody_isA400_notA401() throws Exception {
        mockMvc.perform(post("/rooms")
                        .header("Authorization", managerBearerToken())
                        .contentType("application/json")
                        .content("{\"name\":\"Suite\",\"description\":\"A room with a long description\",\"capacity\":99999999999,\"basePrice\":100}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonBody_withoutToken_isStillUnauthorized() throws Exception {
        mockMvc.perform(post("/rooms").contentType("application/json").content("{bad")).andExpect(status().isUnauthorized());
    }

    @Test
    void staffRoomsList_withoutToken_isUnauthorized() throws Exception {
        mockMvc.perform(get("/rooms")).andExpect(status().isUnauthorized());
    }

    @Test
    void staffRoomsList_withManagerToken_isOk() throws Exception {
        when(roomService.list()).thenReturn(List.of(sampleRoom()));
        mockMvc.perform(get("/rooms").header("Authorization", managerBearerToken())).andExpect(status().isOk());
    }

    @Test
    void usersList_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", managerBearerToken())).andExpect(status().isForbidden());
    }

    @Test
    void roomImage_existingFile_withoutToken_isOkWithBytes() throws Exception {
        mockMvc.perform(get("/uploads/rooms/room-1/photo.jpg"))
                .andExpect(status().isOk())
                .andExpect(content().bytes("fake-jpeg-bytes".getBytes()));
    }

    @Test
    void roomImage_missingFile_isNotFound() throws Exception {
        mockMvc.perform(get("/uploads/rooms/room-1/does-not-exist.jpg")).andExpect(status().isNotFound());
    }

    // Directory-traversal defense itself (".." in filename/roomId, backslashes, etc.) is
    // covered exhaustively by RoomImageServiceTest at the unit level, where it isn't at the
    // mercy of how MockMvc/the servlet container happen to decode an encoded path segment.

    private static Room sampleRoom() {
        return new Room("room-1", "Ocean View Suite", "A lovely room", 2, 1, "1500.00", List.of(), OffsetDateTime.now());
    }
}
