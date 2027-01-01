package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

/**
 * Ports lib/email.ts 1:1, including its fail-open contract: any failure here is caught and
 * logged, never propagated into the booking create/update flow that calls it.
 *
 * <p>An email that accompanies an operation goes out on the {@code email} thread once that operation
 * has committed ({@link #sendLater}): the provider is a network call, and made inside the operation's
 * transaction a provider that hung kept the booking row locked and its database connection taken -
 * ten such presses and no page of the system answered. It also never tells a guest about a change
 * that was rolled back. Only the methods that return a boolean send in the caller's thread, because
 * the caller acts on the answer; they must not be called inside a transaction. Every call is bounded
 * by {@code app.email.connect-timeout-ms} and {@code app.email.read-timeout-ms}.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final UserRepository userRepository;
    private final GuestRepository guestRepository;
    private final RestClient restClient;
    private final String resendApiKey;
    private final String from;
    private final String siteUrl;
    // Bounded: a provider that is down for hours must not pile emails up without end.
    private final ThreadPoolExecutor outbox = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(500), r -> {
        Thread t = new Thread(r, "email");
        t.setDaemon(true);
        return t;
    });

    public EmailService(
            UserRepository userRepository,
            GuestRepository guestRepository,
            @Value("${app.email.resend-api-key}") String resendApiKey,
            @Value("${app.email.from}") String from,
            @Value("${app.email.site-url}") String siteUrl,
            @Value("${app.email.api-url:https://api.resend.com}") String apiUrl,
            @Value("${app.email.connect-timeout-ms:5000}") int connectTimeoutMillis,
            @Value("${app.email.read-timeout-ms:10000}") int readTimeoutMillis) {
        this.userRepository = userRepository;
        this.guestRepository = guestRepository;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectTimeoutMillis)).build());
        requests.setReadTimeout(Duration.ofMillis(readTimeoutMillis));
        this.restClient = RestClient.builder().baseUrl(apiUrl).requestFactory(requests).build();
        this.resendApiKey = resendApiKey;
        this.from = from;
        this.siteUrl = siteUrl;
    }

    /** What is already queued still goes out on a restart, within one call's time. */
    @PreDestroy
    void finishQueued() {
        outbox.shutdown();
        try {
            if (!outbox.awaitTermination(10, TimeUnit.SECONDS)) {
                log.warn("{} queued email(s) were not sent before shutdown", outbox.getQueue().size());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Who in the office hears about bookings and messages: ADMIN and MANAGER, not the restaurant's staff, and only while
     * their account is active - a former manager must not go on receiving guests' names and phones. An account may have no
     * email at all (see UserCreateInput).
     */
    private List<String> officeEmails() {
        return userRepository.findByRoleIn(List.of(Role.ADMIN, Role.MANAGER)).stream()
                .filter(UserEntity::isActive)
                .map(UserEntity::getEmail)
                .filter(Objects::nonNull)
                .toList();
    }

    public void sendNewBookingEmail(BookingEntity booking, RoomEntity room) {
        try {
            List<String> to = officeEmails();
            if (to.isEmpty()) {
                return;
            }

            String html = "<p>New booking request received.</p>"
                    + "<ul>"
                    + "<li>Room: " + esc(room.getName()) + "</li>"
                    + "<li>Guest: " + esc(booking.getGuestName()) + " (" + esc(booking.getGuestEmail()) + ", " + esc(booking.getGuestPhone()) + ")</li>"
                    + "<li>Check-in: " + booking.getCheckIn() + "</li>"
                    + "<li>Check-out: " + booking.getCheckOut() + "</li>"
                    + "<li>Total: " + com.sunsetbeach.mapper.PriceFormat.baht(booking.getTotalPrice()) + "</li>"
                    + "</ul>"
                    + "<p><a href=\"" + siteUrl + "/admin/bookings/" + booking.getId() + "\">View in admin</a></p>";

            sendLater("sendNewBookingEmail", to, "New booking request — " + room.getName(), html);
        } catch (Exception e) {
            log.error("sendNewBookingEmail failed:", e);
        }
    }

    /**
     * Staff-facing (never guest-facing) nudge for {@link BookingExpiryService}: one email per
     * sweep listing every unconfirmed public booking that's one business day away from being
     * auto-cancelled, not one email per booking. A per-booking email would turn the reminder
     * itself into an amplification channel for the exact flood this system defends against with
     * {@link com.sunsetbeach.security.BookingRateLimiter} and the auto-expiry sweep: N fake
     * bookings crossing the reminder threshold in the same 15-minute sweep would otherwise mean N
     * emails landing in ADMIN/MANAGER inboxes at once - the protection becoming the attack
     * surface. It also degrades gracefully on an ordinary busy weekend, where a dozen genuine
     * inquiries piling up should read as one clear list, not a dozen separate notifications.
     *
     * <p>Deliberately the same ADMIN/MANAGER audience as {@link #sendNewBookingEmail} - this is
     * the safety net meant to make the actual auto-cancellation a non-event in practice, not a
     * replacement for the guest-facing "cancelled" email {@link #sendGuestStatusEmail} sends for
     * a real, considered cancellation. Returns whether it went out: the sweep marks the bookings as
     * reminded only then, and otherwise tries again on its next run. An empty {@code bookings} and an
     * unconfigured {@code RESEND_API_KEY} are false - nothing was sent.
     */
    public boolean sendBookingExpiringReminderDigestEmail(List<BookingEntity> bookings, Map<String, RoomEntity> roomsByRoomId) {
        if (bookings.isEmpty()) {
            return false;
        }
        try {
            List<String> to = officeEmails();
            if (to.isEmpty()) {
                return false;
            }

            StringBuilder items = new StringBuilder();
            for (BookingEntity booking : bookings) {
                RoomEntity room = roomsByRoomId.get(booking.getRoomId());
                String roomName = room != null ? room.getName() : booking.getRoomId();
                items.append("<li>")
                        .append(esc(roomName))
                        .append(" — ")
                        .append(esc(booking.getGuestName()))
                        .append(" (")
                        .append(esc(booking.getGuestEmail()))
                        .append(", ")
                        .append(esc(booking.getGuestPhone()))
                        .append("), ")
                        .append(booking.getCheckIn())
                        .append(" → ")
                        .append(booking.getCheckOut())
                        .append(" — <a href=\"")
                        .append(siteUrl)
                        .append("/admin/bookings/")
                        .append(booking.getId())
                        .append("\">review</a></li>");
            }

            String html = "<p>" + bookings.size() + " unconfirmed booking request(s) will be automatically cancelled "
                    + "after one more business day with no action:</p>"
                    + "<ul>" + items + "</ul>";

            return send(to, bookings.size() + " unconfirmed booking request(s) expiring soon", html);
        } catch (Exception e) {
            log.error("sendBookingExpiringReminderDigestEmail failed:", e);
            return false;
        }
    }

    public void sendGuestStatusEmail(BookingEntity booking, RoomEntity room) {
        if (booking.getStatus() == BookingStatus.NEW) {
            return;
        }
        // A walk-in booking (POST /bookings/staff without contact info) legitimately has no
        // guestEmail - that's a normal, expected case, not a failure. Returning here avoids both
        // an NPE (List.of(null) throws) and, more importantly, an ERROR-level log entry that
        // would misleadingly look like a real send failure every single time a walk-in's booking
        // is marked PAID/CANCELLED.
        String to = guestEmailFor(booking);
        if (to == null) {
            return;
        }
        try {
            if (booking.getStatus() == BookingStatus.CONFIRMED) {
                sendLater("sendGuestStatusEmail", List.of(to), "Your booking is confirmed — " + room.getName(), confirmedText(booking, room));
                return;
            }
            String stay = esc(room.getName()) + " (" + booking.getCheckIn() + " → " + booking.getCheckOut() + ")";
            String subject = booking.getStatus() == BookingStatus.PAID
                    ? "Your booking is confirmed & paid — " + room.getName()
                    : "Your booking has been cancelled — " + room.getName();
            String html = booking.getStatus() == BookingStatus.PAID
                    ? "<p>Hi " + escapeName(booking.getGuestName()) + ",</p><p>Your payment for " + stay
                            + " has been received. We look forward to welcoming you!</p>"
                    : "<p>Hi " + escapeName(booking.getGuestName()) + ",</p><p>Your booking for " + stay
                            + " has been cancelled. If you have questions, just reply to this email.</p>";

            sendLater("sendGuestStatusEmail", List.of(to), subject, html);
        } catch (Exception e) {
            log.error("sendGuestStatusEmail failed:", e);
        }
    }

    static String confirmedText(BookingEntity booking, RoomEntity room) {
        return "<p>Hi " + escapeName(booking.getGuestName()) + ",</p><p>Your booking is confirmed: " + esc(room.getName()) + ", "
                + DateText.date(booking.getCheckIn()) + " to " + DateText.date(booking.getCheckOut()) + ", "
                + PriceFormat.baht(booking.getTotalPrice()) + " for the stay.</p>"
                + "<p>If anything needs changing, just reply to this email. We look forward to welcoming you!</p>";
    }

    /**
     * Where a booking's guest email goes: the booking's own snapshot {@code guestEmail} when it has
     * one, otherwise the email on its linked Guest card. A walk-in typed in with no email and linked
     * to a card afterwards ({@code PUT /bookings/{id}/guest}) used to get nothing even though the
     * card had an address. The snapshot itself is never rewritten - it stays what was given when
     * the booking was made - this only reads the card at send time. Null when neither has one.
     */
    String guestEmailFor(BookingEntity booking) {
        if (booking.getGuestEmail() != null && !booking.getGuestEmail().isBlank()) {
            return booking.getGuestEmail().trim();
        }
        if (booking.getGuestId() == null) {
            return null;
        }
        try {
            return guestRepository.findById(booking.getGuestId())
                    .map(g -> g.getEmail())
                    .filter(e -> e != null && !e.isBlank())
                    .map(String::trim)
                    .orElse(null);
        } catch (Exception e) {
            log.error("Could not read the linked guest's email for booking {}", booking.getId(), e);
            return null;
        }
    }

    /**
     * Sent by {@code GuestAccountService} on register/resend - same fail-open contract as every
     * other method here (the account is still created/regenerated even if this fails; the
     * {@code POST /guest-auth/register}/{@code resend-verification} response is identical either
     * way, see those operations' own descriptions). {@code name} is nullable (optional at
     * register) and only used for the greeting, never for lookup.
     */
    public void sendGuestVerificationEmail(String email, String name, String token) {
        try {
            String link = siteUrl + "/guest/verify?token=" + token;
            String html = "<p>Hi " + escapeName(name) + ",</p>"
                    + "<p>Verify your email to activate your guest account:</p>"
                    + "<p><a href=\"" + HtmlUtils.htmlEscape(link) + "\">Verify email</a></p>"
                    + "<p>This link expires in 24 hours. If you didn't request this, you can ignore this email.</p>";

            sendLater("sendGuestVerificationEmail", List.of(email), "Verify your email — The Sunset Beach Resort & Spa", html);
        } catch (Exception e) {
            log.error("sendGuestVerificationEmail failed:", e);
        }
    }

    /**
     * Sent by {@code GuestAccountService#requestPasswordReset}. Same fail-open contract as the
     * verification email (the endpoint's response is identical whether or not this went out).
     * The link goes to the site's {@code /guest/reset-password} page, which works from any device
     * - the guest app's "forgot password" screen points the guest at this same email. The name is
     * the guest's own free text, so it is escaped.
     */
    public void sendGuestPasswordResetEmail(String email, String name, String token) {
        try {
            String link = siteUrl + "/guest/reset-password?token=" + token;
            String html = "<p>Hi " + escapeName(name) + ",</p>"
                    + "<p>Someone asked to reset the password for your guest account. To choose a new one:</p>"
                    + "<p><a href=\"" + HtmlUtils.htmlEscape(link) + "\">Reset password</a></p>"
                    + "<p>This link expires in 1 hour and works once. If you didn't ask for this, you can ignore this email - "
                    + "your password hasn't changed.</p>";
            sendLater("sendGuestPasswordResetEmail", List.of(email), "Reset your password — The Sunset Beach Resort & Spa", html);
        } catch (Exception e) {
            log.error("sendGuestPasswordResetEmail failed:", e);
        }
    }

    public static final String PRE_ARRIVAL_SUBJECT = "Your stay is coming up — The Sunset Beach Resort & Spa";
    public static final String POST_STAY_SUBJECT = "Thank you for staying with us — The Sunset Beach Resort & Spa";
    public static final String WIN_BACK_SUBJECT = "We'd love to welcome you back — The Sunset Beach Resort & Spa";

    /**
     * The three lifecycle emails {@link LifecycleEmailService} sends. Unlike every method above,
     * these are not something the guest just caused, so each carries an unsubscribe link (in the
     * body and as a {@code List-Unsubscribe} header) - see that class's javadoc. Same fail-open
     * contract, but each returns whether the email actually went out: the sweep logs a
     * {@code GuestEmailLog} row only on {@code true}, so the log (and the guest card's email
     * history) is what was sent, not what was attempted. An unconfigured {@code RESEND_API_KEY}
     * returns {@code false} for the same reason - nothing went out.
     *
     * <p>{@code name} is the guest's own free text - escaped here, unlike the staff-typed values
     * the older methods above interpolate as-is.
     */
    public boolean sendPreArrivalEmail(String email, String name, String roomName, LocalDate checkIn, LocalDate checkOut, String unsubscribeToken) {
        try {
            String html = "<p>Hi " + escapeName(name) + ",</p>"
                    + "<p>We're looking forward to welcoming you on " + checkIn + ".</p>"
                    + "<ul>"
                    + "<li>Room: " + HtmlUtils.htmlEscape(roomName) + "</li>"
                    + "<li>Check-in: " + checkIn + "</li>"
                    + "<li>Check-out: " + checkOut + "</li>"
                    + "</ul>"
                    + "<p>If anything has changed, or there's something we can arrange before you arrive, just reply to this email.</p>"
                    + unsubscribeFooter(unsubscribeToken);
            return sendLifecycle(email, PRE_ARRIVAL_SUBJECT, html, unsubscribeToken);
        } catch (Exception e) {
            log.error("sendPreArrivalEmail failed:", e);
            return false;
        }
    }

    /** {@code reviewUrl} null or blank leaves the review section out - see {@code LifecycleEmailSettings}. */
    public boolean sendPostStayEmail(String email, String name, String roomName, LocalDate checkIn, LocalDate checkOut, String reviewUrl, String unsubscribeToken) {
        try {
            String review = reviewUrl == null || reviewUrl.isBlank()
                    ? ""
                    : "<p>If you have a moment, we'd be grateful for a review:</p>"
                            + "<p><a href=\"" + HtmlUtils.htmlEscape(reviewUrl) + "\">Leave a review</a></p>";
            String html = "<p>Hi " + escapeName(name) + ",</p>"
                    + "<p>Thank you for staying with us in " + HtmlUtils.htmlEscape(roomName) + " (" + checkIn + " → " + checkOut
                    + "). We hope you had a wonderful time.</p>"
                    + review
                    + "<p>If there's anything you'd like to tell us about your stay, just reply to this email.</p>"
                    + unsubscribeFooter(unsubscribeToken);
            return sendLifecycle(email, POST_STAY_SUBJECT, html, unsubscribeToken);
        } catch (Exception e) {
            log.error("sendPostStayEmail failed:", e);
            return false;
        }
    }

    public boolean sendWinBackEmail(String email, String name, String unsubscribeToken) {
        try {
            String html = "<p>Hi " + escapeName(name) + ",</p>"
                    + "<p>It's been a while since your last stay with us, and we'd love to welcome you back to Koh Samui.</p>"
                    + "<p><a href=\"" + siteUrl + "/booking\">See our rooms and availability</a></p>"
                    + unsubscribeFooter(unsubscribeToken);
            return sendLifecycle(email, WIN_BACK_SUBJECT, html, unsubscribeToken);
        } catch (Exception e) {
            log.error("sendWinBackEmail failed:", e);
            return false;
        }
    }

    private String unsubscribeUrl(String unsubscribeToken) {
        return siteUrl + "/guest/unsubscribe?token=" + URLEncoder.encode(unsubscribeToken, StandardCharsets.UTF_8);
    }

    private String unsubscribeFooter(String unsubscribeToken) {
        return "<p style=\"font-size:12px;color:#888\">You're receiving this because you have a guest account with us. "
                + "<a href=\"" + unsubscribeUrl(unsubscribeToken) + "\">Unsubscribe</a> from these emails.</p>";
    }

    /**
     * Every value interpolated into an email's HTML goes through this or {@link #escapeName}: guest
     * names, emails and phones come from unauthenticated forms (the public booking request, guest
     * registration), and unescaped they put an attacker's links into mail sent from the hotel's own
     * domain - to staff, and to any address someone registers (audit finding H4).
     */
    static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }

    private static String escapeName(String name) {
        return name == null || name.isBlank() ? "there" : HtmlUtils.htmlEscape(name);
    }

    /** Returns false (nothing sent) when RESEND_API_KEY isn't configured - see {@link #send}. */
    private boolean sendLifecycle(String to, String subject, String html, String unsubscribeToken) {
        if (resendApiKey == null || resendApiKey.isBlank()) {
            send(List.of(to), subject, html);
            return false;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", List.of(to));
        body.put("subject", subject);
        body.put("html", html);
        // Mail clients show their own "Unsubscribe" control from this - it opens the same page the
        // body's link does. No List-Unsubscribe-Post (RFC 8058 one-click): that needs a POST
        // endpoint mail providers call directly, and GET /guest-auth/unsubscribe is behind the
        // site's own page on purpose (see its openapi.yaml description).
        body.put("headers", Map.of("List-Unsubscribe", "<" + unsubscribeUrl(unsubscribeToken) + ">"));
        restClient.post()
                .uri("/emails")
                .header("Authorization", "Bearer " + resendApiKey)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        return true;
    }

    /**
     * A message typed on the site's Contact page, to the same people as a new booking. Unlike the
     * other emails here this one <em>is</em> the operation, not something accompanying it: false
     * means nobody will read the message, and the guest has to be told so. Never logs the message.
     */
    public boolean sendContactMessage(String name, String email, String message) {
        try {
            List<String> to = officeEmails();
            if (to.isEmpty()) {
                log.error("sendContactMessage: no active administrator or manager has an email address");
                return false;
            }
            String subject = "Message from the website — " + name.replaceAll("\\p{Cntrl}+", " ");
            String html = "<p>A message was sent from the Contact page. Reply to this email to answer the guest.</p>"
                    + "<ul><li>Name: " + esc(name) + "</li><li>Email: " + esc(email) + "</li></ul>"
                    + "<p>" + esc(message).replace("\n", "<br>") + "</p>";
            if (resendApiKey == null || resendApiKey.isBlank()) {
                send(to, "Message from the website", html);
                return false;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("from", from);
            body.put("to", to);
            body.put("reply_to", email);
            body.put("subject", subject);
            body.put("html", html);
            restClient.post()
                    .uri("/emails")
                    .header("Authorization", "Bearer " + resendApiKey)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.error("sendContactMessage failed:", e);
            return false;
        }
    }

    /**
     * Hands the finished email to the {@code email} thread - after the commit when the caller is in a transaction, so a
     * rolled-back change sends nothing. Never throws: the operation it accompanies has already been done.
     */
    private void sendLater(String what, List<String> to, String subject, String html) {
        Runnable delivery = () -> {
            try {
                send(to, subject, html);
            } catch (Exception e) {
                log.error("{} failed:", what, e);
            }
        };
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            enqueue(what, delivery);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                enqueue(what, delivery);
            }
        });
    }

    private void enqueue(String what, Runnable delivery) {
        try {
            outbox.execute(delivery);
        } catch (RejectedExecutionException e) {
            log.error("{} not sent: {} emails are already waiting for the provider", what, outbox.getQueue().size());
        }
    }

    /** In the calling thread; throws when the provider refuses or does not answer. False when RESEND_API_KEY isn't configured. */
    private boolean send(List<String> to, String subject, String html) {
        if (resendApiKey == null || resendApiKey.isBlank()) {
            // Deliberately does not log `to` or `html`: both can carry guest personal data
            // (email/phone/name/amount - see the callers above), and RESEND_API_KEY being blank
            // is the default in application.properties, not an exceptional state - any
            // environment where someone forgot to configure it would otherwise silently start
            // writing guest PII to the application log on every booking. Set RESEND_API_KEY to
            // send (and see) real email content.
            log.info("[email:dev-log] Would send \"{}\" to {} recipient(s) - RESEND_API_KEY not configured, email not sent.",
                    subject, to.size());
            return false;
        }
        restClient.post()
                .uri("/emails")
                .header("Authorization", "Bearer " + resendApiKey)
                .body(new ResendEmailRequest(from, to, subject, html))
                .retrieve()
                .toBodilessEntity();
        return true;
    }

    private record ResendEmailRequest(String from, List<String> to, String subject, String html) {
    }
}
