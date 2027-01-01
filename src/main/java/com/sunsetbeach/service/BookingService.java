package com.sunsetbeach.service;

import com.sunsetbeach.util.MoneyText;
import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSource;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.FolioPaymentEntity;
import com.sunsetbeach.entity.GuestEntity;
import com.sunsetbeach.entity.GuestRequestEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.PaymentEntity;
import com.sunsetbeach.entity.ShiftEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.SqlStates;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.BookingMapper;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BreakfastRate;
import com.sunsetbeach.model.BookingCreateInput;
import com.sunsetbeach.model.BookingFolio;
import com.sunsetbeach.model.BookingGuestLinkInput;
import com.sunsetbeach.model.BookingPage;
import com.sunsetbeach.model.BookingPosOrder;
import com.sunsetbeach.model.BookingPosOrderItem;
import com.sunsetbeach.model.BookingExtensionBlocker;
import com.sunsetbeach.model.BookingExtensionBlockerAction;
import com.sunsetbeach.model.BookingRearrangeInput;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.BookingScheduleSeen;
import com.sunsetbeach.model.BookingSortField;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BookingStatusInput;
import com.sunsetbeach.model.FolioPayment;
import com.sunsetbeach.model.FolioPaymentCancelInput;
import com.sunsetbeach.model.FolioPaymentInput;
import com.sunsetbeach.model.FolioPaymentKind;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationQuote;
import com.sunsetbeach.model.RelocationRateMode;
import com.sunsetbeach.model.RelocationUndoInput;
import com.sunsetbeach.model.RelocationUndoQuote;
import com.sunsetbeach.model.RepriceInput;
import com.sunsetbeach.model.RepriceQuote;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.ShiftStatus;
import com.sunsetbeach.model.SortDirection;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.StaffBookingQuoteInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.FolioPaymentRepository;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.OrderItemRepository;
import com.sunsetbeach.repository.PaymentRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.OrderRepository;
import com.sunsetbeach.repository.ShiftRepository;
import com.sunsetbeach.security.StaffPrincipal;
import jakarta.persistence.criteria.Predicate;
import org.openapitools.jackson.nullable.JsonNullable;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import com.sunsetbeach.service.BookingFolioCalculator.FolioBreakdown;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionTemplate;
import com.sunsetbeach.model.FolioPaymentMethod;
import com.sunsetbeach.model.FolioRefundInput;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);


    private final RoomRepository roomRepository;
    private final RoomUnitRepository roomUnitRepository;
    private final GuestRepository guestRepository;
    private final BookingRepository bookingRepository;
    private final BookingSegmentRepository segmentRepository;
    private final BookingWriter bookingWriter;
    private final BookingMapper bookingMapper;
    private final EmailService emailService;
    private final PaymentRepository paymentRepository;
    private final FolioPaymentRepository folioPaymentRepository;
    private final OrderItemRepository orderItemRepository;
    private final MenuItemRepository menuItemRepository;
    private final AuditLogService auditLogService;
    private final GuestLinkService guestLinkService;
    private final LedgerService ledgerService;
    private final OverstayChargeService overstayChargeService;
    private final OverstayRule overstayRule;
    private final ShiftRepository shiftRepository;
    private final BookingFolioCalculator folioCalculator;
    private final SpaBookingCancellationService spaBookingCancellation;
    private final GymReservationService gymReservations;
    private final PlatformTransactionManager transactionManager;
    private final GuestRequestService guestRequests;
    private final OrderRepository orderRepository;
    private final VatSettingsService vatSettingsService;

    public BookingService(
            RoomRepository roomRepository,
            RoomUnitRepository roomUnitRepository,
            GuestRepository guestRepository,
            BookingRepository bookingRepository,
            BookingSegmentRepository segmentRepository,
            BookingWriter bookingWriter,
            BookingMapper bookingMapper,
            EmailService emailService,
            PaymentRepository paymentRepository,
            FolioPaymentRepository folioPaymentRepository,
            OrderItemRepository orderItemRepository,
            MenuItemRepository menuItemRepository,
            AuditLogService auditLogService,
            GuestLinkService guestLinkService,
            LedgerService ledgerService,
            OverstayRule overstayRule,
            OverstayChargeService overstayChargeService,
            ShiftRepository shiftRepository,
            BookingFolioCalculator folioCalculator,
            SpaBookingCancellationService spaBookingCancellation,
            GymReservationService gymReservations,
            PlatformTransactionManager transactionManager,
            GuestRequestService guestRequests,
            OrderRepository orderRepository,
            VatSettingsService vatSettingsService,
            Clock clock) {
        this.orderRepository = orderRepository;
        this.vatSettingsService = vatSettingsService;
        this.guestRequests = guestRequests;
        this.clock = clock;
        this.transactionManager = transactionManager;
        this.gymReservations = gymReservations;
        this.folioCalculator = folioCalculator;
        this.spaBookingCancellation = spaBookingCancellation;
        this.shiftRepository = shiftRepository;
        this.overstayRule = overstayRule;
        this.overstayChargeService = overstayChargeService;
        this.roomRepository = roomRepository;
        this.roomUnitRepository = roomUnitRepository;
        this.guestRepository = guestRepository;
        this.bookingRepository = bookingRepository;
        this.segmentRepository = segmentRepository;
        this.bookingWriter = bookingWriter;
        this.bookingMapper = bookingMapper;
        this.emailService = emailService;
        this.paymentRepository = paymentRepository;
        this.folioPaymentRepository = folioPaymentRepository;
        this.orderItemRepository = orderItemRepository;
        this.menuItemRepository = menuItemRepository;
        this.auditLogService = auditLogService;
        this.guestLinkService = guestLinkService;
        this.ledgerService = ledgerService;
    }

    private final Clock clock;
    private static final DateTimeFormatter CSV_TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xxx");

    /**
     * The longest stay a new booking may have. Nobody books a hotel room for 1000 nights on
     * purpose; a typo in the year does, and it blocks the room for all of them. Longer stays are
     * booked in parts. Applies to public and staff creation, not to a SiteMinder import (the
     * guest already agreed that stay on the OTA) or to extending a stay afterwards.
     */
    static final int MAX_NEW_STAY_NIGHTS = 90;

    private List<BookingSegmentEntity> loadSegments(String bookingId) {
        return segmentRepository.findByBookingIdOrderByCheckInAsc(bookingId);
    }

    public Booking createBooking(BookingCreateInput input) {
        return createBooking(input, null);
    }

    /**
     * {@code requestKey} (nullable) is the guest's {@code Idempotency-Key}: a repeat of a request that already made a
     * booking is answered with that booking - nothing is written and no email goes out again.
     */
    public Booking createBooking(BookingCreateInput input, String requestKey) {
        String fingerprint = GuestRequestService.bookingFingerprint(input);
        Booking earlier = bookingMadeEarlier(requestKey, fingerprint);
        if (earlier != null) {
            return earlier;
        }
        LocalDate checkIn = LocalDate.parse(input.getCheckIn());
        LocalDate checkOut = LocalDate.parse(input.getCheckOut());
        if (!checkIn.isBefore(checkOut)) {
            throw ValidationException.field("checkOut", "Check-out must be after check-in.");
        }
        if (checkIn.isBefore(LocalDate.now(clock))) {
            throw ValidationException.field("checkIn", "Check-in can't be in the past.");
        }
        BookingInputRules.requireReasonableLength(checkIn, checkOut);

        RoomEntity room = roomRepository.findById(input.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        int partySize = input.getAdults() + BookingInputRules.childrenOrZero(input.getChildren());
        if (room.getCapacity() != null && partySize > room.getCapacity()) {
            throw ValidationException.field("adults", "This room sleeps at most " + room.getCapacity() + " guests (adults and children together)");
        }

        BookingEntity saved;
        try {
            saved = bookingWriter.insert(
                    room,
                    input.getGuestName(),
                    input.getGuestEmail(),
                    input.getGuestPhone(),
                    checkIn,
                    checkOut,
                    input.getAdults(),
                    BookingInputRules.childrenOrZero(input.getChildren()),
                    requestKey,
                    fingerprint);
        } catch (ConflictException | DataAccessException | TransactionSystemException e) {
            // Two copies of one request at once: the other one won, and its booking is the answer to both.
            Booking twin = bookingMadeEarlier(requestKey, fingerprint);
            if (twin != null) {
                return twin;
            }
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just booked these dates — please try again.");
            }
            throw e;
        }

        linkGuestQuietly(saved);
        emailService.sendNewBookingEmail(saved, room);
        return toPublicAnswer(saved, room);
    }

    private Booking bookingMadeEarlier(String requestKey, String fingerprint) {
        String bookingId = guestRequests.earlier(requestKey, fingerprint).map(GuestRequestEntity::getBookingId).orElse(null);
        if (bookingId == null) {
            return null;
        }
        BookingEntity booking = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        RoomEntity room = roomRepository.findById(booking.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        return toPublicAnswer(booking, room);
    }

    /** The caller of the public form is not signed in: the answer carries the booking itself, never the guest's card or what staff wrote. */
    private Booking toPublicAnswer(BookingEntity booking, RoomEntity room) {
        return bookingMapper.toDto(booking, room, null, null, loadSegments(booking.getId())).guestId(null).notes(null).paymentNote(null);
    }

    /**
     * Find-or-create the booking's Guest card by email (see {@link GuestLinkService}) - after the
     * booking has committed, never inside {@link BookingWriter}'s SERIALIZABLE transaction, where
     * reading {@code Guest} would add a new source of serialization conflicts to every booking.
     * Same "never break the operation it accompanies" rule as printing/email/audit: a booking that
     * failed to link is still a booking, and staff can link it by hand.
     */
    private GuestEntity linkGuestQuietly(BookingEntity booking) {
        try {
            GuestEntity guest = guestLinkService.linkNewBooking(booking.getId());
            booking.setGuestId(guest != null ? guest.getId() : null);
            return guest;
        } catch (RuntimeException e) {
            log.error("Failed to link booking {} to a guest card", booking.getId(), e);
            return null;
        }
    }

    /**
     * Front-desk counterpart of {@link #createBooking} for {@code POST /bookings/staff}: same
     * server-computed pricing and race-safety, but no new-booking notification email (that email
     * is for a guest-submitted inquiry, not every reservation staff makes at the counter), and,
     * if {@code roomUnitId} is given, the physical room is assigned atomically alongside the
     * booking itself - see {@link BookingWriter#insertStaff}.
     */
    public Booking createStaffBooking(StaffBookingCreateInput input) {
        return createStaffBooking(input, true);
    }

    /**
     * {@code mayBackdate}: a booking that starts before today is back-entry (a walk-in logged
     * afterwards, a missed phone booking) - real, but a manager's call, so a cashier or waiter is
     * refused. The controller passes the caller's answer; direct callers (tests, jobs) default to
     * allowed.
     */
    public Booking createStaffBooking(StaffBookingCreateInput input, boolean mayBackdate) {
        return createStaffBooking(input, mayBackdate, mayBackdate);
    }

    /**
     * {@code mayEnterPrice}: {@code agreedTotal} is a price typed by staff instead of the rate
     * plan's - the second deliberate exception to "the server computes every amount" (the first is
     * SiteMinder), and a manager's call, so a caller who may not is refused with 403 when the field
     * is present. Without the field nothing changes. The check runs before anything is written.
     */
    public Booking createStaffBooking(StaffBookingCreateInput input, boolean mayBackdate, boolean mayEnterPrice) {
        BigDecimal agreedTotal = input.getAgreedTotal() != null && input.getAgreedTotal().isPresent() && input.getAgreedTotal().get() != null
                ? MoneyText.parse("agreedTotal", input.getAgreedTotal().get())
                : null;
        if (agreedTotal != null && !mayEnterPrice) {
            throw new ForbiddenException("Only a manager can set the price of a booking by hand");
        }
        LocalDate checkIn = LocalDate.parse(input.getCheckIn());
        LocalDate checkOut = LocalDate.parse(input.getCheckOut());
        if (!checkIn.isBefore(checkOut)) {
            throw ValidationException.field("checkOut", "Check-out must be after check-in.");
        }
        requireMayBackdate(checkIn, mayBackdate, "Only a manager can create a booking that starts in the past");
        BookingInputRules.requireReasonableLength(checkIn, checkOut);
        // Tentative (NEW) or Confirmed; anything else is not a way a booking starts. Omitted = NEW, as before.
        BookingStatus startStatus = input.getStatus() != null ? input.getStatus() : BookingStatus.NEW;
        if (startStatus != BookingStatus.NEW && startStatus != BookingStatus.CONFIRMED) {
            throw ValidationException.field("status", "A new booking can only be Tentative (NEW) or Confirmed (CONFIRMED)");
        }
        String notes = input.getNotes() != null && input.getNotes().isPresent() ? BookingStatusRules.normalizeNotes(input.getNotes().get()) : null;

        RoomEntity room = roomRepository.findById(input.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        String roomUnitId = input.getRoomUnitId().isPresent() ? input.getRoomUnitId().get() : null;
        // Checked before the booking exists, so a stale picked card is a 404 with nothing created,
        // not a booking that silently fell back to find-or-create by email.
        String pickedGuestId = input.getGuestId() != null && input.getGuestId().isPresent() ? input.getGuestId().get() : null;
        if (pickedGuestId != null && !guestRepository.existsById(pickedGuestId)) {
            throw new NotFoundException("Guest not found");
        }

        // What the rate plan would have charged, for the audit entry next to the typed figure.
        // Read before the insert so it is not affected by the booking itself.
        BigDecimal calculatedTotal = agreedTotal != null ? bookingWriter.quoteStaff(room, checkIn, checkOut, null).totalPrice() : null;

        BookingEntity saved;
        try {
            saved = bookingWriter.insertStaff(
                    room,
                    input.getGuestName(),
                    input.getGuestEmail().isPresent() ? input.getGuestEmail().get() : null,
                    input.getGuestPhone().isPresent() ? input.getGuestPhone().get() : null,
                    checkIn,
                    checkOut,
                    input.getChannel(),
                    input.getPurpose() != null ? input.getPurpose() : BookingPurpose.STANDARD,
                    input.getAdults(),
                    BookingInputRules.childrenOrZero(input.getChildren()),
                    roomUnitId,
                    agreedTotal,
                    startStatus,
                    notes);
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just booked these dates — please try again.");
            }
            throw e;
        }

        GuestEntity guest = pickedGuestId != null ? linkPickedGuestQuietly(saved, pickedGuestId) : linkGuestQuietly(saved);
        RoomUnitEntity assignedUnit = findRoomUnit(saved.getRoomUnitId());
        auditLogService.record(
                AuditAction.BOOKING_CREATED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Staff booking created for " + saved.getGuestName() + " in " + room.getName() + " (" + DateText.date(checkIn) + " to " + DateText.date(checkOut) + ")"
                        + (assignedUnit != null ? "; room " + assignedUnit.getLabel() : "")
                        + "; status " + startStatus.getValue()
                        + (notes != null ? "; notes added" : "")
                        + (agreedTotal != null
                                ? "; price set manually: " + PriceFormat.asDecimalString(agreedTotal) + " (rate plan: "
                                        + PriceFormat.asDecimalString(calculatedTotal) + ")"
                                : ""));
        Booking dto = bookingMapper.toDto(saved, room, assignedUnit, guest, loadSegments(saved.getId()));
        int partySize = input.getAdults() + BookingInputRules.childrenOrZero(input.getChildren());
        dto.warning(BookingInputRules.overCapacityWarning(partySize, room.getCapacity()));
        return dto;
    }

    static final int MAX_NOTES_LENGTH = 1000;

    /** {@link #linkGuestQuietly}'s counterpart for a card staff picked in the create form - same after-commit, never-breaks-the-booking contract. */
    private GuestEntity linkPickedGuestQuietly(BookingEntity booking, String guestId) {
        try {
            GuestEntity guest = guestLinkService.linkNewBookingToGuest(booking.getId(), guestId);
            booking.setGuestId(guest.getId());
            return guest;
        } catch (RuntimeException e) {
            log.error("Failed to link booking {} to picked guest {}", booking.getId(), guestId, e);
            return null;
        }
    }

    /**
     * Prices a not-yet-created staff booking for {@code POST /bookings/staff/quote} - see
     * {@link BookingWriter#quoteStaff}. Same date and room checks as {@link #createStaffBooking},
     * so a request the create call would reject as a 400/404 is rejected the same way here.
     */
    public BookingScheduleQuote quoteStaffBooking(StaffBookingQuoteInput input) {
        LocalDate checkIn = LocalDate.parse(input.getCheckIn());
        LocalDate checkOut = LocalDate.parse(input.getCheckOut());
        if (!checkIn.isBefore(checkOut)) {
            throw ValidationException.field("checkOut", "Check-out must be after check-in.");
        }
        BookingInputRules.requireReasonableLength(checkIn, checkOut);
        RoomEntity room = roomRepository.findById(input.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        String roomUnitId = input.getRoomUnitId() != null && input.getRoomUnitId().isPresent() ? input.getRoomUnitId().get() : null;
        BookingWriter.ScheduleQuote quote = bookingWriter.quoteStaff(room, checkIn, checkOut, roomUnitId);
        return new BookingScheduleQuote(PriceFormat.asDecimalString(quote.totalPrice()), quote.nights(), quote.available(), quote.reason());
    }

    /** Longest stay {@link #quotePublicBooking} will price - bounds the work one unauthenticated request can cause. */
    static final int MAX_PUBLIC_QUOTE_NIGHTS = 90;

    /**
     * {@code GET /public/rooms/{id}/quote}: the guest-facing price preview. Same {@link
     * BookingWriter#quoteStaff} computation the staff quote and {@code POST /bookings} use, with no
     * room unit (guests never pick one), so a guest client never has to add up nightly prices
     * itself. Read-only and advisory - the create call re-prices from scratch.
     */
    public BookingScheduleQuote quotePublicBooking(String roomId, String checkInValue, String checkOutValue) {
        LocalDate checkIn = BookingInputRules.parseQuoteDate("checkIn", checkInValue);
        LocalDate checkOut = BookingInputRules.parseQuoteDate("checkOut", checkOutValue);
        if (!checkIn.isBefore(checkOut)) {
            throw ValidationException.field("checkOut", "Check-out must be after check-in.");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(checkIn, checkOut) > MAX_PUBLIC_QUOTE_NIGHTS) {
            throw ValidationException.field("checkOut", "a stay can be at most " + MAX_PUBLIC_QUOTE_NIGHTS + " nights");
        }
        RoomEntity room = roomRepository.findById(roomId).orElseThrow(() -> new NotFoundException("Room not found"));
        BookingWriter.ScheduleQuote quote = bookingWriter.quoteStaff(room, checkIn, checkOut, null);
        return new BookingScheduleQuote(PriceFormat.asDecimalString(quote.totalPrice()), quote.nights(), quote.available(), quote.reason());
    }

    @Transactional
    public Booking updateStatus(String id, BookingStatusInput input) {
        return updateStatus(id, input, false);
    }

    /** {@code roomCoveredByPayments}: {@link #recordFolioPayment} has just seen the payments cover the room, so nothing is asked for it again. */
    private Booking updateStatus(String id, BookingStatusInput input, boolean roomCoveredByPayments) {
        // Row-locked: two concurrent "mark PAID" requests must not both see the old status and
        // both post a room settlement to the ledger below.
        BookingEntity booking = bookingRepository.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Booking not found"));
        BookingStatus oldStatus = booking.getStatus();
        String oldPaymentNote = booking.getPaymentNote();
        // Omitted = left as it is: a form that did not touch the status must not send back the one
        // it was opened with, which may have become PAID meanwhile.
        BookingStatus newStatus = input.getStatus() != null ? input.getStatus() : oldStatus;
        BookingStatusRules.requireNotArrivedToCancel(booking, newStatus);
        BookingStatusRules.requireNotReinstated(booking, newStatus);
        // PAID never writes money off on its own: what is still owed has to arrive with the request
        // as a payment, recorded here in the same transaction as the status change (see settleForPaid).
        if (newStatus == BookingStatus.PAID && oldStatus != BookingStatus.PAID && !roomCoveredByPayments) {
            settleForPaid(booking, input.getPayment());
        }
        booking.setStatus(newStatus);
        // paymentNote is optional+nullable: an omitted field leaves the existing value alone
        // (matches Prisma skipping `undefined` update data), an explicit null clears it.
        boolean paymentNoteChanged = false;
        if (input.getPaymentNote().isPresent()) {
            String note = input.getPaymentNote().get();
            String trimmed = note != null ? note.trim() : null;
            if (PaymentNoteValidator.looksLikeCardNumber(trimmed)) {
                throw ValidationException.field(
                        "paymentNote",
                        "This looks like it contains a payment card number. Don't store full card numbers here - "
                                + "use a reference number or the last 4 digits instead.");
            }
            paymentNoteChanged = !Objects.equals(oldPaymentNote, trimmed);
            booking.setPaymentNote(trimmed);
        }
        // channel is optional but not nullable: omitted (null here) leaves it alone, and there is
        // no "clear" case - a booking always has a channel.
        BookingChannel oldChannel = booking.getChannel();
        if (input.getChannel() != null) {
            booking.setChannel(input.getChannel());
        }
        // purpose/adults/children: same shape as channel - omitted leaves it alone, no clear case.
        BookingPurpose oldPurpose = booking.getPurpose();
        if (input.getPurpose() != null) {
            booking.setPurpose(input.getPurpose());
        }
        int oldAdults = booking.getAdults();
        int oldChildren = booking.getChildren();
        if (input.getAdults() != null) {
            booking.setAdults(input.getAdults());
        }
        if (input.getChildren() != null) {
            booking.setChildren(input.getChildren());
        }
        // The guest as written on this booking (a typo, a changed phone); the linked card is its own record.
        String oldGuestName = booking.getGuestName();
        String oldGuestEmail = booking.getGuestEmail();
        String oldGuestPhone = booking.getGuestPhone();
        if (input.getGuestName() != null) {
            booking.setGuestName(input.getGuestName());
        }
        if (input.getGuestEmail().isPresent()) {
            booking.setGuestEmail(BookingStatusRules.trimmedOrNull(input.getGuestEmail().get()));
        }
        if (input.getGuestPhone().isPresent()) {
            booking.setGuestPhone(BookingStatusRules.trimmedOrNull(input.getGuestPhone().get()));
        }
        // Breakfast (the booking tracker deducts it from the package): omitted leaves it, null clears it.
        Integer oldBreakfastGuests = booking.getBreakfastGuests();
        Integer oldBreakfastRate = booking.getBreakfastRate();
        if (input.getBreakfastGuests().isPresent()) {
            booking.setBreakfastGuests(input.getBreakfastGuests().get());
        }
        if (input.getBreakfastRate().isPresent()) {
            BreakfastRate rate = input.getBreakfastRate().get();
            booking.setBreakfastRate(rate != null ? rate.getValue() : null);
        }
        if (input.getBreakfastGuests().isPresent() || input.getBreakfastRate().isPresent()) {
            BookingStatusRules.requireValidBreakfast(booking, input.getBreakfastGuests().isPresent());
        }
        // Notes about the stay: omitted leaves them, null or blank clears them. The audit entry says they
        // changed, never what they say (allergies are health data).
        String oldNotes = booking.getNotes();
        if (input.getNotes() != null && input.getNotes().isPresent()) {
            booking.setNotes(BookingStatusRules.normalizeNotes(input.getNotes().get()));
        }
        // The reason belongs to the current cancellation only: written on a move into CANCELLED
        // (null when none was given - SiteMinder, the expiry sweep). There is no move out
        // (requireNotReinstated). Re-sending CANCELLED to an already-cancelled booking isn't a
        // status change and leaves it alone, same as the audit entry.
        if (oldStatus != newStatus && newStatus == BookingStatus.CANCELLED) {
            booking.setCancellationReason(BookingStatusRules.cancellationReason(input, BookingStatus.CANCELLED));
        }
        // flush so @UpdateTimestamp (regenerated on every save) is on the object before mapping
        BookingEntity saved = bookingRepository.saveAndFlush(booking);

        // PAID recognises the room revenue - see LedgerService's class javadoc. Same transaction:
        // a status change the ledger missed is worse than none.
        if (oldStatus != BookingStatus.PAID && saved.getStatus() == BookingStatus.PAID) {
            ledgerService.postBookingSettlement(saved, folioPaidToRoom(saved.getId()));
        } else if (oldStatus == BookingStatus.PAID && saved.getStatus() != BookingStatus.PAID) {
            ledgerService.reverseBookingSettlement(saved);
        }

        // A guest who is not coming must not keep a therapist and a spa table: same transaction, so
        // a cancellation never commits with the treatments still booked. Paid spa is left alone and
        // comes back as the response's warning.
        SpaBookingCancellationService.Outcome spaOutcome = oldStatus != BookingStatus.CANCELLED && saved.getStatus() == BookingStatus.CANCELLED
                ? spaBookingCancellation.onBookingCancelled(saved)
                : null;
        String spaWarning = spaOutcome != null ? spaOutcome.warning() : null;
        // Same for the gym: a booking that is not coming releases its gym reservations in the same transaction.
        if (oldStatus != BookingStatus.CANCELLED && saved.getStatus() == BookingStatus.CANCELLED) {
            gymReservations.onBookingEnded(saved, "Booking cancelled");
        }

        RoomEntity room = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        boolean statusChanged = oldStatus != saved.getStatus();
        // Only on a real status change - otherwise correcting the channel or payment note on a
        // PAID booking would re-send the guest a "your payment has been received" email.
        // A confirmation answers a request made on the website, once: not a booking staff typed in, nor one going back
        // to Confirmed from Room paid.
        boolean confirmsARequest = oldStatus == BookingStatus.NEW && saved.getSource() == BookingSource.PUBLIC;
        if (statusChanged && (saved.getStatus() != BookingStatus.CONFIRMED || confirmsARequest)) {
            emailService.sendGuestStatusEmail(saved, room);
        }

        // A channel/purpose/party-size correction rides on BOOKING_STATUS_CHANGED (this endpoint's
        // own action) rather than a new AuditAction, but is always named in the summary - never an
        // unremarked update.
        boolean channelChanged = oldChannel != saved.getChannel();
        boolean purposeChanged = oldPurpose != saved.getPurpose();
        boolean guestsChanged = oldAdults != saved.getAdults() || oldChildren != saved.getChildren();
        boolean breakfastChanged = !Objects.equals(oldBreakfastGuests, saved.getBreakfastGuests())
                || !Objects.equals(oldBreakfastRate, saved.getBreakfastRate());
        boolean notesChanged = !Objects.equals(oldNotes, saved.getNotes());
        boolean nameChanged = !Objects.equals(oldGuestName, saved.getGuestName());
        boolean emailChanged = !Objects.equals(oldGuestEmail, saved.getGuestEmail());
        boolean phoneChanged = !Objects.equals(oldGuestPhone, saved.getGuestPhone());
        if (statusChanged || channelChanged || purposeChanged || guestsChanged || breakfastChanged || notesChanged
                || nameChanged || emailChanged || phoneChanged) {
            List<String> changes = new ArrayList<>();
            if (nameChanged) {
                changes.add("guest name changed from " + oldGuestName + " to " + saved.getGuestName());
            }
            if (emailChanged) {
                changes.add("guest email changed");
            }
            if (phoneChanged) {
                changes.add("guest phone changed");
            }
            if (statusChanged) {
                changes.add("status changed from " + oldStatus.getValue() + " to " + saved.getStatus().getValue());
            }
            if (channelChanged) {
                changes.add("channel changed from " + (oldChannel != null ? oldChannel.getValue() : "none") + " to " + saved.getChannel().getValue());
            }
            if (purposeChanged) {
                changes.add("purpose changed from " + oldPurpose.getValue() + " to " + saved.getPurpose().getValue());
            }
            if (guestsChanged) {
                changes.add("guests changed from " + BookingStatusRules.partySize(oldAdults, oldChildren) + " to " + BookingStatusRules.partySize(saved.getAdults(), saved.getChildren()));
            }
            if (breakfastChanged) {
                changes.add("breakfast changed from " + BookingStatusRules.breakfastText(oldBreakfastGuests, oldBreakfastRate)
                        + " to " + BookingStatusRules.breakfastText(saved.getBreakfastGuests(), saved.getBreakfastRate()));
            }
            if (notesChanged) {
                changes.add(saved.getNotes() == null ? "notes removed" : oldNotes == null ? "notes added" : "notes changed");
            }
            if (spaOutcome != null && spaOutcome.history() != null) {
                changes.add(spaOutcome.history());
            }
            String summary = String.join("; ", changes);
            String reason = statusChanged ? BookingStatusRules.cancellationReason(input, saved.getStatus()) : null;
            auditLogService.record(
                    AuditAction.BOOKING_STATUS_CHANGED,
                    AuditEntityType.BOOKING,
                    saved.getId(),
                    Character.toUpperCase(summary.charAt(0)) + summary.substring(1) + " for " + saved.getGuestName() + " in " + room.getName()
                            + (reason != null ? ". Reason: " + reason : ""));
        }
        // Content is deliberately never included in the summary - paymentNote is free text staff
        // may (against guidance) use for something sensitive; recording that it changed is
        // enough for the audit trail without duplicating that risk into a second table.
        if (paymentNoteChanged) {
            auditLogService.record(
                    AuditAction.BOOKING_PAYMENT_NOTE_CHANGED,
                    AuditEntityType.BOOKING,
                    saved.getId(),
                    "Payment note " + (saved.getPaymentNote() != null ? "updated" : "cleared") + " for " + saved.getGuestName()
                            + " in " + room.getName());
        }

        Booking dto = bookingMapper.toDto(saved, room, findRoomUnit(saved.getRoomUnitId()), findGuest(saved.getGuestId()), loadSegments(saved.getId()));
        // A party that grows above the room's capacity is accepted, as at creation - an extra bed is real.
        String capacityWarning = input.getAdults() != null || input.getChildren() != null
                ? BookingInputRules.overCapacityWarning(saved.getAdults() + saved.getChildren(), room.getCapacity())
                : null;
        dto.setWarning(spaWarning != null && capacityWarning != null ? capacityWarning + " " + spaWarning
                : spaWarning != null ? spaWarning : capacityWarning);
        return dto;
    }

    @Transactional(readOnly = true)
    public List<Booking> list(String from, String to, BookingStatus status, String guestName) {
        return toDtos(bookingRepository.findAll(buildSpecification(from, to, status, guestName, overstayRule.today())));
    }

    /**
     * {@code GET /bookings?spaDate=} - the spa booking form's guests: the same list, without the bookings the spa can
     * never serve (cancelled, checked out, no-show), and a {@code spaUnavailableReason} on one whose stay does not
     * include {@code spaDate}. {@link SpaBookingRules} decides both; nothing here repeats it.
     */
    @Transactional(readOnly = true)
    public List<Booking> listForSpa(String from, String to, BookingStatus status, String guestName, String spaDate) {
        LocalDate date = LocalDate.parse(spaDate);
        List<BookingEntity> entities = bookingRepository.findAll(buildSpecification(from, to, status, guestName, overstayRule.today()));
        List<BookingEntity> servable = entities.stream().filter(b -> !SpaBookingRules.neverServable(b)).toList();
        List<Booking> dtos = toDtos(servable);
        for (int i = 0; i < servable.size(); i++) {
            dtos.get(i).setSpaUnavailableReason(SpaBookingRules.stayProblem(servable.get(i), date));
        }
        return dtos;
    }

    /**
     * The bulk load behind every list: segments and folios for the whole set in one query each,
     * not one per row.
     */
    private List<Booking> toDtos(List<BookingEntity> bookings) {
        if (bookings.isEmpty()) {
            return List.of();
        }
        Map<String, List<BookingSegmentEntity>> segmentsByBookingId =
                segmentRepository.findByBookingIdIn(bookings.stream().map(BookingEntity::getId).toList()).stream()
                        .collect(Collectors.groupingBy(BookingSegmentEntity::getBookingId));
        Map<String, FolioBreakdown> folios = folioCalculator.breakdowns(bookings);
        return bookings.stream()
                .map(b -> bookingMapper.toDto(
                        b,
                        b.getRoom(),
                        b.getRoomUnit(),
                        b.getGuest(),
                        segmentsByBookingId.getOrDefault(b.getId(), List.of()),
                        folios.get(b.getId())))
                .toList();
    }

    /**
     * {@code GET /bookings/search} - the admin Bookings list. The same filters as {@link #list}
     * (including the {@link OverstayRule} widening), plus free text over the guest's own contact
     * fields, the SiteMinder reference and the booking id, sorted and paged in the database so a
     * long history never travels to the screen whole. A tie on the sort column falls back to
     * {@code id}, or a booking could appear on two pages (or none) while paging.
     */
    @Transactional(readOnly = true)
    public BookingPage search(
            String q, String from, String to, BookingStatus status, BookingSortField sort, SortDirection direction, Integer page, Integer pageSize) {
        int pageNumber = page != null ? page : 0;
        int size = pageSize != null ? pageSize : 50;
        HotelDay.requirePageInReach(pageNumber, size);
        BookingSortField sortField = sort != null ? sort : BookingSortField.CHECK_IN;
        Sort.Direction dir = direction == SortDirection.ASC ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort.Order primary = new Sort.Order(dir, BookingListSpecs.sortProperty(sortField));
        if (sortField == BookingSortField.GUEST_NAME || sortField == BookingSortField.ROOM) {
            primary = primary.ignoreCase();
        }
        Sort order = Sort.by(primary, Sort.Order.asc("id"));
        LocalDate today = overstayRule.today();
        Specification<BookingEntity> spec = buildSpecification(from, to, status, null, today).and(BookingListSpecs.textSearch(q));
        if (sort == null && direction == null) {
            // No sort asked for: guests in the room now, then the arrivals to come, then the past (see nearestArrivalsFirst).
            spec = spec.and(BookingListSpecs.nearestArrivalsFirst(today));
            order = Sort.unsorted(); // a pageable sort would replace the specification's own ordering
        }
        Page<BookingEntity> result = bookingRepository.findAll(spec, PageRequest.of(pageNumber, size, order));
        List<Booking> items = toDtos(result.getContent());
        return new BookingPage(items, pageNumber, size, (int) result.getTotalElements());
    }

    /** The guest still in the room this booking would be checked into today, as check-in itself asks it; else null. */
    private com.sunsetbeach.model.TodayBoardRoomOccupant roomOccupant(BookingEntity booking, List<BookingSegmentEntity> segments) {
        LocalDate today = overstayRule.today();
        boolean awaitingCheckIn = booking.getStatus() != BookingStatus.CANCELLED
                && (booking.getOccupancyStatus() == OccupancyStatus.EXPECTED || booking.getOccupancyStatus() == OccupancyStatus.NO_SHOW)
                && !today.isBefore(booking.getCheckIn());
        String unitId = awaitingCheckIn ? OverstayRule.unitOn(booking, segments, today, clock) : null;
        if (unitId == null) {
            return null;
        }
        return overstayRule.otherGuestIn(unitId, booking.getId())
                .map(g -> new com.sunsetbeach.model.TodayBoardRoomOccupant(g.booking().getId(), g.booking().getGuestName(), g.overdueDays())
                        .awaitingRoom(g.awaitingRoom()))
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public Booking getById(String id) {
        BookingEntity booking = bookingRepository.findById(id).orElseThrow(() -> new NotFoundException("Booking not found"));
        RoomEntity room = roomRepository.findById(booking.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        List<BookingSegmentEntity> segments = loadSegments(id);
        Booking dto = bookingMapper.toDto(booking, room, findRoomUnit(booking.getRoomUnitId()), findGuest(booking.getGuestId()), segments);
        // Only here, not in lists: it answers "can this guest be checked in now", asked on a booking's own screen.
        dto.setRoomOccupant(roomOccupant(booking, segments));
        if (booking.getOccupancyStatus() == OccupancyStatus.CHECKED_IN) {
            OverstayRule.roomStillHeld(overstayRule.inHouseByRoomUnit(), id)
                    .ifPresent(held -> dto.setRoomStillHeld(BookingMapper.roomStillHeld(
                            held, roomUnitRepository.findById(held.roomUnitId()).map(RoomUnitEntity::getLabel).orElse(""))));
        }
        // Not stored: read fresh each time, so the warning stays until staff have dealt with the
        // paid spa appointment and goes away by itself afterwards.
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            dto.setWarning(spaBookingCancellation.paidLeftBehind(id));
        }
        return dto;
    }

    /** A guest's full stay history for {@code GET /guests/{id}} - see {@link GuestService#getDetail}. Same bulk-load shape as {@link #list}. */
    @Transactional(readOnly = true)
    public List<Booking> listByGuestId(String guestId) {
        return toDtos(bookingRepository.findByGuestIdOrderByCreatedAtDesc(guestId));
    }

    /**
     * Links ({@code guestId} non-null) or clears ({@code guestId} null) the {@link GuestEntity}
     * for a booking - see {@code PUT /bookings/{id}/guest} in openapi.yaml for why this needs no
     * SERIALIZABLE transaction and no state check on relink, unlike {@link #assignRoomUnit}: a
     * guest link contends for nothing, so an ordinary transaction is enough. Never touches
     * {@code guestName}/{@code guestEmail}/{@code guestPhone} - those stay frozen regardless.
     */
    @Transactional
    public Booking assignGuest(String bookingId, BookingGuestLinkInput input) {
        if (!input.getGuestId().isPresent()) {
            throw ValidationException.field("guestId", "The guest card must be given (send null to unlink it)");
        }
        String guestId = input.getGuestId().get();
        // Locked: the save writes the whole row, so a stale copy would undo a concurrent status change.
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        GuestEntity guest = guestId != null ? guestRepository.findById(guestId).orElseThrow(() -> new NotFoundException("Guest not found")) : null;

        booking.setGuestId(guestId);
        BookingEntity saved = bookingRepository.saveAndFlush(booking);

        RoomEntity room = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        auditLogService.record(
                AuditAction.BOOKING_GUEST_LINKED,
                AuditEntityType.BOOKING,
                saved.getId(),
                guest != null
                        ? "Linked guest " + guest.getName() + " to booking for " + saved.getGuestName() + " in " + room.getName()
                        : "Unlinked guest from booking for " + saved.getGuestName() + " in " + room.getName());
        return bookingMapper.toDto(saved, room, findRoomUnit(saved.getRoomUnitId()), guest, loadSegments(saved.getId()));
    }

    /**
     * Assigns ({@code roomUnitId} non-null) or clears ({@code roomUnitId} null) the physical
     * room for a booking. Mirrors {@link #createBooking}'s race-safety story: the actual
     * validation and write happen inside {@link BookingWriter#assignRoomUnit}, which runs
     * SERIALIZABLE so two concurrent assignments of the same unit can't both succeed; a
     * serialization failure here is translated to the same "try again" conflict as booking
     * creation.
     */
    public Booking assignRoomUnit(String bookingId, RoomUnitAssignmentInput input) {
        String roomUnitId = BookingInputRules.requireRoomUnitIdPresent(input.getRoomUnitId());
        BookingEntity before = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        requireStayNotEnded(before);
        String oldRoomUnitId = before.getRoomUnitId();
        PaidSnapshot paid = paidSnapshot(before);
        String livedIn = roomTheGuestIsIn(bookingId);

        BookingWriter.SegmentRoomUnitResult result;
        try {
            result = roomUnitId == null
                    ? bookingWriter.unassignRoomUnit(bookingId)
                    : bookingWriter.assignRoomUnit(bookingId, roomUnitId);
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just assigned this room — please try again.");
            }
            throw e;
        }
        if (result.movedFromToday() != null) {
            return movedFromToday(result, paid);
        }

        BookingEntity saved = result.booking();
        RoomEntity room = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity oldUnit = findRoomUnit(oldRoomUnitId);
        RoomUnitEntity newUnit = findRoomUnit(saved.getRoomUnitId());
        RoomUnitEntity markedDirty = markVacatedRoomDirty(saved, livedIn, LocalDate.now(clock));
        auditLogService.record(
                AuditAction.BOOKING_ROOM_ASSIGNED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Room " + (oldUnit != null ? oldUnit.getLabel() : "unassigned") + " → "
                        + (newUnit != null ? newUnit.getLabel() : "unassigned") + " for " + saved.getGuestName() + " (" + room.getName()
                        + ")" + RoomMoveNotes.earlierNightsNote(result) + RoomMoveNotes.markedDirtyNote(markedDirty));
        return bookingMapper.toDto(saved, room, newUnit, findGuest(saved.getGuestId()), loadSegments(saved.getId()));
    }

    /**
     * Assigns ({@code roomUnitId} non-null) or clears ({@code roomUnitId} null) the physical room
     * for one named segment - the segment-scoped sibling of {@link #assignRoomUnit}, for a
     * booking that has been split by a relocation (see {@link BookingWriter}'s class javadoc for
     * why both shapes coexist). Same race-safety story: the actual validation and write happen in
     * {@link BookingWriter#reassignSegmentRoomUnit}/{@link BookingWriter#unassignSegmentRoomUnit}.
     */
    public Booking assignSegmentRoomUnit(String bookingId, String segmentId, RoomUnitAssignmentInput input) {
        String roomUnitId = BookingInputRules.requireRoomUnitIdPresent(input.getRoomUnitId());
        BookingSegmentEntity before = segmentRepository.findById(segmentId).orElseThrow(() -> new NotFoundException("Segment not found"));
        requireStayNotEnded(bookingId);
        String oldRoomUnitId = before.getRoomUnitId();
        PaidSnapshot paid = paidSnapshot(bookingId);
        String livedIn = roomTheGuestIsIn(bookingId);

        BookingWriter.SegmentRoomUnitResult result;
        try {
            result = roomUnitId == null
                    ? bookingWriter.unassignSegmentRoomUnit(bookingId, segmentId)
                    : bookingWriter.reassignSegmentRoomUnit(bookingId, segmentId, roomUnitId);
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just assigned this room — please try again.");
            }
            throw e;
        }
        if (result.movedFromToday() != null) {
            return movedFromToday(result, paid);
        }

        BookingEntity saved = result.booking();
        RoomEntity segmentRoom = roomRepository.findById(result.segment().getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomEntity bookingRoom = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity oldUnit = findRoomUnit(oldRoomUnitId);
        RoomUnitEntity newUnit = result.unit();
        RoomUnitEntity markedDirty = markVacatedRoomDirty(saved, livedIn, LocalDate.now(clock));
        auditLogService.record(
                AuditAction.BOOKING_SEGMENT_ROOM_CHANGED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Room " + (oldUnit != null ? oldUnit.getLabel() : "unassigned") + " → "
                        + (newUnit != null ? newUnit.getLabel() : "unassigned") + " for one segment of " + saved.getGuestName() + "'s stay ("
                        + segmentRoom.getName() + ", " + DateText.date(result.segment().getCheckIn()) + " to " + DateText.date(result.segment().getCheckOut()) + ")"
                        + RoomMoveNotes.earlierNightsNote(result) + RoomMoveNotes.markedDirtyNote(markedDirty));
        return bookingMapper.toDto(saved, bookingRoom, findRoomUnit(saved.getRoomUnitId()), findGuest(saved.getGuestId()), loadSegments(saved.getId()));
    }

    /**
     * The Room unit field of a guest in the house with nights behind them, which {@link BookingWriter} made a relocation
     * from today: recorded exactly as one ({@link #recordRelocation}), and the screen told where the earlier nights are.
     */
    private Booking movedFromToday(BookingWriter.SegmentRoomUnitResult result, PaidSnapshot paid) {
        Booking dto = recordRelocation(result.movedFromToday(), paid, result.stayedInUnitId(), LocalDate.now(clock));
        return dto.roomMoveNote(movedFromTodayNote(result.stayedInUnitId()));
    }

    /**
     * Swaps this segment's physical room with another segment's, atomically - the write path
     * behind {@code POST /bookings/{id}/segments/{segmentId}/swap-room-unit}. The actual
     * validation and write happen in {@link BookingWriter#swapSegmentRoomUnits}, which runs
     * SERIALIZABLE against a world where neither move has happened yet (see that method's
     * javadoc). Writes one audit entry under <em>each</em> booking's own id, naming the other
     * guest, so each booking's own history shows the move - unlike every other write in this
     * class, this one genuinely changes two bookings, not one. Returns only the dragged booking's
     * own updated DTO, matching this API's single-booking-nesting convention; the other booking's
     * own change must be fetched separately (see the endpoint's own description).
     */
    public Booking swapSegmentRoomUnit(String bookingId, String segmentId, SwapSegmentRoomUnitInput input) {
        // Both sides of the swap: either one's stay being over leaves its room as it was.
        requireStayNotEnded(bookingId);
        segmentRepository.findById(input.getWithSegmentId()).ifPresent(other -> requireStayNotEnded(other.getBookingId()));
        String livedIn = roomTheGuestIsIn(bookingId);
        String otherLivedIn = segmentRepository.findById(input.getWithSegmentId())
                .map(other -> roomTheGuestIsIn(other.getBookingId()))
                .orElse(null);
        BookingWriter.SwapResult result;
        try {
            result = bookingWriter.swapSegmentRoomUnits(bookingId, segmentId, input.getWithSegmentId());
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just changed one of these rooms — please try again.");
            }
            throw e;
        }

        BookingEntity saved = result.booking();
        BookingEntity otherSaved = result.otherBooking();
        RoomUnitEntity newUnit = findRoomUnit(result.segment().getRoomUnitId());
        RoomUnitEntity otherNewUnit = findRoomUnit(result.otherSegment().getRoomUnitId());
        Set<String> swapped = Set.of(saved.getId(), otherSaved.getId());
        RoomUnitEntity markedDirty = markVacatedRoomDirty(saved, livedIn, LocalDate.now(clock), swapped);
        RoomUnitEntity otherMarkedDirty = markVacatedRoomDirty(otherSaved, otherLivedIn, LocalDate.now(clock), swapped);
        String stayed = nightsNote(result.stayedInUnitId(), result.takenAlong(), newUnit);
        String otherStayed = nightsNote(result.otherStayedInUnitId(), result.otherTakenAlong(), otherNewUnit);
        auditLogService.record(
                AuditAction.BOOKING_ROOMS_SWAPPED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Swapped rooms with " + otherSaved.getGuestName() + " in " + result.room().getName() + ": now "
                        + (newUnit != null ? newUnit.getLabel() : "unassigned") + stayed + RoomMoveNotes.markedDirtyNote(markedDirty));
        auditLogService.record(
                AuditAction.BOOKING_ROOMS_SWAPPED,
                AuditEntityType.BOOKING,
                otherSaved.getId(),
                "Swapped rooms with " + saved.getGuestName() + " in " + result.room().getName() + ": now "
                        + (otherNewUnit != null ? otherNewUnit.getLabel() : "unassigned") + otherStayed + RoomMoveNotes.markedDirtyNote(otherMarkedDirty));

        Booking dto = bookingMapper.toDto(
                saved, result.room(), findRoomUnit(saved.getRoomUnitId()), findGuest(saved.getGuestId()), loadSegments(saved.getId()));
        List<String> moved = new ArrayList<>();
        if (result.stayedInUnitId() != null) {
            moved.add(movedFromTodayNote(result.stayedInUnitId()));
        }
        if (result.otherStayedInUnitId() != null) {
            moved.add(otherSaved.getGuestName() + ": " + movedFromTodayNote(result.otherStayedInUnitId()));
        }
        return moved.isEmpty() ? dto : dto.roomMoveNote(String.join(". ", moved));
    }

    /** What the screen says when a room change was made from today. */
    private String movedFromTodayNote(String stayedInUnitId) {
        RoomUnitEntity stayedIn = findRoomUnit(stayedInUnitId);
        return "Moved from today; earlier nights stay in Room " + (stayedIn != null ? stayedIn.getLabel() : "?");
    }

    /** For the history of a change of room: where the nights already slept are recorded now. Empty when none were concerned. */
    private String nightsNote(String stayedInUnitId, BookingSegmentEntity takenAlong, RoomUnitEntity newUnit) {
        if (stayedInUnitId != null) {
            RoomUnitEntity stayedIn = findRoomUnit(stayedInUnitId);
            return "; moved from today, earlier nights stay in room " + (stayedIn != null ? stayedIn.getLabel() : "?");
        }
        return takenAlong == null ? "" : RoomMoveNotes.takenAlongNote(takenAlong, newUnit);
    }

    /**
     * Changes a booking's dates and/or physical room in one operation - the write path behind
     * {@code PATCH /bookings/{id}/schedule}. Mirrors {@link #createBooking}'s race-safety story:
     * the actual validation/write happens in {@link BookingWriter#updateSchedule}, which runs
     * SERIALIZABLE and excludes this booking's own current reservation from every conflict
     * check; a serialization failure here is translated to the same "try again" conflict as
     * booking creation.
     */
    public Booking updateSchedule(String bookingId, BookingScheduleInput input) {
        return updateSchedule(bookingId, input, false);
    }

    /**
     * {@link #updateSchedule(String, BookingScheduleInput)} for a guest leaving early
     * ({@code earlyDeparture}): a booking split across several rooms may drop the trailing rooms
     * entirely - see {@link BookingWriter#updateSchedule(String, LocalDate, LocalDate, String, boolean)}.
     * Used only by {@link BookingOccupancyService#checkOut}; the {@code PATCH} endpoint never sets it.
     */
    public Booking updateSchedule(String bookingId, BookingScheduleInput input, boolean earlyDeparture) {
        return updateSchedule(bookingId, input, earlyDeparture, true);
    }

    /** @param mayBackdate whether the caller may relocate from a past date - it words the refusal of an extension */
    public Booking updateSchedule(String bookingId, BookingScheduleInput input, boolean earlyDeparture, boolean mayBackdate) {
        BookingWriter.ScheduleSeen seen = scheduleSeen(input);
        if (seen != null && bookingWriter.alreadyAsAsked(
                bookingId, LocalDate.parse(input.getCheckIn()), LocalDate.parse(input.getCheckOut()),
                BookingInputRules.requireRoomUnitIdPresent(input.getRoomUnitId()), seen)) {
            return getById(bookingId); // a repeat of a request whose answer was lost: done already, nothing to record
        }
        return applySchedule(bookingId, input, earlyDeparture, mayBackdate,
                (checkIn, checkOut, roomUnitId) ->
                        bookingWriter.updateSchedule(bookingId, checkIn, checkOut, roomUnitId, earlyDeparture, mayBackdate, seen));
    }

    /**
     * {@code POST /bookings/{id}/schedule/rearrange}: the bookings in the way of an extension are moved or left without a
     * room and the stay extended, in one transaction ({@link BookingWriter#rearrangeAndExtend}); each of them gets its
     * own history entry.
     */
    public Booking rearrangeAndExtend(String bookingId, BookingRearrangeInput input, boolean mayBackdate) {
        List<BookingWriter.PlannedStep> steps = input.getSteps().stream()
                .map(s -> new BookingWriter.PlannedStep(
                        s.getSegmentId(), s.getRoomUnitId().isPresent() ? s.getRoomUnitId().get() : null))
                .toList();
        BookingWriter.RearrangeResult[] done = new BookingWriter.RearrangeResult[1];
        Booking dto = applySchedule(bookingId,
                new BookingScheduleInput(input.getCheckIn(), input.getCheckOut()).roomUnitId(input.getRoomUnitId()), false,
                mayBackdate,
                (checkIn, checkOut, roomUnitId) -> {
                    done[0] = bookingWriter.rearrangeAndExtend(bookingId, checkIn, checkOut, roomUnitId, steps, mayBackdate);
                    return done[0].schedule();
                });
        for (BookingWriter.Blocker moved : done[0].moved()) {
            auditLogService.record(
                    AuditAction.BOOKING_ROOM_ASSIGNED,
                    AuditEntityType.BOOKING,
                    moved.bookingId(),
                    "Room " + (moved.moveTo() != null ? "changed to " + moved.moveTo().getLabel() : "unassigned") + " to extend "
                            + dto.getGuestName() + "'s stay (was " + done[0].fromRoomLabel() + ", for " + moved.guestName() + ")");
        }
        return dto;
    }

    /** {@code BookingScheduleInput.expected}, or null when the caller says nothing about what it saw. */
    private static BookingWriter.ScheduleSeen scheduleSeen(BookingScheduleInput input) {
        BookingScheduleSeen seen = input.getExpected();
        return seen == null
                ? null
                : new BookingWriter.ScheduleSeen(
                        LocalDate.parse(seen.getCheckIn()), LocalDate.parse(seen.getCheckOut()), seen.getRoomUnitId().orElse(null));
    }

    private interface ScheduleWrite {
        BookingWriter.ScheduleResult apply(LocalDate checkIn, LocalDate checkOut, String roomUnitId);
    }

    private Booking applySchedule(
            String bookingId, BookingScheduleInput input, boolean earlyDeparture, boolean mayBackdate, ScheduleWrite write) {
        LocalDate checkIn = LocalDate.parse(input.getCheckIn());
        LocalDate checkOut = LocalDate.parse(input.getCheckOut());
        if (!checkIn.isBefore(checkOut)) {
            throw ValidationException.field("checkOut", "Check-out must be after check-in.");
        }
        String roomUnitId = BookingInputRules.requireRoomUnitIdPresent(input.getRoomUnitId());

        BookingEntity before = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        requireStayNotEnded(before);
        requireMayMoveArrival(before, checkIn, mayBackdate);
        LocalDate oldCheckIn = before.getCheckIn();
        LocalDate oldCheckOut = before.getCheckOut();
        String oldRoomUnitId = before.getRoomUnitId();
        // An early departure is settled again by the check-out itself, once it is known whether the unused nights are charged
        // (settleAgainAfterEarlyDeparture); every other schedule change reprices the stay here.
        PaidSnapshot paid = earlyDeparture ? null : paidSnapshot(before);
        String livedIn = roomTheGuestIsIn(bookingId);

        BookingWriter.ScheduleResult result;
        try {
            result = write.apply(checkIn, checkOut, roomUnitId);
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just changed this booking's schedule — please try again.");
            }
            throw e;
        }

        // A stay extended over nights already charged as overstay turns them into ordinary nights of the booking (priced
        // by the extension): the overstay charge for those dates is voided here, so nothing is counted twice.
        overstayChargeService.reconcile(bookingId);
        BookingEntity saved = earlyDeparture ? result.booking() : reopenPaidIfPriceChanged(result.booking(), paid, "the stay was changed");

        RoomEntity room = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity newUnit = findRoomUnit(saved.getRoomUnitId());

        StringBuilder summary = new StringBuilder("Schedule changed for ")
                .append(saved.getGuestName())
                .append(" in ")
                .append(room.getName())
                .append(": dates ")
                .append(DateText.date(oldCheckIn))
                .append(" – ")
                .append(DateText.date(oldCheckOut))
                .append(" → ")
                .append(DateText.date(checkIn))
                .append(" – ")
                .append(DateText.date(checkOut));
        if (!Objects.equals(oldRoomUnitId, saved.getRoomUnitId())) {
            RoomUnitEntity oldUnit = findRoomUnit(oldRoomUnitId);
            summary.append("; room ")
                    .append(oldUnit != null ? oldUnit.getLabel() : "unassigned")
                    .append(" → ")
                    .append(newUnit != null ? newUnit.getLabel() : "unassigned");
        }
        if (result.stayedInUnitId() != null) {
            RoomUnitEntity stayedIn = findRoomUnit(result.stayedInUnitId());
            summary.append("; room ").append(result.movedTo().getLabel()).append(" from today, earlier nights stay in room ")
                    .append(stayedIn != null ? stayedIn.getLabel() : "?").append(result.recordedNote());
        } else if (result.takenAlong() != null) {
            summary.append(RoomMoveNotes.takenAlongNote(result.takenAlong(), result.unit()));
        }
        // Gym sessions that now fall outside the stay go (one in progress is switched off by the automation).
        int gymCancelled = gymReservations.onStayChanged(saved);
        if (gymCancelled > 0) {
            summary.append("; ").append(gymCancelled).append(" gym reservation(s) outside the new stay cancelled");
        }
        // The same for spa appointments (BOOKED, not yet over) that now lie outside the stay.
        int spaCancelled = spaBookingCancellation.onStayChanged(saved);
        if (spaCancelled > 0) {
            summary.append("; ").append(spaCancelled).append(" spa appointment(s) outside the new stay cancelled");
        }
        summary.append(RoomMoveNotes.markedDirtyNote(markVacatedRoomDirty(saved, livedIn, LocalDate.now(clock))));
        auditLogService.record(AuditAction.BOOKING_SCHEDULE_CHANGED, AuditEntityType.BOOKING, saved.getId(), summary.toString());

        Booking dto = bookingMapper.toDto(saved, room, newUnit, findGuest(saved.getGuestId()), loadSegments(saved.getId()));
        return result.stayedInUnitId() == null ? dto : dto.roomMoveNote(movedFromTodayNote(result.stayedInUnitId()));
    }

    /**
     * Non-mutating preview for {@code POST /bookings/{id}/schedule/quote} - see
     * {@link BookingWriter#quoteSchedule}. No serialization-failure handling needed here: this
     * read never writes, so there is nothing for Postgres to report a conflict on.
     */
    @Transactional(readOnly = true)
    public BookingScheduleQuote quoteSchedule(String bookingId, BookingScheduleInput input) {
        return quoteSchedule(bookingId, input, true);
    }

    @Transactional(readOnly = true)
    public BookingScheduleQuote quoteSchedule(String bookingId, BookingScheduleInput input, boolean mayBackdate) {
        LocalDate checkIn = LocalDate.parse(input.getCheckIn());
        LocalDate checkOut = LocalDate.parse(input.getCheckOut());
        if (!checkIn.isBefore(checkOut)) {
            throw ValidationException.field("checkOut", "Check-out must be after check-in.");
        }
        String roomUnitId = BookingInputRules.requireRoomUnitIdPresent(input.getRoomUnitId());
        BookingWriter.ScheduleSeen seen = scheduleSeen(input);
        if (seen != null && !bookingWriter.alreadyAsAsked(bookingId, checkIn, checkOut, roomUnitId, seen)) {
            Optional<String> changed = bookingWriter.changedSince(bookingId, checkIn, checkOut, seen);
            if (changed.isPresent()) {
                return new BookingScheduleQuote("0.00", 0, false, changed.get()).blockers(List.of()).changedMeanwhile(true);
            }
        }
        requireMayMoveArrival(
                bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found")), checkIn, mayBackdate);

        BookingWriter.ScheduleQuote quote = bookingWriter.quoteSchedule(bookingId, checkIn, checkOut, roomUnitId, false, mayBackdate);
        BookingScheduleQuote dto = new BookingScheduleQuote(PriceFormat.asDecimalString(quote.totalPrice()), quote.nights(), quote.available(), quote.reason());
        dto.blockers(quote.blockers().stream()
                .map(b -> new BookingExtensionBlocker(b.bookingId(), b.segmentId(), b.guestName(),
                        BookingExtensionBlockerAction.fromValue(b.action().name()), b.text())
                        .roomUnitId(b.moveTo() != null ? b.moveTo().getId() : null))
                .toList());
        if (quote.canRearrange()) {
            dto.canRearrange(true);
        }
        if (quote.wayOn() == BookingWriter.ExtensionWayOn.RELOCATE) {
            dto.relocateFirst(true);
        } else if (quote.wayOn() == BookingWriter.ExtensionWayOn.ROOM_UNIT) {
            dto.roomUnitFirst(true);
        }
        String ended = stayEndedReason(bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found")));
        if (ended != null) {
            return new BookingScheduleQuote(dto.getTotalPrice(), dto.getNights(), false, ended).blockers(List.of());
        }
        applyPaidImpact(bookingId, quote.totalPrice(), dto::reopensPaid, dto::paidWarning);
        return dto;
    }

    /**
     * Moves a guest to a different room (possibly a different room *type*) - the write path
     * behind {@code POST /bookings/{id}/relocate}. Mirrors {@link #createBooking}'s race-safety
     * story: the actual validation/write happens in {@link BookingWriter#relocate}, which runs
     * SERIALIZABLE. This overload is for callers that are not a staff request (full authority);
     * the controller passes what the signed-in role may do.
     */
    public Booking relocate(String bookingId, RelocationInput input) {
        return relocate(bookingId, input, true, true);
    }

    /**
     * @param mayKeepRate  keeping the original rate across room types (free upgrade) - MANAGER+
     * @param mayBackdate  an {@code effectiveDate} before today - MANAGER+
     */
    public Booking relocate(String bookingId, RelocationInput input, boolean mayKeepRate, boolean mayBackdate) {
        requireStayNotEnded(bookingId);
        LocalDate effectiveDate = LocalDate.parse(input.getEffectiveDate());
        requireMayRelocateFrom(effectiveDate, mayBackdate);
        String newRoomUnitId = input.getRoomUnitId().isPresent() ? input.getRoomUnitId().get() : null;
        BookingEntity target = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        if (target.getOccupancyStatus() == OccupancyStatus.CHECKED_IN && !effectiveDate.isAfter(LocalDate.now(clock)) && newRoomUnitId == null) {
            // Moving a guest who is in the house to "no room assigned" loses where they sleep (a cashier once did exactly that).
            throw ValidationException.field("roomUnitId", "A checked-in guest needs a room");
        }
        PaidSnapshot paid = paidSnapshot(target);
        String livedIn = roomTheGuestIsIn(bookingId);

        BookingWriter.RelocationResult result;
        try {
            result = bookingWriter.relocate(bookingId, effectiveDate, input.getRoomId(), newRoomUnitId, input.getRateMode(), mayKeepRate);
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just booked these dates — please try again.");
            }
            throw e;
        }
        return recordRelocation(result, paid, livedIn, effectiveDate);
    }

    /** Everything that follows a relocation's own write: a reopened payment, the room left behind, the history entry. */
    private Booking recordRelocation(BookingWriter.RelocationResult result, PaidSnapshot paid, String livedIn, LocalDate effectiveDate) {
        BookingEntity saved = reopenPaidIfPriceChanged(result.booking(), paid, "the guest was moved to another room");
        RoomEntity newRoom = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity markedDirty = markVacatedRoomDirty(saved, livedIn, effectiveDate);
        String rate = result.rateMode() == null ? ""
                : "; " + (result.rateMode() == RelocationRateMode.KEEP_RATE ? "original rate kept" : "new rate applied") + ", total "
                        + PriceFormat.baht(result.oldTotal()) + " → " + PriceFormat.baht(result.newTotal());
        auditLogService.record(
                AuditAction.BOOKING_RELOCATED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Relocated " + saved.getGuestName() + " from " + result.oldRoom().getName()
                        + (result.oldUnitLabel() != null ? " (" + result.oldUnitLabel() + ")" : "") + " to " + result.newRoom().getName()
                        + (result.newUnit() != null ? " (" + result.newUnit().getLabel() + ")" : "") + ", effective " + DateText.date(effectiveDate)
                        + (Boolean.TRUE.equals(result.wholeSegment()) ? " (from the first night of the stay segment)" : "") + rate
                        + result.recordedNote() + RoomMoveNotes.markedDirtyNote(markedDirty));
        return bookingMapper.toDto(
                saved, newRoom, findRoomUnit(saved.getRoomUnitId()), findGuest(saved.getGuestId()), loadSegments(saved.getId()));
    }

    // --- A price change on a booking marked PAID -----------------------------------------------

    /** What a {@code PAID} booking had covered before a price-changing write: see {@link #reopenPaidIfPriceChanged}. */
    record PaidSnapshot(BigDecimal roomOwed, BigDecimal settledOutside) {}

    /**
     * Taken before a staff write that can change the stay's price. Null unless the booking is {@code PAID} and the caller is
     * a staff member (a SiteMinder date change has no person to record a payment under - its price is the OTA's total).
     */
    PaidSnapshot paidSnapshot(String bookingId) {
        return paidSnapshot(bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found")));
    }

    /**
     * The same after an early check-out ({@link BookingOccupancyService#checkOut}): the nights not charged leave the price of a
     * {@code PAID} room, and the books have to follow. With the unused nights charged the room costs what it did (price plus
     * fee), and nothing happens.
     */
    void settleAgainAfterEarlyDeparture(String bookingId, PaidSnapshot before) {
        settleAgain(bookingId, before, "the guest left early");
    }

    void settleAgain(String bookingId, PaidSnapshot before, String why) {
        reopenPaidIfPriceChanged(bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found")), before, why);
    }

    private PaidSnapshot paidSnapshot(BookingEntity booking) {
        if (booking.getStatus() != BookingStatus.PAID || !isStaffCaller()) {
            return null;
        }
        FolioBreakdown folio = folioCalculator.breakdown(booking).asIfTheGuestComes();
        return new PaidSnapshot(folio.roomOwed(), folio.settledOutside().max(BigDecimal.ZERO));
    }

    private static boolean isStaffCaller() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof StaffPrincipal;
    }

    /**
     * Owner's decision: a change of price on a {@code PAID} booking reopens it. {@code PAID} says "the room, as it was priced,
     * was paid" - and {@code settledOutside} (derived from {@code PAID} alone) would otherwise swallow any growth of the price
     * as "collected outside", leaving a Settled folio the guest has not paid. So, in one transaction: what a legacy hand-set
     * {@code PAID} had covered outside is first recorded as an {@code OTHER} folio payment (with its ledger posting), so it is
     * not charged a second time; the booking goes back to {@code CONFIRMED}, the room settlement is mirrored in the ledger, and
     * the folio shows the difference as owed. When the room is still covered by payments afterwards (the price fell) it is
     * settled again at the new price and stays {@code PAID}, with the difference as credit. A payment of the difference sets
     * {@code PAID} again by itself ({@link #recordFolioPayment}). No guest email: it is a correction of a figure, not news.
     * Runs after the writer's own SERIALIZABLE transaction has committed the new price.
     */
    private BookingEntity reopenPaidIfPriceChanged(BookingEntity written, PaidSnapshot before, String why) {
        if (before == null) {
            return paidIfPaymentsNowCoverTheRoom(written, why);
        }
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            BookingEntity booking = bookingRepository.findByIdForUpdate(written.getId()).orElseThrow(() -> new NotFoundException("Booking not found"));
            if (booking.getStatus() != BookingStatus.PAID) {
                return;
            }
            FolioBreakdown now = folioCalculator.breakdown(booking).asIfTheGuestComes();
            if (now.roomOwed().compareTo(before.roomOwed()) == 0) {
                return;
            }
            if (before.settledOutside().signum() > 0) {
                insertFolioPayment(booking, new FolioPaymentInput(FolioPaymentMethod.OTHER, PriceFormat.asDecimalString(before.settledOutside())),
                        before.settledOutside());
            }
            BookingEntity reopened = reopenRoom(booking);
            FolioBreakdown after = folioCalculator.breakdown(reopened).asIfTheGuestComes();
            String outcome;
            if (after.roomCoveredByPayments()) {
                reopened.setStatus(BookingStatus.PAID);
                reopened = bookingRepository.saveAndFlush(reopened);
                ledgerService.postBookingSettlement(reopened, after.paidToRoom());
                outcome = "the room stays paid and was settled again at the new price"
                        + (after.creditBalance().signum() > 0 ? "; the guest has a credit of " + PriceFormat.baht(after.creditBalance()) : "");
            } else {
                outcome = "Room paid reopened (the booking is Confirmed again); the guest owes " + PriceFormat.baht(after.balanceDue());
            }
            auditLogService.record(
                    AuditAction.BOOKING_STATUS_CHANGED,
                    AuditEntityType.BOOKING,
                    reopened.getId(),
                    "Price changed after payment for " + reopened.getGuestName() + " (" + why + "): room " + PriceFormat.baht(before.roomOwed())
                            + " → " + PriceFormat.baht(now.roomOwed()) + "; " + outcome
                            + (before.settledOutside().signum() > 0
                                    ? "; " + PriceFormat.baht(before.settledOutside()) + " settled outside before the price change, recorded as a payment by method OTHER"
                                    : ""));
        });
        return bookingRepository.findById(written.getId()).orElse(written);
    }

    /**
     * The other direction: the room was not paid in full, and its price has now fallen to what the payments already cover.
     * {@code PAID} follows the balance ({@link #recordFolioPayment} sets it on the payment that covers the room), and here
     * there is no further payment to set it - the booking stayed Confirmed with nothing owed and its room revenue never
     * reached the books. No guest email, as for a reopening: a figure was corrected, no money came in. Not for a change with
     * no staff member behind it (SiteMinder).
     */
    /** {@code PAID} back to {@code CONFIRMED} with the room settlement mirrored in the ledger. */
    private BookingEntity reopenRoom(BookingEntity booking) {
        booking.setStatus(BookingStatus.CONFIRMED);
        BookingEntity reopened = bookingRepository.saveAndFlush(booking);
        ledgerService.reverseBookingSettlement(reopened);
        return reopened;
    }

    private BookingEntity paidIfPaymentsNowCoverTheRoom(BookingEntity written, String why) {
        if (!isStaffCaller()) {
            return written;
        }
        if (written.getStatus() == BookingStatus.PAID) {
            return settledWhileThePriceChanged(written, why);
        }
        if (!(written.getStatus() == BookingStatus.NEW || written.getStatus() == BookingStatus.CONFIRMED)) {
            return written;
        }
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            BookingEntity booking = bookingRepository.findByIdForUpdate(written.getId()).orElseThrow(() -> new NotFoundException("Booking not found"));
            BookingStatus was = booking.getStatus();
            FolioBreakdown folio = folioCalculator.breakdown(booking);
            if (!(was == BookingStatus.NEW || was == BookingStatus.CONFIRMED) || !folio.roomCoveredByPayments()) {
                return;
            }
            booking.setStatus(BookingStatus.PAID);
            BookingEntity paid = bookingRepository.saveAndFlush(booking);
            ledgerService.postBookingSettlement(paid, folio.paidToRoom());
            auditLogService.record(
                    AuditAction.BOOKING_STATUS_CHANGED,
                    AuditEntityType.BOOKING,
                    paid.getId(),
                    "Room paid for " + paid.getGuestName() + " (" + why + "): the payments already taken cover the room at its new price of "
                            + PriceFormat.baht(folio.roomOwed())
                            + (folio.creditBalance().signum() > 0 ? "; the guest has a credit of " + PriceFormat.baht(folio.creditBalance()) : ""));
        });
        return bookingRepository.findById(written.getId()).orElse(written);
    }

    /**
     * Not {@code PAID} when the price change began, {@code PAID} now: a payment came in between and settled the room at the
     * price it still had. The books say which price that was, and a different one is reopened like any paid room's -
     * otherwise the growth would read as settled outside, which nobody did.
     */
    private BookingEntity settledWhileThePriceChanged(BookingEntity written, String why) {
        BigDecimal settled = ledgerService.settledRoom(written.getId());
        if (settled.signum() == 0 || settled.compareTo(written.roomAmount()) == 0) {
            return written;
        }
        return reopenPaidIfPriceChanged(written, new PaidSnapshot(settled, BigDecimal.ZERO), why);
    }

    /**
     * Fills a quote's {@code reopensPaid}/{@code paidWarning} for a booking marked {@code PAID} whose total would become {@code
     * newBookingTotal} - by the rule {@link #reopenPaidIfPriceChanged} then applies: the room stays paid while the money that
     * is there for it covers the new price, a credit from an earlier, higher price included.
     */
    private void applyPaidImpact(String bookingId, BigDecimal newBookingTotal,
            java.util.function.Consumer<Boolean> reopens, java.util.function.Consumer<String> warning) {
        BookingEntity booking = bookingRepository.findById(bookingId).orElse(null);
        if (booking == null || booking.getStatus() != BookingStatus.PAID || newBookingTotal.compareTo(booking.getTotalPrice()) == 0) {
            return;
        }
        FolioBreakdown folio = folioCalculator.breakdown(booking).asIfTheGuestComes();
        BigDecimal missing = newBookingTotal.add(booking.getEarlyDepartureFee()).subtract(folio.availableForTheRoom());
        if (missing.signum() > 0) {
            reopens.accept(true);
            warning.accept("Room paid will be reopened: the guest will owe " + PriceFormat.baht(missing) + ".");
            return;
        }
        reopens.accept(false);
        BigDecimal credit = folio.creditAtStayPrice(newBookingTotal);
        String left = credit.signum() > 0 ? PriceFormat.baht(credit) : null;
        if (newBookingTotal.compareTo(booking.getTotalPrice()) > 0) {
            warning.accept("The room stays paid: the guest's credit covers the difference" + (left != null ? ", and " + left + " of it is left." : "."));
        } else {
            warning.accept("The room stays paid; the price is lower" + (left != null ? ", so the guest will have a credit of " + left + "." : "."));
        }
    }

    /**
     * Back-entry: an arrival date before today is a manager's call, whether a booking is created with it or its dates are
     * changed to it.
     */
    private void requireMayBackdate(LocalDate arrival, boolean mayBackdate, String refusal) {
        if (!mayBackdate && arrival.isBefore(LocalDate.now(clock))) {
            throw new ForbiddenException(refusal);
        }
    }

    /**
     * {@link #requireMayBackdate} for a change of dates: asked only when the arrival changes, so a stay already under way
     * is extended or shortened as before. Nights a guest in the house has stayed are nobody's to take off, a manager's
     * included, so that change is left to the writer's own 409.
     */
    private void requireMayMoveArrival(BookingEntity booking, LocalDate arrival, boolean mayBackdate) {
        if (!arrival.equals(booking.getCheckIn()) && !bookingWriter.removesStayedNights(booking, arrival)) {
            requireMayBackdate(arrival, mayBackdate, "Only a manager can move the arrival to a date in the past");
        }
    }

    /** A move that starts before today is a back-dated change of where the guest slept: MANAGER+. */
    private void requireMayRelocateFrom(LocalDate effectiveDate, boolean mayBackdate) {
        if (!mayBackdate && effectiveDate.isBefore(LocalDate.now(clock))) {
            throw new ForbiddenException("Only a manager can move a guest from a date in the past");
        }
    }

    /**
     * The room a guest in the house has just left needs cleaning from that moment, not at their
     * eventual check-out (which only marks the room of the last night - re-marking the earlier one
     * then would dirty a room housekeeping had long since cleaned). Asked by every write that can
     * change the room of the part of the stay they are in today: a relocation and its undo, the room
     * unit of the booking or of a segment, a schedule change, a swap - a corrected wrong assignment
     * included, since a wrong "dirty" is cheaper to put right than a slept-in room sold as clean.
     * {@code livedIn} is where they were before the write ({@link #roomTheGuestIsIn}); nothing is
     * marked if they are still there (a change to a later part of the stay, a move planned for a
     * later day, one whose new room is not picked yet), for a guest who is not {@code CHECKED_IN},
     * or while somebody who should have left that room is still in it ({@link
     * OverstayRule#stillHeldByAnother}). A room that is already dirty is not touched again. Returns
     * the room marked now, else null.
     */
    private RoomUnitEntity markVacatedRoomDirty(BookingEntity booking, String livedIn, LocalDate effectiveDate) {
        return markVacatedRoomDirty(booking, livedIn, effectiveDate, Set.of(booking.getId()));
    }

    /** {@link #markVacatedRoomDirty(BookingEntity, String, LocalDate)} where {@code movers} change rooms together (a swap). */
    private RoomUnitEntity markVacatedRoomDirty(BookingEntity booking, String livedIn, LocalDate effectiveDate, Set<String> movers) {
        if (livedIn == null || booking.getOccupancyStatus() != OccupancyStatus.CHECKED_IN || effectiveDate.isAfter(LocalDate.now(clock))) {
            return null;
        }
        if (livedIn.equals(roomTheGuestIsIn(booking.getId()))) {
            return null;
        }
        // Moved out of a room an earlier guest never left (two in one room, resolved by moving this one): still theirs.
        if (OverstayRule.stillHeldByAnother(overstayRule.inHouseByRoomUnit(), livedIn, movers)) {
            return null;
        }
        RoomUnitEntity left = roomUnitRepository.findById(livedIn).orElse(null);
        if (left == null || left.getHousekeepingStatus() == HousekeepingStatus.DIRTY) {
            return null;
        }
        left.setHousekeepingStatus(HousekeepingStatus.DIRTY);
        return roomUnitRepository.saveAndFlush(left);
    }

    /** Where a checked-in guest is today ({@link OverstayRule#unitOn}); null for anybody else. */
    private String roomTheGuestIsIn(String bookingId) {
        BookingEntity booking = bookingRepository.findById(bookingId).orElse(null);
        return booking == null || booking.getOccupancyStatus() != OccupancyStatus.CHECKED_IN
                ? null
                : OverstayRule.unitOn(booking, loadSegments(bookingId), LocalDate.now(clock), clock);
    }

    /**
     * Non-mutating preview for {@code POST /bookings/{id}/relocate/quote} - see
     * {@link BookingWriter#quoteRelocation}. Same role rules as the apply call for a past date;
     * {@code KEEP_RATE} is reported ({@code mayKeepRate}) rather than refused, so a cashier still
     * sees both prices.
     */
    @Transactional(readOnly = true)
    public RelocationQuote quoteRelocation(String bookingId, RelocationInput input) {
        return quoteRelocation(bookingId, input, true, true);
    }

    @Transactional(readOnly = true)
    public RelocationQuote quoteRelocation(String bookingId, RelocationInput input, boolean mayKeepRate, boolean mayBackdate) {
        LocalDate effectiveDate = LocalDate.parse(input.getEffectiveDate());
        requireMayRelocateFrom(effectiveDate, mayBackdate);
        String newRoomUnitId = input.getRoomUnitId().isPresent() ? input.getRoomUnitId().get() : null;

        BookingWriter.RelocationQuoteResult q =
                bookingWriter.quoteRelocation(bookingId, effectiveDate, input.getRoomId(), newRoomUnitId, input.getRateMode(), mayKeepRate);
        RelocationQuote dto = new RelocationQuote(
                PriceFormat.asDecimalString(q.totalPrice()),
                q.nights(),
                q.available(),
                q.reason(),
                PriceFormat.asDecimalString(q.currentTotal()),
                q.sameType(),
                q.wholeSegment(),
                q.rateMode(),
                q.mayKeepRate(),
                PriceFormat.asDecimalString(q.keepTotal()),
                PriceFormat.asDecimalString(q.keepTotal().subtract(q.currentTotal())));
        if (q.newTotal() != null) {
            dto.newRateTotalPrice(PriceFormat.asDecimalString(q.newTotal()));
            dto.newRatePriceDifference(PriceFormat.asDecimalString(q.newTotal().subtract(q.currentTotal())));
        }
        String ended = stayEndedReason(bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found")));
        if (ended != null) {
            return dto.available(false).reason(ended);
        }
        applyPaidImpact(bookingId, q.totalPrice(), dto::reopensPaid, dto::paidWarning);
        return dto;
    }

    /**
     * Reverses a relocation, merging two segments back into one - the write path behind
     * {@code POST /bookings/{id}/undo-relocation}. Same race-safety story as {@link #relocate}:
     * the earlier room may no longer be free for the range it is about to re-absorb.
     */
    public Booking undoRelocation(String bookingId, RelocationUndoInput input) {
        return undoRelocation(bookingId, input, true);
    }

    /** @param mayBackdate undoing a move from a date in the past takes back what a manager did or the guest lived in - MANAGER+ */
    public Booking undoRelocation(String bookingId, RelocationUndoInput input, boolean mayBackdate) {
        requireStayNotEnded(bookingId);
        LocalDate splitDate = LocalDate.parse(input.getSplitDate());
        if (!mayBackdate && splitDate.isBefore(LocalDate.now(clock))) {
            throw new ForbiddenException("Only a manager can undo a move from a date in the past");
        }
        PaidSnapshot paid = paidSnapshot(bookingId);
        String livedIn = roomTheGuestIsIn(bookingId);

        BookingWriter.RelocationResult result;
        try {
            result = bookingWriter.undoRelocation(bookingId, splitDate);
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just booked these dates — please try again.");
            }
            throw e;
        }

        BookingEntity saved = reopenPaidIfPriceChanged(result.booking(), paid, "the move to another room was undone");
        RoomEntity currentRoom = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity markedDirty = markVacatedRoomDirty(saved, livedIn, LocalDate.now(clock));
        auditLogService.record(
                AuditAction.BOOKING_RELOCATION_UNDONE,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Undid relocation for " + saved.getGuestName() + " — discarded move to " + result.oldRoom().getName()
                        + (result.oldUnitLabel() != null ? " (" + result.oldUnitLabel() + ")" : "") + ", back to " + result.newRoom().getName()
                        + (result.newUnit() != null ? " (" + result.newUnit().getLabel() + ")" : "") + " from " + DateText.date(splitDate)
                        + RoomMoveNotes.markedDirtyNote(markedDirty));
        return bookingMapper.toDto(saved, currentRoom, result.newUnit(), findGuest(saved.getGuestId()), loadSegments(saved.getId()));
    }

    /** What {@link #undoRelocation} would make the whole stay cost - for its confirm dialog. */
    @Transactional(readOnly = true)
    public RelocationUndoQuote quoteUndoRelocation(String bookingId, RelocationUndoInput input) {
        BookingEntity booking = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        requireStayNotEnded(booking);
        BigDecimal newTotal = bookingWriter.totalAfterUndo(bookingId, LocalDate.parse(input.getSplitDate()));
        RelocationUndoQuote dto =
                new RelocationUndoQuote(PriceFormat.asDecimalString(booking.getTotalPrice()), PriceFormat.asDecimalString(newTotal));
        applyPaidImpact(bookingId, newTotal, dto::reopensPaid, dto::paidWarning);
        return dto;
    }

    /**
     * The one explicit, deliberate way to move an already-agreed price forward - the write path
     * behind {@code POST /bookings/{id}/reprice}. See {@link BookingWriter}'s class javadoc
     * ("Nightly price snapshots") for why every other schedule-touching write preserves an
     * already-agreed night's price instead of recomputing it.
     */
    public Booking reprice(String bookingId, RepriceInput input) {
        requireStayNotEnded(bookingId);
        PaidSnapshot paid = paidSnapshot(bookingId);
        BookingWriter.RepriceResult result;
        try {
            result = bookingWriter.reprice(bookingId, input.getSegmentId());
        } catch (DataAccessException | TransactionSystemException e) {
            if (isSerializationFailure(e)) {
                throw new ConflictException("Someone just changed this booking — please try again.");
            }
            throw e;
        }

        BookingEntity saved = reopenPaidIfPriceChanged(result.booking(), paid, "the nights were repriced");
        RoomEntity room = roomRepository.findById(saved.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity unit = findRoomUnit(saved.getRoomUnitId());
        auditLogService.record(
                AuditAction.BOOKING_REPRICED,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Repriced " + result.nightsRepriced() + " night(s) for " + saved.getGuestName() + ": " + PriceFormat.baht(result.oldSegmentTotal())
                        + " → " + PriceFormat.baht(result.newSegmentTotal()));
        return bookingMapper.toDto(saved, room, unit, findGuest(saved.getGuestId()), loadSegments(saved.getId()));
    }

    /**
     * Non-mutating preview for {@code POST /bookings/{id}/reprice/quote} - see
     * {@link BookingWriter#quoteReprice}. No serialization-failure handling needed here: this
     * read never writes, so there is nothing for Postgres to report a conflict on.
     */
    @Transactional(readOnly = true)
    public RepriceQuote quoteReprice(String bookingId, RepriceInput input) {
        requireStayNotEnded(bookingId);
        BookingWriter.RepriceResult result = bookingWriter.quoteReprice(bookingId, input.getSegmentId());
        RepriceQuote dto = new RepriceQuote(
                PriceFormat.asDecimalString(result.oldSegmentTotal()),
                PriceFormat.asDecimalString(result.newSegmentTotal()),
                result.nightsRepriced());
        BigDecimal newBookingTotal = result.booking().getTotalPrice().subtract(result.oldSegmentTotal()).add(result.newSegmentTotal());
        applyPaidImpact(bookingId, newBookingTotal, dto::reopensPaid, dto::paidWarning);
        return dto;
    }

    /**
     * {@code roomUnitId} must be present in the request body (a string or explicit {@code null})
     * for {@code RoomUnitAssignmentInput}/{@code BookingScheduleInput} - deliberately checked
     * here rather than via a generated {@code @NotNull}, because
     * {@code org.openapitools:jackson-databind-nullable}'s {@code @UnwrapByDefault} Jakarta
     * {@code ValueExtractor} for {@code JsonNullable} would make {@code @NotNull} validate the
     * *unwrapped* value instead, incorrectly rejecting the exact {@code null} this field exists
     * to accept (see both schemas' descriptions in openapi.yaml).
     */
    /**
     * A guest who has checked out has no stay left to change: moving the dates, relocating or
     * repricing would add charges to a folio the desk has already closed. 409, with the booking
     * untouched. (A checkout that shortens the stay changes the dates itself while the guest is
     * still {@code CHECKED_IN}, before the checkout completes.)
     */
    private void requireStayNotEnded(String bookingId) {
        requireStayNotEnded(bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found")));
    }

    private static void requireStayNotEnded(BookingEntity booking) {
        String ended = stayEndedReason(booking);
        if (ended != null) {
            throw new ConflictException(ended);
        }
    }

    /** Why the dates, room and price of this booking can't be changed any more; null while they can. The quotes answer it as their "no". */
    private static String stayEndedReason(BookingEntity booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return "This booking is cancelled - its dates, room and price can't be changed.";
        }
        return booking.getOccupancyStatus() == OccupancyStatus.CHECKED_OUT
                ? "This guest has already checked out - the stay and its price can't be changed any more."
                : null;
    }

    private RoomUnitEntity findRoomUnit(String roomUnitId) {
        return roomUnitId != null ? roomUnitRepository.findById(roomUnitId).orElse(null) : null;
    }

    private GuestEntity findGuest(String guestId) {
        return guestId != null ? guestRepository.findById(guestId).orElse(null) : null;
    }

    /**
     * Everything this booking has been charged - room, early-departure fee, POS room charges.
     * See {@link #computeFolioBreakdown} for the one place the folio is computed.
     */
    @Transactional(readOnly = true)
    public BigDecimal computeFolio(String bookingId) {
        return computeFolioBreakdown(bookingId).folioTotal();
    }

    /** {@link #computeFolioBreakdown}, rendered for {@code GET /bookings/{id}/folio}. */
    @Transactional
    public BookingFolio getFolio(String bookingId) {
        // Tonight's night accrues when the day begins; a page opened before the sweep got to it still shows it.
        overstayChargeService.reconcile(bookingId);
        FolioBreakdown b = computeFolioBreakdown(bookingId);
        BigDecimal vatRate = vatSettingsService.currentRate();
        return new BookingFolio(
                PriceFormat.asDecimalString(b.stayPrice()),
                PriceFormat.asDecimalString(b.earlyDepartureFee()),
                PriceFormat.asDecimalString(b.roomChargesGross()),
                PriceFormat.asDecimalString(b.roomChargesOutstanding()),
                PriceFormat.asDecimalString(b.folioTotal()),
                PriceFormat.asDecimalString(b.paid()),
                PriceFormat.asDecimalString(b.settledOutside()),
                PriceFormat.asDecimalString(b.balanceDue()),
                PriceFormat.asDecimalString(b.creditBalance()),
                b.overstayNightsOwed(),
                b.overstayNightsOwed() > 0 && b.overstayIncludesTonight(),
                PriceFormat.asDecimalString(b.overstayOwed()),
                b.roomChargeCount(),
                PriceFormat.asDecimalString(b.roomOwed()),
                PriceFormat.asDecimalString(vatRate),
                PriceFormat.asDecimalString(RevenueClassification.vatInside(b.folioTotal(), vatRate)))
                .amountToMarkPaid(PriceFormat.asDecimalString(b.asUnsettled().balanceDue()));
    }

    /**
     * What's actually left to collect right now - {@link FolioBreakdown#balanceDue}. The one
     * number check-out, the today board, the property map and the booking page all show as
     * "owed", so a partial payment or a status change can never leave two screens disagreeing.
     */
    @Transactional(readOnly = true)
    public BigDecimal computeOutstandingBalance(String bookingId) {
        return computeFolioBreakdown(bookingId).balanceDue();
    }

    /**
     * {@link #computeOutstandingBalance} as it would be if the stay were priced at {@code
     * stayPrice} instead - the check-out preview's "nights stayed only" choice. Same breakdown, one
     * input swapped, so the dialog never does folio arithmetic of its own.
     */
    @Transactional(readOnly = true)
    public BigDecimal computeOutstandingBalanceWithStayPrice(String bookingId, BigDecimal stayPrice) {
        FolioBreakdown b = computeFolioBreakdown(bookingId);
        return b.withStayPrice(stayPrice).balanceDue();
    }

    /**
     * The one place a booking's folio is computed is {@link BookingFolioCalculator} - see its
     * javadoc for what is charged, what is collected and what {@code settledOutside} means.
     */
    private FolioBreakdown computeFolioBreakdown(String bookingId) {
        BookingEntity booking = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        return folioCalculator.breakdown(booking);
    }

    /**
     * Folio payments that went to the room, for {@link LedgerService#postBookingSettlement}: that
     * part of the room was already debited to Cash when it was collected, so the settlement takes
     * it from Guest Ledger instead of counting the cash twice.
     */
    BigDecimal folioPaidToRoom(String bookingId) {
        return computeFolioBreakdown(bookingId).paidToRoom();
    }

    /**
     * Records money collected against a booking's folio - the room, its early-departure fee and
     * POS room charges alike, up to {@link FolioBreakdown#balanceDue}. Rejects an amount above
     * that - a fat-finger guard, not a restriction on partial payment.
     *
     * <p>Linked to the recorder's open cash shift, if any, so the cash counts in that shift's
     * expected cash ({@code ShiftService}). When this payment leaves the room fully covered on a
     * {@code NEW}/{@code CONFIRMED} booking, the booking becomes {@code PAID} here, through
     * {@link #updateStatus} (same ledger settlement, guest email and audit entry as a hand-set
     * {@code PAID}) - the balance is the authority, {@code PAID} follows it. The booking row is
     * locked first, so two payments at once can't both pass the overpay check or both flip
     * {@code PAID}.
     */
    @Transactional
    public FolioPayment recordFolioPayment(String bookingId, FolioPaymentInput input) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        overstayChargeService.reconcile(bookingId); // the overpay check below must see every night owed
        BigDecimal amount = BookingInputRules.parseFolioAmount(input);
        BigDecimal outstanding = computeFolioBreakdown(bookingId).balanceDue();
        if (amount.compareTo(outstanding) > 0) {
            throw new ConflictException(
                    "This would overpay the folio - " + PriceFormat.baht(outstanding) + " is currently outstanding.");
        }

        FolioPaymentEntity saved = insertFolioPayment(booking, input, amount);

        markPaidOnceCovered(booking);

        return toFolioPaymentDto(saved, false);
    }

    /**
     * Writes one folio payment row, its ledger posting and its audit entry. Callers have already
     * locked the booking and decided the amount is acceptable ({@link #recordFolioPayment}: not
     * above the balance; {@link #settleForPaid}: exactly what is owed) - this is only the write, so
     * the two can't drift on who recorded it, which cash shift it counts in, or what the books say.
     */
    /**
     * The staff member's open cash shift, for money they take or give back. Cash needs one, as in the POS (owner's decision,
     * 27 December 2026): cash outside a shift is in nobody's count, so a missing sum was never noticed.
     */
    private String drawerShiftId(String userId, FolioPaymentMethod method) {
        Optional<ShiftEntity> shift = shiftRepository.findByOpenerAndStatusForPayment(userId, ShiftStatus.OPEN);
        if (shift.isEmpty() && method == FolioPaymentMethod.CASH) {
            throw new ConflictException("You don't have an open cash shift. Open a shift first, so that this cash is counted in it.");
        }
        return shift.map(ShiftEntity::getId).orElse(null);
    }

    /**
     * Takes back a payment (or a refund) that was recorded by mistake: a row with the opposite amount, never a change of the
     * row itself. No money moved, so it is taken back from the shift it was counted in while that shift is still open, and
     * from no shift once it is closed - that drawer was counted without the money and the difference explained in its note.
     * The booking row's lock serialises two presses; the unique index on {@code cancelsPaymentId} is what decides.
     */
    @Transactional
    public FolioPayment cancelFolioPayment(String bookingId, String paymentId, FolioPaymentCancelInput input) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        FolioPaymentEntity wrong = folioPaymentRepository.findById(paymentId)
                .filter(p -> p.getBookingId().equals(bookingId))
                .orElseThrow(() -> new NotFoundException("Payment not found"));
        if (wrong.getKind() == FolioPaymentKind.CANCELLATION) {
            throw new ConflictException("This is a cancellation itself and can't be cancelled. Record the payment again instead.");
        }
        if (folioPaymentRepository.existsByCancelsPaymentId(paymentId)) {
            throw new ConflictException("This entry has already been cancelled.");
        }
        overstayChargeService.reconcile(bookingId);
        FolioBreakdown before = folioCalculator.breakdown(booking).asIfTheGuestComes();
        if (before.paid().subtract(wrong.getAmount()).signum() < 0) {
            throw new ConflictException("Money from this payment has already been refunded. Cancel the refund first, then this payment.");
        }

        FolioPaymentEntity cancellation = new FolioPaymentEntity();
        cancellation.setBookingId(bookingId);
        cancellation.setKind(FolioPaymentKind.CANCELLATION);
        cancellation.setCancelsPaymentId(paymentId);
        cancellation.setReason(input.getReason());
        cancellation.setMethod(wrong.getMethod());
        cancellation.setAmount(wrong.getAmount().negate());
        cancellation.setRecordedByUserId(currentStaff().id());
        if (wrong.getShiftId() != null) {
            shiftRepository.findByIdForPayment(wrong.getShiftId())
                    .filter(shift -> shift.getStatus() == ShiftStatus.OPEN)
                    .ifPresent(shift -> cancellation.setShiftId(shift.getId()));
        }
        FolioPaymentEntity saved = folioPaymentRepository.saveAndFlush(cancellation);
        ledgerService.reverseFolioPayment(wrong, saved, booking.getGuestName());

        String outcome = reopenIfTheRoomLostMoney(booking, before);
        auditLogService.record(
                AuditAction.BOOKING_FOLIO_PAYMENT_CANCELLED,
                AuditEntityType.BOOKING,
                bookingId,
                "Cancelled the " + (wrong.getAmount().signum() < 0 ? "refund" : "payment") + " of " + PriceFormat.baht(wrong.getAmount().abs())
                        + " (" + wrong.getMethod().getValue() + ", " + DateText.date(TimestampFormat.inHotelZone(wrong.getCreatedAt(), clock).toLocalDate()) + ") on "
                        + booking.getGuestName() + "'s folio: " + input.getReason() + outcome);
        markPaidOnceCovered(booking);
        return toFolioPaymentDto(saved, false);
    }

    /**
     * A {@code PAID} room whose money was taken back or refunded is not paid any more: {@code settledOutside} is derived from
     * {@code PAID} alone and would read the hole as "collected outside". Reopened as after a price change - what a legacy
     * hand-set {@code PAID} had covered outside is recorded first, or it would become the guest's debt.
     *
     * @return the words for the history, empty when nothing changed
     */
    private String reopenIfTheRoomLostMoney(BookingEntity booking, FolioBreakdown before) {
        FolioBreakdown after = folioCalculator.breakdown(booking).asIfTheGuestComes();
        if (booking.getStatus() != BookingStatus.PAID || after.paidToRoom().compareTo(before.paidToRoom()) >= 0) {
            return "";
        }
        BigDecimal outside = before.settledOutside().max(BigDecimal.ZERO);
        if (outside.signum() > 0) {
            insertFolioPayment(booking, new FolioPaymentInput(FolioPaymentMethod.OTHER, PriceFormat.asDecimalString(outside)), outside);
        }
        reopenRoom(booking);
        return "; Room paid reopened (the booking is Confirmed again)";
    }

    /**
     * Records money given back to the guest: at most the credit, so it never makes a debt. The room of a {@code PAID} no-show
     * is part of the credit (nothing is owed for it), which is why a refund can reopen {@code PAID} too. {@code expectedCredit} is what the administrator saw - the same refund sent twice finds another credit and stops.
     */
    @Transactional
    public FolioPayment refundFolio(String bookingId, FolioRefundInput input) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        overstayChargeService.reconcile(bookingId);
        BigDecimal amount = BookingInputRules.parseFolioAmount(input.getAmount());
        BigDecimal expected = MoneyText.parse("expectedCredit", input.getExpectedCredit());
        FolioBreakdown folio = folioCalculator.breakdown(booking);
        BigDecimal credit = folio.creditBalance();
        if (credit.compareTo(expected) != 0) {
            throw new ConflictException("The amount to refund has changed: it was " + PriceFormat.baht(expected) + ", now it is "
                    + PriceFormat.baht(credit) + ". Nothing was refunded - reload the page and check the payments.");
        }
        if (amount.compareTo(credit) > 0) {
            throw new ConflictException("Only " + PriceFormat.baht(credit) + " was collected beyond what is charged, so no more than that can be refunded.");
        }
        StaffPrincipal actor = currentStaff();
        FolioPaymentEntity refund = new FolioPaymentEntity();
        refund.setBookingId(bookingId);
        refund.setKind(FolioPaymentKind.REFUND);
        refund.setReason(input.getReason());
        refund.setMethod(input.getMethod());
        refund.setAmount(amount.negate());
        refund.setRecordedByUserId(actor.id());
        refund.setShiftId(drawerShiftId(actor.id(), input.getMethod()));
        FolioPaymentEntity saved = folioPaymentRepository.saveAndFlush(refund);
        ledgerService.postFolioRefund(saved, booking.getGuestName());
        String outcome = reopenIfTheRoomLostMoney(booking, folio.asIfTheGuestComes());
        auditLogService.record(
                AuditAction.BOOKING_FOLIO_REFUNDED,
                AuditEntityType.BOOKING,
                bookingId,
                "Refunded " + PriceFormat.baht(amount) + " (" + input.getMethod().getValue() + ") to " + booking.getGuestName() + ": "
                        + input.getReason() + outcome);
        return toFolioPaymentDto(saved, false);
    }

    private static StaffPrincipal currentStaff() {
        return (StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    /** {@code PAID} follows the money: set as soon as the folio payments cover the room. */
    private void markPaidOnceCovered(BookingEntity booking) {
        if ((booking.getStatus() == BookingStatus.NEW || booking.getStatus() == BookingStatus.CONFIRMED)
                && computeFolioBreakdown(booking.getId()).roomCoveredByPayments()) {
            // Covered by payments is all PAID says; an overstay or a later bar bill still owed must not refuse this payment.
            updateStatus(booking.getId(), new BookingStatusInput().status(BookingStatus.PAID), true);
        }
    }

    private FolioPaymentEntity insertFolioPayment(BookingEntity booking, FolioPaymentInput input, BigDecimal amount) {
        StaffPrincipal actor = (StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        FolioPaymentEntity entity = new FolioPaymentEntity();
        entity.setBookingId(booking.getId());
        entity.setMethod(input.getMethod());
        entity.setAmount(amount);
        entity.setRecordedByUserId(actor.id());
        entity.setShiftId(drawerShiftId(actor.id(), input.getMethod()));
        FolioPaymentEntity saved = folioPaymentRepository.saveAndFlush(entity);

        ledgerService.postFolioPayment(saved, booking.getGuestName());
        auditLogService.record(
                AuditAction.BOOKING_FOLIO_PAYMENT_RECORDED,
                AuditEntityType.BOOKING,
                booking.getId(),
                "Recorded " + PriceFormat.baht(amount) + " (" + input.getMethod().getValue() + ") against "
                        + booking.getGuestName() + "'s folio");
        return saved;
    }

    /**
     * The gate in front of a change into {@code PAID}. What is owed is the folio as if the booking
     * were not yet settled ({@link FolioBreakdown#asUnsettled}) - a {@code CANCELLED} booking being
     * reinstated owes its room again, and nothing has been "settled outside" yet. When that is
     * above zero the request must carry a payment of exactly that amount, which is recorded here;
     * a missing or different one is a 409 and nothing is written. When nothing is owed a payment is
     * optional, and one that would overpay is refused like any other.
     */
    private void settleForPaid(BookingEntity booking, FolioPaymentInput payment) {
        FolioBreakdown folio = folioCalculator.breakdown(booking).asUnsettled();
        // A no-show, or a stay whose dates went by with nobody arriving, owes nothing for its room - so "paid" would need no
        // money, post the whole room as cash, and settle the stay for free if the guest turns up after all.
        if (folio.roomOwed().signum() == 0 && booking.roomAmount().signum() > 0) {
            throw new ConflictException("This guest has not arrived, so nothing is owed for the room and it can't be marked paid."
                    + " If they come after all, check them in first.");
        }
        BigDecimal owed = folio.balanceDue();
        if (payment == null) {
            if (owed.signum() > 0) {
                throw new ConflictException(PriceFormat.baht(owed)
                        + " is still owed on this booking. Record a payment for that amount to mark it paid.");
            }
            return;
        }
        BigDecimal amount = BookingInputRules.parseFolioAmount(payment);
        if (owed.signum() > 0 && amount.compareTo(owed) != 0) {
            throw new ConflictException("To mark this booking paid the payment must be exactly " + PriceFormat.baht(owed)
                    + ", what is still owed (not " + PriceFormat.baht(amount) + ").");
        }
        if (owed.signum() == 0) {
            throw new ConflictException("Nothing is owed on this booking - mark it paid without a payment.");
        }
        insertFolioPayment(booking, payment, amount);
    }

    /** Settlement history behind {@link #computeFolioBreakdown}'s {@code roomChargesTotal} - see {@link #recordFolioPayment}. */
    @Transactional(readOnly = true)
    public List<FolioPayment> listFolioPayments(String bookingId) {
        if (!bookingRepository.existsById(bookingId)) {
            throw new NotFoundException("Booking not found");
        }
        List<FolioPaymentEntity> rows = folioPaymentRepository.findByBookingIdOrderByCreatedAtAsc(bookingId);
        Set<String> cancelled = rows.stream().map(FolioPaymentEntity::getCancelsPaymentId).filter(Objects::nonNull).collect(Collectors.toSet());
        return rows.stream().map(row -> toFolioPaymentDto(row, cancelled.contains(row.getId()))).toList();
    }

    private FolioPayment toFolioPaymentDto(FolioPaymentEntity entity, boolean cancelled) {
        return new FolioPayment(
                entity.getId(),
                entity.getBookingId(),
                entity.getKind(),
                entity.getMethod(),
                PriceFormat.asDecimalString(entity.getAmount()),
                entity.getRecordedByUserId(),
                TimestampFormat.toUtc(entity.getCreatedAt()))
                .shiftId(entity.getShiftId())
                .reason(entity.getReason())
                .cancelsPaymentId(entity.getCancelsPaymentId())
                .cancelled(cancelled);
    }

    /**
     * One entry per ROOM_CHARGE Payment against this booking - the same underlying data
     * {@link #computeFolio} sums, just itemized instead of totaled. Powers the admin "Room
     * charges" view without a per-row GET /orders/{id} round trip.
     */
    @Transactional(readOnly = true)
    public List<BookingPosOrder> listPosOrders(String bookingId) {
        if (!bookingRepository.existsById(bookingId)) {
            throw new NotFoundException("Booking not found");
        }

        List<PaymentEntity> payments = roomChargePayments(bookingId);
        if (payments.isEmpty()) {
            return List.of();
        }

        List<String> orderIds = payments.stream().map(PaymentEntity::getOrderId).toList();
        Map<String, List<OrderItemEntity>> itemsByOrderId = orderItemRepository.findByOrderIdIn(orderIds).stream()
                .collect(Collectors.groupingBy(OrderItemEntity::getOrderId));

        List<String> menuItemIds =
                itemsByOrderId.values().stream().flatMap(List::stream).map(OrderItemEntity::getMenuItemId).distinct().toList();
        Map<String, String> menuItemNames =
                menuItemRepository.findAllById(menuItemIds).stream().collect(Collectors.toMap(MenuItemEntity::getId, MenuItemEntity::getName));
        Map<String, Long> orderNumbers =
                orderRepository.findAllById(orderIds).stream().collect(Collectors.toMap(OrderEntity::getId, OrderEntity::getNumber));

        return payments.stream()
                .sorted(Comparator.comparing(PaymentEntity::getCreatedAt))
                .map(payment -> toBookingPosOrder(
                        payment, orderNumbers.get(payment.getOrderId()), itemsByOrderId.getOrDefault(payment.getOrderId(), List.of()), menuItemNames))
                .toList();
    }

    /** Shared by {@link #computeFolio} and {@link #listPosOrders} - the one query both read from. */
    private List<PaymentEntity> roomChargePayments(String bookingId) {
        return paymentRepository.findByBookingIdAndMethod(bookingId, PaymentMethod.ROOM_CHARGE);
    }

    private static BookingPosOrder toBookingPosOrder(
            PaymentEntity payment, Long orderNumber, List<OrderItemEntity> items, Map<String, String> menuItemNames) {
        List<BookingPosOrderItem> itemDtos = items.stream()
                .map(item -> new BookingPosOrderItem(
                        menuItemNames.getOrDefault(item.getMenuItemId(), "Unknown item"), item.getQuantity()))
                .toList();
        return new BookingPosOrder(
                payment.getOrderId(),
                orderNumber,
                PriceFormat.asDecimalString(payment.getAmount()),
                TimestampFormat.toUtc(payment.getCreatedAt()),
                itemDtos);
    }

    @Transactional(readOnly = true)
    public String exportCsv(String from, String to, BookingStatus status) {
        // guestName search is deliberately not offered on the bulk CSV export - see
        // GET /bookings/export's own description for why that stays a plain date-range report.
        List<BookingEntity> bookings = bookingRepository.findAll(buildSpecification(from, to, status, null, null));
        auditLogService.record(
                AuditAction.BOOKINGS_EXPORTED,
                AuditEntityType.BOOKING,
                null,
                "Exported " + bookings.size() + " booking(s)"
                        + (from != null || to != null ? " for " + (from != null ? from : "…") + " to " + (to != null ? to : "…") : "")
                        + (status != null ? ", status=" + status.getValue() : ""));
        return buildCsv(bookings);
    }

    /**
     * Shared by {@link #list} and {@link #exportCsv} - same filters, same `checkIn` ascending
     * order. {@code guestName} (case-insensitive substring) is passed as {@code null} from
     * {@link #exportCsv} - it's a `GET /bookings`-only filter, see that operation's description.
     *
     * <p>{@code today}, when given, widens the date range by {@link OverstayRule}: a guest still
     * checked in past checkOut is still staying on every date up to today, so a range reaching
     * back to today or earlier includes them - this is what lets POS charge-to-room and the spa's
     * guest picker (both {@code from=to=today}-style lookups) find them. {@code null} keeps the
     * plain agreed-dates filter, for the CSV export (a date-range report, not a who's-here query).
     */
    private static Specification<BookingEntity> buildSpecification(
            String from, String to, BookingStatus status, String guestName, LocalDate today) {
        LocalDate fromDate = from != null ? HotelDay.requireSensible("from", LocalDate.parse(from)) : null;
        LocalDate toDate = to != null ? HotelDay.requireSensible("to", LocalDate.parse(to)) : null;
        String guestNamePattern = guestName != null && !guestName.isBlank() ? "%" + guestName.toLowerCase().trim() + "%" : null;

        return (root, query, cb) -> {
            if (Long.class != query.getResultType()) {
                root.fetch("room");
            }
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromDate != null) {
                Predicate staysPastFrom = cb.greaterThan(root.get("checkOut"), fromDate);
                if (today != null && !fromDate.isAfter(today)) {
                    Predicate overdue = cb.and(
                            cb.equal(root.get("occupancyStatus"), OccupancyStatus.CHECKED_IN),
                            cb.notEqual(root.get("status"), BookingStatus.CANCELLED),
                            cb.lessThan(root.get("checkOut"), today));
                    staysPastFrom = cb.or(staysPastFrom, overdue);
                }
                predicates.add(staysPastFrom);
            }
            if (toDate != null) {
                // <=, not < : checkIn/checkOut is a half-open [checkIn, checkOut) stay window,
                // but from/to is a closed [from, to] query range - a booking checking in exactly
                // on `to` (e.g. from=to=today, checkIn=today) must still match. A strict "<"
                // here would silently drop same-day check-ins from range queries.
                predicates.add(cb.lessThanOrEqualTo(root.get("checkIn"), toDate));
            }
            if (guestNamePattern != null) {
                predicates.add(cb.like(cb.lower(root.get("guestName")), guestNamePattern));
            }
            query.orderBy(cb.asc(root.get("checkIn")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * "Balance due" is {@link BookingFolioCalculator}'s figure, the same one every list carries, and
     * "Created at" is the hotel's wall-clock with its offset written out - the column holds UTC, and
     * a bare time in a file opened on another machine reads as whatever zone that machine is in.
     */
    private String buildCsv(List<BookingEntity> bookings) {
        Map<String, FolioBreakdown> folios = bookings.isEmpty() ? Map.of() : folioCalculator.breakdowns(bookings);
        CsvBuilder csv = new CsvBuilder();
        csv.row(
                "ID", "Room", "Room unit", "Guest", "Email", "Phone", "Check-in", "Check-out", "Stay total", "Balance due", "Status", "Payment note",
                "Created at (Asia/Bangkok)");
        for (BookingEntity b : bookings) {
            csv.row(
                    b.getId(),
                    b.getRoom().getName(),
                    b.getRoomUnit() != null ? b.getRoomUnit().getLabel() : "",
                    b.getGuestName(),
                    b.getGuestEmail(),
                    b.getGuestPhone(),
                    b.getCheckIn().toString(),
                    b.getCheckOut().toString(),
                    PriceFormat.asDecimalString(b.getTotalPrice()),
                    PriceFormat.asDecimalString(folios.get(b.getId()).balanceDue()),
                    b.getStatus().getValue(),
                    b.getPaymentNote() != null ? b.getPaymentNote() : "",
                    CSV_TIMESTAMP.format(b.getCreatedAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(clock.getZone())));
        }
        return csv.toString();
    }

    private static boolean isSerializationFailure(Throwable ex) {
        return SqlStates.is(ex, SqlStates.SERIALIZATION_FAILURE);
    }
}
