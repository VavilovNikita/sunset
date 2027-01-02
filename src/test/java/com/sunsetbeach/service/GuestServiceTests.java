package com.sunsetbeach.service;
import com.sunsetbeach.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingGuestLinkInput;
import com.sunsetbeach.model.Guest;
import com.sunsetbeach.model.GuestCreateInput;
import com.sunsetbeach.model.GuestDetail;
import com.sunsetbeach.model.GuestUpdateInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.security.StaffPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * DB-backed (real dev Postgres), NOT {@code @Transactional} - same reasoning as
 * {@code UserRoomUnitAuditLogTests}: {@code AuditLogService.record} commits in its own
 * transaction regardless of what this test's own transaction does, so a rollback-based test
 * would still leave real audit rows behind. Covers {@link GuestService} directly (search,
 * create/update/delete, the delete-blocked-by-a-booking backstop) and {@link
 * BookingService#assignGuest} (link/unlink/relink, including the confirmed no-warning-on-relink
 * behaviour) - see both classes' own javadoc for the design this exercises.
 */
@SpringBootTest
class GuestServiceTests extends AbstractIntegrationTest {

    @Autowired
    private GuestService guestService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private GuestRepository guestRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RoomUnitRepository roomUnitRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingSegmentRepository bookingSegmentRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private final List<String> createdGuestIds = new java.util.ArrayList<>();
    private final List<String> createdRoomIds = new java.util.ArrayList<>();
    private final List<String> createdBookingIds = new java.util.ArrayList<>();

    @BeforeEach
    void setUpSecurityContext() {
        StaffPrincipal principal = new StaffPrincipal("cashier-actor", "guest-test-actor@example.com", Role.CASHIER);
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_CASHIER"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        // Bookings (and their segments) first - Booking.guestId/roomId are both RESTRICT, so
        // Guest/Room can't go until every booking pointing at them is gone.
        for (String bookingId : createdBookingIds) {
            auditLogRepository.deleteAll(entriesFor(AuditEntityType.BOOKING, bookingId));
            bookingSegmentRepository.deleteAll(bookingSegmentRepository.findByBookingIdOrderByCheckInAsc(bookingId));
            bookingRepository.findById(bookingId).ifPresent(bookingRepository::delete);
        }
        for (String guestId : createdGuestIds) {
            auditLogRepository.deleteAll(entriesFor(AuditEntityType.GUEST, guestId));
            guestRepository.findById(guestId).ifPresent(guestRepository::delete);
        }
        for (String roomId : createdRoomIds) {
            roomUnitRepository.deleteAll(roomUnitRepository.findByRoomId(roomId));
            roomRepository.deleteById(roomId);
        }
    }

    private List<AuditLogEntity> entriesFor(AuditEntityType entityType, String entityId) {
        return auditLogRepository.findAll().stream()
                .filter(e -> e.getEntityType() == entityType && entityId.equals(e.getEntityId()))
                .toList();
    }

    private Guest createGuest(String name, String email, String phone) {
        Guest guest = guestService.create(new GuestCreateInput(name).email(email).phone(phone));
        createdGuestIds.add(guest.getId());
        return guest;
    }

