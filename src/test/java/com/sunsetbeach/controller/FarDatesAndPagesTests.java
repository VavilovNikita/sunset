package com.sunsetbeach.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.security.StaffPrincipal;
import java.net.URI;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.web.servlet.MockMvc;

/** Parameters no screen sends: a 400 (or a 404 for a file), never a 500 and a stack trace in the log. */
@SpringBootTest
@AutoConfigureMockMvc
class FarDatesAndPagesTests extends AbstractIntegrationTest {

    private static final UsernamePasswordAuthenticationToken ADMIN = new UsernamePasswordAuthenticationToken(
            new StaffPrincipal("far-dates-admin", "far-dates@example.com", Role.ADMIN), null, AuthorityUtils.createAuthorityList("ROLE_ADMIN"));

    @Autowired private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {
        "/bookings/search?page=2147483647&pageSize=200",
        "/audit-log?page=2147483647&pageSize=200",
        "/audit-log?from=9999-12-31",
        "/orders?from=%2B999999999-12-31",
        "/orders?to=%2B999999999-12-31",
        "/orders?to=9999-12-31",
        "/shifts?from=%2B999999999-12-31",
        "/shifts?to=9999-12-31",
        "/night-audit?date=9999-12-31",
        "/payments/summary?from=2026-01-01&to=9999-12-31",
        "/bookings/search?from=0000-01-01",
    })
    void isA400(String url) throws Exception {
        mockMvc.perform(get(URI.create(url)).with(authentication(ADMIN))).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/uploads/rooms/x/%F0%9F%98%80.jpg", "/uploads/menu/x/%F0%9F%98%80.jpg", "/uploads/rooms/x/a%00.jpg"})
    void anUnspellableFileName_isNotFound(String url) throws Exception {
        mockMvc.perform(get(URI.create(url))).andExpect(status().is4xxClientError());
    }
}
