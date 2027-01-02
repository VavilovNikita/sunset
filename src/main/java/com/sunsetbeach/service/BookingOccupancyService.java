package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.BookingSource;
import com.sunsetbeach.entity.CheckOutReleasedNightEntity;
import com.sunsetbeach.entity.GuestEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.SqlStates;
import com.sunsetbeach.mapper.BookingMapper;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.HeldNights;
import com.sunsetbeach.model.CheckInResult;
import com.sunsetbeach.model.CheckInRoomNeeded;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.CheckOutPreview;
import com.sunsetbeach.model.CheckOutResult;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.PendingRoomMove;
import com.sunsetbeach.model.RoomConflict;
import com.sunsetbeach.model.RoomConflictKind;
import com.sunsetbeach.model.RoomStillHeld;
import com.sunsetbeach.model.TodayBoard;
import com.sunsetbeach.model.TodayBoardEntry;
import com.sunsetbeach.model.TodayBoardRoomOccupant;
import com.sunsetbeach.model.WebBookingRequest;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.CheckOutReleasedNightRepository;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Physical guest occupancy - check-in, check-out, no-show, and the front desk's daily "today"
 * board - kept as its own service rather than growing {@link BookingService} further, mirroring
 * how {@link BookingCalendarService}/{@link AvailabilityService} already split their own read
 * models out.
 *
 * <p>Occupancy itself never touches {@link BookingSegmentEntity} or availability (the one
 * exception is an early checkout that also shortens the stay - see {@link #checkOut}): occupancy is a single value on the booking row ({@code
 * BookingEntity.occupancyStatus}), independent of how many room-change segments a stay has (a
 * relocation mid-stay never touches it), and never feeds back into what {@link
 * AvailabilityService}/{@link BookingCalendarService} compute - see the generated {@code
 * OccupancyStatus} schema's own description for why that separation is load-bearing, not
 * incidental.
 *
 * <p>{@code NO_SHOW} is a label, not an action: {@link #markNoShow} changes nothing about the
 * booking's dates, {@code status}, or availability. The deliberate way to actually release a
 * no-show's remaining nights is the existing cancel/shorten path - a separate decision by staff,
 * never a side effect of this one.
 */
@Service
public class BookingOccupancyService {

    private final BookingRepository bookingRepository;
    private final BookingSegmentRepository segmentRepository;
    private final RoomRepository roomRepository;
    private final RoomUnitRepository roomUnitRepository;
    private final GuestRepository guestRepository;
    private final BookingMapper bookingMapper;
    private final BookingService bookingService;
    private final AuditLogService auditLogService;
    private final BookingWriter bookingWriter;
    private final GymReservationService gymReservations;
    private final OverstayChargeService overstayChargeService;
    private final OverstayRule overstayRule;
    private final BookingFolioCalculator folioCalculator;
    private final OpenBookingOrders openBookingOrders;
    private final CheckOutReleasedNightRepository releasedNightRepository;
    private final BookingExpiryService bookingExpiryService;
    private final TransactionTemplate checkOutTransaction;
    private final Clock clock;
    /** One check-out of a booking at a time (by booking id, striped): see {@link #checkOut}. One server, so a lock in memory is enough. */
    private final ReentrantLock[] checkOutLocks = Stream.generate(ReentrantLock::new).limit(64).toArray(ReentrantLock[]::new);

    public BookingOccupancyService(
            BookingRepository bookingRepository,
            BookingSegmentRepository segmentRepository,
            RoomRepository roomRepository,
            RoomUnitRepository roomUnitRepository,
            GuestRepository guestRepository,
            BookingMapper bookingMapper,
            BookingService bookingService,
            AuditLogService auditLogService,
            BookingWriter bookingWriter,
            GymReservationService gymReservations,
            OverstayChargeService overstayChargeService,
            OverstayRule overstayRule,
            BookingFolioCalculator folioCalculator,
            OpenBookingOrders openBookingOrders,
            CheckOutReleasedNightRepository releasedNightRepository,
            BookingExpiryService bookingExpiryService,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.releasedNightRepository = releasedNightRepository;
        this.bookingExpiryService = bookingExpiryService;
        this.gymReservations = gymReservations;
        this.overstayChargeService = overstayChargeService;
        this.overstayRule = overstayRule;
        this.folioCalculator = folioCalculator;
        this.openBookingOrders = openBookingOrders;
        this.bookingWriter = bookingWriter;
        this.checkOutTransaction = new TransactionTemplate(transactionManager);
        this.bookingRepository = bookingRepository;
        this.segmentRepository = segmentRepository;
        this.roomRepository = roomRepository;
        this.roomUnitRepository = roomUnitRepository;
        this.guestRepository = guestRepository;
        this.bookingMapper = bookingMapper;
        this.bookingService = bookingService;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    /**
     * Only legal for a booking that is not {@code CANCELLED}, from its check-in date through its
     * check-out date (hotel date; {@link BookingMapper#checkInClosedReason}), once the part of the stay the guest sleeps
     * in today has a physical room ({@link OverstayRule#unitOn} - the moment a key is
     * handed over) and while occupancy is {@code EXPECTED} or {@code NO_SHOW} (a guest who
     * no-showed can still turn up late and check in normally). Anything else is a 409 (400 for the
     * missing room). Checking into a {@code DIRTY} room is a warning, not a rejection - a room
     * sometimes gets finished while the guest waits, and the desk must not stall on it.
     */
    @Transactional
    public CheckInResult checkIn(String bookingId) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException("This booking is cancelled and can't be checked in.");
        }
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(booking.getCheckIn())) {
            throw new ConflictException("This booking can't be checked in before its check-in date (" + DateText.date(booking.getCheckIn()) + ").");
        }
        // A stay that is over is not checked into: the guest would be overdue from the first minute, with the nights
        // charged at the price list instead of the agreed price.
        BookingMapper.checkInClosedReason(booking, today).ifPresent(reason -> {
            throw new ConflictException(reason);
        });
        if (booking.getOccupancyStatus() == OccupancyStatus.CHECKED_IN) {
            throw new ConflictException("This booking is already checked in.");
        }
        if (booking.getOccupancyStatus() == OccupancyStatus.CHECKED_OUT) {
            throw new ConflictException("This booking has already checked out.");
        }

        // The room the guest walks into today, and the only one check-in needs: a move planned for a later night may
        // still have none.
        List<BookingSegmentEntity> segments = segmentRepository.findByBookingIdOrderByCheckInAsc(bookingId);
        String arrivalUnitId = OverstayRule.unitOn(booking, segments, today, clock);
        if (arrivalUnitId == null) {
            throw new BadRequestException(BookingMapper.roomNeededReason(booking, segments, today));
        }
        // Locked, so two arrivals assigned to one room can't both find it empty.
        RoomUnitEntity unit =
                roomUnitRepository.findByIdForUpdate(arrivalUnitId).orElseThrow(() -> new NotFoundException("Room unit not found"));
        // A block, not a warning like a dirty room: who is checked into a room is the system's own record, and two
        // guests in one room break check-out, housekeeping, the maps and charges to the room.
        overstayRule.otherGuestIn(unit.getId(), bookingId).ifPresent(other -> {
            throw new ConflictException(
                    OverstayRule.occupiedMessage(unit.getLabel(), other, "Check them out or move this arrival to another room first."));
        });
        // So a move of another guest into this room that is running right now fails and retries (BookingWriter).
        roomUnitRepository.markUsed(unit.getId());
        boolean wasDirty = unit.getHousekeepingStatus() == HousekeepingStatus.DIRTY;

        booking.setOccupancyStatus(OccupancyStatus.CHECKED_IN);
        booking.setCheckedInAt(nowUtc());
        BookingEntity saved = bookingRepository.saveAndFlush(booking);

        auditLogService.record(
                AuditAction.BOOKING_CHECKED_IN,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Checked in " + saved.getGuestName() + " (" + unit.getLabel() + ")" + (wasDirty ? " - room was not marked clean" : ""));

        String warning = wasDirty ? "Room " + unit.getLabel() + " has not been marked clean since the last checkout." : null;
        return new CheckInResult(toDto(saved), warning);
    }

    /**
     * Only legal while occupancy is {@code CHECKED_IN}. Sets the booking's current room {@code
     * DIRTY} ({@code PATCH /room-units/{id}/housekeeping} marks it cleaned again - a separate,
     * deliberate step) and reports {@link BookingService#computeOutstandingBalance} at this
     * instant, the last moment front desk can act on it before the guest walks out.
     *
     * <p>An early checkout with {@code shortenStay} first moves {@code checkOut} to today (never
     * before the first night) through {@link BookingService#updateSchedule} - the same path a
     * desk-side schedule change takes, so availability, the calendar, the night audit and every
     * report see the shorter stay without knowing about checkout. Leaving the old dates standing
     * kept the room sold and the nights counted after the guest had gone. With {@code
     * chargeUnusedNights} the released nights' agreed price (the drop in {@code totalPrice}) is
     * kept as {@code earlyDepartureFee}. Not one transaction: the schedule change runs
     * SERIALIZABLE in {@link BookingWriter}, which can't join an outer transaction, so the
     * preconditions are checked before it and the checkout itself follows in its own. A second press meanwhile
     * waits and is told the guest has left: running beside the first, it found the stay already shortened, checked
     * the guest out with no unused nights to charge, and the first one's early-departure fee was lost.
     */
    public CheckOutResult checkOut(String bookingId, CheckOutInput input) {
        ReentrantLock lock = checkOutLocks[Math.floorMod(bookingId.hashCode(), checkOutLocks.length)];
        lock.lock();
        try {
            return checkOutAlone(bookingId, input);
        } finally {
            lock.unlock();
        }
    }

    private CheckOutResult checkOutAlone(String bookingId, CheckOutInput input) {
        boolean shorten = input != null && Boolean.TRUE.equals(input.getShortenStay());
        boolean chargeUnused = input != null && Boolean.TRUE.equals(input.getChargeUnusedNights());
        BookingEntity before = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        requireCheckedIn(before);

        BigDecimal released = BigDecimal.ZERO;
        // Read now: inside a caller's transaction `before` is the same managed entity the schedule
        // change below rewrites.
        LocalDate originalCheckOut = before.getCheckOut();
        BigDecimal priceBefore = before.getTotalPrice();
        // The room the guest is physically in now, read before an early departure drops trailing segments
        // (a move that took effect today puts them in the new room, which the shortened stay forgets).
        String currentRoomUnitId = currentRoomUnitId(before);
        BookingService.PaidSnapshot paid = bookingService.paidSnapshot(bookingId);
        List<CheckOutReleasedNightEntity> releasedNights = List.of();
        if (shorten) {
            EarlyDeparture plan = planEarlyDeparture(before);
            if (plan != null) {
                if (!plan.quote().available()) {
                    throw new ConflictException(plan.quote().reason());
                }
                releasedNights = bookingWriter.nightsFrom(bookingId, plan.shortenedCheckOut());
                BookingScheduleInput schedule = new BookingScheduleInput(before.getCheckIn().toString(), plan.shortenedCheckOut().toString())
                        .roomUnitId(plan.roomUnitId());
                Booking shortened = bookingService.updateSchedule(bookingId, schedule, true);
                released = priceBefore.subtract(new BigDecimal(shortened.getTotalPrice()));
            }
        }
        BigDecimal releasedAmount = released;
        List<CheckOutReleasedNightEntity> toRemember = releasedNights;
        BigDecimal fee = chargeUnused ? released : BigDecimal.ZERO;
        return checkOutTransaction.execute(status -> {
            releasedNightRepository.deleteOfBooking(bookingId);
            releasedNightRepository.saveAll(toRemember);
            return completeCheckOut(bookingId, originalCheckOut, releasedAmount, fee, currentRoomUnitId, paid);
        });
    }

    /**
     * {@code POST /bookings/{id}/check-in/undo} (MANAGER+, owner's decision): a guest checked in by mistake is expected
     * again, on the day of the check-in only. Nothing else about the booking changes - what was charged to the room
     * meanwhile stays on it and is owed.
     */
    @Transactional
    public Booking undoCheckIn(String bookingId) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        requireCheckedIn(booking);
        if (BookingMapper.occupancyUndo(booking, clock).isEmpty()) {
            throw new ConflictException("A check-in can only be undone on the same day. Check the guest out instead.");
        }
        booking.setOccupancyStatus(OccupancyStatus.EXPECTED);
        booking.setCheckedInAt(null);
        BookingEntity saved = bookingRepository.saveAndFlush(booking);
        auditLogService.record(
                AuditAction.BOOKING_CHECK_IN_UNDONE, AuditEntityType.BOOKING, saved.getId(),
                "Check-in of " + saved.getGuestName() + " undone - expected again");
        return toDto(saved);
    }

    /**
     * {@code POST /bookings/{id}/check-out/undo} (MANAGER+, owner's decision), on the day of the check-out only:
     * {@link BookingWriter#undoCheckOut}, then what follows from the guest being in the house again - tonight's overstay
     * night, if they are past check-out, and a room paid at the shorter price.
     */
    public Booking undoCheckOut(String bookingId) {
        ReentrantLock lock = checkOutLocks[Math.floorMod(bookingId.hashCode(), checkOutLocks.length)];
        lock.lock();
        try {
            BookingEntity before = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
            LocalDate shortenedTo = before.getCheckOut();
            BookingService.PaidSnapshot paid = bookingService.paidSnapshot(bookingId);
            BookingEntity back;
            try {
                back = bookingWriter.undoCheckOut(bookingId);
            } catch (DataAccessException | TransactionSystemException e) {
                if (SqlStates.is(e, SqlStates.SERIALIZATION_FAILURE)) {
                    throw new ConflictException("Someone just changed this room - please try again.");
                }
                throw e;
            }
            LocalDate checkOut = back.getCheckOut();
            return checkOutTransaction.execute(status -> {
                overstayChargeService.reconcile(bookingId);
                bookingService.settleAgain(bookingId, paid, "the check-out was undone");
                BookingEntity saved = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
                auditLogService.record(
                        AuditAction.BOOKING_CHECK_OUT_UNDONE, AuditEntityType.BOOKING, bookingId,
                        "Check-out of " + saved.getGuestName() + " undone - in the house again"
                                + (checkOut.equals(shortenedTo) ? "" : "; stay back to " + DateText.date(checkOut) + " at the agreed prices"));
                return toDto(saved);
            });
        } finally {
            lock.unlock();
        }
    }

    /** {@code Booking.heldNights}: what {@link #releaseNights} would free now, or empty. */
    @Transactional(readOnly = true)
    public Optional<HeldNights> heldNights(String bookingId) {
        BookingEntity booking = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        LocalDate from = firstNightToRelease(booking);
        if (from == null) {
            return Optional.empty();
        }
        BigDecimal amount = bookingWriter.nightsFrom(bookingId, from).stream().map(CheckOutReleasedNightEntity::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Optional.of(new HeldNights(from.toString(), booking.getCheckOut().toString(),
                (int) ChronoUnit.DAYS.between(from, booking.getCheckOut()), PriceFormat.asDecimalString(amount)));
    }

    private LocalDate firstNightToRelease(BookingEntity booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getOccupancyStatus() != OccupancyStatus.CHECKED_OUT) {
            return null;
        }
        LocalDate from = earliestCheckOut(booking);
        return from.isBefore(booking.getCheckOut()) ? from : null;
    }

    /** Today, but never before the first night is over: that one is always charged. */
    private LocalDate earliestCheckOut(BookingEntity booking) {
        LocalDate today = LocalDate.now(clock);
        LocalDate firstNightEnd = booking.getCheckIn().plusDays(1);
        return today.isAfter(firstNightEnd) ? today : firstNightEnd;
    }

    /**
     * {@code POST /bookings/{id}/release-nights} (MANAGER+): a guest who left early was checked out without ending the
     * stay, and the room stayed held until the booked departure with no way to free it. The same shortening as the
     * check-out's own, done afterwards.
     */
    public Booking releaseNights(String bookingId, boolean chargeUnused) {
        ReentrantLock lock = checkOutLocks[Math.floorMod(bookingId.hashCode(), checkOutLocks.length)];
        lock.lock();
        try {
            BookingEntity before = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
            LocalDate from = firstNightToRelease(before);
            if (from == null) {
                throw new ConflictException(before.getOccupancyStatus() == OccupancyStatus.CHECKED_OUT
                        ? "This booking holds no more nights."
                        : "This guest has not checked out.");
            }
            LocalDate originalCheckOut = before.getCheckOut();
            BigDecimal priceBefore = before.getTotalPrice();
            BookingService.PaidSnapshot paid = bookingService.paidSnapshot(bookingId);
            EarlyDeparture plan = planEarlyDeparture(before);
            if (!plan.quote().available()) {
                throw new ConflictException(plan.quote().reason());
            }
            List<CheckOutReleasedNightEntity> nights = bookingWriter.nightsFrom(bookingId, from);
            Booking shortened = bookingService.updateSchedule(bookingId,
                    new BookingScheduleInput(before.getCheckIn().toString(), from.toString()).roomUnitId(plan.roomUnitId()), true);
            BigDecimal released = priceBefore.subtract(new BigDecimal(shortened.getTotalPrice()));
            return checkOutTransaction.execute(status -> {
                BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
                if (BookingMapper.occupancyUndo(booking, clock).isPresent()) {
                    // Today's check-out can still be undone, and then these nights come back with it.
                    releasedNightRepository.deleteOfBooking(bookingId);
                    releasedNightRepository.saveAll(nights);
                }
                if (chargeUnused && released.signum() > 0) {
                    booking.setEarlyDepartureFee(booking.getEarlyDepartureFee().add(released));
                    bookingRepository.saveAndFlush(booking);
                }
                if (released.signum() > 0) {
                    bookingService.settleAgainAfterEarlyDeparture(bookingId, paid);
                }
                auditLogService.record(
                        AuditAction.BOOKING_SCHEDULE_CHANGED, AuditEntityType.BOOKING, bookingId,
                        "Nights " + DateText.date(from) + " to " + DateText.date(originalCheckOut) + " of " + booking.getGuestName()
                                + " released after check-out; unused nights (" + PriceFormat.baht(released) + ") "
                                + (chargeUnused ? "charged as early departure" : "not charged"));
                return bookingService.getById(bookingId);
            });
        } finally {
            lock.unlock();
        }
    }

    /**
     * {@code POST /bookings/{id}/record-stay} (MANAGER+): the guest stayed and left, and nobody pressed Check in. Such a
     * booking could neither be checked in any more nor paid (a room nobody arrived for is not owed). Only what happened
     * is recorded; the times are the hotel's usual noon, since nobody knows the real ones.
     */
    public Booking recordStay(String bookingId) {
        checkOutTransaction.executeWithoutResult(status -> {
            BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
            if (booking.getStatus() == BookingStatus.CANCELLED) {
                throw new ConflictException("This booking is cancelled.");
            }
            if (booking.getOccupancyStatus() == OccupancyStatus.CHECKED_IN || booking.getOccupancyStatus() == OccupancyStatus.CHECKED_OUT) {
                throw new ConflictException("This guest has already been checked in.");
            }
            if (BookingMapper.checkInClosedReason(booking, LocalDate.now(clock)).isEmpty()) {
                throw new ConflictException("This stay is not over yet - check the guest in instead.");
            }
            boolean wasNoShow = booking.getOccupancyStatus() == OccupancyStatus.NO_SHOW;
            booking.setOccupancyStatus(OccupancyStatus.CHECKED_OUT);
            booking.setCheckedInAt(noonUtc(booking.getCheckIn()));
            booking.setCheckedOutAt(noonUtc(booking.getCheckOut()));
            bookingRepository.saveAndFlush(booking);
            auditLogService.record(
                    AuditAction.BOOKING_CHECKED_OUT, AuditEntityType.BOOKING, bookingId,
                    "Recorded that " + booking.getGuestName() + " stayed " + DateText.date(booking.getCheckIn()) + " to " + DateText.date(booking.getCheckOut())
                            + (wasNoShow ? " (was marked no-show)" : " (was never checked in)"));
        });
        // The room is owed now: a deposit that covers it makes it paid.
        bookingService.settleAgain(bookingId, null, "the stay was recorded");
        return bookingService.getById(bookingId);
    }

    private LocalDateTime noonUtc(LocalDate day) {
        return LocalDateTime.ofInstant(day.atTime(12, 0).atZone(clock.getZone()).toInstant(), ZoneOffset.UTC);
    }

    /** {@link OverstayRule#unitOn} for a booking's stored segments, today. */
    private String currentRoomUnitId(BookingEntity booking) {
        return OverstayRule.unitOn(booking, segmentRepository.findByBookingIdOrderByCheckInAsc(booking.getId()), LocalDate.now(clock), clock);
    }

    private CheckOutResult completeCheckOut(
            String bookingId, LocalDate originalCheckOut, BigDecimal released, BigDecimal fee, String currentRoomUnitId,
            BookingService.PaidSnapshot paid) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        requireCheckedIn(booking);
        // The nights slept past check-out are charged up to last night; tonight's, accrued at the start of the day, is released.
        overstayChargeService.settleAtCheckOut(booking);
        // A new room never picked: the nights since the move are recorded where they were slept, while still in the house.
        String recorded = bookingWriter.recordNightsSleptAtDeparture(booking);

        booking.setOccupancyStatus(OccupancyStatus.CHECKED_OUT);
        booking.setCheckedOutAt(nowUtc());
        if (fee.signum() > 0) {
            booking.setEarlyDepartureFee(booking.getEarlyDepartureFee().add(fee));
        }
        BookingEntity saved = bookingRepository.saveAndFlush(booking);
        // The guest has left: gym sessions still ahead (or running) go with them, in this same transaction.
        int gymCancelled = gymReservations.onBookingEnded(saved, "Guest checked out");

        String roomLabel = null;
        boolean alreadyDirty = false;
        if (currentRoomUnitId != null) {
            RoomUnitEntity unit =
                    roomUnitRepository.findById(currentRoomUnitId).orElseThrow(() -> new NotFoundException("Room unit not found"));
            alreadyDirty = unit.getHousekeepingStatus() == HousekeepingStatus.DIRTY;
            unit.setHousekeepingStatus(HousekeepingStatus.DIRTY);
            roomUnitRepository.saveAndFlush(unit);
            roomLabel = unit.getLabel();
        }
        if (released.signum() > 0) {
            bookingService.settleAgainAfterEarlyDeparture(bookingId, paid);
        }
        BigDecimal outstanding = bookingService.computeOutstandingBalance(bookingId);

        String shortened = "";
        if (!saved.getCheckOut().equals(originalCheckOut)) {
            shortened = "; stay shortened from " + DateText.date(originalCheckOut) + " to " + DateText.date(saved.getCheckOut())
                    + (fee.signum() > 0
                            ? ", unused nights (" + PriceFormat.baht(fee) + ") charged as early departure"
                            : ", unused nights (" + PriceFormat.baht(released) + ") not charged");
        }
        auditLogService.record(
                AuditAction.BOOKING_CHECKED_OUT,
                AuditEntityType.BOOKING,
                saved.getId(),
                "Checked out " + saved.getGuestName() + (roomLabel != null ? " (" + roomLabel + (alreadyDirty ? "" : ", now marked dirty") + ")" : "")
                        + shortened
                        + recorded
                        + (gymCancelled > 0 ? "; " + gymCancelled + " gym reservation(s) cancelled" : "")
                        + (outstanding.signum() > 0
                                ? "; checkout confirmed with " + PriceFormat.baht(outstanding) + " unpaid"
                                : "")
                        + openBookingOrders.of(saved).stream()
                                .map(o -> "; order #" + o.getNumber() + " (" + PriceFormat.baht(new BigDecimal(o.getTotal())) + ") left open")
                                .collect(java.util.stream.Collectors.joining()));

        return new CheckOutResult(toDto(saved), PriceFormat.asDecimalString(outstanding));
    }

    /**
     * {@code GET /bookings/{id}/check-out/preview} - what {@link #checkOut} with {@code
     * shortenStay} would do right now, priced by the same {@link BookingWriter#quoteSchedule} the
     * schedule form uses.
     */
    @Transactional
    public CheckOutPreview previewCheckOut(String bookingId) {
        CheckOutPreview preview = previewAmounts(bookingId);
        // In no balance above, and not chargeable to the room once the guest is out: said before the press.
        BookingEntity booking = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        return preview.openOrders(openBookingOrders.of(booking));
    }

    private CheckOutPreview previewAmounts(String bookingId) {
        // As the folio does: nights the sweep has not charged yet are what the check-out is about to charge.
        overstayChargeService.reconcile(bookingId);
        BookingEntity booking = bookingRepository.findById(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        BigDecimal currentRoom = booking.roomAmount();
        String currentTotal = PriceFormat.asDecimalString(currentRoom);
        // Tonight's overstay night is released by the check-out itself, so it is not part of what the guest settles now.
        // Both figures are answered, so the screen can say why it is not the one on the Today board.
        BigDecimal dueNow = bookingService.computeOutstandingBalance(bookingId);
        BigDecimal dueAfter = dueNow.subtract(overstayChargeService.tonightsCharge(bookingId)).max(BigDecimal.ZERO);
        String outstanding = PriceFormat.asDecimalString(dueAfter);
        String owedNow = PriceFormat.asDecimalString(dueNow);
        boolean tonightNotCharged = dueNow.compareTo(dueAfter) > 0;
        EarlyDeparture plan = planEarlyDeparture(booking);
        if (plan == null) {
            return new CheckOutPreview(false, false, null, null, 0, "0.00", currentTotal, currentTotal, outstanding, owedNow, tonightNotCharged, outstanding);
        }
        int nightsReleased = (int) ChronoUnit.DAYS.between(plan.shortenedCheckOut(), booking.getCheckOut());
        if (!plan.quote().available()) {
            return new CheckOutPreview(
                    true, false, plan.quote().reason(), plan.shortenedCheckOut(), nightsReleased, "0.00", currentTotal, currentTotal, outstanding,
                    owedNow, tonightNotCharged, outstanding);
        }
        BigDecimal unused = booking.getTotalPrice().subtract(plan.quote().totalPrice());
        BigDecimal shortenedOutstanding = bookingService.computeOutstandingBalanceWithStayPrice(bookingId, plan.quote().totalPrice());
        return new CheckOutPreview(
                true,
                true,
                null,
                plan.shortenedCheckOut(),
                nightsReleased,
                PriceFormat.asDecimalString(unused),
                currentTotal,
                PriceFormat.asDecimalString(currentRoom.subtract(unused)),
                outstanding,
                owedNow,
                tonightNotCharged,
                PriceFormat.asDecimalString(shortenedOutstanding));
    }

    /**
     * Null when checking out today isn't early: the stay already ends today or earlier, or it's a
     * one-night stay leaving on its arrival day (the first night is always charged). The room
     * passed to the schedule change is the one holding the stay's new last night - the one the
     * guest is leaving. After a relocation that is not always the last segment's: a guest who
     * leaves on the day of the move never uses the new room, and its segment is dropped.
     */
    private EarlyDeparture planEarlyDeparture(BookingEntity booking) {
        LocalDate shortened = earliestCheckOut(booking);
        if (!shortened.isBefore(booking.getCheckOut())) {
            return null;
        }
        List<BookingSegmentEntity> segments = segmentRepository.findByBookingIdOrderByCheckInAsc(booking.getId());
        BookingSegmentEntity leaving = segments.stream().filter(s -> s.getCheckIn().isBefore(shortened)).reduce((first, second) -> second).orElse(null);
        String roomUnitId = leaving != null ? leaving.getRoomUnitId() : booking.getRoomUnitId();
        BookingWriter.ScheduleQuote quote = bookingWriter.quoteSchedule(booking.getId(), booking.getCheckIn(), shortened, roomUnitId, true);
        return new EarlyDeparture(shortened, roomUnitId, quote);
    }

    private record EarlyDeparture(LocalDate shortenedCheckOut, String roomUnitId, BookingWriter.ScheduleQuote quote) {}

    private static void requireCheckedIn(BookingEntity booking) {
        if (booking.getOccupancyStatus() != OccupancyStatus.CHECKED_IN) {
            throw new ConflictException("This booking hasn't been checked in.");
        }
    }

    /**
     * Only legal while occupancy is {@code EXPECTED} - a booking already checked in, checked
     * out, or already marked no-show has nothing left for this to change.
     */
    @Transactional
    public Booking markNoShow(String bookingId) {
        // Locked like checkIn/updateStatus: the save writes the whole row, and a stale read would
        // put back a status another request had just changed (audit finding H5).
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        if (booking.getOccupancyStatus() != OccupancyStatus.EXPECTED) {
            throw new ConflictException("This booking is not awaiting arrival.");
        }

        booking.setOccupancyStatus(OccupancyStatus.NO_SHOW);
        BookingEntity saved = bookingRepository.saveAndFlush(booking);

        auditLogService.record(
                AuditAction.BOOKING_NO_SHOW_MARKED, AuditEntityType.BOOKING, saved.getId(), "Marked " + saved.getGuestName() + " as no-show");

        return toDto(saved);
    }

    /**
     * {@code POST /bookings/{id}/no-show/undo} (CASHIER+, like marking one): a guest marked by mistake, or one who is
     * still on the way, is expected again. Nothing was released by the no-show, so nothing has to be taken back.
     */
    @Transactional
    public Booking undoNoShow(String bookingId) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId).orElseThrow(() -> new NotFoundException("Booking not found"));
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException("This booking is cancelled, so the no-show can't be undone.");
        }
        if (booking.getOccupancyStatus() != OccupancyStatus.NO_SHOW) {
            throw new ConflictException("This booking is not marked as a no-show.");
        }
        BookingMapper.checkInClosedReason(booking, LocalDate.now(clock)).ifPresent(reason -> {
            throw new ConflictException("This stay ended on " + DateText.date(booking.getCheckOut()) + ", so the no-show can't be undone.");
        });
        booking.setOccupancyStatus(OccupancyStatus.EXPECTED);
        BookingEntity saved = bookingRepository.saveAndFlush(booking);
        auditLogService.record(
                AuditAction.BOOKING_NO_SHOW_UNDONE, AuditEntityType.BOOKING, saved.getId(),
                "No-show of " + saved.getGuestName() + " undone - expected again");
        return toDto(saved);
    }

    /**
     * The website's requests nobody has answered, oldest first, each with the moment {@link BookingExpiryService}
     * cancels it. That service's own candidates and its own deadline.
     */
    private List<WebBookingRequest> webRequests() {
        return bookingRepository.findByStatusAndSourceOrderByCreatedAtAsc(BookingStatus.NEW, BookingSource.PUBLIC).stream()
                .map(b -> new WebBookingRequest(
                        b.getId(), b.getGuestName(), b.getRoom().getName(), b.getCheckIn().toString(), b.getCheckOut().toString(),
                        b.getAdults(), b.getChildren(), TimestampFormat.toUtc(b.getCreatedAt()),
                        TimestampFormat.toUtc(bookingExpiryService.cancelsAt(b.getCreatedAt()))))
                .toList();
    }

    /**
     * The front desk's daily working set - see the generated {@code TodayBoard} schema's own
     * description for exactly which bookings land in which of the three lists. Computed fresh on
     * every call, not a stored snapshot. "Today" is the hotel's date from the shared {@link
     * Clock}: a bare {@code LocalDate.now()} on the UTC server showed yesterday's board until
     * 07:00 Bangkok.
     */
    @Transactional(readOnly = true)
    public TodayBoard getTodayBoard() {
        LocalDate today = LocalDate.now(clock);
        LocalDate yesterday = today.minusDays(1);
        // A guest who lands late comes after midnight: until the hour a check-in still counts for the night before
        // (OverstayRule), yesterday's arrivals stay on the board. After it they are the night audit's.
        List<BookingEntity> late = LocalTime.now(clock).isBefore(OverstayRule.NIGHT_ARRIVAL_UNTIL) ? expectedOn(yesterday) : List.of();
        List<BookingEntity> expected = expectedOn(today);
        // On or before today, not only on it: a guest who should have left on an earlier day is
        // still due out (OverstayRule), and this list is where the desk's check-out button lives.
        List<BookingEntity> leaving = bookingRepository
                .findByOccupancyStatusAndStatusNotAndCheckOutLessThanEqual(OccupancyStatus.CHECKED_IN, BookingStatus.CANCELLED, today);
        List<BookingEntity> staying = bookingRepository.findByOccupancyStatusAndStatusNot(OccupancyStatus.CHECKED_IN, BookingStatus.CANCELLED);
        BoardFacts facts = boardFacts(Stream.of(late, expected, leaving, staying).flatMap(List::stream).toList(), today);

        List<TodayBoardEntry> arriving = new ArrayList<>();
        for (BookingEntity arrival : late) {
            arriving.add(arrivalEntry(arrival, facts).dueYesterday("Was due yesterday (" + DateText.date(yesterday) + ")"));
        }
        for (BookingEntity arrival : expected) {
            arriving.add(arrivalEntry(arrival, facts));
        }
        List<TodayBoardEntry> departing = leaving.stream().map(b -> toEntry(b, facts)).toList();
        List<TodayBoardEntry> inHouse = staying.stream().map(b -> toEntry(b, facts)).toList();
        return new TodayBoard(arriving, departing, inHouse)
                .roomConflicts(roomConflicts(arriving, inHouse, facts))
                .webRequests(webRequests());
    }

    /**
     * Everything the board's cards are made of, read once for all of them: the queries don't grow with the number of
     * guests. {@code roomToday}: the room each booking is (or will be checked) in today, {@link OverstayRule#unitOn}.
     */
    private record BoardFacts(
            LocalDate today,
            Map<String, List<OverstayRule.InHouseGuest>> inHouseByUnit,
            Map<String, Booking> bookings,
            Map<String, BookingFolioCalculator.FolioBreakdown> folios,
            Map<String, String> roomToday,
            Map<String, String> unitLabels) {

        String label(String unitId) {
            return unitLabels.getOrDefault(unitId, "");
        }
    }

    private BoardFacts boardFacts(List<BookingEntity> listed, LocalDate today) {
        // A guest due out today is in two of the lists.
        Map<String, BookingEntity> byId = new LinkedHashMap<>();
        listed.forEach(b -> byId.put(b.getId(), b));
        Map<String, List<BookingSegmentEntity>> segments = byId.isEmpty() ? Map.of() : segmentRepository.findByBookingIdIn(List.copyOf(byId.keySet())).stream()
                .sorted(Comparator.comparing(BookingSegmentEntity::getCheckIn))
                .collect(Collectors.groupingBy(BookingSegmentEntity::getBookingId));
        Map<String, BookingFolioCalculator.FolioBreakdown> folios = folioCalculator.breakdowns(byId.values());
        Map<String, String> roomToday = new HashMap<>();
        byId.forEach((id, booking) -> roomToday.put(id, OverstayRule.unitOn(booking, segments.getOrDefault(id, List.of()), today, clock)));
        return new BoardFacts(
                today,
                overstayRule.inHouseByRoomUnit(),
                bookingMapper.toDtos(byId.values(), segments, folios).stream().collect(Collectors.toMap(Booking::getId, Function.identity())),
                folios,
                roomToday,
                roomUnitRepository.findAll().stream().collect(Collectors.toMap(RoomUnitEntity::getId, RoomUnitEntity::getLabel)));
    }

    private List<BookingEntity> expectedOn(LocalDate day) {
        return bookingRepository.findByOccupancyStatusAndStatusNotAndCheckInIs(OccupancyStatus.EXPECTED, BookingStatus.CANCELLED, day);
    }

    private TodayBoardEntry arrivalEntry(BookingEntity arrival, BoardFacts facts) {
        return toEntry(arrival, facts).roomOccupant(roomOccupant(arrival, facts));
    }

    /** What needs somebody first; the ordinary turnover, which is only information, last. */
    private static final List<RoomConflictKind> CONFLICT_ORDER = List.of(
            RoomConflictKind.OVERSTAY_ARRIVAL,
            RoomConflictKind.ARRIVAL_ROOM_OCCUPIED,
            RoomConflictKind.MOVE_ROOM_OCCUPIED,
            RoomConflictKind.MOVE_WITHOUT_ROOM,
            RoomConflictKind.ARRIVAL_WITHOUT_ROOM,
            RoomConflictKind.ARRIVAL_AFTER_DEPARTURE);

    /**
     * Today's room conflicts, from the facts the entries themselves carry - who is physically in which room
     * ({@link OverstayRule#inHouseByRoomUnit}), the moves in effect ({@code roomStillHeld}, {@code pendingRoomMove}) and
     * the arrivals without a room ({@code checkInRoomNeeded}). The one list behind the Today block and the morning
     * summary; the ones to act on first, an ordinary turnover last and marked informational.
     */
    private List<RoomConflict> roomConflicts(List<TodayBoardEntry> arriving, List<TodayBoardEntry> inHouse, BoardFacts facts) {
        List<RoomConflict> conflicts = new ArrayList<>();
        for (TodayBoardEntry entry : arriving) {
            Booking booking = entry.getBooking();
            String arrives = entry.getDueYesterday() == null ? " arrives today" : " was due yesterday";
            CheckInRoomNeeded needed = booking.getCheckInRoomNeeded();
            if (needed != null) {
                conflicts.add(new RoomConflict(RoomConflictKind.ARRIVAL_WITHOUT_ROOM, false,
                        booking.getGuestName() + arrives + " with no room assigned (" + needed.getRoomName() + ")", booking.getId())
                        .roomName(needed.getRoomName()));
                continue;
            }
            String unitId = facts.roomToday().get(booking.getId());
            if (unitId == null) {
                continue;
            }
            OverstayRule.otherGuestIn(facts.inHouseByUnit(), unitId, booking.getId()).ifPresent(there -> {
                String label = facts.label(unitId);
                boolean turnover = !there.overdue() && !there.awaitingRoom() && there.dueOutToday();
                RoomConflictKind kind = there.overdue() ? RoomConflictKind.OVERSTAY_ARRIVAL
                        : turnover ? RoomConflictKind.ARRIVAL_AFTER_DEPARTURE
                        : RoomConflictKind.ARRIVAL_ROOM_OCCUPIED;
                String why = there.overdue() ? "is still there (past check-out)"
                        : turnover ? "is due out today"
                        : there.awaitingRoom() ? "is still there (new room not chosen yet)" : "is still checked in there";
                conflicts.add(new RoomConflict(kind, turnover,
                        "Room " + label + ": " + booking.getGuestName() + arrives + ", " + there.booking().getGuestName() + " " + why,
                        there.booking().getId())
                        .roomLabel(label));
            });
        }
        for (TodayBoardEntry entry : inHouse) {
            Booking booking = entry.getBooking();
            RoomStillHeld held = entry.getRoomStillHeld();
            if (held != null) {
                String label = facts.label(facts.roomToday().get(booking.getId()));
                String why = switch (held.getState()) {
                    case PAST_CHECK_OUT -> "past check-out";
                    case AWAITING_ROOM -> "waiting for a new room";
                    case DUE_OUT_TODAY -> "due out today";
                };
                conflicts.add(new RoomConflict(RoomConflictKind.MOVE_ROOM_OCCUPIED, false,
                        "Room " + label + ": " + booking.getGuestName() + " has moved in, " + held.getGuestName() + " is still there (" + why + ")",
                        held.getBookingId())
                        .roomLabel(label));
            }
            PendingRoomMove pending = entry.getPendingRoomMove();
            if (pending != null) {
                String staying = pending.getStayingInRoom();
                conflicts.add(new RoomConflict(RoomConflictKind.MOVE_WITHOUT_ROOM, false,
                        booking.getGuestName() + " is moving: the new room is not chosen yet"
                                + (staying == null ? "" : " (still in Room " + staying + ")"),
                        booking.getId())
                        .roomLabel(staying)
                        .roomName(pending.getRoomName()));
            }
        }
        conflicts.sort(Comparator.<RoomConflict>comparingInt(c -> CONFLICT_ORDER.indexOf(c.getKind())).thenComparing(RoomConflict::getText));
        return conflicts;
    }

    /** The guest still in the room an arrival would check into, or null - {@link #checkIn}'s own question. */
    private TodayBoardRoomOccupant roomOccupant(BookingEntity arrival, BoardFacts facts) {
        String unitId = facts.roomToday().get(arrival.getId());
        if (unitId == null) {
            return null;
        }
        return OverstayRule.otherGuestIn(facts.inHouseByUnit(), unitId, arrival.getId())
                .map(g -> new TodayBoardRoomOccupant(g.booking().getId(), g.booking().getGuestName(), g.overdueDays()).awaitingRoom(g.awaitingRoom()))
                .orElse(null);
    }

    /**
     * {@code checkedInAt}/{@code checkedOutAt} are UTC wall-clock, like the {@code
     * @CreationTimestamp}/{@code @UpdateTimestamp} columns beside them: {@code BookingMapper} labels
     * them {@code Z} via {@code TimestampFormat.toUtc}, and {@code ReportService}'s in-house test
     * compares {@code checkedOutAt} against {@link ReportDateRange}'s UTC bounds. The shared clock is
     * Bangkok-zoned, so {@code LocalDateTime.now(clock)} would store the hotel's wall-clock, seven
     * hours ahead of what every reader assumes - take the clock's instant, rendered in UTC.
     */
    private LocalDateTime nowUtc() {
        return LocalDateTime.now(clock.withZone(ZoneOffset.UTC));
    }

    private TodayBoardEntry toEntry(BookingEntity entity, BoardFacts facts) {
        BookingFolioCalculator.FolioBreakdown folio = facts.folios().get(entity.getId());
        Booking dto = facts.bookings().get(entity.getId());
        return new TodayBoardEntry(dto, PriceFormat.asDecimalString(folio.balanceDue()))
                .pendingRoomMove(dto.getPendingRoomMove())
                .roomStillHeld(OverstayRule.roomStillHeld(facts.inHouseByUnit(), entity.getId())
                        .map(held -> BookingMapper.roomStillHeld(held, facts.label(held.roomUnitId())))
                        .orElse(null))
                .overdueDays(OverstayRule.overdueDays(entity, facts.today()))
                // The one count to show next to the guest: the nights charged, tonight's among them or not.
                .overstayNights(folio.overstayNightsOwed())
                .overstayIncludesTonight(folio.overstayNightsOwed() > 0 && folio.overstayIncludesTonight());
    }

    private Booking toDto(BookingEntity entity) {
        RoomEntity room = roomRepository.findById(entity.getRoomId()).orElseThrow(() -> new NotFoundException("Room not found"));
        RoomUnitEntity roomUnit = entity.getRoomUnitId() != null ? roomUnitRepository.findById(entity.getRoomUnitId()).orElse(null) : null;
        GuestEntity guest = entity.getGuestId() != null ? guestRepository.findById(entity.getGuestId()).orElse(null) : null;
        List<BookingSegmentEntity> segments = segmentRepository.findByBookingIdOrderByCheckInAsc(entity.getId());
        return bookingMapper.toDto(entity, room, roomUnit, guest, segments);
    }
}
