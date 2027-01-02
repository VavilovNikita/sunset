package com.sunsetbeach.controller;

import com.sunsetbeach.api.GuestAccountApi;
import com.sunsetbeach.entity.GuestAccountEntity;
import com.sunsetbeach.error.UnauthorizedException;
import com.sunsetbeach.mapper.GuestAccountMapper;
import com.sunsetbeach.model.GuestAccount;
import com.sunsetbeach.model.GuestAccountAuthResponse;
import com.sunsetbeach.model.GuestBookingView;
import com.sunsetbeach.model.GuestPasswordChangeInput;
import com.sunsetbeach.repository.GuestAccountRepository;
import com.sunsetbeach.security.CurrentGuest;
import com.sunsetbeach.security.ClientIpResolver;
import com.sunsetbeach.security.GuestAccountLoginRateLimiter;
import com.sunsetbeach.security.GuestJwtService;
import com.sunsetbeach.security.GuestPrincipal;
import com.sunsetbeach.service.GuestAccountService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated {@code /guest/**} - implements the generated {@link GuestAccountApi}, unlike {@link GuestAccountAuthController} (see that class's own comment for why). */
@RestController
public class GuestAccountController implements GuestAccountApi {

    private final GuestAccountService guestAccountService;
    private final GuestAccountRepository guestAccountRepository;
    private final GuestAccountMapper guestAccountMapper;
    private final GuestJwtService guestJwtService;
    private final GuestAccountLoginRateLimiter loginRateLimiter;
    private final HttpServletRequest httpRequest; // Spring's proxy: the request being answered

    public GuestAccountController(
            GuestAccountService guestAccountService,
            GuestAccountRepository guestAccountRepository,
            GuestAccountMapper guestAccountMapper,
            GuestJwtService guestJwtService,
            GuestAccountLoginRateLimiter loginRateLimiter,
            HttpServletRequest httpRequest) {
        this.guestAccountService = guestAccountService;
        this.guestAccountRepository = guestAccountRepository;
        this.guestAccountMapper = guestAccountMapper;
        this.guestJwtService = guestJwtService;
        this.loginRateLimiter = loginRateLimiter;
        this.httpRequest = httpRequest;
    }

    @Override
    public ResponseEntity<GuestAccount> getCurrentGuestAccount() {
        GuestAccountEntity entity = guestAccountRepository.findById(CurrentGuest.id())
                .orElseThrow(() -> new UnauthorizedException("Account no longer exists"));
        return ResponseEntity.ok(guestAccountMapper.toDto(entity));
    }

    @Override
    public ResponseEntity<List<GuestBookingView>> listCurrentGuestBookings() {
        return ResponseEntity.ok(guestAccountService.listBookings(CurrentGuest.id()));
    }

    @Override
    public ResponseEntity<GuestAccountAuthResponse> changeGuestAccountPassword(GuestPasswordChangeInput input) {
        GuestAccountEntity updated = loginRateLimiter.guard(
                ClientIpResolver.resolve(httpRequest), CurrentGuest.email(),
                () -> guestAccountService.changePassword(CurrentGuest.id(), input.getCurrentPassword(), input.getNewPassword()));
        GuestPrincipal refreshed = new GuestPrincipal(updated.getId(), updated.getEmail());
        String token = guestJwtService.issue(refreshed, updated.getTokenVersion());
        return ResponseEntity.ok(new GuestAccountAuthResponse(token, guestAccountMapper.toDto(updated)));
    }

    @Override
    public ResponseEntity<Void> guestSignOutEverywhere() {
        guestAccountService.signOutEverywhere(CurrentGuest.id());
        return ResponseEntity.noContent().build();
    }
}
