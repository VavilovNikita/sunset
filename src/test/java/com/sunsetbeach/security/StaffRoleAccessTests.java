package com.sunsetbeach.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import jakarta.servlet.http.HttpServletRequest;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.yaml.snakeyaml.Yaml;

/**
 * "Staff (no POS)": every route of openapi.yaml a STAFF may call, spelled out, with and without each job
 * function. A new {@code authenticated()} rule shows up here, so nobody opens the till to them by accident.
 */
@SpringBootTest
class StaffRoleAccessTests extends AbstractIntegrationTest {

    private static final Set<String> OWN = Set.of(
            "GET /auth/me", "PATCH /auth/password", "POST /auth/sign-out-everywhere", "GET /shift-codes", "GET /roster/me");

    @Autowired private SecurityFilterChain chain;

    private AuthorizationManager<HttpServletRequest> rules;
    private final List<String[]> routes = new ArrayList<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void readTheRoutes() throws Exception {
        AuthorizationFilter filter = (AuthorizationFilter) chain.getFilters().stream().filter(AuthorizationFilter.class::isInstance).findFirst().orElseThrow();
        rules = (AuthorizationManager<HttpServletRequest>) (Object) filter.getAuthorizationManager();
        try (InputStream in = Files.newInputStream(Path.of("openapi.yaml"))) {
            Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) ((Map<String, Object>) new Yaml().load(in)).get("paths");
            paths.forEach((path, operations) -> operations.keySet().stream()
                    .filter(Set.of("get", "post", "put", "patch", "delete")::contains)
                    .forEach(method -> routes.add(new String[] {method.toUpperCase(), path})));
        }
    }

    private static Authentication holding(String... authorities) {
        return new UsernamePasswordAuthenticationToken("someone", null, AuthorityUtils.createAuthorityList(authorities));
    }

    private boolean allowed(Authentication who, String[] route) {
        String path = route[1].replaceAll("\\{[^}]+}", "x");
        MockHttpServletRequest request = new MockHttpServletRequest(route[0], path);
        request.setServletPath(path);
        return rules.authorize(() -> who, request).isGranted();
    }

    /** What these authorities open beyond what everybody on the internet has. */
    private Set<String> opens(String... authorities) {
        Authentication nobody = new AnonymousAuthenticationToken("key", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        Set<String> out = new TreeSet<>();
        for (String[] route : routes) {
            if (allowed(holding(authorities), route) && !allowed(nobody, route)) {
                out.add(route[0] + " " + route[1]);
            }
        }
        return out;
    }

    private static Set<String> own(String... more) {
        Set<String> out = new TreeSet<>(OWN);
        out.addAll(List.of(more));
        return out;
    }

    @Test
    void withoutAFunction_onlyTheirOwnProfileAndSchedule() {
        assertThat(opens("ROLE_STAFF")).isEqualTo(own());
    }

    @Test
    void anEngineer_hasTheMaintenanceTasksAndTheRoomsTheyAreFiledFor() {
        assertThat(opens("ROLE_STAFF", "FUNCTION_ENGINEER")).isEqualTo(own(
                "GET /maintenance-tasks", "POST /maintenance-tasks", "GET /maintenance-tasks/{id}/photos/{filename}",
                "PATCH /maintenance-tasks/{id}/status", "GET /room-units"));
    }

    @Test
    void aHousekeeper_hasTheHousekeepingBoard() {
        assertThat(opens("ROLE_STAFF", "FUNCTION_HOUSEKEEPER")).isEqualTo(own("GET /housekeeping/rooms", "PATCH /room-units/{id}/housekeeping"));
    }

    @Test
    void aTherapist_readsTheSpaSchedule() {
        assertThat(opens("ROLE_STAFF", "FUNCTION_THERAPIST")).isEqualTo(own("GET /spa-appointments", "GET /spa-appointments/therapists"));
    }

    /** HR has the same pages whatever the role: what a WAITER with HR has over a plain WAITER, a STAFF with HR has over a plain STAFF. */
    @Test
    void hr_opensTheSameForStaffAsForAWaiter() {
        Set<String> forWaiter = opens("ROLE_WAITER", "FUNCTION_HR");
        forWaiter.removeAll(opens("ROLE_WAITER"));
        Set<String> forStaff = opens("ROLE_STAFF", "FUNCTION_HR");
        forStaff.removeAll(OWN);
        assertThat(forStaff).isEqualTo(forWaiter).contains("GET /payslips", "GET /roster", "GET /shift-change-requests");
    }

    @Test
    void aWaiter_keepsThePointOfSale() {
        assertThat(opens("ROLE_WAITER")).containsAll(OWN).contains(
                "GET /menu", "GET /menu/{id}", "GET /tables", "GET /orders", "POST /orders", "GET /restaurant-map", "GET /restaurant-map/image",
                "GET /bookings/{id}/folio", "GET /bookings/{id}/pos-orders", "GET /bookings/{id}/folio-payments", "GET /print-jobs",
                "GET /maintenance-tasks", "POST /maintenance-tasks", "GET /room-units");
    }
}
