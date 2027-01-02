package com.sunsetbeach.security;

import com.sunsetbeach.repository.GuestAccountRepository;
import com.sunsetbeach.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * All login/session management lives in this app - see AuthController for
 * POST /auth/login|register and GET /auth/me. Every authenticated request carries the JWT
 * issued by login in an {@code Authorization: Bearer} header (see JwtAuthFilter); there is no
 * server-side session state.
 */
@Configuration
public class SecurityConfig {

    /** Lowest role that may read the lighting state and send commands (the settings are always ADMIN). */
    private static final com.sunsetbeach.model.Role LIGHTING_CONTROL_ROLE = com.sunsetbeach.model.Role.MANAGER;

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtService jwtService,
            UserRepository userRepository,
            GuestJwtService guestJwtService,
            GuestAccountRepository guestAccountRepository,
            RestAuthEntryPoint authEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            @Value("${app.integrations.siteminder.api-key:}") String siteMinderIntegrationKey) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        // The servlet container re-dispatches every sendError()/uncaught exception
                        // to /error as a second, ERROR-type request - which, without this, the
                        // rules below reject as unauthenticated, so a malformed JSON body or an
                        // unexpected exception reached the client as "401 Unauthorized" instead of
                        // its real 400/500 (and the admin UI reads a 401 as "session expired").
                        // Only the container's own error dispatch matches; a real request to
                        // /error is still a REQUEST dispatch and falls through to the rules.
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/public/**").permitAll()
                        .requestMatchers("/uploads/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/bookings").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        // GuestAccount: a brand-new, fully separate identity system from staff Auth -
                        // see the GuestAccountAuth/GuestAccount tag descriptions. /guest-auth/** is
                        // public (its own rate limiters guard abuse - see GuestAccountAuthController);
                        // /guest/** requires a valid guestBearerAuth JWT, granted as ROLE_GUEST by
                        // GuestJwtAuthFilter below - never hasRole() against the staff RoleHierarchy,
                        // since GUEST isn't part of it and must never inherit/be inherited by it.
                        .requestMatchers("/guest-auth/**").permitAll()
                        .requestMatchers("/guest/**").hasRole("GUEST")
                        // Self-service password change: any authenticated staff role, no ADMIN
                        // needed - this is the one account-security action every user can take
                        // on their own account without help. See PATCH /users/{id}/password for
                        // the ADMIN-only counterpart that resets *someone else's* password.
                        .requestMatchers(HttpMethod.PATCH, "/auth/password").authenticated()
                        // Likewise one's own sessions: ending them all needs no role.
                        .requestMatchers(HttpMethod.POST, "/auth/sign-out-everywhere").authenticated()
                        .requestMatchers(HttpMethod.POST, "/auth/register").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Hard-restricted to ADMIN regardless of RoleHierarchy - MANAGER/CASHIER/WAITER
                        // never get here even though the hierarchy grants them everything below ADMIN
                        // elsewhere (see PosRoleHierarchyTests for the regression test).
                        .requestMatchers("/users/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Same ADMIN-only tier, reads included: these settings decide what automated
                        // email reaches every eligible guest (see LifecycleEmailSettingsService), a
                        // bigger blast radius than the MANAGER floor most admin screens use. ADMIN is
                        // the top of the hierarchy, so hasRole(ADMIN) admits nobody else.
                        .requestMatchers("/settings/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Gym equipment over the Tuya cloud. The device list, the Tuya project listing and the
                        // call counter are ADMIN (the first lets a person decide what the page can switch, the
                        // second spends Tuya quota); switching a fan or an air conditioner is CASHIER+ - front
                        // desk work. Specific matcher first: /gym/settings/** must not fall into /gym/**.
                        .requestMatchers("/gym/settings/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers("/gym/**").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // WLED lighting controllers. The controller list (and the address test, which makes the
                        // server send a request to an address an admin typed) is ADMIN; reading the live state and
                        // sending commands is LIGHTING_CONTROL_ROLE - the one place to change if the owner picks
                        // another role. Specific matcher first: /lighting/settings/** must not fall into /lighting/**.
                        .requestMatchers("/lighting/settings/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers("/lighting/**").hasRole(LIGHTING_CONTROL_ROLE.getValue())
                        // Night audit (checklist read and closing a day): CASHIER+, not the MANAGER+
                        // of /reports/** - it's routine front-desk work done every day, same reasoning
                        // as PATCH /room-units/*/housekeeping's lower bar below. The snapshot reuses
                        // ReportService's occupancy math, but only its property-wide total.
                        .requestMatchers("/night-audit", "/night-audit/**").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Room *type* management (Rooms/Pricing tags): reads are CASHIER+ - a CASHIER
                        // creating a walk-in booking via POST /bookings/staff needs to be able to name
                        // the room type and quote its price through an authenticated endpoint, rather
                        // than being forced to the public, unauthenticated GET /public/rooms/** to do
                        // their own job (the same "action allowed, prerequisite read blocked" asymmetry
                        // already fixed for RoomUnits/Availability below). Writes (create/update/delete
                        // a room type, upload/delete images, set price overrides) stay MANAGER-only.
                        // GET matchers must come first - more specific (method + path) than the general
                        // rule below, same ordering requirement as /room-units.
                        .requestMatchers(HttpMethod.GET, "/rooms", "/rooms/*").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers("/rooms/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.GET, "/pricing/*").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers("/pricing/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Physical room CRUD (RoomUnit): reads are WAITER+ (room numbers aren't
                        // sensitive - and a CASHIER assigning a room to a booking via PUT
                        // /bookings/{id}/room-unit below needs to be able to list candidates in the
                        // first place, or the action is permitted but unusable). Writes stay
                        // MANAGER-only. The GET matcher must come first - more specific
                        // (method + path) than the general rule below, same ordering requirement as
                        // /orders/*/close vs /orders/** further down.
                        //
                        // The manual-block sub-resource (/room-units/{id}/blocks/**) stays
                        // MANAGER+ for BOTH reads and writes, deliberately not loosened alongside the
                        // parent resource: a block's `reason` is free text staff write for each other
                        // ("owner's dog chewed the carpet, do not sell until replaced") and can carry
                        // internal notes not meant for every role - frontend should treat this list as
                        // MANAGER-only, not assume it follows GET /room-units's visibility.
                        .requestMatchers(HttpMethod.GET, "/room-units").access(waiterPlusOrEngineer())
                        // Housekeeping status is a deliberately lower bar than the rest of
                        // /room-units/** (MANAGER+ below) - front desk flips this day to day, not
                        // just managers - so it needs its own rule ahead of the catch-all, same
                        // ordering requirement as the GET carve-out above. CASHIER+ *or* the
                        // HOUSEKEEPER job function, whatever the role (owner's decision): these two
                        // routes are all the function opens. The board is its own narrow read because
                        // GET /property-map and GET /rooms carry guest names and money.
                        .requestMatchers(HttpMethod.PATCH, "/room-units/*/housekeeping").access(cashierPlusOrHousekeeper())
                        .requestMatchers(HttpMethod.GET, "/housekeeping/rooms").access(cashierPlusOrHousekeeper())
                        // PATCH /room-units/positions (the property map editor's batch save) needs no
                        // separate rule here - it isn't the GET or housekeeping carve-out above, so it
                        // falls straight through to the MANAGER+ catch-all below, which is exactly the
                        // role this write needs. Same "no separate rule needed" reasoning as
                        // GET /bookings/today further down.
                        .requestMatchers("/room-units/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Property map: viewing (both the aggregate JSON and the background image
                        // itself) is CASHIER+, same floor as GET /bookings/today - this is the front
                        // desk's own screen, not a manager report. Replacing the background image is
                        // MANAGER+, matching the room-photo upload precedent (POST /rooms/{id}/images).
                        // Deliberately NOT under /uploads/** (permitAll, public-site room photos) -
                        // this image is an internal tool, never reachable from the public site.
                        .requestMatchers(HttpMethod.GET, "/property-map", "/property-map/image").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/property-map/image").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Maintenance tasks: filing and reading are open to WAITER and above and to the
                        // ENGINEER function (a STAFF without it has no maintenance page) - the person who notices a problem is often the one standing in the
                        // room, not necessarily a manager, and a role that can file one must be able
                        // to see it again (this project has fixed that asymmetry three times already,
                        // see the /room-units and /rooms notes above/below). Blocking the room stays a
                        // manager decision. Status transitions use .access(...) rather than hasRole()/
                        // hasAuthority() alone - see engineerOrManagerPlus() below for why.
                        .requestMatchers(HttpMethod.GET, "/maintenance-tasks", "/maintenance-tasks/*/photos/*")
                        .access(waiterPlusOrEngineer())
                        .requestMatchers(HttpMethod.POST, "/maintenance-tasks").access(waiterPlusOrEngineer())
                        .requestMatchers(HttpMethod.PATCH, "/maintenance-tasks/*/block").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.POST, "/maintenance-tasks/*/block").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/maintenance-tasks/*/status").access(engineerOrManagerPlus())
                        // Availability: CASHIER+, not MANAGER+ as openapi.yaml originally documented -
                        // this description predates front-desk room assignment. The per-unit breakdown
                        // here is exactly what a CASHIER needs to see which physical room is free
                        // before calling PUT /bookings/{id}/room-unit (also CASHIER+, below) - gating
                        // it at MANAGER+ would recreate the same "action allowed, prerequisite read
                        // blocked" asymmetry that GET /room-units above was loosened to fix.
                        .requestMatchers(HttpMethod.GET, "/availability/*").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Bookings: same reasoning as availability above - openapi.yaml documented
                        // list/get/status-update as ADMIN/MANAGER, written before this app had a
                        // front-desk role at all. Finding a guest's booking, changing its status/
                        // payment note, and seeing per-unit availability to assign a room are the
                        // front desk's actual job, so all four are CASHIER+ (openapi.yaml updated to
                        // match, not left stale). PUT .../room-unit is already CASHIER+ above.
                        // GET /bookings/export is the one deliberate exception: bulk CSV of every
                        // guest's name/email/phone across a date range is a different risk profile
                        // than looking up one booking at a time, so it stays MANAGER+ - and its rule
                        // must come first, since "/bookings/*" below would otherwise also match the
                        // literal path segment "export".
                        .requestMatchers(HttpMethod.GET, "/bookings/*/folio", "/bookings/*/pos-orders").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        .requestMatchers(HttpMethod.GET, "/bookings/export").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // GET /bookings/calendar and GET /bookings/search are matched by the general GET /bookings/* rule
                        // below (same CASHIER+ role, no reason to loosen/tighten it separately) -
                        // Ant-style "*" matches exactly one path segment, same as how
                        // GET /bookings/export above already coexists with it. Left unlisted here
                        // deliberately; EndpointCoverageTests confirms it isn't falling through to
                        // the anyRequest() catch-all.
                        .requestMatchers(HttpMethod.GET, "/bookings", "/bookings/*").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/bookings/*").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Assigning/unassigning a booking's physical room is a front-desk (CASHIER+)
                        // operation - explicitly matched (rather than left to a general /bookings/**
                        // rule) since it has its own role independent of the PATCH above.
                        .requestMatchers(HttpMethod.PUT, "/bookings/*/room-unit").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // The segment-scoped room-assignment sibling and the two-booking swap -
                        // same CASHIER+ tier as PUT /bookings/*/room-unit just above, same
                        // explicit-rule requirement (three-segment paths past "/bookings/" aren't
                        // covered by any wildcard rule here, including the one just above).
                        .requestMatchers(HttpMethod.PUT, "/bookings/*/segments/*/room-unit").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/segments/*/swap-room-unit").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Linking/unlinking a booking's Guest record - same CASHIER+ tier and same
                        // explicit-rule requirement as PUT /bookings/*/room-unit just above.
                        .requestMatchers(HttpMethod.PUT, "/bookings/*/guest").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Front-desk booking creation (POST /bookings/staff) and the booking
                        // calendar grid's schedule-change operations - all CASHIER+, all
                        // two-segment-plus paths past "/bookings/" so none of them are covered by
                        // the single-segment "/bookings/*" wildcard above and each needs its own
                        // explicit rule (same reasoning as PUT /bookings/*/room-unit).
                        .requestMatchers(HttpMethod.POST, "/bookings/staff").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/staff/quote").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/schedule/quote").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/schedule/rearrange").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/bookings/*/schedule").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Mid-stay room relocation (a guest moving to a different room, possibly a
                        // different room type) - same CASHIER+ tier as the rest of front-desk
                        // reservation work above, same explicit-rule requirement (multi-segment paths
                        // past "/bookings/" aren't covered by "/bookings/*"). The quote path has one
                        // extra segment ("relocate/quote") than "relocate"/"undo-relocation" - Ant "*"
                        // matches exactly one segment, so it needs its own matcher, not a shared one.
                        .requestMatchers(HttpMethod.POST, "/bookings/*/relocate/quote").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/relocate").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/undo-relocation", "/bookings/*/undo-relocation/quote").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Repricing a segment to current rates is a deliberate override of an
                        // already-agreed price, not front-desk administration of a guest's own
                        // request - one tier above the CASHIER-level schedule/relocate operations
                        // above, same explicit-rule requirement (multi-segment paths past
                        // "/bookings/" aren't covered by "/bookings/*").
                        .requestMatchers(HttpMethod.POST, "/bookings/*/reprice/quote").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/reprice").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Physical occupancy (check-in/check-out/no-show) - same CASHIER+ tier as
                        // the rest of front-desk reservation work above, same explicit-rule
                        // requirement (two-segment paths past "/bookings/" aren't covered by
                        // "/bookings/*"). GET /bookings/today needs no separate rule - it's a
                        // single path segment, already covered by the general
                        // "/bookings", "/bookings/*" GET rule above at the same CASHIER+ role.
                        // Undoing either, the same day only, is a manager's (owner's decision), and so is putting right
                        // afterwards what was not pressed: nights still held, a stay nobody checked in.
                        .requestMatchers(HttpMethod.POST, "/bookings/*/check-in/undo", "/bookings/*/check-out/undo",
                                "/bookings/*/release-nights", "/bookings/*/record-stay").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/check-in").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/check-out").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.GET, "/bookings/*/check-out/preview").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/no-show", "/bookings/*/no-show/undo").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Folio payments: recording one is money-handling, CASHIER+ same as the
                        // rest of front-desk work above. Listing them is informational (the same
                        // "what's owed" story GET /bookings/*/folio already tells any
                        // floor role) so it starts at WAITER, matching that endpoint's own bar
                        // rather than the write's.
                        .requestMatchers(HttpMethod.GET, "/bookings/*/folio-payments").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        .requestMatchers(HttpMethod.POST, "/bookings/*/folio-payments").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Taking a payment back or giving money back is the administrator's alone (owner's decision,
                        // 27 December 2026) - stricter than voiding a sent POS line, which is MANAGER+.
                        .requestMatchers(HttpMethod.POST, "/bookings/*/folio-payments/*/cancel", "/bookings/*/folio-refunds")
                                .hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Guests: every operation (search, create, read/update/delete a card) is
                        // CASHIER+ alike, same floor as the rest of front-desk reservation work
                        // above - one matcher covers the whole /guests/** surface.
                        // Merging two cards deletes one and can't be undone: MANAGER+.
                        .requestMatchers(HttpMethod.POST, "/guests/*/merge").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers("/guests/**").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // POS module: read endpoints (GET /menu, /tables, /orders/**) start at WAITER -
                        // STAFF ("Staff (no POS)") has none of it. Explicitly matched below rather
                        // than left to fall through to anyRequest(), so the EndpointCoverageTests
                        // guard (every openapi.yaml path must be claimed by a specific rule before the
                        // final anyRequest() catch-all) passes for them too. Mutating endpoints are
                        // gated per the agreed contract:
                        .requestMatchers(HttpMethod.POST, "/menu", "/menu/*/image", "/menu/*/image/from-url").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/menu/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.DELETE, "/menu/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.GET, "/menu", "/menu/*").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        .requestMatchers(HttpMethod.POST, "/tables").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // PATCH /tables/positions (the spa floor-plan editor's batch save) needs
                        // no separate rule - it isn't the GET carve-out below, so it falls
                        // straight through to this MANAGER+ PATCH rule, exactly the role this
                        // write needs. Same "no separate rule needed" reasoning as
                        // PATCH /room-units/positions above.
                        .requestMatchers(HttpMethod.PATCH, "/tables/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.DELETE, "/tables/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.GET, "/tables").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        // Restaurant floor map: read by anyone who can read /tables (a waiter
                        // finding a table); replacing the image is MANAGER+, same as the spa map.
                        // Placing tables is PATCH /tables/positions, already MANAGER+ above.
                        .requestMatchers(HttpMethod.GET, "/restaurant-map", "/restaurant-map/image").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        .requestMatchers(HttpMethod.POST, "/restaurant-map/image").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Spa: booking is CASHIER+, same floor as the rest of front-desk reservation
                        // work (GET /bookings, POST /bookings/staff above). READING the half-hour grid
                        // is CASHIER+ *or* the THERAPIST job function, whatever the role: a therapist
                        // must see the schedule they work to (owner's decision). Read only - every write
                        // below stays CASHIER+, and the function grants nothing else.
                        .requestMatchers(HttpMethod.GET, "/spa-appointments", "/spa-appointments/therapists")
                        .access(cashierPlusOrTherapist())
                        .requestMatchers(HttpMethod.POST, "/spa-appointments").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/spa-appointments/*/status").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Rescheduling (drag to another table/time) - same CASHIER+ tier and same
                        // explicit-rule requirement as PATCH .../status just above.
                        .requestMatchers(HttpMethod.PATCH, "/spa-appointments/*/schedule").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Table swap (drag one appointment onto another) - same CASHIER+ tier as
                        // reschedule; see SwapSpaAppointmentTableInput for why this stays table-only.
                        .requestMatchers(HttpMethod.POST, "/spa-appointments/*/swap-table").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Adding/removing a treatment - same CASHIER+ tier as the rest of this
                        // surface; the BOOKED/COMPLETED lifecycle gating is a service-level rule
                        // (SpaAppointmentService), not a role distinction.
                        .requestMatchers(HttpMethod.POST, "/spa-appointments/*/treatments").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.DELETE, "/spa-appointments/*/treatments/*").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Top-up of the linked order with the treatments it is missing - CASHIER+, like the billing it feeds.
                        .requestMatchers(HttpMethod.POST, "/spa-appointments/*/bill-missing-treatments").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Spa map background image - same CASHIER-read/MANAGER-write split as
                        // GET/POST /property-map/image just above, mirrored deliberately (see
                        // SpaMapService's own class javadoc for why this is a separate image, not
                        // a reuse of the property map's).
                        .requestMatchers(HttpMethod.GET, "/spa-map", "/spa-map/image").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.POST, "/spa-map/image").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // More specific than the /orders/** rule below, so it must come first -
                        // authorizeHttpRequests matches in declaration order.
                        .requestMatchers(HttpMethod.POST, "/orders/*/close").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // A copy of the receipt /close printed - same floor as /close itself.
                        .requestMatchers(HttpMethod.POST, "/orders/*/print-receipt").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Taking a line off a ticket the kitchen already has is how a shortfall
                        // would be hidden - see voidOrderItem's own openapi.yaml description.
                        .requestMatchers(HttpMethod.POST, "/orders/*/items/*/void").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers("/orders/**").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        // Same ordering requirement: /shifts/*/export and the bare /shifts list
                        // (till reconciliation across many shifts, same tier as the export and
                        // the audit log below) before the general /shifts/** rule.
                        .requestMatchers(HttpMethod.GET, "/shifts/*/export").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.GET, "/shifts").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers("/shifts/**").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        .requestMatchers(HttpMethod.GET, "/payments/summary").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Same floor as /payments/summary and /bookings/export - the accountant's
                        // revenue workbook exposes nothing either of those doesn't already.
                        .requestMatchers(HttpMethod.GET, "/reports/revenue-export").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // The in-house list (Z180) is the one CASHIER+ report: the front desk's
                        // routine daily list of who is in which room, same tier and reasoning as
                        // /night-audit above - not a strategic figure like the rest of /reports.
                        .requestMatchers(HttpMethod.GET, "/reports/in-house").hasRole(com.sunsetbeach.model.Role.CASHIER.getValue())
                        // Same floor again: occupancy/ADR is derived from booking prices a manager
                        // already sees, the sales mix from the same payments as the revenue export,
                        // and guest LTV from the booking list plus guest cards. Top production and
                        // market segment are the occupancy figures regrouped by channel/purpose; the
                        // manager report (Z370) is the same figures for one night, and the forecast
                        // (Z440) the manager report's per-night figures across a range. The revenue
                        // statistic (Z410) is occupancy's room revenue plus the sales mix's POS
                        // revenue with VAT extracted - it also shows the VAT rate, which is otherwise
                        // ADMIN-only under /settings/**, deliberately: a manager may read the rate a
                        // report used, just not change it.
                        .requestMatchers(
                                        HttpMethod.GET,
                                        "/reports/occupancy",
                                        "/reports/pos-sales-mix",
                                        "/reports/guest-ltv",
                                        "/reports/top-production",
                                        "/reports/market-segment",
                                        "/reports/manager",
                                        "/reports/forecast",
                                        "/reports/revenue-statistic",
                                        "/reports/trial-balance",
                                        "/reports/booking-tracker",
                                        "/reports/booking-tracker/export",
                                        "/reports/future-bookings",
                                        "/reports/future-bookings/export")
                                .hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // The booking tracker's inputs (a month's target and baseline) and the notes of a weekly snapshot are
                        // typed by a manager: the same floor as reading the tracker. The figures themselves never change.
                        .requestMatchers(HttpMethod.PUT, "/reports/booking-tracker/months/*")
                        .hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/reports/booking-tracker/snapshots/*")
                        .hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Ledger: reads MANAGER+, the same floor as the trial balance and every other
                        // financial report above. Writes (a manual entry, a reversal, a new account)
                        // are ADMIN-only - hasRole(ADMIN) admits nobody else - because a manual entry
                        // can claim any revenue, expense or cash movement: the same "changes what the
                        // hotel's own figures say" blast radius /settings/vat is ADMIN-only for.
                        .requestMatchers(HttpMethod.GET, "/ledger/accounts", "/ledger/entries")
                        .hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.POST, "/ledger/accounts", "/ledger/entries", "/ledger/entries/*/reverse")
                        .hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Audit log: read-only, MANAGER+ - the disputes it exists to resolve (a
                        // cash discrepancy, a guest billing question, a suspected misuse of a
                        // role) are exactly what a manager needs to investigate without
                        // escalating to an admin, same reasoning as /payments/summary above and
                        // the booking/shift CSV exports. There is no write route for any role -
                        // every entry is written internally by AuditLogService, never through
                        // this API.
                        .requestMatchers(HttpMethod.GET, "/audit-log").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Printer CRUD/test (registering, editing, deleting, test-printing a physical
                        // printer) is MANAGER-only. The print-job queue is WAITER+ - any staff role may
                        // view/retry it, but PrinterService itself filters what a non-MANAGER caller can
                        // see/retry down to KITCHEN_TICKET/BAR_TICKET/PREBILL (Z-reports and guest receipts are
                        // cashier/management information - see PrinterService#isVisible). POST
                        // /print-jobs/dismiss needs no separate rule - it's the same WAITER+ floor as
                        // retry, deliberately not raised: a dismissal can only ever touch a document type
                        // the caller could already see and retry, so the blast radius of a wrong one is
                        // already bounded, and the front-line staff working the floor (who told the
                        // kitchen by voice, who knows the printer was swapped) are exactly who should be
                        // able to close it without escalating to a manager - see dismissPrintJobs's javadoc.
                        .requestMatchers("/printers/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers("/print-jobs/**").hasRole(com.sunsetbeach.model.Role.WAITER.getValue())
                        // Roster: reading a shift code's own meaning, and reading your own
                        // schedule, are open to any authenticated staff member - see the Roster
                        // tag description for why (an employee reading their own grid needs to
                        // know what "9" means as much as a manager does). Both must be listed
                        // before nothing else, since neither is a prefix of a MANAGER-only path
                        // below - "/roster" (exact) and "/roster/me" (exact) never collide.
                        .requestMatchers(HttpMethod.GET, "/shift-codes", "/roster/me").authenticated()
                        // The Excel schedule import is ADMIN only, stricter than the rest of this
                        // module's MANAGER floor - it can create User accounts (see
                        // RosterImportService#createNameMapping), the one action /users/** itself
                        // is also hard-restricted to ADMIN for, regardless of the role hierarchy.
                        .requestMatchers("/roster/import/preview", "/roster/import/name-mappings", "/roster/import/color-mappings", "/roster/import/commit")
                        .hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // The grid re-import is the same ADMIN floor as the hand-built import above,
                        // for the same reason - it can also create User accounts (path B's employee
                        // fallback reuses RosterImportService#createNameMapping) and, on top of that,
                        // new ShiftCode rows (see RosterGridImportService's own javadoc).
                        .requestMatchers("/roster/grid-import/preview", "/roster/grid-import/commit").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // The Excel grid export is ADMIN only too - same floor as the import, not
                        // the CSV actuals export (which stays MANAGER+ below). Not a prefix of the
                        // bare "/roster" MANAGER+ rule below, so order relative to it doesn't
                        // matter, listed here next to the rest of this module's ADMIN-only rules.
                        .requestMatchers("/roster/export").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Attendance, everything that follows from it, pay rates, patterns, coverage minimums, sick
                        // leave, medical certificates and shift requests are ADMIN or HR (owner's decision,
                        // 21 December 2026): a MANAGER works with the schedule only. Writes of attendance, patterns,
                        // coverage and pay rates are ADMIN only - HR gets no new write rights. These specific rules
                        // come before the MANAGER-floor roster rules below. HR is hasAuthority(FUNCTION_HR), never
                        // hasRole.
                        .requestMatchers(HttpMethod.GET, "/roster", "/roster/employees").access(managerPlusOrHr())
                        .requestMatchers(HttpMethod.GET, "/roster/actuals-export").access(adminOrHr())
                        .requestMatchers(HttpMethod.POST, "/roster/medical-leave").access(adminOrHr())
                        // A manager removes ordinary entries; HR (below MANAGER) removes sick leave only. Which entry
                        // needs which is the service's (RosterService#deleteEntry) - a route can't see it.
                        .requestMatchers(HttpMethod.DELETE, "/roster/entries/*").access(managerPlusOrHr())
                        .requestMatchers("/medical-certificates", "/medical-certificates/**").access(adminOrHr())
                        .requestMatchers(HttpMethod.PATCH, "/shift-codes/*/requires-certificate").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers(HttpMethod.GET, "/employee-patterns", "/employee-patterns/**").access(adminOrHr())
                        .requestMatchers("/employee-patterns", "/employee-patterns/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers(HttpMethod.GET, "/staff-area-coverage-rules", "/staff-area-coverage-rules/**").access(adminOrHr())
                        .requestMatchers("/staff-area-coverage-rules", "/staff-area-coverage-rules/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers(HttpMethod.GET, "/employee-pay-rates", "/employee-pay-rates/**").access(adminOrHr())
                        .requestMatchers("/employee-pay-rates", "/employee-pay-rates/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // server-time is a diagnostic of the terminals, ADMIN only, so before the GET rule.
                        .requestMatchers("/attendance/server-time", "/attendance/devices", "/attendance/devices/**")
                        .hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers(HttpMethod.GET, "/attendance", "/attendance/summary", "/attendance/today", "/attendance/terminal-health")
                        .access(adminOrHr())
                        .requestMatchers("/attendance", "/attendance/**").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        // Payslips: ADMIN or the HR job function, whatever the role - not "MANAGER+ or HR". A salary is
                        // more sensitive than a medical certificate, so a manager without HR gets 403 on every route.
                        // HR is hasAuthority(FUNCTION_HR), never hasRole. The template (/settings/payslip) stays under
                        // the ADMIN-only /settings/** rule.
                        .requestMatchers("/payslips", "/payslips/**").access(adminOrHr())
                        // Shift requests (employees' asks to move/remove a shift, filed in the staff bot): reading is
                        // ADMIN or HR; deciding, withdrawing and the HR director's leave are ADMIN or HR here, and the
                        // service then asks "are you one of today's deciders" (leave dates and the fallback setting
                        // decide that, which a route can't see). HR is hasAuthority(FUNCTION_HR), never hasRole.
                        .requestMatchers(HttpMethod.GET, "/shift-change-requests", "/shift-change-requests/deciders").access(adminOrHr())
                        .requestMatchers(HttpMethod.PUT, "/shift-change-requests/hr-vacation").access(adminOrHr())
                        .requestMatchers(HttpMethod.POST, "/shift-change-requests/*/decision", "/shift-change-requests/*/cancel").access(adminOrHr())
                        .requestMatchers(HttpMethod.POST, "/shift-codes").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Not a prefix of the bare "/shift-codes" GET/POST rules above, so order
                        // relative to them doesn't matter - listed here anyway, next to the rest
                        // of this resource's rules.
                        .requestMatchers(HttpMethod.POST, "/shift-codes/*/versions").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/shift-codes/*/active").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/shift-codes/*/kind").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers(HttpMethod.PATCH, "/shift-codes/*/display-color").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Generating and copying a month stay MANAGER+: the generator reads the patterns on the server,
                        // so a manager need not see them.
                        .requestMatchers("/roster/employees", "/roster/generate", "/roster/copy").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        .requestMatchers("/roster", "/roster/entries", "/roster/entries/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // Notification centre: status, the staff list, linking a Telegram chat and language
                        // are MANAGER+ (a manager who can link a chat must also see who there is to link -
                        // /users/** is ADMIN-only, so /notifications/staff is its own list). The settings are
                        // ADMIN through /settings/** above. Telegram is polled, never called in: no public route. The log is
                        // ADMIN only: its texts tell who was late or absent.
                        .requestMatchers("/notifications/log").hasRole(com.sunsetbeach.model.Role.ADMIN.getValue())
                        .requestMatchers("/notifications/**").hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // SiteMinder import: the polling script's own credential only (see
                        // IntegrationKeyAuthFilter) - hasAuthority, not hasRole, so no staff role
                        // reaches it through the hierarchy. The mapping table it reads is room-type
                        // configuration, MANAGER+ like /rooms/** writes.
                        .requestMatchers(HttpMethod.POST, "/integrations/siteminder/reservations").hasAuthority(IntegrationPrincipal.SITEMINDER_AUTHORITY)
                        .requestMatchers("/integrations/siteminder/room-type-mappings", "/integrations/siteminder/room-type-mappings/*")
                                .hasRole(com.sunsetbeach.model.Role.MANAGER.getValue())
                        // GET /auth/me is the one endpoint outside all the tag groups above - any
                        // valid JWT, no role check (it just echoes back who the token belongs to).
                        .requestMatchers(HttpMethod.GET, "/auth/me").authenticated()
                        // Deliberately left empty: every openapi.yaml path above this point is now
                        // claimed by a specific rule. anyRequest().authenticated() stays as a safety
                        // net for anything not yet in the contract, not as a place new endpoint groups
                        // silently land in - see EndpointCoverageTests, which fails the build the next
                        // time that happens instead of relying on someone noticing in review.
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(new JwtAuthFilter(jwtService, userRepository), UsernamePasswordAuthenticationFilter.class)
                // Same position as JwtAuthFilter, not before/after it - the two verify against
                // different secrets and populate the same SecurityContext independently, so
                // there's no ordering dependency between them (see this filter's own javadoc).
                .addFilterBefore(new GuestJwtAuthFilter(guestJwtService, guestAccountRepository), UsernamePasswordAuthenticationFilter.class)
                // Also independent of the two JWT filters: it only ever acts on the one import path.
                .addFilterBefore(new IntegrationKeyAuthFilter(siteMinderIntegrationKey), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * ADMIN > MANAGER > CASHIER > WAITER > STAFF. STAFF is a person without the POS: nothing in this
     * file asks for hasRole(STAFF); what they may reach is the {@code authenticated()} rules (own
     * profile, own schedule, shift codes) and the rules a job function opens. Spring Security's authorizeHttpRequests DSL picks up
     * a RoleHierarchy bean from the context automatically for every hasRole()/hasAnyRole() call
     * built through it (since 6.3 - see AuthorizeHttpRequestsConfigurer#authorizationManagerFactory),
     * so this is the only wiring needed - no explicit expression handler required. The one
     * exception is `/users/**`, matched with a literal hasRole(ADMIN) check above that this
     * hierarchy does not loosen (STAFF < WAITER < CASHIER < MANAGER < ADMIN still means only ADMIN
     * satisfies it).
     *
     * <p>Job functions (see {@code com.sunsetbeach.model.JobFunction} - ENGINEER, HOUSEKEEPER)
     * are a second, deliberately independent axis and never appear in this hierarchy string or
     * as a ROLE_ authority: {@link JwtAuthFilter} grants them as their own {@code FUNCTION_<name>}
     * authorities (e.g. {@code "FUNCTION_ENGINEER"}), gate a path on one with
     * {@code hasAuthority("FUNCTION_ENGINEER")} - never {@code hasRole()}/{@code hasAnyRole()},
     * which would route it through this hierarchy and let it inherit/grant along the role ladder,
     * exactly what a function must not do. {@code PATCH /maintenance-tasks/{id}/status} is the
     * first path gated this way - see {@link #engineerOrManagerPlus()}.
     */
    @Bean
    public RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("""
                ROLE_ADMIN > ROLE_MANAGER
                ROLE_MANAGER > ROLE_CASHIER
                ROLE_CASHIER > ROLE_WAITER
                ROLE_WAITER > ROLE_STAFF
                """);
    }

    /**
     * FUNCTION_ENGINEER OR role MANAGER-or-above - a manager is the fallback for progressing a
     * maintenance task if nobody currently holds the ENGINEER function. Built with {@code
     * AuthorizationManagers.anyOf(...)} rather than a single hasRole()/hasAuthority() call
     * because there's no fluent-DSL builder for "one of several unrelated checks"; the MANAGER+
     * half is built the same way {@code hasRole(...)} would build it internally, with the same
     * {@link #roleHierarchy()} instance wired in by hand, since constructing an
     * AuthorityAuthorizationManager directly - unlike going through {@code .hasRole(...)} in the
     * authorizeHttpRequests DSL - does not pick up the hierarchy bean automatically.
     */
    private AuthorizationManager<RequestAuthorizationContext> engineerOrManagerPlus() {
        AuthorityAuthorizationManager<RequestAuthorizationContext> managerOrAbove =
                AuthorityAuthorizationManager.hasRole(com.sunsetbeach.model.Role.MANAGER.getValue());
        managerOrAbove.setRoleHierarchy(roleHierarchy());
        AuthorityAuthorizationManager<RequestAuthorizationContext> engineerFunction = AuthorityAuthorizationManager.hasAuthority("FUNCTION_ENGINEER");
        return AuthorizationManagers.anyOf(managerOrAbove, engineerFunction);
    }

    /** WAITER-or-above OR FUNCTION_ENGINEER - reading and filing maintenance tasks, and the rooms they are filed for. */
    private AuthorizationManager<RequestAuthorizationContext> waiterPlusOrEngineer() {
        return roleOrAboveOr(com.sunsetbeach.model.Role.WAITER, "FUNCTION_ENGINEER");
    }

    /** MANAGER-or-above OR FUNCTION_HR - the read gate of the roster and of shift requests. */
    private AuthorizationManager<RequestAuthorizationContext> managerPlusOrHr() {
        AuthorityAuthorizationManager<RequestAuthorizationContext> managerOrAbove =
                AuthorityAuthorizationManager.hasRole(com.sunsetbeach.model.Role.MANAGER.getValue());
        managerOrAbove.setRoleHierarchy(roleHierarchy());
        return AuthorizationManagers.anyOf(managerOrAbove, AuthorityAuthorizationManager.hasAuthority("FUNCTION_HR"));
    }

    /** ADMIN OR FUNCTION_HR - who may decide shift requests at the route level. */
    private AuthorizationManager<RequestAuthorizationContext> adminOrHr() {
        AuthorityAuthorizationManager<RequestAuthorizationContext> admin =
                AuthorityAuthorizationManager.hasRole(com.sunsetbeach.model.Role.ADMIN.getValue());
        admin.setRoleHierarchy(roleHierarchy());
        return AuthorizationManagers.anyOf(admin, AuthorityAuthorizationManager.hasAuthority("FUNCTION_HR"));
    }

    /**
     * Role CASHIER-or-above OR FUNCTION_THERAPIST - the read gate of the spa schedule. Built like
     * {@link #engineerOrManagerPlus()}: the role half needs the hierarchy wired in by hand, the
     * function half is a plain authority (never a role, so it can't climb the ladder).
     */
    private AuthorizationManager<RequestAuthorizationContext> cashierPlusOrTherapist() {
        return cashierPlusOr("FUNCTION_THERAPIST");
    }

    /** Role CASHIER-or-above OR FUNCTION_HOUSEKEEPER - the housekeeping board and marking a room clean or dirty. */
    private AuthorizationManager<RequestAuthorizationContext> cashierPlusOrHousekeeper() {
        return cashierPlusOr("FUNCTION_HOUSEKEEPER");
    }

    private AuthorizationManager<RequestAuthorizationContext> cashierPlusOr(String functionAuthority) {
        return roleOrAboveOr(com.sunsetbeach.model.Role.CASHIER, functionAuthority);
    }

    private AuthorizationManager<RequestAuthorizationContext> roleOrAboveOr(com.sunsetbeach.model.Role role, String functionAuthority) {
        AuthorityAuthorizationManager<RequestAuthorizationContext> roleOrAbove = AuthorityAuthorizationManager.hasRole(role.getValue());
        roleOrAbove.setRoleHierarchy(roleHierarchy());
        return AuthorizationManagers.anyOf(roleOrAbove, AuthorityAuthorizationManager.hasAuthority(functionAuthority));
    }
}
