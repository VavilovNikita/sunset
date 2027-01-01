package com.sunsetbeach.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.config.JacksonConfig;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.model.AvailabilityResponse;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BookingSegment;
import com.sunsetbeach.model.BookingCalendarResponse;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.BookingGuestLinkInput;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.Guest;
import com.sunsetbeach.model.GuestCreateInput;
import com.sunsetbeach.model.GuestDetail;
import com.sunsetbeach.model.GuestUpdateInput;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.CloseOrderInput;
import com.sunsetbeach.model.DismissPrintJobsInput;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.MenuItem;
import com.sunsetbeach.model.MenuItemInput;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.model.PaymentsSummary;
import com.sunsetbeach.model.PricingResponse;
import com.sunsetbeach.model.PrintDocumentType;
import com.sunsetbeach.model.PrintJob;
import com.sunsetbeach.model.PrintAttemptResult;
import com.sunsetbeach.model.PrintJobStatus;
import com.sunsetbeach.model.PropertyMap;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.Room;
import com.sunsetbeach.model.RoomUnit;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.RoomUnitInput;
import com.sunsetbeach.model.RoomUnitPositionInput;
import com.sunsetbeach.model.RoomUnitUpdateInput;
import com.sunsetbeach.model.ShiftTotals;
import com.sunsetbeach.model.SpaAppointment;
import com.sunsetbeach.model.SpaAppointmentCreateInput;
import com.sunsetbeach.model.SpaAppointmentResult;
import com.sunsetbeach.model.SpaAppointmentScheduleInput;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.model.SpaAppointmentStatusUpdateInput;
import com.sunsetbeach.model.SpaAppointmentTreatment;
import com.sunsetbeach.model.SpaAppointmentTreatmentCreateInput;
import com.sunsetbeach.model.SpaSchedule;
import com.sunsetbeach.model.SpaTherapist;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import com.sunsetbeach.model.SwapSpaAppointmentTableInput;
import com.sunsetbeach.model.Table;
import com.sunsetbeach.model.TablePositionInput;
import com.sunsetbeach.model.TableShape;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.RestAccessDeniedHandler;
import com.sunsetbeach.security.RestAuthEntryPoint;
import com.sunsetbeach.security.SecurityConfig;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.AvailabilityService;
import com.sunsetbeach.service.BookingService;
import com.sunsetbeach.service.GuestService;
import com.sunsetbeach.service.MenuService;
import com.sunsetbeach.service.OrderService;
import com.sunsetbeach.service.PaymentService;
import com.sunsetbeach.service.PricingService;
import com.sunsetbeach.service.PrinterService;
import com.sunsetbeach.service.PropertyMapService;
import com.sunsetbeach.service.RoomService;
import com.sunsetbeach.service.RoomUnitService;
import com.sunsetbeach.service.ShiftService;
import com.sunsetbeach.service.SpaAppointmentService;
import com.sunsetbeach.service.SpaMapService;
import com.sunsetbeach.service.TableService;
import com.sunsetbeach.service.UserService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/**
 * Verifies the RoleHierarchy bean (ADMIN &gt; MANAGER &gt; CASHIER &gt; WAITER) behaves as
 * intended for the POS module's per-path role checks, and - the risk item this exists to close
 * - that it does NOT loosen the hard ADMIN-only restriction on {@code /users/**}.
 */
@WebMvcTest(
        controllers = {
            MenuController.class,
            OrderController.class,
            UserController.class,
            ShiftController.class,
            PaymentController.class,
            ReportController.class,
            PrinterController.class,
            RoomUnitController.class,
            BookingController.class,
            RoomController.class,
            PricingController.class,
            AvailabilityController.class,
            PropertyMapController.class,
            com.sunsetbeach.controller.AuditLogController.class,
            com.sunsetbeach.controller.MaintenanceTaskController.class,
            TableController.class,
            SpaController.class,
            RestaurantMapController.class,
            GuestController.class,
            com.sunsetbeach.controller.RosterController.class,
            com.sunsetbeach.controller.AttendanceDeviceController.class,
            com.sunsetbeach.controller.SettingsController.class,
            com.sunsetbeach.controller.NightAuditController.class,
            com.sunsetbeach.controller.LedgerController.class
        })
@Import({SecurityConfig.class, JwtService.class, com.sunsetbeach.security.GuestJwtService.class, RestAuthEntryPoint.class, RestAccessDeniedHandler.class, JacksonConfig.class,
        com.sunsetbeach.security.BookingRateLimiter.class})
class PosRoleHierarchyTests {

    private static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long!!";
    private static final String GUEST_JWT_SECRET = "test-guest-jwt-secret-at-least-32-bytes!!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JsonMapper objectMapper;

    @MockitoBean
    private com.sunsetbeach.service.TerminalHealthService terminalHealthService;

    @MockitoBean
    private MenuService menuService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ShiftService shiftService;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private com.sunsetbeach.service.RevenueExportService revenueExportService;

    @MockitoBean
    private com.sunsetbeach.service.ReportService reportService;

    @MockitoBean
    private PrinterService printerService;

    @MockitoBean
    private RoomUnitService roomUnitService;

    @MockitoBean
    private com.sunsetbeach.service.HousekeepingBoardService housekeepingBoardService;

    @MockitoBean
    private PropertyMapService propertyMapService;

    @MockitoBean
    private BookingService bookingService;

    @MockitoBean
    private com.sunsetbeach.service.BookingCalendarService bookingCalendarService;

    @MockitoBean
    private com.sunsetbeach.service.BookingOccupancyService bookingOccupancyService;

    @MockitoBean
    private RoomService roomService;

    @MockitoBean
    private PricingService pricingService;

    @MockitoBean
    private AvailabilityService availabilityService;

    @MockitoBean
    private com.sunsetbeach.service.AuditLogService auditLogService;

    @MockitoBean
    private com.sunsetbeach.service.MaintenanceTaskService maintenanceTaskService;

    @MockitoBean
    private TableService tableService;

    @MockitoBean
    private SpaAppointmentService spaAppointmentService;

    @MockitoBean
    private SpaMapService spaMapService;

    @MockitoBean
    private com.sunsetbeach.service.RestaurantMapService restaurantMapService;

    @MockitoBean
    private GuestService guestService;

    @MockitoBean
    private com.sunsetbeach.service.ShiftCodeService shiftCodeService;

    @MockitoBean
    private com.sunsetbeach.service.EmployeePatternService employeePatternService;

    @MockitoBean
    private com.sunsetbeach.service.RosterService rosterService;

    @MockitoBean
    private com.sunsetbeach.service.StaffAreaCoverageRuleService staffAreaCoverageRuleService;

    @MockitoBean
    private com.sunsetbeach.service.AttendanceService attendanceService;

    @MockitoBean
    private com.sunsetbeach.service.AttendanceDeviceService attendanceDeviceService;

    @MockitoBean
    private com.sunsetbeach.service.EmployeePayRateService employeePayRateService;

    @MockitoBean
    private com.sunsetbeach.service.RosterImportService rosterImportService;

    @MockitoBean
    private com.sunsetbeach.service.RosterGridImportService rosterGridImportService;

    @MockitoBean
    private com.sunsetbeach.service.MedicalLeaveService medicalLeaveService;

    @MockitoBean
    private com.sunsetbeach.service.RosterExportService rosterExportService;

    @MockitoBean
    private com.sunsetbeach.service.LifecycleEmailSettingsService lifecycleEmailSettingsService;

    @MockitoBean
    private com.sunsetbeach.service.PayslipService payslipService;

    @MockitoBean
    private com.sunsetbeach.service.PayslipSettingsService payslipSettingsService;

    @MockitoBean
    private com.sunsetbeach.service.VatSettingsService vatSettingsService;

    @MockitoBean
    private com.sunsetbeach.service.ServiceChargeSettingsService serviceChargeSettingsService;

    @MockitoBean
    private com.sunsetbeach.service.BookingTrackerService bookingTrackerService;

    @MockitoBean
    private com.sunsetbeach.service.BookingTrackerExportService bookingTrackerExportService;

    @MockitoBean
    private com.sunsetbeach.service.FutureBookingsService futureBookingsService;

    @MockitoBean
    private com.sunsetbeach.service.PrintLayoutService printLayoutService;

    @MockitoBean
    private com.sunsetbeach.service.NotificationSettingsService notificationSettingsService;

    @MockitoBean
    private com.sunsetbeach.service.StaffBotSettingsService staffBotSettingsService;

    @MockitoBean
    private com.sunsetbeach.service.ManualUpdateService manualUpdateService;

    @MockitoBean
    private com.sunsetbeach.service.ShiftChangeRequestService shiftChangeRequestService;

    @MockitoBean
    private com.sunsetbeach.service.ShiftRequestDeciderService shiftRequestDeciderService;

    @MockitoBean
    private com.sunsetbeach.service.NightAuditService nightAuditService;

    @MockitoBean
    private com.sunsetbeach.service.LedgerService ledgerService;

    // JwtAuthFilter now re-checks the issuing user's active/tokenVersion against the DB on every
    // request (see JwtAuthFilter/JwtService.ParsedToken) - every token this class issues uses id
    // "user-1" regardless of role, so one stub covers every test.
    @MockitoBean
    private UserRepository userRepository;