    private RoomEntity createRoom() {
        RoomEntity room = new RoomEntity();
        room.setName("Guest Test Room " + UUID.randomUUID());
        room.setDescription("Room used only by GuestServiceTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        RoomEntity saved = roomRepository.saveAndFlush(room);
        createdRoomIds.add(saved.getId());
        return saved;
    }

    private Booking createBooking(String guestName) {
        RoomEntity room = createRoom();
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("Guest Test Unit " + UUID.randomUUID());
        unit.setActive(true);
        roomUnitRepository.saveAndFlush(unit);

        LocalDate checkIn = LocalDate.now().plusDays(30);
        LocalDate checkOut = checkIn.plusDays(2);
        Booking booking = bookingService.createStaffBooking(
                new StaffBookingCreateInput(room.getId(), guestName, checkIn.toString(), checkOut.toString(), BookingChannel.WALK_IN, 1).roomUnitId(unit.getId()));
        createdBookingIds.add(booking.getId());
        return booking;
    }

    // --- search -------------------------------------------------------------------------------

    @Test
    void anEmailThatIsNone_isRefused() {
        assertThatThrownBy(() -> guestService.create(new GuestCreateInput("Bad Email " + UUID.randomUUID()).email("not an email")))
                .isInstanceOf(com.sunsetbeach.error.ValidationException.class);
    }

    @Test
    void search_matchesByNameEmailOrPhone_caseInsensitively() {
        String unique = UUID.randomUUID().toString();
        Guest byName = createGuest("Jane Doe " + unique, null, null);
        Guest byEmail = createGuest("Someone Else " + unique, "match-" + unique + "@example.com", null);
        Guest byPhone = createGuest("Another Person " + unique, null, "555-" + unique);
        createGuest("Unrelated Guest " + unique, "unrelated-" + unique + "@example.com", "555-unrelated-" + unique);

        assertThat(guestService.search("jane doe " + unique.toUpperCase())).extracting("id").containsExactly(byName.getId());
        assertThat(guestService.search("MATCH-" + unique.toUpperCase())).extracting("id").containsExactly(byEmail.getId());
        assertThat(guestService.search("555-" + unique)).extracting("id").containsExactly(byPhone.getId());
    }

    @Test
    void search_blankQuery_returnsEveryGuest() {
        String unique = UUID.randomUUID().toString();
        Guest a = createGuest("Search All A " + unique, null, null);
        Guest b = createGuest("Search All B " + unique, null, null);

        List<Guest> all = guestService.search(null);

        assertThat(all).extracting("id").contains(a.getId(), b.getId());
    }

    @Test
    void search_noMatch_returnsEmptyNotError() {
        assertThat(guestService.search("no-such-guest-" + UUID.randomUUID())).isEmpty();
    }

    // --- create / update / delete --------------------------------------------------------------

    @Test
    void create_writesAuditEntry() {
        Guest guest = createGuest("Audit Guest " + UUID.randomUUID(), "audit@example.com", null);

        List<AuditLogEntity> entries = entriesFor(AuditEntityType.GUEST, guest.getId()).stream()
                .filter(e -> e.getAction() == AuditAction.GUEST_CREATED)
                .toList();
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getSummary()).contains(guest.getName());
    }

    @Test
    void update_isFullReplacement_andWritesAuditEntry() {
        Guest guest = createGuest("Original Name " + UUID.randomUUID(), "original@example.com", "111");

        String newName = "Updated Name " + UUID.randomUUID();
        Guest updated = guestService.update(guest.getId(), new GuestUpdateInput(newName, false, List.of()).phone("222"));

        assertThat(updated.getName()).isEqualTo(newName);
        assertThat(updated.getPhone().get()).isEqualTo("222");
        // Full replacement: email, omitted this time, is cleared rather than left alone.
        assertThat(updated.getEmail().get()).isNull();

        List<AuditLogEntity> entries = entriesFor(AuditEntityType.GUEST, guest.getId()).stream()
                .filter(e -> e.getAction() == AuditAction.GUEST_UPDATED)
                .toList();
        assertThat(entries).hasSize(1);
    }

    // --- VIP / date of birth / tags -------------------------------------------------------------

    @Test
    void create_withoutProfileFields_defaultsToNotVipNoBirthDateNoTags() {
        Guest guest = createGuest("Defaults Guest " + UUID.randomUUID(), null, null);

        assertThat(guest.getVip()).isFalse();
        assertThat(guest.getDateOfBirth().get()).isNull();
        assertThat(guest.getTags()).isEmpty();
    }

