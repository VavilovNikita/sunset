package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.MaintenanceTaskEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitBlockEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.mapper.RoomUnitMapper;
import com.sunsetbeach.model.BookingCalendarResponse;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.CalendarBooking;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.RoomTypeCalendar;
import com.sunsetbeach.model.RoomTypeDailyAvailability;
import com.sunsetbeach.model.RoomUnitBlock;
import com.sunsetbeach.model.RoomUnitBlockMaintenanceTask;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.MaintenanceTaskRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitBlockRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.util.NaturalOrder;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read model behind {@code GET /bookings/calendar} - everything the booking calendar grid needs
 * for an arbitrary {@code [from, to)} range, across every room type at once. Deliberately
 * separate from {@link AvailabilityService}: that service answers a per-room-type, per-month
 * occupancy/pricing question with booleans and counts; this one is a booking-identity read model
 * (guest name, status, exact booking id per stay) for rendering and driving a drag/resize grid.
 * The per-day "remaining units" count both services expose is still the same single formula -
 * see {@link InventoryMath}.
 */
@Service
public class BookingCalendarService {

    /**
     * Up to a year on one screen (the calendar's own zoom-out requirement), same cap as
     * {@link DateRangeUtil#MAX_RANGE_DAYS} - still bounded, not unbounded: an arbitrarily large
     * request is rejected with a clear error rather than made to time out. Was 92 days before
     * the grid grew day/week/month zoom levels; reusing the shared constant now rather than
     * keeping a second, smaller one that would need to track it.
     */
    public static final int MAX_CALENDAR_RANGE_DAYS = DateRangeUtil.MAX_RANGE_DAYS;

    private final RoomRepository roomRepository;
    private final RoomUnitRepository roomUnitRepository;
    private final RoomUnitBlockRepository roomUnitBlockRepository;
    private final BookingSegmentRepository segmentRepository;
    private final RoomUnitMapper roomUnitMapper;
    private final UserRepository userRepository;
    private final MaintenanceTaskRepository maintenanceTaskRepository;
    private final OverstayRule overstayRule;

    public BookingCalendarService(
            RoomRepository roomRepository,
            RoomUnitRepository roomUnitRepository,
            RoomUnitBlockRepository roomUnitBlockRepository,
            BookingSegmentRepository segmentRepository,
            RoomUnitMapper roomUnitMapper,
            UserRepository userRepository,
            MaintenanceTaskRepository maintenanceTaskRepository,
            OverstayRule overstayRule) {
        this.overstayRule = overstayRule;
        this.roomRepository = roomRepository;
        this.roomUnitRepository = roomUnitRepository;
        this.roomUnitBlockRepository = roomUnitBlockRepository;
        this.segmentRepository = segmentRepository;
        this.roomUnitMapper = roomUnitMapper;
        this.userRepository = userRepository;
        this.maintenanceTaskRepository = maintenanceTaskRepository;
    }