    // SecurityConfig's filter chain now also wires GuestJwtAuthFilter (see that class) - never
    // exercised by this staff-only role-hierarchy suite, but the bean it depends on must still
    // resolve for the context to start.
    @MockitoBean
    private com.sunsetbeach.repository.GuestAccountRepository guestAccountRepository;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwt-secret", () -> JWT_SECRET);
        registry.add("app.security.jwt-ttl-days", () -> "7");
        registry.add("app.security.guest-jwt-secret", () -> GUEST_JWT_SECRET);
        registry.add("app.security.guest-jwt-ttl-days", () -> "30");
    }

    @BeforeEach
    void stubActiveUser() {
        UserEntity entity = new UserEntity();
        entity.setId("user-1");
        entity.setEmail("user-1@example.com");
        entity.setName(entity.getEmail());
        entity.setActive(true);
        when(userRepository.findById("user-1")).thenReturn(Optional.of(entity));
    }

    private String token(Role role) {
        return "Bearer " + jwtService.issue(new StaffPrincipal("user-1", role.getValue().toLowerCase() + "@example.com", role));
    }

    /** Overrides stubActiveUser()'s default (no functions) for the tests that need FUNCTION_<name> authorities granted. */
    private void stubActiveUserWithFunctions(String... functions) {
        UserEntity entity = new UserEntity();
        entity.setId("user-1");
        entity.setEmail("user-1@example.com");
        entity.setName(entity.getEmail());
        entity.setActive(true);
        entity.setJobFunctions(functions);
        when(userRepository.findById("user-1")).thenReturn(Optional.of(entity));
    }

    // --- /users/** stays ADMIN-only despite the hierarchy granting everything else down-chain ---

    @Test
    void usersList_withAdminToken_isOk() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", token(Role.ADMIN))).andExpect(status().isOk());
    }

    @Test
    void usersList_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", token(Role.MANAGER))).andExpect(status().isForbidden());
    }

    @Test
    void usersList_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void usersList_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void resetUserPassword_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/password")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"a-new-password1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void resetUserPassword_withAdminToken_isOk() throws Exception {
        when(userService.resetPassword(eq("user-2"), anyString())).thenReturn(sampleUser());
        mockMvc.perform(patch("/users/user-2/password")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"a-new-password1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateUserActive_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/active")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateUserActive_withAdminToken_isOk() throws Exception {
        when(userService.setActive(eq("user-2"), anyString(), eq(false))).thenReturn(sampleUserUpdateResult());
        mockMvc.perform(patch("/users/user-2/active")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
    }

    // --- voiding a sent order line is MANAGER+, stricter than the WAITER floor of /orders/** ---

    private static final String VOID_BODY = "{\"quantity\":1,\"reason\":\"Guest sent it back\"}";

    @Test
    void voidOrderItem_belowManager_isForbidden() throws Exception {
        for (Role role : new Role[] {Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(post("/orders/order-1/items/item-1/void")
                            .header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VOID_BODY))
                    .andExpect(status().isForbidden());
        }
        verify(orderService, never()).voidItem(anyString(), anyString(), any(), anyString());
    }

    @Test
    void voidOrderItem_withManagerToken_isOk() throws Exception {
        when(orderService.voidItem(eq("order-1"), eq("item-1"), any(), eq("user-1"))).thenReturn(new Order());
        mockMvc.perform(post("/orders/order-1/items/item-1/void")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VOID_BODY))
                .andExpect(status().isOk());
    }

    // --- /settings/** is ADMIN-only too, reads included - stricter than the MANAGER floor most
    // admin screens use, so MANAGER is tested specifically ---

    private static final String LIFECYCLE_SETTINGS_BODY = "{\"preArrivalEnabled\":true,\"preArrivalDaysBefore\":3,"
            + "\"postStayEnabled\":true,\"postStayDaysAfter\":1,\"postStayReviewUrl\":null,"
            + "\"winBackEnabled\":false,\"winBackMonthsSinceStay\":12}";

    @Test
    void lifecycleEmailSettings_putBelowAdmin_isForbidden() throws Exception {
        for (Role role : new Role[] {Role.MANAGER, Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(put("/settings/lifecycle-emails")
                            .header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(LIFECYCLE_SETTINGS_BODY))
                    .andExpect(status().isForbidden());
        }
        verify(lifecycleEmailSettingsService, never()).update(any());
    }

    // --- /settings/vat: the same ADMIN-only tier, reads included. A MANAGER sees the rate only as
    // the one GET /reports/revenue-statistic computed with ---

    @Test
    void vatSettings_belowAdmin_isForbidden() throws Exception {
        for (Role role : new Role[] {Role.MANAGER, Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(get("/settings/vat").header("Authorization", token(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put("/settings/vat")
                            .header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"vatRate\":10}"))
                    .andExpect(status().isForbidden());
        }
        verify(vatSettingsService, never()).get();
        verify(vatSettingsService, never()).update(any());
    }

    @Test
    void vatSettings_withAdminToken_isOk() throws Exception {
        com.sunsetbeach.model.VatSettings settings = new com.sunsetbeach.model.VatSettings("7.00", java.time.OffsetDateTime.now());
        when(vatSettingsService.get()).thenReturn(settings);
        when(vatSettingsService.update(any())).thenReturn(settings);

        mockMvc.perform(get("/settings/vat").header("Authorization", token(Role.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/settings/vat")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vatRate\":7.5}"))
                .andExpect(status().isOk());
    }

    // --- /settings/service-charge: the same ADMIN-only tier as VAT ---

    @Test
    void serviceChargeSettings_belowAdmin_isForbidden_andAdminMayReadAndChange() throws Exception {
        for (Role role : new Role[] {Role.MANAGER, Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(get("/settings/service-charge").header("Authorization", token(role))).andExpect(status().isForbidden());
            mockMvc.perform(put("/settings/service-charge").header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"serviceChargeRate\":10}"))
                    .andExpect(status().isForbidden());
        }
        verify(serviceChargeSettingsService, never()).update(any());
        com.sunsetbeach.model.ServiceChargeSettings settings = new com.sunsetbeach.model.ServiceChargeSettings(
                "10.00", java.time.OffsetDateTime.parse("2031-01-01T00:00:00Z"));
        when(serviceChargeSettingsService.get()).thenReturn(settings);
        when(serviceChargeSettingsService.update(any())).thenReturn(settings);
        mockMvc.perform(get("/settings/service-charge").header("Authorization", token(Role.ADMIN))).andExpect(status().isOk());
        mockMvc.perform(put("/settings/service-charge").header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"serviceChargeRate\":12.5}"))
                .andExpect(status().isOk());
        for (String body : new String[] {"{}", "{\"serviceChargeRate\":-1}", "{\"serviceChargeRate\":100}"}) {
            mockMvc.perform(put("/settings/service-charge").header("Authorization", token(Role.ADMIN))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    // --- /reports/booking-tracker: read, export and both writes are MANAGER+ ---

    @Test
    void bookingTracker_belowManager_isForbidden_andManagerMayReadExportAndEdit() throws Exception {
        for (Role role : new Role[] {Role.CASHIER, Role.WAITER}) {
            String auth = token(role);
            mockMvc.perform(get("/reports/booking-tracker").header("Authorization", auth)).andExpect(status().isForbidden());
            mockMvc.perform(get("/reports/booking-tracker/export").header("Authorization", auth)).andExpect(status().isForbidden());
            mockMvc.perform(get("/reports/future-bookings").header("Authorization", auth)).andExpect(status().isForbidden());
            mockMvc.perform(get("/reports/future-bookings/export").header("Authorization", auth)).andExpect(status().isForbidden());
            mockMvc.perform(put("/reports/booking-tracker/months/2031-01").header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/reports/booking-tracker/snapshots/s1").header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
        }
        verify(bookingTrackerService, never()).updateMonth(any(), any());
        verify(bookingTrackerService, never()).updateSnapshot(any(), any());

        String manager = token(Role.MANAGER);
        when(bookingTrackerService.report(any(), any(), any())).thenReturn(new com.sunsetbeach.model.BookingTrackerReport());
        when(bookingTrackerExportService.export(any(), any(), any()))
                .thenReturn(new com.sunsetbeach.service.BookingTrackerExportService.Export("x.xlsx", new byte[] {1}));
        mockMvc.perform(get("/reports/booking-tracker?fromMonth=2031-01&toMonth=2031-03").header("Authorization", manager)).andExpect(status().isOk());
        mockMvc.perform(get("/reports/booking-tracker/export").header("Authorization", manager)).andExpect(status().isOk());
        mockMvc.perform(put("/reports/booking-tracker/months/2031-01").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targetRoomNights\":100}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/reports/booking-tracker/snapshots/s1").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"owner\":\"Nok\"}"))
                .andExpect(status().isOk());
        // Shape is checked before the service is asked.
        mockMvc.perform(get("/reports/booking-tracker?fromMonth=2031-13").header("Authorization", manager)).andExpect(status().isBadRequest());
        mockMvc.perform(put("/reports/booking-tracker/months/2031-13").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/reports/booking-tracker/months/2031-01").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targetRoomNights\":-1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/reports/booking-tracker/snapshots/s1").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"owner\":\"" + "x".repeat(121) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void vatSettings_missingOrOutOfRangeRate_isBadRequest() throws Exception {
        for (String body : new String[] {"{}", "{\"vatRate\":-1}", "{\"vatRate\":100}"}) {
            mockMvc.perform(put("/settings/vat")
                            .header("Authorization", token(Role.ADMIN))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(vatSettingsService, never()).update(any());
    }

    // --- Ledger: reads (and the trial balance, Z120) MANAGER+, writes ADMIN-only ---

    private static final String MANUAL_ENTRY_BODY =
            "{\"entryDate\":\"2031-01-01\",\"description\":\"Supplies\",\"lines\":["
                    + "{\"accountCode\":\"6000\",\"debit\":\"10.00\"},{\"accountCode\":\"1000\",\"credit\":\"10.00\"}]}";
    private static final String ACCOUNT_BODY = "{\"code\":\"6100\",\"name\":\"Utilities\",\"type\":\"EXPENSE\"}";
    private static final String REVERSE_BODY = "{\"description\":\"Wrong account\"}";

    @Test
    void ledgerReads_managerOk_belowManagerForbidden() throws Exception {
        when(ledgerService.trialBalance(anyString())).thenReturn(new com.sunsetbeach.model.TrialBalanceReport());
        when(ledgerService.listEntries(anyString(), anyString())).thenReturn(List.of());
        when(ledgerService.listAccounts()).thenReturn(List.of());
        String[] urls = {"/reports/trial-balance?asOf=2031-01-31", "/ledger/entries?from=2031-01-01&to=2031-01-31", "/ledger/accounts"};
        for (String url : urls) {
            mockMvc.perform(get(url).header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
            for (Role role : new Role[] {Role.CASHIER, Role.WAITER}) {
                mockMvc.perform(get(url).header("Authorization", token(role))).andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void trialBalance_missingOrMalformedAsOf_isBadRequest() throws Exception {
        for (String query : new String[] {"", "?asOf=2031-1-31"}) {
            mockMvc.perform(get("/reports/trial-balance" + query).header("Authorization", token(Role.MANAGER)))
                    .andExpect(status().isBadRequest());
        }
        verify(ledgerService, never()).trialBalance(any());
    }

    @Test
    void ledgerWrites_belowAdmin_areForbidden() throws Exception {
        for (Role role : new Role[] {Role.MANAGER, Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(post("/ledger/entries").header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON).content(MANUAL_ENTRY_BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/ledger/entries/entry-1/reverse").header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON).content(REVERSE_BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/ledger/accounts").header("Authorization", token(role))
                            .contentType(MediaType.APPLICATION_JSON).content(ACCOUNT_BODY))
                    .andExpect(status().isForbidden());
        }
        verify(ledgerService, never()).createManualEntry(any());
        verify(ledgerService, never()).reverse(any(), any());
        verify(ledgerService, never()).createAccount(any());
    }

    @Test
    void ledgerWrites_withAdminToken_areCreated() throws Exception {
        when(ledgerService.createManualEntry(any())).thenReturn(new com.sunsetbeach.model.JournalEntry());
        when(ledgerService.reverse(anyString(), any())).thenReturn(new com.sunsetbeach.model.JournalEntry());
        when(ledgerService.createAccount(any())).thenReturn(new com.sunsetbeach.model.LedgerAccount());

        mockMvc.perform(post("/ledger/entries").header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(MANUAL_ENTRY_BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/ledger/entries/entry-1/reverse").header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(REVERSE_BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/ledger/accounts").header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(ACCOUNT_BODY))
                .andExpect(status().isCreated());
    }

    // --- undoing a check-in or check-out is MANAGER+, although making one is CASHIER+ ---

    @Test
    void undoingACheckInOrCheckOut_isTheManagers() throws Exception {
        for (String route : new String[] {"/bookings/x/check-in/undo", "/bookings/x/check-out/undo"}) {
            for (Role role : new Role[] {Role.CASHIER, Role.WAITER}) {
                mockMvc.perform(post(route).header("Authorization", token(role))).andExpect(status().isForbidden());
            }
            int manager = mockMvc.perform(post(route).header("Authorization", token(Role.MANAGER))).andReturn().getResponse().getStatus();
            assertThat(manager).isNotIn(401, 403);
        }
    }

    // --- /night-audit is CASHIER+, lower than /reports/**' MANAGER+ - routine front-desk work ---

    private static final String NIGHT_AUDIT_CLOSE_BODY = "{\"date\":\"2026-09-27\",\"notes\":null}";

    @Test
    void nightAudit_withCashierToken_canViewAndClose() throws Exception {
        when(nightAuditService.get(any())).thenReturn(new com.sunsetbeach.model.NightAudit(
                "2026-09-27", java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(),
                new com.sunsetbeach.model.OccupancyReportRow(null, null, 0, 0, 0, null, "0.00", null, null), null));
        when(nightAuditService.close(any())).thenReturn(new com.sunsetbeach.model.NightAuditClosure(
                "2026-09-27", "user-1", "Cashier", java.time.OffsetDateTime.now(), null));

        mockMvc.perform(get("/night-audit").header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/night-audit/close")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NIGHT_AUDIT_CLOSE_BODY))
                .andExpect(status().isOk());
    }

    @Test
    void nightAudit_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/night-audit").header("Authorization", token(Role.WAITER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/night-audit/close")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(NIGHT_AUDIT_CLOSE_BODY))
                .andExpect(status().isForbidden());
        verify(nightAuditService, never()).close(any());
    }

    @Test
    void lifecycleEmailSettings_getBelowAdmin_isForbidden() throws Exception {
        for (Role role : new Role[] {Role.MANAGER, Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(get("/settings/lifecycle-emails").header("Authorization", token(role)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void lifecycleEmailSettings_withAdminToken_isOk() throws Exception {
        com.sunsetbeach.model.LifecycleEmailSettings settings = new com.sunsetbeach.model.LifecycleEmailSettings(
                true, 3, true, 1, null, false, 12, java.time.OffsetDateTime.now());
        when(lifecycleEmailSettingsService.get()).thenReturn(settings);
        when(lifecycleEmailSettingsService.update(any())).thenReturn(settings);

        mockMvc.perform(get("/settings/lifecycle-emails").header("Authorization", token(Role.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/settings/lifecycle-emails")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LIFECYCLE_SETTINGS_BODY))
                .andExpect(status().isOk());
    }

    @Test
    void lifecycleEmailSettings_outOfRangeNumber_isBadRequest() throws Exception {
        mockMvc.perform(put("/settings/lifecycle-emails")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LIFECYCLE_SETTINGS_BODY.replace("\"winBackMonthsSinceStay\":12", "\"winBackMonthsSinceStay\":0")))
                .andExpect(status().isBadRequest());
        verify(lifecycleEmailSettingsService, never()).update(any());
    }

    @Test
    void updateUserFunctions_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/functions")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"functions\":[\"ENGINEER\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateUserFunctions_withAdminToken_isOk() throws Exception {
        when(userService.updateFunctions(eq("user-2"), any())).thenReturn(sampleUserUpdateResult());
        mockMvc.perform(patch("/users/user-2/functions")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"functions\":[\"ENGINEER\"]}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateUserOvertimeEligibility_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/overtime-eligibility")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overtimeEligible\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateUserOvertimeEligibility_withAdminToken_isOk() throws Exception {
        when(userService.updateOvertimeEligible(eq("user-2"), eq(false))).thenReturn(sampleUser());
        mockMvc.perform(patch("/users/user-2/overtime-eligibility")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overtimeEligible\":false}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateUserName_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/name")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Renamed\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateUserName_withAdminToken_isOk() throws Exception {
        when(userService.updateName(eq("user-2"), any())).thenReturn(sampleUser());
        mockMvc.perform(patch("/users/user-2/name")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Renamed\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateUserName_emptyOrMissing_isRejectedBySchemaBeforeTheService() throws Exception {
        for (String body : new String[] {"{\"name\":\"\"}", "{}"}) {
            mockMvc.perform(patch("/users/user-2/name")
                            .header("Authorization", token(Role.ADMIN))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(userService, never()).updateName(any(), any());
    }

    @Test
    void updateUserFullName_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/full-name")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Full Name\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateUserFullName_withAdminToken_isOk() throws Exception {
        when(userService.updateFullName(eq("user-2"), any())).thenReturn(sampleUser());
        mockMvc.perform(patch("/users/user-2/full-name")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Full Name\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateUserEnrollmentNumber_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/users/user-2/enrollment-number")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enrollmentNumber\":123}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateUserEnrollmentNumber_withAdminToken_isOk() throws Exception {
        when(userService.updateEnrollmentNumber(eq("user-2"), any())).thenReturn(sampleUser());
        mockMvc.perform(patch("/users/user-2/enrollment-number")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enrollmentNumber\":123}"))
                .andExpect(status().isOk());
    }

    // --- POST /menu requires MANAGER or above ---

    @Test
    void createMenuItem_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/menu")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleMenuItemInput())))
                .andExpect(status().isForbidden());
    }

    @Test
    void createMenuItem_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(post("/menu")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleMenuItemInput())))
                .andExpect(status().isForbidden());
    }

    @Test
    void createMenuItem_withManagerToken_isCreated() throws Exception {
        when(menuService.create(any())).thenReturn(sampleMenuItem());
        mockMvc.perform(post("/menu")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleMenuItemInput())))
                .andExpect(status().isCreated());
    }

    @Test
    void createMenuItem_withAdminToken_isCreated() throws Exception {
        // Hierarchy: ADMIN > MANAGER, so ADMIN must also satisfy a hasRole(MANAGER) check.
        when(menuService.create(any())).thenReturn(sampleMenuItem());
        mockMvc.perform(post("/menu")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleMenuItemInput())))
                .andExpect(status().isCreated());
    }

    // --- POST /orders requires WAITER or above (i.e. any staff role) ---

    @Test
    void createOrder_withWaiterToken_isCreated() throws Exception {
        when(orderService.create(any(), anyString())).thenReturn(sampleOrder());
        mockMvc.perform(post("/orders")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrderCreateInput())))
                .andExpect(status().isCreated());
    }

    // --- POST /orders/{id}/close requires CASHIER or above - WAITER is not enough ---

    @Test
    void closeOrder_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/orders/order-1/close")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CloseOrderInput(PaymentMethod.CASH))))
                .andExpect(status().isForbidden());
    }

    @Test
    void closeOrder_withCashierToken_isOk() throws Exception {
        when(orderService.close(anyString(), any(), anyString())).thenReturn(sampleOrder());
        mockMvc.perform(post("/orders/order-1/close")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CloseOrderInput(PaymentMethod.CASH))))
                .andExpect(status().isOk());
    }

    // --- POST /orders/{id}/print-receipt requires CASHIER or above, the same floor as close ---

    @Test
    void printOrderReceipt_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/orders/order-1/print-receipt").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void printOrderReceipt_withCashierToken_isCreated() throws Exception {
        when(orderService.printReceipt(anyString())).thenReturn(new PrintAttemptResult(false));
        mockMvc.perform(post("/orders/order-1/print-receipt").header("Authorization", token(Role.CASHIER))).andExpect(status().isCreated());
    }

    // --- GET /shifts/{id}/export requires MANAGER or above - CASHIER is not enough ---

    @Test
    void exportShift_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/shifts/shift-1/export").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void exportShift_withManagerToken_isOk() throws Exception {
        when(shiftService.exportCsv(anyString())).thenReturn("ID,Order,Method,Amount,Booking,Recorded by,Created at");
        mockMvc.perform(get("/shifts/shift-1/export").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    // --- GET /shifts requires MANAGER or above - CASHIER is not enough ---

    @Test
    void listShifts_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/shifts").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void listShifts_withManagerToken_isOk() throws Exception {
        when(shiftService.list(any(), any(), any())).thenReturn(List.of());
        mockMvc.perform(get("/shifts").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    // --- GET /payments/summary requires MANAGER or above - CASHIER is not enough ---

    @Test
    void paymentsSummary_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/payments/summary?from=2031-01-01&to=2031-01-31").header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void paymentsSummary_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/payments/summary?from=2031-01-01&to=2031-01-31").header("Authorization", token(Role.WAITER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void paymentsSummary_withManagerToken_isOk() throws Exception {
        when(paymentService.getSummary(anyString(), anyString())).thenReturn(samplePaymentsSummary());
        mockMvc.perform(get("/payments/summary?from=2031-01-01&to=2031-01-31").header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isOk());
    }

    @Test
    void paymentsSummary_missingFromParam_isBadRequest() throws Exception {
        mockMvc.perform(get("/payments/summary?to=2031-01-31").header("Authorization", token(Role.MANAGER))).andExpect(status().isBadRequest());
    }

    // --- GET /reports/revenue-export: same MANAGER floor as /payments/summary ---

    @Test
    void revenueExport_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/reports/revenue-export?from=2031-01-01&to=2031-01-31").header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void revenueExport_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/reports/revenue-export?from=2031-01-01&to=2031-01-31").header("Authorization", token(Role.WAITER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void revenueExport_withManagerToken_isOk() throws Exception {
        when(revenueExportService.export(anyString(), anyString())).thenReturn(new byte[] {1});
        mockMvc.perform(get("/reports/revenue-export?from=2031-01-01&to=2031-01-31").header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isOk());
    }

    @Test
    void revenueExport_missingOrMalformedDate_isBadRequest() throws Exception {
        for (String query : new String[] {"to=2031-01-31", "from=2031-01-01", "from=2031-1-1&to=2031-01-31", "from=yesterday&to=2031-01-31"}) {
            mockMvc.perform(get("/reports/revenue-export?" + query).header("Authorization", token(Role.MANAGER)))
                    .andExpect(status().isBadRequest());
        }
        verify(revenueExportService, never()).export(any(), any());
    }

    @Test
    void revenueExport_fromAfterTo_isBadRequest() throws Exception {
        when(revenueExportService.export(anyString(), anyString())).thenThrow(com.sunsetbeach.error.ValidationException.field("to", "must be on or after from"));
        mockMvc.perform(get("/reports/revenue-export?from=2031-02-01&to=2031-01-31").header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isBadRequest());
    }

    // --- GET /reports/occupancy, /reports/pos-sales-mix, /reports/guest-ltv, top-production, market-segment, forecast, revenue-statistic: same MANAGER floor ---

    private static final String[] DASHBOARD_REPORTS = {
        "/reports/occupancy?from=2031-01-01&to=2031-01-31",
        "/reports/pos-sales-mix?from=2031-01-01&to=2031-01-31",
        "/reports/guest-ltv",
        "/reports/top-production?from=2031-01-01&to=2031-01-31",
        "/reports/market-segment?from=2031-01-01&to=2031-01-31",
        "/reports/forecast?from=2031-01-01&to=2031-01-31",
        "/reports/revenue-statistic?from=2031-01-01&to=2031-01-31",
    };

    @Test
    void dashboardReports_belowManager_areForbidden() throws Exception {
        for (String url : DASHBOARD_REPORTS) {
            for (Role role : new Role[] {Role.CASHIER, Role.WAITER}) {
                mockMvc.perform(get(url).header("Authorization", token(role))).andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void dashboardReports_withManagerToken_areOk() throws Exception {
        when(reportService.occupancy(anyString(), anyString())).thenReturn(new com.sunsetbeach.model.OccupancyReport());
        when(reportService.posSalesMix(anyString(), anyString())).thenReturn(new com.sunsetbeach.model.PosSalesMixReport());
        when(reportService.guestLtv(any())).thenReturn(new com.sunsetbeach.model.GuestLtvReport());
        when(reportService.topProduction(anyString(), anyString())).thenReturn(new com.sunsetbeach.model.TopProductionReport());
        when(reportService.marketSegment(anyString(), anyString())).thenReturn(new com.sunsetbeach.model.MarketSegmentReport());
        when(reportService.forecast(anyString(), anyString())).thenReturn(new com.sunsetbeach.model.ForecastReport());
        when(reportService.revenueStatistic(anyString(), anyString())).thenReturn(new com.sunsetbeach.model.RevenueStatisticReport());
        for (String url : DASHBOARD_REPORTS) {
            mockMvc.perform(get(url).header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
        }
    }

    @Test
    void dashboardReports_missingOrMalformedDate_isBadRequest() throws Exception {
        for (String path : new String[] {"/reports/occupancy", "/reports/pos-sales-mix", "/reports/top-production", "/reports/market-segment", "/reports/forecast", "/reports/revenue-statistic"}) {
            for (String query : new String[] {"to=2031-01-31", "from=2031-01-01", "from=2031-1-1&to=2031-01-31"}) {
                mockMvc.perform(get(path + "?" + query).header("Authorization", token(Role.MANAGER))).andExpect(status().isBadRequest());
            }
        }
        verify(reportService, never()).occupancy(any(), any());
        verify(reportService, never()).posSalesMix(any(), any());
        verify(reportService, never()).topProduction(any(), any());
        verify(reportService, never()).marketSegment(any(), any());
        verify(reportService, never()).forecast(any(), any());
        verify(reportService, never()).revenueStatistic(any(), any());
    }

    // --- GET /reports/manager: MANAGER floor like the rest; GET /reports/in-house: the one CASHIER+ report ---

    @Test
    void managerReport_managerOk_cashierForbidden() throws Exception {
        when(reportService.manager(any())).thenReturn(new com.sunsetbeach.model.ManagerReport());
        mockMvc.perform(get("/reports/manager?date=2031-01-31").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
        for (Role role : new Role[] {Role.CASHIER, Role.WAITER}) {
            mockMvc.perform(get("/reports/manager").header("Authorization", token(role))).andExpect(status().isForbidden());
        }
    }

    @Test
    void inHouseReport_cashierOk_waiterForbidden() throws Exception {
        when(reportService.inHouse(any())).thenReturn(new com.sunsetbeach.model.InHouseReport());
        for (Role role : new Role[] {Role.CASHIER, Role.MANAGER}) {
            mockMvc.perform(get("/reports/in-house?date=2031-01-31").header("Authorization", token(role))).andExpect(status().isOk());
        }
        mockMvc.perform(get("/reports/in-house").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void singleNightReports_malformedDate_isBadRequest() throws Exception {
        for (String path : new String[] {"/reports/in-house", "/reports/manager"}) {
            mockMvc.perform(get(path + "?date=2031-1-1").header("Authorization", token(Role.MANAGER))).andExpect(status().isBadRequest());
        }
        verify(reportService, never()).inHouse(any());
        verify(reportService, never()).manager(any());
    }

    @Test
    void guestLtv_limitOutOfRange_isBadRequest() throws Exception {
        for (String limit : new String[] {"0", "201", "abc"}) {
            mockMvc.perform(get("/reports/guest-ltv?limit=" + limit).header("Authorization", token(Role.MANAGER))).andExpect(status().isBadRequest());
        }
        verify(reportService, never()).guestLtv(any());
    }

    // --- GET /audit-log requires MANAGER or above - same reasoning as /payments/summary above:
    // the disputes it exists to resolve need to be investigable without escalating to an admin. ---

    @Test
    void auditLog_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/audit-log").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void auditLog_withManagerToken_isOk() throws Exception {
        when(auditLogService.search(any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean()))
                .thenReturn(new com.sunsetbeach.model.AuditLogPage(List.of(), 0, 50, 0));
        mockMvc.perform(get("/audit-log").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    // --- /printers and /print-jobs require MANAGER or above ---

    @Test
    void listPrinters_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/printers").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void listPrinters_withManagerToken_isOk() throws Exception {
        when(printerService.list()).thenReturn(List.of());
        mockMvc.perform(get("/printers").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    @Test
    void listPrintJobs_withWaiterToken_isOk() throws Exception {
        // Unlike /printers/**, the queue itself is WAITER+ - PrinterService does the actual
        // per-role document-type filtering, not the security gate.
        when(printerService.listPrintJobs(any(), any(), anyBoolean(), eq(Role.WAITER))).thenReturn(List.of());
        mockMvc.perform(get("/print-jobs").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void listPrintJobs_withManagerToken_isOk() throws Exception {
        when(printerService.listPrintJobs(any(), any(), anyBoolean(), eq(Role.MANAGER))).thenReturn(List.of());
        mockMvc.perform(get("/print-jobs").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    @Test
    void retryPrintJob_withWaiterToken_isOk() throws Exception {
        when(printerService.retryPrintJob(anyString(), eq(Role.WAITER))).thenReturn(samplePrintJob());
        mockMvc.perform(post("/print-jobs/job-1/retry").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    // Deliberately the same WAITER+ floor as retry, not a higher one - see dismissPrintJobs's
    // javadoc (PrinterService) and the SecurityConfig comment for why.
    @Test
    void dismissPrintJobs_withWaiterToken_isOk() throws Exception {
        when(printerService.dismissPrintJobs(any(), any(), eq(Role.WAITER), anyString())).thenReturn(List.of(samplePrintJob()));
        mockMvc.perform(post("/print-jobs/dismiss")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DismissPrintJobsInput(List.of("job-1")))))
                .andExpect(status().isOk());
    }

    // --- GET /room-units is open to any staff role, including WAITER - room numbers aren't
    // sensitive, and a CASHIER needs this list to pick a candidate before calling
    // PUT /bookings/{id}/room-unit below. Mutating endpoints stay MANAGER-only. ---

    @Test
    void listRoomUnits_withWaiterToken_isOk() throws Exception {
        when(roomUnitService.list(null)).thenReturn(List.of());
        mockMvc.perform(get("/room-units").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void createRoomUnit_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(post("/room-units")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitInput("room-1", "203"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createRoomUnit_withManagerToken_isCreated() throws Exception {
        when(roomUnitService.create(any())).thenReturn(sampleRoomUnit());
        mockMvc.perform(post("/room-units")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitInput("room-1", "203"))))
                .andExpect(status().isCreated());
    }

    @Test
    void updateRoomUnit_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/room-units/unit-1")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitUpdateInput("203", true))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteRoomUnit_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(delete("/room-units/unit-1").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void deleteRoomUnit_withManagerToken_isOk() throws Exception {
        mockMvc.perform(delete("/room-units/unit-1").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    // --- Manual blocks (RoomUnitBlock.reason can carry internal staff notes) stay MANAGER-only
    // even though the parent GET /room-units above is open to every staff role - the two must
    // not be assumed to share visibility. ---

    @Test
    void listRoomUnitBlocks_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(get("/room-units/unit-1/blocks").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void listRoomUnitBlocks_withManagerToken_isOk() throws Exception {
        when(roomUnitService.listBlocks("unit-1")).thenReturn(List.of());
        mockMvc.perform(get("/room-units/unit-1/blocks").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    // --- PATCH /room-units/positions (property map editor's batch save) is MANAGER-only, same
    // tier as the rest of /room-units/** writes - falls through to that catch-all, no dedicated
    // rule in SecurityConfig, this is the regression test for that. ---

    @Test
    void saveRoomUnitPositions_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/room-units/positions")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(new RoomUnitPositionInput("unit-1").positionX(BigDecimal.valueOf(0.5)).positionY(BigDecimal.valueOf(0.5))))))
                .andExpect(status().isForbidden());
    }

    @Test
    void saveRoomUnitPositions_withManagerToken_isOk() throws Exception {
        when(roomUnitService.savePositions(any())).thenReturn(List.of(sampleRoomUnit()));
        mockMvc.perform(patch("/room-units/positions")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(new RoomUnitPositionInput("unit-1").positionX(BigDecimal.valueOf(0.5)).positionY(BigDecimal.valueOf(0.5))))))
                .andExpect(status().isOk());
    }

    // --- PATCH /tables/positions (spa floor-plan editor's batch save) is MANAGER-only, same
    // tier and same "falls through to the PATCH /tables/** catch-all" reasoning as
    // PATCH /room-units/positions above. ---

    @Test
    void saveTablePositions_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/tables/positions")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                List.of(new TablePositionInput("table-1").positionX(BigDecimal.valueOf(0.5)).positionY(BigDecimal.valueOf(0.5))))))
                .andExpect(status().isForbidden());
    }

    @Test
    void saveTablePositions_withManagerToken_isOk() throws Exception {
        when(tableService.savePositions(any())).thenReturn(List.of(sampleTable()));
        mockMvc.perform(patch("/tables/positions")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                List.of(new TablePositionInput("table-1").positionX(BigDecimal.valueOf(0.5)).positionY(BigDecimal.valueOf(0.5))))))
                .andExpect(status().isOk());
    }

    // --- Spa: booking/reading the half-hour grid is CASHIER+ - reception is the only surface in
    // v1, no therapist self-service (see JobFunction.THERAPIST). ---

    @Test
    void getSpaSchedule_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/spa-appointments?date=2027-01-01").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void getSpaSchedule_withWaiterTokenAndTherapistFunction_isOk() throws Exception {
        // A therapist reads the schedule they work to whatever their role - the function is independent of RoleHierarchy.
        stubActiveUserWithFunctions("THERAPIST");
        when(spaAppointmentService.getSchedule(any())).thenReturn(sampleSpaSchedule());
        mockMvc.perform(get("/spa-appointments?date=2027-01-01").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void getSpaSchedule_withWaiterTokenAndAnotherFunction_isForbidden() throws Exception {
        stubActiveUserWithFunctions("HOUSEKEEPER");
        mockMvc.perform(get("/spa-appointments?date=2027-01-01").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void listSpaTherapists_withWaiterTokenAndTherapistFunction_isOk() throws Exception {
        stubActiveUserWithFunctions("THERAPIST");
        when(spaAppointmentService.listTherapists()).thenReturn(List.of(new SpaTherapist("user-1", "Therapist One").email("therapist@example.com")));
        mockMvc.perform(get("/spa-appointments/therapists").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void everySpaChange_withWaiterTokenAndTherapistFunction_isForbidden() throws Exception {
        // The function is read access only: not one of the writes opens up.
        stubActiveUserWithFunctions("THERAPIST");
        String auth = token(Role.WAITER);
        String json = "{}";
        mockMvc.perform(post("/spa-appointments").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mockMvc.perform(patch("/spa-appointments/appt-1/status").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mockMvc.perform(patch("/spa-appointments/appt-1/schedule").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mockMvc.perform(post("/spa-appointments/appt-1/swap-table").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mockMvc.perform(post("/spa-appointments/appt-1/treatments").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/spa-appointments/appt-1/treatments/treatment-1").header("Authorization", auth)).andExpect(status().isForbidden());
        mockMvc.perform(post("/spa-appointments/appt-1/bill-missing-treatments").header("Authorization", auth)).andExpect(status().isForbidden());
        mockMvc.perform(get("/spa-map").header("Authorization", auth)).andExpect(status().isForbidden());
    }

    @Test
    void getSpaSchedule_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.getSchedule(any())).thenReturn(sampleSpaSchedule());
        mockMvc.perform(get("/spa-appointments?date=2027-01-01").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void listSpaTherapists_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/spa-appointments/therapists").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void listSpaTherapists_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.listTherapists()).thenReturn(List.of(new SpaTherapist("user-1", "Therapist One").email("therapist@example.com")));
        mockMvc.perform(get("/spa-appointments/therapists").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void createSpaAppointment_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/spa-appointments")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SpaAppointmentCreateInput("booking-1", "table-1", "user-1", "menu-1", "2027-01-01", "10:00"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createSpaAppointment_withCashierToken_isCreated() throws Exception {
        when(spaAppointmentService.create(any(), anyString())).thenReturn(new SpaAppointmentResult(sampleSpaAppointment(), null));
        mockMvc.perform(post("/spa-appointments")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SpaAppointmentCreateInput("booking-1", "table-1", "user-1", "menu-1", "2027-01-01", "10:00"))))
                .andExpect(status().isCreated());
    }

    @Test
    void updateSpaAppointmentStatus_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/spa-appointments/appt-1/status")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SpaAppointmentStatusUpdateInput(SpaAppointmentStatus.CANCELLED))))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateSpaAppointmentStatus_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.updateStatus(eq("appt-1"), any(), anyString())).thenReturn(sampleSpaAppointment());
        mockMvc.perform(patch("/spa-appointments/appt-1/status")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SpaAppointmentStatusUpdateInput(SpaAppointmentStatus.CANCELLED))))
                .andExpect(status().isOk());
    }

    @Test
    void updateSpaAppointmentSchedule_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/spa-appointments/appt-1/schedule")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SpaAppointmentScheduleInput("table-1", "user-1", "2027-01-01", "10:00"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateSpaAppointmentSchedule_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.updateSchedule(eq("appt-1"), any(), anyString())).thenReturn(sampleSpaAppointment());
        mockMvc.perform(patch("/spa-appointments/appt-1/schedule")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SpaAppointmentScheduleInput("table-1", "user-1", "2027-01-01", "10:00"))))
                .andExpect(status().isOk());
    }

    @Test
    void swapSpaAppointmentTable_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/spa-appointments/appt-1/swap-table")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwapSpaAppointmentTableInput("appt-2"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void swapSpaAppointmentTable_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.swapTables(eq("appt-1"), any(), anyString())).thenReturn(sampleSpaAppointment());
        mockMvc.perform(post("/spa-appointments/appt-1/swap-table")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwapSpaAppointmentTableInput("appt-2"))))
                .andExpect(status().isOk());
    }

    @Test
    void addSpaAppointmentTreatment_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/spa-appointments/appt-1/treatments")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SpaAppointmentTreatmentCreateInput("menu-1"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void addSpaAppointmentTreatment_withCashierToken_isCreated() throws Exception {
        when(spaAppointmentService.addTreatment(eq("appt-1"), any(), anyString())).thenReturn(sampleSpaAppointment());
        mockMvc.perform(post("/spa-appointments/appt-1/treatments")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SpaAppointmentTreatmentCreateInput("menu-1"))))
                .andExpect(status().isCreated());
    }

    @Test
    void removeSpaAppointmentTreatment_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(delete("/spa-appointments/appt-1/treatments/treatment-1").header("Authorization", token(Role.WAITER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void removeSpaAppointmentTreatment_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.removeTreatment(eq("appt-1"), eq("treatment-1"), anyString())).thenReturn(sampleSpaAppointment());
        mockMvc.perform(delete("/spa-appointments/appt-1/treatments/treatment-1").header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isOk());
    }

    @Test
    void billMissingSpaTreatments_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/spa-appointments/appt-1/bill-missing-treatments").header("Authorization", token(Role.WAITER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void billMissingSpaTreatments_withCashierToken_isOk() throws Exception {
        when(spaAppointmentService.billMissingTreatments(eq("appt-1"), anyString())).thenReturn(sampleSpaAppointment());
        mockMvc.perform(post("/spa-appointments/appt-1/bill-missing-treatments").header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isOk());
    }

    // --- Property map: viewing is CASHIER+ (same floor as GET /bookings/today), replacing the
    // background image is MANAGER+ (same floor as POST /rooms/{id}/images). ---

    @Test
    void getPropertyMap_withCashierToken_isOk() throws Exception {
        when(propertyMapService.get()).thenReturn(samplePropertyMap());
        mockMvc.perform(get("/property-map").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void getPropertyMap_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/property-map").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void getPropertyMapImage_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/property-map/image").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void uploadPropertyMapImage_withCashierToken_isForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "plan.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/property-map/image").file(file).header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadPropertyMapImage_withManagerToken_isCreated() throws Exception {
        when(propertyMapService.uploadImage(any())).thenReturn(samplePropertyMap());
        MockMultipartFile file = new MockMultipartFile("file", "plan.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/property-map/image").file(file).header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isCreated());
    }

    // --- Spa map: same CASHIER-viewing/MANAGER-replacing split as the property map just above -
    // mirrored deliberately, see SpaMapService's own class javadoc. ---

    @Test
    void getSpaMap_withCashierToken_isOk() throws Exception {
        when(spaMapService.get()).thenReturn(sampleSpaMap());
        mockMvc.perform(get("/spa-map").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void getSpaMap_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/spa-map").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void getSpaMapImage_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/spa-map/image").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void uploadSpaMapImage_withCashierToken_isForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "plan.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/spa-map/image").file(file).header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadSpaMapImage_withManagerToken_isCreated() throws Exception {
        when(spaMapService.uploadImage(any())).thenReturn(sampleSpaMap());
        MockMultipartFile file = new MockMultipartFile("file", "plan.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/spa-map/image").file(file).header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isCreated());
    }

    // --- Restaurant map: any staff reads it (a waiter finding a table, same floor as GET
    // /tables), only MANAGER+ replaces the image - unlike the spa map's CASHIER read floor. ---

    @Test
    void getRestaurantMap_withWaiterToken_isOk() throws Exception {
        when(restaurantMapService.get()).thenReturn(sampleRestaurantMap());
        mockMvc.perform(get("/restaurant-map").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void uploadRestaurantMapImage_withCashierToken_isForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "plan.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/restaurant-map/image").file(file).header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadRestaurantMapImage_withManagerToken_isCreated() throws Exception {
        when(restaurantMapService.uploadImage(any())).thenReturn(sampleRestaurantMap());
        MockMultipartFile file = new MockMultipartFile("file", "plan.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/restaurant-map/image").file(file).header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isCreated());
    }

    // --- PUT /bookings/{id}/room-unit requires CASHIER or above - and now that GET /room-units
    // is WAITER+, a CASHIER can actually list candidates before calling it. This is the
    // asymmetry (action allowed, prerequisite read blocked) this test class was missing
    // coverage for. ---

    @Test
    void assignBookingRoomUnit_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(put("/bookings/booking-1/room-unit")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitAssignmentInput().roomUnitId("unit-1"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void assignBookingRoomUnit_withCashierToken_isOk() throws Exception {
        when(bookingService.assignRoomUnit(eq("booking-1"), any())).thenReturn(sampleBooking());
        mockMvc.perform(put("/bookings/booking-1/room-unit")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitAssignmentInput().roomUnitId("unit-1"))))
                .andExpect(status().isOk());
    }

    /**
     * Regression test for a real bug this endpoint had: {@code roomUnitId} used to be listed
     * under {@code required} in openapi.yaml (nullable but required-present), which made the
     * generator emit {@code @NotNull} on the {@code JsonNullable<String>} getter. Because
     * {@code org.openapitools:jackson-databind-nullable}'s Jakarta integration registers an
     * {@code @UnwrapByDefault ValueExtractor} for {@code JsonNullable}, that {@code @NotNull}
     * validated the *unwrapped* value - silently rejecting the exact {@code roomUnitId: null}
     * payload this endpoint exists to accept, with a 400 instead of clearing the assignment. No
     * prior test sent an explicit JSON {@code null} through the real {@code @Valid} pipeline
     * (existing coverage only exercised non-null assignment), so this went uncaught.
     */
    @Test
    void assignBookingRoomUnit_withExplicitNull_unassigns() throws Exception {
        when(bookingService.assignRoomUnit(eq("booking-1"), any())).thenReturn(sampleBooking());
        mockMvc.perform(put("/bookings/booking-1/room-unit")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomUnitId\":null}"))
                .andExpect(status().isOk());
    }

    // --- PUT /bookings/{id}/segments/{segmentId}/room-unit and POST .../swap-room-unit are the
    // same CASHIER+ tier as PUT /bookings/{id}/room-unit just above, with their own explicit
    // rules in SecurityConfig (three-segment paths past "/bookings/" need one). ---

    @Test
    void assignBookingSegmentRoomUnit_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(put("/bookings/booking-1/segments/segment-1/room-unit")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitAssignmentInput().roomUnitId("unit-1"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void assignBookingSegmentRoomUnit_withCashierToken_isOk() throws Exception {
        when(bookingService.assignSegmentRoomUnit(eq("booking-1"), eq("segment-1"), any())).thenReturn(sampleBooking());
        mockMvc.perform(put("/bookings/booking-1/segments/segment-1/room-unit")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RoomUnitAssignmentInput().roomUnitId("unit-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void swapBookingSegmentRoomUnit_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/bookings/booking-1/segments/segment-1/swap-room-unit")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwapSegmentRoomUnitInput("segment-2"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void swapBookingSegmentRoomUnit_withCashierToken_isOk() throws Exception {
        when(bookingService.swapSegmentRoomUnit(eq("booking-1"), eq("segment-1"), any())).thenReturn(sampleBooking());
        mockMvc.perform(post("/bookings/booking-1/segments/segment-1/swap-room-unit")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SwapSegmentRoomUnitInput("segment-2"))))
                .andExpect(status().isOk());
    }

    // --- PUT /bookings/{id}/guest requires CASHIER or above, same tier as PUT /bookings/{id}/
    // room-unit just above - and, unlike that endpoint, relinking to a different guest needs no
    // confirmation/state check, so there's no equivalent of the room-unit 409 conflict cases to
    // cover here. ---

    @Test
    void assignBookingGuest_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(put("/bookings/booking-1/guest")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingGuestLinkInput().guestId("guest-1"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void assignBookingGuest_withCashierToken_isOk() throws Exception {
        when(bookingService.assignGuest(eq("booking-1"), any())).thenReturn(sampleBooking());
        mockMvc.perform(put("/bookings/booking-1/guest")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingGuestLinkInput().guestId("guest-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void assignBookingGuest_withExplicitNull_unlinks() throws Exception {
        when(bookingService.assignGuest(eq("booking-1"), any())).thenReturn(sampleBooking());
        mockMvc.perform(put("/bookings/booking-1/guest")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestId\":null}"))
                .andExpect(status().isOk());
    }

    // --- /guests/** is CASHIER or above across every operation - search, create, and the
    // per-guest card (read/update/delete) all share the same floor as the rest of front-desk
    // reservation work (GET /bookings, POST /bookings/staff). ---

    @Test
    void searchGuests_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/guests").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void searchGuests_withCashierToken_isOk() throws Exception {
        when(guestService.search(any())).thenReturn(List.of(sampleGuest()));
        mockMvc.perform(get("/guests").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void createGuest_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/guests")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GuestCreateInput("Jane Doe"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createGuest_withCashierToken_isCreated() throws Exception {
        when(guestService.create(any())).thenReturn(sampleGuest());
        mockMvc.perform(post("/guests")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GuestCreateInput("Jane Doe"))))
                .andExpect(status().isCreated());
    }

    @Test
    void getGuest_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/guests/guest-1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void getGuest_withCashierToken_isOk() throws Exception {
        when(guestService.getDetail("guest-1")).thenReturn(sampleGuestDetail());
        mockMvc.perform(get("/guests/guest-1").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void updateGuest_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/guests/guest-1")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GuestUpdateInput("Jane Doe", false, List.of()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateGuest_withCashierToken_isOk() throws Exception {
        when(guestService.update(eq("guest-1"), any())).thenReturn(sampleGuest());
        mockMvc.perform(patch("/guests/guest-1")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GuestUpdateInput("Jane Doe", false, List.of()))))
                .andExpect(status().isOk());
    }

    @Test
    void deleteGuest_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(delete("/guests/guest-1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void deleteGuest_withCashierToken_isOk() throws Exception {
        mockMvc.perform(delete("/guests/guest-1").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    // --- Access for /rooms/**, /pricing/**, GET /bookings*, GET /availability/{roomId} was
    // brought in line with what openapi.yaml documents (previously all of these silently fell
    // through to anyRequest().authenticated(), open to any staff role including WAITER
    // regardless of the documented role). See EndpointCoverageTests for the structural guard
    // that catches a future path missing a rule like this entirely; these confirm the specific
    // roles landed correctly for the paths that changed. ---

    @Test
    void listRooms_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/rooms").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    // CASHIER+ (not just MANAGER+): a CASHIER quoting a room type to a walk-in via
    // POST /bookings/staff needs to read this list through an authenticated endpoint - see
    // SecurityConfig's GET /rooms, /rooms/* rule and openapi.yaml's updated description.
    @Test
    void listRooms_withCashierToken_isOk() throws Exception {
        when(roomService.list()).thenReturn(List.of());
        mockMvc.perform(get("/rooms").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void listRooms_withManagerToken_isOk() throws Exception {
        when(roomService.list()).thenReturn(List.of());
        mockMvc.perform(get("/rooms").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    @Test
    void createRoom_withCashierToken_isForbidden() throws Exception {
        // Reads are CASHIER+, writes stay MANAGER-only - same read/write split as RoomUnits.
        mockMvc.perform(post("/rooms")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"description\":\"x\",\"capacity\":1,\"quantity\":1,\"basePrice\":\"100.00\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getRoomPricing_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/pricing/room-1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    // CASHIER+ (not just MANAGER+): same reasoning as GET /rooms above - a CASHIER needs to
    // quote a price to a walk-in guest through an authenticated endpoint.
    @Test
    void getRoomPricing_withCashierToken_isOk() throws Exception {
        when(pricingService.getPricing(eq("room-1"), any())).thenReturn(new PricingResponse(BigDecimal.TEN, List.of()));
        mockMvc.perform(get("/pricing/room-1").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void getRoomPricing_withManagerToken_isOk() throws Exception {
        when(pricingService.getPricing(eq("room-1"), any())).thenReturn(new PricingResponse(BigDecimal.TEN, List.of()));
        mockMvc.perform(get("/pricing/room-1").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    @Test
    void setRoomPricing_withCashierToken_isForbidden() throws Exception {
        // PATCH (setting a price override) stays MANAGER-only even though GET is now CASHIER+.
        mockMvc.perform(patch("/pricing/room-1")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"2031-01-01\",\"to\":\"2031-01-02\",\"price\":100}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getRoomAvailability_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/availability/room-1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void getRoomAvailability_withCashierToken_isOk() throws Exception {
        when(availabilityService.getAvailability(eq("room-1"), any())).thenReturn(new AvailabilityResponse(List.of()));
        mockMvc.perform(get("/availability/room-1").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void listBookings_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/bookings").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void listBookings_withCashierToken_isOk() throws Exception {
        when(bookingService.list(any(), any(), any(), any())).thenReturn(List.of());
        mockMvc.perform(get("/bookings").header("Authorization", token(Role.CASHIER))).andExpect(status().isOk());
    }

    @Test
    void updateBookingStatus_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/bookings/booking-1")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void exportBookings_withCashierToken_isForbidden() throws Exception {
        // The one deliberate exception in the Bookings group: bulk guest-PII export stays
        // MANAGER+ even though the single-booking reads/writes above are CASHIER+.
        mockMvc.perform(get("/bookings/export").header("Authorization", token(Role.CASHIER))).andExpect(status().isForbidden());
    }

    @Test
    void exportBookings_withManagerToken_isOk() throws Exception {
        when(bookingService.exportCsv(any(), any(), any())).thenReturn("ID,Room,Guest,Email,Phone,Check-in,Check-out,Stay total,Status,Payment note,Created at");
        mockMvc.perform(get("/bookings/export").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    // --- POST /bookings/staff, GET /bookings/calendar, PATCH /bookings/{id}/schedule and
    // POST /bookings/{id}/schedule/quote all require CASHIER or above - front-desk operations
    // for the booking calendar grid, same role as the other single-booking Bookings endpoints
    // above. ---

    @Test
    void createStaffBooking_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/bookings/staff")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StaffBookingCreateInput("room-1", "Guest", "2031-01-01", "2031-01-02", BookingChannel.WALK_IN, 1))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createStaffBooking_withCashierToken_isCreated() throws Exception {
        when(bookingService.createStaffBooking(any())).thenReturn(sampleBooking());
        mockMvc.perform(post("/bookings/staff")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StaffBookingCreateInput("room-1", "Guest", "2031-01-01", "2031-01-02", BookingChannel.WALK_IN, 1))))
                .andExpect(status().isCreated());
    }

    @Test
    void getBookingsCalendar_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/bookings/calendar?from=2031-01-01&to=2031-01-08").header("Authorization", token(Role.WAITER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getBookingsCalendar_withCashierToken_isOk() throws Exception {
        when(bookingCalendarService.getCalendar(any(), any())).thenReturn(new BookingCalendarResponse(
                "2031-01-01", "2031-01-08", List.of(), List.of(), List.of()));
        mockMvc.perform(get("/bookings/calendar?from=2031-01-01&to=2031-01-08").header("Authorization", token(Role.CASHIER)))
                .andExpect(status().isOk());
    }

    @Test
    void updateBookingSchedule_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/bookings/booking-1/schedule")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingScheduleInput("2031-01-01", "2031-01-02").roomUnitId(null))))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateBookingSchedule_withCashierToken_isOk() throws Exception {
        when(bookingService.updateSchedule(eq("booking-1"), any(), eq(false), eq(false))).thenReturn(sampleBooking());
        mockMvc.perform(patch("/bookings/booking-1/schedule")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingScheduleInput("2031-01-01", "2031-01-02").roomUnitId(null))))
                .andExpect(status().isOk());
    }

    @Test
    void quoteBookingSchedule_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/bookings/booking-1/schedule/quote")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingScheduleInput("2031-01-01", "2031-01-02").roomUnitId(null))))
                .andExpect(status().isForbidden());
    }

    @Test
    void quoteBookingSchedule_withCashierToken_isOk() throws Exception {
        when(bookingService.quoteSchedule(eq("booking-1"), any(), eq(false)))
                .thenReturn(new BookingScheduleQuote("1500.00", 1, true, null));
        mockMvc.perform(post("/bookings/booking-1/schedule/quote")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BookingScheduleInput("2031-01-01", "2031-01-02").roomUnitId(null))))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(bookingService).quoteSchedule(eq("booking-1"), any(), eq(false));
    }

    /** The role words the refusal of an extension, so it has to reach the service. */
    @Test
    void bookingSchedule_withManagerToken_passesThatTheCallerMayBackdate() throws Exception {
        String body = objectMapper.writeValueAsString(new BookingScheduleInput("2031-01-01", "2031-01-02").roomUnitId(null));
        mockMvc.perform(post("/bookings/booking-1/schedule/quote")
                        .header("Authorization", token(Role.MANAGER)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/bookings/booking-1/schedule")
                        .header("Authorization", token(Role.MANAGER)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(bookingService).quoteSchedule(eq("booking-1"), any(), eq(true));
        org.mockito.Mockito.verify(bookingService).updateSchedule(eq("booking-1"), any(), eq(false), eq(true));
    }

    // --- Maintenance tasks: filing/reading are open to any authenticated staff role, blocking the
    // room is MANAGER+, status transitions are FUNCTION_ENGINEER *or* MANAGER+ (a manager is the
    // fallback if nobody currently holds the function - see SecurityConfig#engineerOrManagerPlus) ---

    @Test
    void listMaintenanceTasks_withWaiterToken_isOk() throws Exception {
        mockMvc.perform(get("/maintenance-tasks").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void createMaintenanceTask_withWaiterToken_isCreated() throws Exception {
        when(maintenanceTaskService.create(eq("unit-1"), eq("AC is leaking"), any(), any())).thenReturn(sampleMaintenanceTask());
        mockMvc.perform(multipart("/maintenance-tasks")
                        .param("roomUnitId", "unit-1")
                        .param("description", "AC is leaking")
                        .header("Authorization", token(Role.WAITER)))
                .andExpect(status().isCreated());
    }

    @Test
    void blockMaintenanceTaskRoom_withManagerToken_isOk() throws Exception {
        when(maintenanceTaskService.addBlock(eq("task-1"), any(), any()))
                .thenReturn(new com.sunsetbeach.model.MaintenanceTaskBlockResult(sampleMaintenanceTask(), sampleRoomUnitBlockResult()));
        mockMvc.perform(post("/maintenance-tasks/task-1/block")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromDate\":\"2031-01-01\",\"toDate\":\"2031-01-02\",\"reason\":\"repair\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void blockMaintenanceTaskRoom_withCashierToken_isForbidden() throws Exception {
        mockMvc.perform(post("/maintenance-tasks/task-1/block")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromDate\":\"2031-01-01\",\"toDate\":\"2031-01-02\",\"reason\":\"repair\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateMaintenanceTaskStatus_withManagerToken_isOk() throws Exception {
        when(maintenanceTaskService.updateStatus(eq("task-1"), any())).thenReturn(sampleMaintenanceTask());
        mockMvc.perform(patch("/maintenance-tasks/task-1/status")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateMaintenanceTaskStatus_withCashierTokenAndNoFunction_isForbidden() throws Exception {
        mockMvc.perform(patch("/maintenance-tasks/task-1/status")
                        .header("Authorization", token(Role.CASHIER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateMaintenanceTaskStatus_withWaiterTokenAndEngineerFunction_isOk() throws Exception {
        // The point of this test: a WAITER (the lowest role) with the ENGINEER function granted
        // can still do this - the function is independent of RoleHierarchy, not a role in disguise.
        stubActiveUserWithFunctions("ENGINEER");
        when(maintenanceTaskService.updateStatus(eq("task-1"), any())).thenReturn(sampleMaintenanceTask());
        mockMvc.perform(patch("/maintenance-tasks/task-1/status")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void updateMaintenanceTaskStatus_withWaiterTokenAndHousekeeperFunction_isForbidden() throws Exception {
        // Confirms the gate checks specifically for ENGINEER, not "has any function at all".
        stubActiveUserWithFunctions("HOUSEKEEPER");
        mockMvc.perform(patch("/maintenance-tasks/task-1/status")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());
    }

    private static com.sunsetbeach.model.MaintenanceTask sampleMaintenanceTask() {
        return new com.sunsetbeach.model.MaintenanceTask(
                "task-1", "unit-1", "room-1", "Ocean View Suite", "203", "AC is leaking",
                com.sunsetbeach.model.MaintenanceTaskStatus.OPEN, null, "user-1", "user-1@example.com", List.of(), OffsetDateTime.now(), null);
    }

    private static com.sunsetbeach.model.RoomUnitBlockResult sampleRoomUnitBlockResult() {
        return new com.sunsetbeach.model.RoomUnitBlockResult(
                new com.sunsetbeach.model.RoomUnitBlock("block-1", "unit-1", "2031-01-01", "2031-01-02", "repair", OffsetDateTime.now(), "user-1@example.com", null),
                null, List.of(), List.of());
    }

    private static RoomUnit sampleRoomUnit() {
        return new RoomUnit("unit-1", "room-1", "203", true, HousekeepingStatus.CLEAN, OffsetDateTime.now());
    }

    private static PropertyMap samplePropertyMap() {
        return new PropertyMap(null, null, List.of());
    }

    private static com.sunsetbeach.model.RestaurantMap sampleRestaurantMap() {
        return new com.sunsetbeach.model.RestaurantMap(null, null, List.of());
    }

    private static com.sunsetbeach.model.SpaMap sampleSpaMap() {
        return new com.sunsetbeach.model.SpaMap(null, null, List.of());
    }

    private static Room sampleRoom() {
        return new Room("room-1", "Ocean View Suite", "A lovely room", 2, 3, "1500.00", List.of(), OffsetDateTime.now());
    }

    private static com.sunsetbeach.model.User sampleUser() {
        return new com.sunsetbeach.model.User("user-2", "user-2@example.com", Role.CASHIER, true, List.of(), true, OffsetDateTime.now());
    }

    private static com.sunsetbeach.model.UserUpdateResult sampleUserUpdateResult() {
        return new com.sunsetbeach.model.UserUpdateResult(sampleUser(), null);
    }

    private static BookingSegment sampleBookingSegment() {
        return new BookingSegment("segment-1", "room-1", sampleRoom(), "unit-1", sampleRoomUnit(), "2026-01-01", "2026-01-02", "1500.00");
    }

    private static Booking sampleBooking() {
        return new Booking(
                "booking-1",
                "room-1",
                sampleRoom(),
                "unit-1",
                sampleRoomUnit(),
                "Guest",
                "guest@example.com",
                "+66800000000",
                null,
                null,
                "2026-01-01",
                "2026-01-02",
                "1500.00",
                BookingStatus.NEW,
                BookingChannel.DIRECT, BookingPurpose.STANDARD, 1, 0,
                null,
                OccupancyStatus.EXPECTED,
                null,
                null,
                null,
                null,
                null,
                List.of(sampleBookingSegment()),
                OffsetDateTime.now(),
                OffsetDateTime.now());
    }

    private static Guest sampleGuest() {
        return new Guest("guest-1", "Jane Doe", "jane@example.com", "+66800000000", null, false, null, List.of(), OffsetDateTime.now(), OffsetDateTime.now());
    }

    private static GuestDetail sampleGuestDetail() {
        return new GuestDetail(
                "guest-1", "Jane Doe", "jane@example.com", "+66800000000", null, false, null, List.of(), OffsetDateTime.now(), OffsetDateTime.now(), List.of(), null, List.of());
    }

    private static PrintJob samplePrintJob() {
        return new PrintJob(
                "job-1",
                "printer-1",
                PrintDocumentType.KITCHEN_TICKET,
                "Kitchen ticket — Order #ORDER-1",
                PrintJobStatus.SENT,
                1,
                null,
                OffsetDateTime.now(),
                OffsetDateTime.now());
    }

    // --- Roster ---------------------------------------------------------------------------

    @Test
    void retireShiftCode_isForManagersAndAbove() throws Exception {
        for (Role role : new Role[] {Role.WAITER, Role.CASHIER}) {
            mockMvc.perform(patch("/shift-codes/code-1/active").contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}")
                            .header("Authorization", token(role)))
                    .andExpect(status().isForbidden());
        }
        when(shiftCodeService.updateActive("code-1", false, false)).thenReturn(sampleShiftCode());
        mockMvc.perform(patch("/shift-codes/code-1/active").contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}")
                        .header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isOk());
    }

    @Test
    void listShiftCodes_withWaiterToken_isOk() throws Exception {
        // Any authenticated staff member - an employee reading their own schedule needs to know
        // what a code means as much as a manager does, see the Roster tag description.
        when(shiftCodeService.list(any(), eq(false))).thenReturn(java.util.List.of());
        mockMvc.perform(get("/shift-codes").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void createShiftCode_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/shift-codes")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.sunsetbeach.model.ShiftCodeCreateInput("9", com.sunsetbeach.model.ShiftCodeKind.OPEN_SCHEDULE, true, true, "2027-01-01").staffArea(com.sunsetbeach.model.StaffArea.RESTAURANT))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createShiftCode_withManagerToken_isCreated() throws Exception {
        when(shiftCodeService.create(any(), anyString(), org.mockito.ArgumentMatchers.eq(false))).thenReturn(sampleShiftCode());
        mockMvc.perform(post("/shift-codes")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.sunsetbeach.model.ShiftCodeCreateInput("9", com.sunsetbeach.model.ShiftCodeKind.OPEN_SCHEDULE, true, true, "2027-01-01").staffArea(com.sunsetbeach.model.StaffArea.RESTAURANT))))
                .andExpect(status().isCreated());
    }

    @Test
    void getMyRoster_withWaiterToken_isOk() throws Exception {
        when(rosterService.getMyRoster(anyString(), anyInt(), anyInt())).thenReturn(java.util.List.of());
        mockMvc.perform(get("/roster/me?year=2027&month=1").header("Authorization", token(Role.WAITER))).andExpect(status().isOk());
    }

    @Test
    void getRosterMonth_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/roster?year=2027&month=1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void getRosterMonth_withManagerToken_isOk() throws Exception {
        when(rosterService.getMonth(anyInt(), anyInt())).thenReturn(sampleRosterMonth());
        mockMvc.perform(get("/roster?year=2027&month=1").header("Authorization", token(Role.MANAGER))).andExpect(status().isOk());
    }

    @Test
    void moveRosterEntry_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(patch("/roster/entries/entry-1/date")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.RosterMoveInput("2027-01-02"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void moveRosterEntry_withManagerToken_isOk() throws Exception {
        when(rosterService.moveEntry(eq("entry-1"), any(), anyString(), eq(false))).thenReturn(sampleRosterEntry());
        mockMvc.perform(patch("/roster/entries/entry-1/date")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.RosterMoveInput("2027-01-02"))))
                .andExpect(status().isOk());
    }

    @Test
    void setStaffAreaCoverageRule_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(put("/staff-area-coverage-rules/KITCHEN")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.StaffAreaCoverageRuleInput(2))))
                .andExpect(status().isForbidden());
    }

    @Test
    void setStaffAreaCoverageRule_withAdminToken_isOk() throws Exception {
        when(staffAreaCoverageRuleService.set(any(), any(), anyString())).thenReturn(sampleCoverageRule());
        mockMvc.perform(put("/staff-area-coverage-rules/KITCHEN")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.StaffAreaCoverageRuleInput(2))))
                .andExpect(status().isOk());
    }

    @Test
    void recordAttendancePunch_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/attendance")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.AttendancePunchCreateInput(
                                "user-1", OffsetDateTime.now(), com.sunsetbeach.model.PunchDirection.IN))))
                .andExpect(status().isForbidden());
    }

    @Test
    void recordAttendancePunch_withAdminToken_isCreated() throws Exception {
        when(attendanceService.recordPunch(any(), anyString())).thenReturn(sampleAttendancePunch());
        mockMvc.perform(post("/attendance")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.AttendancePunchCreateInput(
                                "user-1", OffsetDateTime.now(), com.sunsetbeach.model.PunchDirection.IN))))
                .andExpect(status().isCreated());
    }

    @Test
    void listAttendanceDevices_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/attendance/devices").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void listAttendanceDevices_withAdminToken_isOk() throws Exception {
        when(attendanceDeviceService.list()).thenReturn(List.of(sampleAttendanceDevice()));
        mockMvc.perform(get("/attendance/devices").header("Authorization", token(Role.ADMIN))).andExpect(status().isOk());
    }

    @Test
    void createAttendanceDevice_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/attendance/devices")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleAttendanceDeviceInput())))
                .andExpect(status().isForbidden());
    }

    @Test
    void createAttendanceDevice_withAdminToken_isCreated() throws Exception {
        when(attendanceDeviceService.create(any())).thenReturn(sampleAttendanceDevice());
        mockMvc.perform(post("/attendance/devices")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleAttendanceDeviceInput())))
                .andExpect(status().isCreated());
    }

    @Test
    void updateAttendanceDevice_withAdminToken_isOk() throws Exception {
        when(attendanceDeviceService.update(eq("device-1"), any())).thenReturn(sampleAttendanceDevice());
        mockMvc.perform(patch("/attendance/devices/device-1")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleAttendanceDeviceInput())))
                .andExpect(status().isOk());
    }

    @Test
    void deleteAttendanceDevice_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(delete("/attendance/devices/device-1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void deleteAttendanceDevice_withAdminToken_isOk() throws Exception {
        mockMvc.perform(delete("/attendance/devices/device-1").header("Authorization", token(Role.ADMIN))).andExpect(status().isOk());
    }

    @Test
    void resyncAttendanceDevice_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/attendance/devices/device-1/resync").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void resyncAttendanceDevice_withAdminToken_isOk() throws Exception {
        when(attendanceDeviceService.resync("device-1")).thenReturn(sampleAttendanceDevice());
        mockMvc.perform(post("/attendance/devices/device-1/resync").header("Authorization", token(Role.ADMIN))).andExpect(status().isOk());
    }

    @Test
    void createEmployeePayRate_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(post("/employee-pay-rates")
                        .header("Authorization", token(Role.WAITER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.EmployeePayRateCreateInput("user-1", "700.00", "2027-01-01"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createEmployeePayRate_withAdminToken_isCreated() throws Exception {
        when(employeePayRateService.create(any(), anyString())).thenReturn(sampleEmployeePayRate());
        mockMvc.perform(post("/employee-pay-rates")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new com.sunsetbeach.model.EmployeePayRateCreateInput("user-1", "700.00", "2027-01-01"))))
                .andExpect(status().isCreated());
    }

    @Test
    void exportRosterActuals_withWaiterToken_isForbidden() throws Exception {
        mockMvc.perform(get("/roster/actuals-export?year=2027&month=1").header("Authorization", token(Role.WAITER))).andExpect(status().isForbidden());
    }

    @Test
    void exportRosterActuals_withAdminToken_isOk() throws Exception {
        when(rosterExportService.exportActuals(anyInt(), anyInt(), anyString())).thenReturn(new byte[0]);
        mockMvc.perform(get("/roster/actuals-export?year=2027&month=1").header("Authorization", token(Role.ADMIN))).andExpect(status().isOk());
    }

    // --- The Excel schedule importer is ADMIN only - a floor stricter than the rest of Roster's MANAGER+ ---

    @Test
    void previewRosterImport_withManagerToken_isForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/roster/import/preview").file(file).param("year", "2026").param("month", "9")
                        .header("Authorization", token(Role.MANAGER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void previewRosterImport_withAdminToken_isOk() throws Exception {
        when(rosterImportService.preview(any(), eq(2026), eq(9), eq(false))).thenReturn(
                new com.sunsetbeach.model.RosterImportPreview(
                        "import-1", 2026, 9, java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), 0, false,
                        false, 0, 0, java.util.List.of(), java.util.List.of()));
        MockMultipartFile file = new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/roster/import/preview").file(file).param("year", "2026").param("month", "9")
                        .header("Authorization", token(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    void createRosterImportNameMapping_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(post("/roster/import/name-mappings")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rawName\":\"Alice\",\"employeeUserId\":\"user-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void createRosterImportColorMapping_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(post("/roster/import/color-mappings")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffArea\":\"KITCHEN\",\"rawCode\":\"9\",\"fillColor\":\"BLUE\",\"shiftCodeId\":\"code-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void commitRosterImport_withManagerToken_isForbidden() throws Exception {
        mockMvc.perform(post("/roster/import/commit")
                        .header("Authorization", token(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"importId\":\"import-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void commitRosterImport_withAdminToken_isOk() throws Exception {
        when(rosterImportService.commit(eq("import-1"), anyString())).thenReturn(new com.sunsetbeach.model.RosterImportResult(2026, 9, 3, 0, 0, 0, 0));
        mockMvc.perform(post("/roster/import/commit")
                        .header("Authorization", token(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"importId\":\"import-1\"}"))
                .andExpect(status().isOk());
    }

    private static com.sunsetbeach.model.ShiftCode sampleShiftCode() {
        com.sunsetbeach.model.ShiftCode dto = new com.sunsetbeach.model.ShiftCode(
                "code-1", "9", true, true, "2027-01-01", true, "manager@example.com", OffsetDateTime.now(), false);
        dto.staffArea(com.sunsetbeach.model.StaffArea.RESTAURANT);
        return dto;
    }

    private static com.sunsetbeach.model.RosterEntry sampleRosterEntry() {
        return new com.sunsetbeach.model.RosterEntry(
                "entry-1", "user-1", "Waiter One", "2027-01-02", sampleShiftCode(), false, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private static com.sunsetbeach.model.RosterMonth sampleRosterMonth() {
        return new com.sunsetbeach.model.RosterMonth(2027, 1, java.util.List.of(), java.util.List.of());
    }

    private static com.sunsetbeach.model.StaffAreaCoverageRule sampleCoverageRule() {
        return new com.sunsetbeach.model.StaffAreaCoverageRule(com.sunsetbeach.model.StaffArea.KITCHEN, 2, "manager@example.com", OffsetDateTime.now());
    }

    private static com.sunsetbeach.model.AttendancePunch sampleAttendancePunch() {
        return new com.sunsetbeach.model.AttendancePunch(
                "punch-1", "user-1", "Waiter One", OffsetDateTime.now(), "2026-09-01", com.sunsetbeach.model.PunchDirection.IN,
                com.sunsetbeach.model.PunchSource.MANUAL, OffsetDateTime.now());
    }

    private static com.sunsetbeach.model.AttendanceDevice sampleAttendanceDevice() {
        return new com.sunsetbeach.model.AttendanceDevice(
                "device-1", "Front Desk Clock", "SN-1", "192.168.1.50", 4370, "Asia/Bangkok", true, false, OffsetDateTime.now());
    }

    private static com.sunsetbeach.model.AttendanceDeviceInput sampleAttendanceDeviceInput() {
        return new com.sunsetbeach.model.AttendanceDeviceInput("Front Desk Clock", "SN-1", "192.168.1.50", "Asia/Bangkok");
    }

    private static com.sunsetbeach.model.EmployeePayRate sampleEmployeePayRate() {
        return new com.sunsetbeach.model.EmployeePayRate(
                "rate-1", "user-1", "Waiter One", "700.00", "2027-01-01", "manager@example.com", OffsetDateTime.now());
    }

    private static MenuItemInput sampleMenuItemInput() {
        return new MenuItemInput("Pad Thai", "Mains", BigDecimal.valueOf(250)).description("Stir-fried rice noodles");
    }

    private static MenuItem sampleMenuItem() {
        return new MenuItem(
                "menu-1", "Pad Thai", "Stir-fried rice noodles", "Mains", MenuDepartment.KITCHEN, "250.00", true, OffsetDateTime.now());
    }

    private static Table sampleTable() {
        return new Table("table-1", Zone.SPA, "Spa Table 1", 1, TableShape.ROUND, true);
    }

    private static SpaAppointment sampleSpaAppointment() {
        return new SpaAppointment(
                "appt-1",
                "booking-1",
                "Guest",
                "table-1",
                "Spa Table 1",
                "user-1",
                "Therapist One",
                List.of(new SpaAppointmentTreatment("treatment-1", "menu-1", "Massage", 60, "1500.00")),
                "2027-01-01",
                "10:00",
                60,
                SpaAppointmentStatus.BOOKED,
                null,
                List.of(),
                "user-2",
                null,
                null,
                OffsetDateTime.now(),
                OffsetDateTime.now());
    }

    private static SpaSchedule sampleSpaSchedule() {
        return new SpaSchedule("2027-01-01", "09:00", "20:00", 30, List.of(sampleTable()), List.of(sampleSpaAppointment()));
    }

    private static Order sampleOrder() {
        return new Order(
                "order-1",
                1L,
                null,
                null,
                List.of(),
                null,
                null,
                "Walk-in",
                OrderStatus.OPEN,
                "user-1",
                "user-1@example.com",
                "0.00",
                null,
                List.of(),
                OffsetDateTime.now(),
                OffsetDateTime.now(),
                null,
                null);
    }

    private static PaymentsSummary samplePaymentsSummary() {
        ShiftTotals totals = new ShiftTotals("0.00", "0.00", "0.00", "0.00", 0);
        return new PaymentsSummary("2031-01-01", "2031-01-31", totals, "0.00", "0.00");
    }
}