    @Test
    void createAndUpdate_roundTripProfileFields_andNormalizeTagsTheSameWay() {
        GuestCreateInput input = new GuestCreateInput("Profile Guest " + UUID.randomUUID())
                .vip(true)
                .dateOfBirth("1987-04-12")
                .tags(List.of("", " honeymoon ", "  ", "honeymoon", "late checkout"));
        Guest created = guestService.create(input);
        createdGuestIds.add(created.getId());

        assertThat(created.getVip()).isTrue();
        assertThat(created.getDateOfBirth().get()).isEqualTo("1987-04-12");
        assertThat(created.getTags()).containsExactly("honeymoon", "late checkout");

        Guest updated = guestService.update(
                created.getId(), new GuestUpdateInput(created.getName(), false, List.of("repeat guest", " ", "repeat guest ")));

        assertThat(updated.getVip()).isFalse();
        // Full replacement: dateOfBirth, omitted this time, is cleared - same as email/phone/notes.
        assertThat(updated.getDateOfBirth().get()).isNull();
        assertThat(updated.getTags()).containsExactly("repeat guest");

        GuestDetail detail = guestService.getDetail(created.getId());
        assertThat(detail.getVip()).isFalse();
        assertThat(detail.getTags()).containsExactly("repeat guest");
    }