    @Transactional(readOnly = true)
    public BookingCalendarResponse getCalendar(LocalDate from, LocalDate to) {
        if (!from.isBefore(to)) {
            throw new BadRequestException("The start date must be before the end date.");
        }
        long rangeDays = ChronoUnit.DAYS.between(from, to);
        if (rangeDays > MAX_CALENDAR_RANGE_DAYS) {
            throw new BadRequestException("Range too large (max " + MAX_CALENDAR_RANGE_DAYS + " days)");
        }

        List<RoomEntity> rooms = roomRepository.findAll();
        List<RoomUnitEntity> allUnits = roomUnitRepository.findAll();
        Map<String, List<RoomUnitEntity>> unitsByRoomId = allUnits.stream().collect(Collectors.groupingBy(RoomUnitEntity::getRoomId));

        List<String> allUnitIds = allUnits.stream().map(RoomUnitEntity::getId).toList();
        List<RoomUnitBlockEntity> blocks = allUnitIds.isEmpty()
                ? List.of()
                : roomUnitBlockRepository.findByFromDateLessThanEqualAndToDateGreaterThanEqual(to.minusDays(1), from);
        Map<String, List<RoomUnitBlockEntity>> blocksByUnitId = blocks.stream().collect(Collectors.groupingBy(RoomUnitBlockEntity::getRoomUnitId));

        List<BookingSegmentEntity> segments = new ArrayList<>(
                segmentRepository.findByBooking_StatusNotAndCheckInLessThanAndCheckOutGreaterThan(BookingStatus.CANCELLED, to, from));
        Map<String, List<BookingSegmentEntity>> segmentsByRoomId = segments.stream().collect(Collectors.groupingBy(BookingSegmentEntity::getRoomId));

        // A guest still checked in past checkOut keeps their room through tonight (OverstayRule).
        // Their last segment may have ended before this window, so it's added to the bars here -
        // the grid draws the agreed stay plus the overstay after it, never a moved checkOut.
        Map<String, OverstayRule.Overstay> overstayBySegmentId = overstayRule.current().stream()
                .filter(o -> o.overlaps(from, to))
                .collect(Collectors.toMap(o -> o.lastSegment().getId(), o -> o, (a, b) -> a));
        Set<String> listedSegmentIds = segments.stream().map(BookingSegmentEntity::getId).collect(Collectors.toSet());
        overstayBySegmentId.values().stream()
                .filter(o -> !listedSegmentIds.contains(o.lastSegment().getId()))
                .forEach(o -> segments.add(o.lastSegment()));
        Map<String, List<OverstayRule.Overstay>> overstaysByRoomId =
                overstayBySegmentId.values().stream().collect(Collectors.groupingBy(OverstayRule.Overstay::roomId));

        // A guest whose new room is not picked sleeps tonight in the room of an earlier part (OverstayRule): that bar is
        // listed too, so the grid can draw the night in its row. Not counted - the type's count has the night already.
        Map<String, OverstayRule.WaitingGuest> waitingBySegmentId = overstayRule.waitingTonight().stream()
                .filter(w -> !w.night().isBefore(from) && w.night().isBefore(to))
                .collect(Collectors.toMap(w -> w.heldIn().getId(), w -> w, (a, b) -> a));
        Set<String> shownSegmentIds = segments.stream().map(BookingSegmentEntity::getId).collect(Collectors.toSet());
        waitingBySegmentId.values().stream()
                .filter(w -> !shownSegmentIds.contains(w.heldIn().getId()))
                .forEach(w -> segments.add(w.heldIn()));

        // segmentCount on each CalendarBooking is the *whole* booking's segment count, not just
        // how many fall inside [from, to) - the grid needs to know "has this booking ever been
        // relocated" (to decide whether drag-resize/move is offered) even when only one of its
        // segments is visible in the current view.
        List<String> bookingIds = segments.stream().map(BookingSegmentEntity::getBookingId).distinct().toList();
        Map<String, Long> segmentCountByBookingId = bookingIds.isEmpty()
                ? Map.of()
                : segmentRepository.findByBookingIdIn(bookingIds).stream()
                        .collect(Collectors.groupingBy(BookingSegmentEntity::getBookingId, Collectors.counting()));

        List<LocalDate> days = DateRangeUtil.eachDateInRange(from, to.minusDays(1));

        List<RoomTypeCalendar> roomTypes = rooms.stream()
                .sorted(Comparator.comparing(RoomEntity::getName, NaturalOrder.INSTANCE))
                .map(room -> toRoomTypeCalendar(room, unitsByRoomId.getOrDefault(room.getId(), List.of()),
                        segmentsByRoomId.getOrDefault(room.getId(), List.of()), overstaysByRoomId.getOrDefault(room.getId(), List.of()),
                        blocksByUnitId, days))
                .toList();

        List<CalendarBooking> calendarBookings = segments.stream()
                .sorted(Comparator.comparing(BookingSegmentEntity::getCheckIn))
                .map(s -> toCalendarBooking(
                        s,
                        segmentCountByBookingId.getOrDefault(s.getBookingId(), 1L).intValue(),
                        overstayBySegmentId.get(s.getId()),
                        waitingBySegmentId.get(s.getId())))
                .toList();

        List<RoomUnitBlock> blockDtos = toBlockDtos(blocks);

        return new BookingCalendarResponse(from.toString(), to.toString(), roomTypes, calendarBookings, blockDtos);
    }