    @Test
    void create_dateOfBirthInTheFuture_isRejectedAndNothingIsSaved() {
        String name = "Future Birth " + UUID.randomUUID();

        assertThatThrownBy(() -> guestService.create(new GuestCreateInput(name).dateOfBirth("2999-01-01")))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).getFieldErrors()).containsKey("dateOfBirth"));

        assertThat(guestService.search(name)).isEmpty();
    }

    @Test
    void update_dateOfBirthInTheFuture_isRejected() {
        Guest guest = createGuest("Future Birth Update " + UUID.randomUUID(), null, null);

        assertThatThrownBy(() -> guestService.update(
                        guest.getId(), new GuestUpdateInput(guest.getName(), false, List.of()).dateOfBirth("2999-01-01")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void create_dateOfBirthMatchingPatternButNotARealDate_isRejectedNotA500() {
        assertThatThrownBy(() -> guestService.create(new GuestCreateInput("Bad Date " + UUID.randomUUID()).dateOfBirth("1990-02-30")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void update_togglingVip_saysSoInTheAuditSummary_andOtherEditsDoNot() {
        Guest guest = createGuest("Vip Audit " + UUID.randomUUID(), null, null);
        String name = guest.getName();

        guestService.update(guest.getId(), new GuestUpdateInput(name, true, List.of()));
        guestService.update(guest.getId(), new GuestUpdateInput(name, true, List.of("honeymoon")).notes("Prefers sea view"));
        guestService.update(guest.getId(), new GuestUpdateInput(name, false, List.of("honeymoon")));
        String newName = "Vip Audit Renamed " + UUID.randomUUID();
        guestService.update(guest.getId(), new GuestUpdateInput(newName, true, List.of("honeymoon")));

        List<String> summaries = entriesFor(AuditEntityType.GUEST, guest.getId()).stream()
                .filter(e -> e.getAction() == AuditAction.GUEST_UPDATED)
                .map(AuditLogEntity::getSummary)
                .toList();
        assertThat(summaries).containsExactlyInAnyOrder(
                "Guest " + name + " marked VIP",
                "Guest " + name + " updated",
                "Guest " + name + " unmarked VIP",
                "Guest " + name + " renamed to " + newName + "; marked VIP");
    }

    @Test
    void getDetail_unknownId_isNotFound() {
        assertThatThrownBy(() -> guestService.getDetail("no-such-guest")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getDetail_includesGuestsBookingHistory() {
        Guest guest = createGuest("Detail Guest " + UUID.randomUUID(), null, null);
        Booking booking = createBooking("Detail Guest's Booking");
        bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(guest.getId()));

        GuestDetail detail = guestService.getDetail(guest.getId());

        assertThat(detail.getBookings()).extracting("id").containsExactly(booking.getId());
    }

    @Test
    void delete_withNoBookings_succeeds() {
        Guest guest = createGuest("Deletable Guest " + UUID.randomUUID(), null, null);

        guestService.delete(guest.getId());
        createdGuestIds.remove(guest.getId());

        assertThat(guestRepository.existsById(guest.getId())).isFalse();
        List<AuditLogEntity> entries = entriesFor(AuditEntityType.GUEST, guest.getId()).stream()
                .filter(e -> e.getAction() == AuditAction.GUEST_DELETED)
                .toList();
        assertThat(entries).hasSize(1);
        auditLogRepository.deleteAll(entries);
    }

    @Test
    void delete_withABookingOnRecord_isBlockedRegardlessOfStayBeingPastOrFuture() {
        Guest guest = createGuest("Guest With History " + UUID.randomUUID(), null, null);
        Booking booking = createBooking("Guest With History's Booking");
        bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(guest.getId()));

        assertThatThrownBy(() -> guestService.delete(guest.getId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("bookings on record");

        assertThat(guestRepository.existsById(guest.getId())).isTrue();
    }

    // --- booking <-> guest link -----------------------------------------------------------------

    @Test
    void assignGuest_linksGuestAndWritesAuditEntry() {
        Guest guest = createGuest("Linked Guest " + UUID.randomUUID(), null, null);
        Booking booking = createBooking("Booking To Link");

        Booking linked = bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(guest.getId()));

        assertThat(linked.getGuestId().get()).isEqualTo(guest.getId());
        assertThat(linked.getGuest()).isNotNull();
        assertThat(linked.getGuest().getId()).isEqualTo(guest.getId());
        // The booking's own frozen snapshot fields never move, regardless of the link.
        assertThat(linked.getGuestName()).isEqualTo(booking.getGuestName());

        List<AuditLogEntity> entries = entriesFor(AuditEntityType.BOOKING, booking.getId()).stream()
                .filter(e -> e.getAction() == AuditAction.BOOKING_GUEST_LINKED)
                .toList();
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getSummary()).contains(guest.getName());
    }

    @Test
    void assignGuest_null_unlinksGuest() {
        Guest guest = createGuest("Unlink Guest " + UUID.randomUUID(), null, null);
        Booking booking = createBooking("Booking To Unlink");
        bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(guest.getId()));

        Booking unlinked = bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(null));

        assertThat(unlinked.getGuestId().get()).isNull();
        assertThat(unlinked.getGuest()).isNull();
    }

    /**
     * Confirmed requirement: relinking to a different guest needs no warning and no state check -
     * nothing downstream depends on which Guest a booking points to, unlike room/inventory
     * actions. This just needs to succeed cleanly, twice in a row, with no exception in between.
     */
    @Test
    void assignGuest_relinkToADifferentGuest_needsNoConfirmationAndSucceeds() {
        Guest first = createGuest("First Guest " + UUID.randomUUID(), null, null);
        Guest second = createGuest("Second Guest " + UUID.randomUUID(), null, null);
        Booking booking = createBooking("Booking To Relink");

        bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(first.getId()));
        Booking relinked = bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId(second.getId()));

        assertThat(relinked.getGuestId().get()).isEqualTo(second.getId());

        List<AuditLogEntity> linkEntries = entriesFor(AuditEntityType.BOOKING, booking.getId()).stream()
                .filter(e -> e.getAction() == AuditAction.BOOKING_GUEST_LINKED)
                .toList();
        assertThat(linkEntries).hasSize(2);
    }

    @Test
    void assignGuest_unknownGuestId_isNotFound() {
        Booking booking = createBooking("Booking With Bad Guest");

        assertThatThrownBy(() -> bookingService.assignGuest(booking.getId(), new BookingGuestLinkInput().guestId("no-such-guest")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void assignGuest_unknownBookingId_isNotFound() {
        Guest guest = createGuest("Guest For Bad Booking " + UUID.randomUUID(), null, null);

        assertThatThrownBy(() -> bookingService.assignGuest("no-such-booking", new BookingGuestLinkInput().guestId(guest.getId())))
                .isInstanceOf(NotFoundException.class);
    }

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private String card(String name, String email, String phone, String notes) {
        Guest guest = guestService.create(new GuestCreateInput(name).email(email).phone(phone).notes(notes));
        createdGuestIds.add(guest.getId());
        return guest.getId();
    }

    /** A cancelled booking moved by a merge keeps its updatedAt: the manager report dates the cancellation by it. */
    @Test
    void merge_movesEverythingToTheCardThatStays_andLosesNothingTyped() {
        String tag = java.util.UUID.randomUUID().toString().substring(0, 8);
        String kept = card("Ann Lee", null, "0811112222", "Likes tea");
        String duplicate = card("Lee Ann", "ann-" + tag + "@example.com", "+66 99 000 1111", "Allergic to nuts");
        jdbc.update("UPDATE \"Guest\" SET vip = true, tags = ARRAY['honeymoon'] WHERE id = ?", duplicate);
        String accountId = java.util.UUID.randomUUID().toString();
        jdbc.update("INSERT INTO \"GuestAccount\" (id, email, \"passwordHash\", name, \"guestId\", \"unsubscribeToken\", \"updatedAt\")"
                + " VALUES (?, ?, 'x', 'Ann', ?, ?, now())", accountId, "ann-" + tag + "@example.com", duplicate, tag);
        String bookingId = createBooking("Lee Ann").getId();
        bookingService.assignGuest(bookingId, new BookingGuestLinkInput().guestId(duplicate));
        jdbc.update("UPDATE \"Booking\" SET \"updatedAt\" = '2030-01-02 03:04' WHERE id = ?", bookingId);
        try {
            Guest merged = guestService.merge(kept, new com.sunsetbeach.model.GuestMergeInput(duplicate));

            assertThat(merged.getEmail().get()).isEqualTo("ann-" + tag + "@example.com");
            assertThat(merged.getPhone().get()).isEqualTo("0811112222");
            assertThat(merged.getVip()).isTrue();
            assertThat(merged.getTags()).containsExactly("honeymoon");
            assertThat(merged.getNotes().get()).contains("Likes tea", "Allergic to nuts", "name Lee Ann", "phone +66 99 000 1111");
            assertThat(guestRepository.findById(duplicate)).isEmpty();
            assertThat(jdbc.queryForObject("SELECT \"guestId\" FROM \"GuestAccount\" WHERE id = ?", String.class, accountId)).isEqualTo(kept);
            assertThat(guestService.getDetail(kept).getBookings()).extracting(com.sunsetbeach.model.Booking::getId).containsExactly(bookingId);
            assertThat(jdbc.queryForObject("SELECT to_char(\"updatedAt\", 'YYYY-MM-DD HH24:MI') FROM \"Booking\" WHERE id = ?", String.class, bookingId))
                    .isEqualTo("2030-01-02 03:04");
        } finally {
            jdbc.update("DELETE FROM \"GuestAccount\" WHERE id = ?", accountId);
        }
    }

    @Test
    void merge_isRefusedWhole_whenBothHaveAnAccount_orTheNotesDoNotFit() {
        String tag = java.util.UUID.randomUUID().toString().substring(0, 8);
        String one = card("Notes One", null, null, "a".repeat(1500));
        String two = card("Notes One", null, null, "b".repeat(1500));
        assertThatThrownBy(() -> guestService.merge(one, new com.sunsetbeach.model.GuestMergeInput(two)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("2,000");
        assertThat(guestRepository.findById(two)).isPresent();
        for (String id : List.of(one, two)) {
            jdbc.update("INSERT INTO \"GuestAccount\" (id, email, \"passwordHash\", name, \"guestId\", \"unsubscribeToken\", \"updatedAt\")"
                    + " VALUES (?, ?, 'x', 'N', ?, ?, now())", "acc-" + id, tag + id + "@example.com", id, tag + id);
        }
        try {
            assertThatThrownBy(() -> guestService.merge(one, new com.sunsetbeach.model.GuestMergeInput(two)))
                    .isInstanceOf(ConflictException.class).hasMessageContaining("account");
        } finally {
            jdbc.update("DELETE FROM \"GuestAccount\" WHERE id IN (?, ?)", "acc-" + one, "acc-" + two);
        }
    }
}