    /**
     * Batched, not one query per block - the calendar can show a whole year at once, and a block
     * spans however many rows are on screen. Same enrichment {@link RoomUnitService#listBlocks}
     * does for its own read, kept independent (a different repository set, a different service)
     * rather than forcing a shared dependency between two services that otherwise have nothing to
     * do with each other, for the sake of one private helper.
     */
    private List<RoomUnitBlock> toBlockDtos(List<RoomUnitBlockEntity> blocks) {
        Set<String> creatorIds = blocks.stream().map(RoomUnitBlockEntity::getCreatedByUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> emailByUserId =
                userRepository.findAllById(creatorIds).stream().collect(Collectors.toMap(UserEntity::getId, UserEntity::getEmail));

        List<String> blockIds = blocks.stream().map(RoomUnitBlockEntity::getId).toList();
        Map<String, RoomUnitBlockMaintenanceTask> taskByBlockId = maintenanceTaskRepository.findByBlockIdIn(blockIds).stream()
                .collect(Collectors.toMap(
                        MaintenanceTaskEntity::getBlockId,
                        t -> new RoomUnitBlockMaintenanceTask(t.getId(), t.getDescription(), t.getStatus()),
                        (a, b) -> a));

        return blocks.stream()
                .map(b -> roomUnitMapper.toDto(
                        b, b.getCreatedByUserId() != null ? emailByUserId.get(b.getCreatedByUserId()) : null, taskByBlockId.get(b.getId())))
                .toList();
    }

    private RoomTypeCalendar toRoomTypeCalendar(
            RoomEntity room,
            List<RoomUnitEntity> units,
            List<BookingSegmentEntity> roomSegments,
            List<OverstayRule.Overstay> roomOverstays,
            Map<String, List<RoomUnitBlockEntity>> blocksByUnitId,
            List<LocalDate> days) {
        List<RoomUnitEntity> activeUnits = units.stream().filter(RoomUnitEntity::isActive).toList();

        List<RoomTypeDailyAvailability> dailyAvailable = days.stream()
                .map(date -> {
                    long blockedUnitsToday = activeUnits.stream()
                            .filter(u -> blocksByUnitId.getOrDefault(u.getId(), List.of()).stream()
                                    .anyMatch(b -> !date.isBefore(b.getFromDate()) && !date.isAfter(b.getToDate())))
                            .count();
                    long bookedToday =
                            roomSegments.stream().filter(s -> !date.isBefore(s.getCheckIn()) && date.isBefore(s.getCheckOut())).count()
                                    + roomOverstays.stream().filter(o -> o.covers(date)).count();
                    int available = InventoryMath.availableCount(activeUnits.size(), (int) blockedUnitsToday, (int) bookedToday);
                    return new RoomTypeDailyAvailability(date.toString(), available);
                })
                .toList();

        List<com.sunsetbeach.model.RoomUnit> roomUnitDtos = units.stream()
                .sorted(Comparator.comparing(RoomUnitEntity::getLabel, NaturalOrder.INSTANCE))
                .map(roomUnitMapper::toDto)
                .toList();

        return new RoomTypeCalendar(room.getId(), room.getName(), roomUnitDtos, dailyAvailable);
    }

    /** One bar per *segment* - see {@code CalendarBooking}'s schema description for why. */
    private static CalendarBooking toCalendarBooking(
            BookingSegmentEntity s, int segmentCount, OverstayRule.Overstay overstay, OverstayRule.WaitingGuest waiting) {
        CalendarBooking dto = new CalendarBooking(
                s.getId(),
                s.getBookingId(),
                s.getRoomId(),
                s.getRoomUnitId(),
                s.getBooking().getGuestName(),
                s.getCheckIn().toString(),
                s.getCheckOut().toString(),
                s.getBooking().getStatus(),
                PriceFormat.asDecimalString(s.getTotalPrice()),
                segmentCount);
        if (overstay != null) {
            dto.setOverstayUntil(overstay.toExclusive().toString());
        }
        if (waiting != null) {
            dto.setWaitingForRoomNight(waiting.night().toString());
        }
        if (s.getBooking().getOccupancyStatus() == OccupancyStatus.CHECKED_OUT) {
            dto.setCheckedOut(true);
        }
        return dto;
    }
}
