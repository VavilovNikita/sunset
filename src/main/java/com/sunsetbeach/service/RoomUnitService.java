package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.MaintenanceTaskEntity;
import com.sunsetbeach.entity.RoomUnitBlockEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.RoomUnitMapper;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.HousekeepingStatus;
import com.sunsetbeach.model.RoomUnit;
import com.sunsetbeach.model.RoomUnitBlock;
import com.sunsetbeach.model.RoomUnitBlockAffectedBooking;
import com.sunsetbeach.model.RoomUnitBlockInput;
import com.sunsetbeach.model.RoomUnitBlockMaintenanceTask;
import com.sunsetbeach.model.RoomUnitBlockResult;
import com.sunsetbeach.model.RoomUnitInput;
import com.sunsetbeach.model.RoomUnitPositionInput;
import com.sunsetbeach.model.RoomUnitUpdateInput;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.MaintenanceTaskRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitBlockRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.util.NaturalOrder;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomUnitService {

    private final RoomRepository roomRepository;
    private final RoomUnitRepository roomUnitRepository;
    private final RoomUnitBlockRepository roomUnitBlockRepository;
    private final BookingSegmentRepository segmentRepository;
    private final BookingRepository bookingRepository;
    private final RoomUnitMapper roomUnitMapper;
    private final AuditLogService auditLogService;
    private final UserRepository userRepository;
    private final MaintenanceTaskRepository maintenanceTaskRepository;
    private final Clock clock;
    private final OverstayRule overstayRule;
    private final NotificationEvents notificationEvents;

    public RoomUnitService(
            RoomRepository roomRepository,
            RoomUnitRepository roomUnitRepository,
            RoomUnitBlockRepository roomUnitBlockRepository,
            BookingSegmentRepository segmentRepository,
            BookingRepository bookingRepository,
            RoomUnitMapper roomUnitMapper,
            AuditLogService auditLogService,
            UserRepository userRepository,
            MaintenanceTaskRepository maintenanceTaskRepository,
            NotificationEvents notificationEvents,
            Clock clock,
            OverstayRule overstayRule) {
        this.overstayRule = overstayRule;
        this.clock = clock;
        this.notificationEvents = notificationEvents;
        this.roomRepository = roomRepository;
        this.roomUnitRepository = roomUnitRepository;
        this.roomUnitBlockRepository = roomUnitBlockRepository;
        this.segmentRepository = segmentRepository;
        this.bookingRepository = bookingRepository;
        this.roomUnitMapper = roomUnitMapper;
        this.auditLogService = auditLogService;
        this.userRepository = userRepository;
        this.maintenanceTaskRepository = maintenanceTaskRepository;
    }

    @Transactional(readOnly = true)
    public List<RoomUnit> list(String roomId) {
        List<RoomUnitEntity> entities = roomId != null ? roomUnitRepository.findByRoomId(roomId) : roomUnitRepository.findAll();
        return entities.stream().sorted(Comparator.comparing(RoomUnitEntity::getLabel, NaturalOrder.INSTANCE)).map(roomUnitMapper::toDto).toList();
    }

    @Transactional
    public RoomUnit create(RoomUnitInput input) {
        if (!roomRepository.existsById(input.getRoomId())) {
            throw new BadRequestException("Room not found");
        }

        requireLabelFree(input.getLabel(), null);
        RoomUnitEntity entity = new RoomUnitEntity();
        roomUnitMapper.applyInput(entity, input);
        RoomUnitEntity saved;
        try {
            // flush so @CreationTimestamp (populated at insert time) is on the object before mapping,
            // and so the label's unique-constraint violation (if any) surfaces here, not later.
            saved = roomUnitRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This label is already in use by another room.");
        }
        auditLogService.record(AuditAction.ROOM_UNIT_CREATED, AuditEntityType.ROOM_UNIT, saved.getId(), "Room unit " + saved.getLabel() + " created");
        return roomUnitMapper.toDto(saved);
    }

    /** A label is unique ignoring case and spaces ("Q1" = "q1"); V143's index holds it under a race. */
    private void requireLabelFree(String label, String excludeId) {
        if (label != null && roomUnitRepository.existsByNormalizedLabel(label, excludeId)) {
            throw new ConflictException("This label is already in use by another room.");
        }
    }

    @Transactional
    public RoomUnit update(String id, RoomUnitUpdateInput input) {
        RoomUnitEntity entity = findEntity(id);
        String oldLabel = entity.getLabel();
        boolean oldActive = entity.isActive();

        if (entity.isActive() && !input.getIsActive()) {
            if (hasUpcomingBooking(id)) {
                throw new ConflictException("Room " + entity.getLabel() + " has an upcoming booking assigned and can't be deactivated.");
            }
            requireNobodyInIt(entity, "deactivated");
        }

        requireLabelFree(input.getLabel(), id);
        roomUnitMapper.applyUpdate(entity, input);
        RoomUnitEntity saved;
        try {
            saved = roomUnitRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This label is already in use by another room.");
        }

        StringBuilder summary = new StringBuilder("Room unit ").append(oldLabel).append(" updated");
        if (!Objects.equals(oldLabel, saved.getLabel())) {
            summary.append(" (renamed to ").append(saved.getLabel()).append(")");
        }
        if (oldActive != saved.isActive()) {
            summary.append(saved.isActive() ? "; reactivated" : "; deactivated");
        }
        auditLogService.record(AuditAction.ROOM_UNIT_UPDATED, AuditEntityType.ROOM_UNIT, saved.getId(), summary.toString());

        return roomUnitMapper.toDto(saved);
    }

    /**
     * Independent of {@link #update} (label/isActive, MANAGER+) and of {@link #createBlock}
     * (which pulls a unit off sale for a written reason) - see {@code HousekeepingStatus}'s own
     * description. CASHIER+ on the backend (a deliberately lower bar than the rest of
     * {@code /room-units/**}), since front desk is who actually needs to flip this day to day.
     */
    @Transactional
    public RoomUnit updateHousekeeping(String id, HousekeepingStatus status) {
        RoomUnitEntity entity = findEntity(id);
        HousekeepingStatus old = entity.getHousekeepingStatus();
        entity.setHousekeepingStatus(status);
        RoomUnitEntity saved = roomUnitRepository.saveAndFlush(entity);

        if (old != saved.getHousekeepingStatus()) {
            auditLogService.record(
                    AuditAction.ROOM_UNIT_HOUSEKEEPING_CHANGED,
                    AuditEntityType.ROOM_UNIT,
                    saved.getId(),
                    "Room " + saved.getLabel() + " marked " + saved.getHousekeepingStatus().getValue().toLowerCase());
        }
        return roomUnitMapper.toDto(saved);
    }

    /**
     * Batch: the manager's property-map editor drags several rooms around and saves once, so
     * this applies the whole array in one transaction rather than one request per drag. Every
     * entry is validated (paired nulls, `roomUnitId` exists) before any write happens - the same
     * all-or-nothing approach as {@code RoomService.uploadImages}. Independent of {@link #update}
     * and {@link #updateHousekeeping} - same reasoning as those two staying apart from each
     * other, a position is neither the label/isActive flag nor the cleaning state.
     */
    @Transactional
    public List<RoomUnit> savePositions(List<RoomUnitPositionInput> inputs) {
        for (RoomUnitPositionInput input : inputs) {
            BigDecimal x = input.getPositionX().orElse(null);
            BigDecimal y = input.getPositionY().orElse(null);
            if ((x == null) != (y == null)) {
                throw ValidationException.field("positionY", "positionX and positionY must both be set or both be null");
            }
            // Bean Validation's @DecimalMin/@DecimalMax on the DTO already enforce this at the
            // HTTP boundary, but this service doesn't only ever get called through that path -
            // re-checking here means the rule holds regardless of caller, not just the generated
            // controller wiring.
            if (outOfRange(x)) {
                throw ValidationException.field("positionX", "The horizontal position must be between 0 and 1");
            }
            if (outOfRange(y)) {
                throw ValidationException.field("positionY", "The vertical position must be between 0 and 1");
            }
        }

        List<String> ids = inputs.stream().map(RoomUnitPositionInput::getRoomUnitId).toList();
        Map<String, RoomUnitEntity> entitiesById =
                roomUnitRepository.findAllById(ids).stream().collect(Collectors.toMap(RoomUnitEntity::getId, e -> e));
        for (String id : ids) {
            if (!entitiesById.containsKey(id)) {
                throw new BadRequestException("Unknown room unit: " + id);
            }
        }

        List<RoomUnitEntity> saved = new ArrayList<>();
        for (RoomUnitPositionInput input : inputs) {
            RoomUnitEntity entity = entitiesById.get(input.getRoomUnitId());
            BigDecimal newX = input.getPositionX().orElse(null);
            BigDecimal newY = input.getPositionY().orElse(null);
            boolean changed = !positionEquals(entity.getPositionX(), newX) || !positionEquals(entity.getPositionY(), newY);

            entity.setPositionX(newX);
            entity.setPositionY(newY);
            RoomUnitEntity savedEntity = roomUnitRepository.save(entity);
            saved.add(savedEntity);

            if (changed) {
                auditLogService.record(
                        AuditAction.ROOM_UNIT_POSITION_UPDATED,
                        AuditEntityType.ROOM_UNIT,
                        savedEntity.getId(),
                        newX == null
                                ? "Room " + savedEntity.getLabel() + " removed from the property map"
                                : "Room " + savedEntity.getLabel() + " placed on the property map");
            }
        }
        roomUnitRepository.flush();
        return saved.stream().map(roomUnitMapper::toDto).toList();
    }

    private static boolean outOfRange(BigDecimal value) {
        return value != null && (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0);
    }

    /** Scale-insensitive comparison - "0.5" from a request body and "0.5000" round-tripped through numeric(5,4) are the same position. */
    private static boolean positionEquals(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.compareTo(b) == 0;
    }

    @Transactional
    public void delete(String id) {
        RoomUnitEntity entity = findEntity(id);
        if (hasUpcomingBooking(id)) {
            throw new ConflictException("Room " + entity.getLabel() + " has an upcoming booking assigned and can't be deleted.");
        }
        requireNobodyInIt(entity, "deleted");
        try {
            // Backstop for a unit that still has *past* (checked-out) bookings pointing at it -
            // hasUpcomingBooking only screens out future commitments, but Booking.roomUnitId's
            // FK is RESTRICT either way, so history is preserved rather than silently orphaned.
            roomUnitRepository.delete(entity);
            roomUnitRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Room " + entity.getLabel() + " has bookings on record and can't be deleted.");
        }
        auditLogService.record(AuditAction.ROOM_UNIT_DELETED, AuditEntityType.ROOM_UNIT, id, "Room unit " + entity.getLabel() + " deleted");
    }

    /** A non-cancelled booking assigned to this unit whose stay hasn't ended yet - deactivating/deleting would silently orphan it. */
    /** A guest can be in a room no segment holds from today on: due out, overdue, or not yet given their new room. */
    private void requireNobodyInIt(RoomUnitEntity unit, String what) {
        overstayRule.inHouseByRoomUnit().getOrDefault(unit.getId(), List.of()).stream().findFirst().ifPresent(guest -> {
            throw new ConflictException("Room " + unit.getLabel() + " has a guest checked into it (" + guest.booking().getGuestName()
                    + ") and can't be " + what + ".");
        });
    }

    private boolean hasUpcomingBooking(String roomUnitId) {
        return segmentRepository.existsByRoomUnitIdAndBooking_StatusNotAndCheckOutGreaterThan(roomUnitId, BookingStatus.CANCELLED, LocalDate.now(clock));
    }

    @Transactional(readOnly = true)
    public List<RoomUnitBlock> listBlocks(String roomUnitId) {
        findEntity(roomUnitId);
        return toBlockDtos(roomUnitBlockRepository.findByRoomUnitId(roomUnitId));
    }

    /**
     * Batched, not one query per block - the same "resolve creator email + linked task in one
     * pass" enrichment {@link com.sunsetbeach.service.BookingCalendarService} does for the
     * calendar's own block segments, reused here so a block looks the same regardless of which
     * endpoint returned it.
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

    /**
     * Warn-don't-block, matching {@link BookingOccupancyService#checkIn}: the block is created
     * (and returned) even when it overlaps a booking, with {@link RoomUnitBlockResult#getWarning()}
     * set instead of a rejection. Overlap is computed from {@link BookingSegmentEntity} (the
     * source of truth for which unit a booking occupies on which dates - see {@link
     * AvailabilityService#computeInventory}), not {@link BookingEntity}'s own summary
     * checkIn/checkOut, even though the warning lists the *booking's* summary fields once a
     * bookingId is known to be affected.
     */
    @Transactional
    public RoomUnitBlockResult createBlock(String roomUnitId, RoomUnitBlockInput input, String actorUserId) {
        RoomUnitEntity unit = lockForBlock(roomUnitId);

        LocalDate fromDate = LocalDate.parse(input.getFromDate());
        LocalDate toDate = LocalDate.parse(input.getToDate());
        if (fromDate.isAfter(toDate)) {
            throw ValidationException.field("toDate", "The first day must not be after the last day");
        }
        if (toDate.isBefore(LocalDate.now(clock))) {
            throw ValidationException.field("toDate", "The last day has already passed - a block must still cover today or a later day");
        }
        requireNotBlockedAlready(unit, fromDate, toDate, null);

        RoomUnitBlockEntity entity = new RoomUnitBlockEntity();
        entity.setRoomUnitId(roomUnitId);
        entity.setFromDate(fromDate);
        entity.setToDate(toDate);
        entity.setReason(input.getReason().trim());
        entity.setCreatedByUserId(actorUserId);
        // Who must close it. Omitted means ENGINEER (a block made from an engineer's task, or the common case).
        entity.setResponsibleFunction(input.getResponsibleFunction() == null ? "ENGINEER" : input.getResponsibleFunction().getValue());
        RoomUnitBlockEntity saved = roomUnitBlockRepository.saveAndFlush(entity);
        // Told only after this transaction commits, and never able to fail it.
        notificationEvents.blockCreated(saved.getId());

        List<RoomUnitBlockAffectedBooking> affectedBookings = findAffectedBookings(roomUnitId, fromDate, toDate);
        List<RoomUnitBlockAffectedBooking> affectedUnassignedBookings = findAffectedUnassignedBookings(unit.getRoomId(), fromDate, toDate);
        String warning = buildWarning(affectedBookings, affectedUnassignedBookings);

        auditLogService.record(
                AuditAction.ROOM_UNIT_BLOCK_CREATED,
                AuditEntityType.ROOM_UNIT,
                roomUnitId,
                "Room " + unit.getLabel() + " blocked " + DateText.date(fromDate) + " to " + DateText.date(toDate) + " (" + entity.getReason() + ")"
                        + (affectedBookings.isEmpty() ? "" : " - overlaps " + affectedBookings.size() + " booking(s) assigned to this room")
                        + (affectedUnassignedBookings.isEmpty()
                                ? ""
                                : " - overlaps " + affectedUnassignedBookings.size() + " unassigned booking(s) of this room type"));

        // A freshly created block never has a maintenance task yet - one can only be linked
        // afterward (see RoomUnitMapper#toDto's own comment).
        String createdByEmail = actorUserId != null ? userRepository.findById(actorUserId).map(UserEntity::getEmail).orElse(null) : null;
        return new RoomUnitBlockResult(roomUnitMapper.toDto(saved, createdByEmail, null), warning, affectedBookings, affectedUnassignedBookings);
    }

    /**
     * A block that is still to end (today included) lasts until {@code newToDate} instead - a repair that takes longer
     * than guessed. Same rules and warning as a new block, asked about the added days only. One that has run out is not
     * stretched over the days the room was on sale: a new block is made for it.
     */
    @Transactional
    public RoomUnitBlockResult extendBlock(String roomUnitId, String blockId, LocalDate newToDate) {
        RoomUnitEntity unit = lockForBlock(roomUnitId);
        RoomUnitBlockEntity block = roomUnitBlockRepository.findByIdAndRoomUnitId(blockId, roomUnitId)
                .orElseThrow(() -> new NotFoundException("Room unit or block not found"));
        LocalDate oldToDate = block.getToDate();
        if (oldToDate.isBefore(LocalDate.now(clock))) {
            throw new ConflictException("The block ended " + DateText.date(oldToDate) + " and the room is back on sale - block the room again instead.");
        }
        if (!newToDate.isAfter(oldToDate)) {
            throw ValidationException.field("toDate", "The room is already blocked until " + DateText.date(oldToDate) + " - choose a later day");
        }
        LocalDate firstAdded = oldToDate.plusDays(1);
        requireNotBlockedAlready(unit, firstAdded, newToDate, blockId);
        block.setToDate(newToDate);
        RoomUnitBlockEntity saved = roomUnitBlockRepository.saveAndFlush(block);

        List<RoomUnitBlockAffectedBooking> affectedBookings = findAffectedBookings(roomUnitId, firstAdded, newToDate);
        List<RoomUnitBlockAffectedBooking> affectedUnassignedBookings = findAffectedUnassignedBookings(unit.getRoomId(), firstAdded, newToDate);
        auditLogService.record(
                AuditAction.ROOM_UNIT_BLOCK_CREATED,
                AuditEntityType.ROOM_UNIT,
                roomUnitId,
                "Block on room " + unit.getLabel() + " extended from " + DateText.date(oldToDate) + " to " + DateText.date(newToDate) + " (" + saved.getReason() + ")"
                        + (affectedBookings.isEmpty() ? "" : " - overlaps " + affectedBookings.size() + " booking(s) assigned to this room"));
        String createdByEmail = saved.getCreatedByUserId() != null ? userRepository.findById(saved.getCreatedByUserId()).map(UserEntity::getEmail).orElse(null) : null;
        return new RoomUnitBlockResult(
                roomUnitMapper.toDto(saved, createdByEmail, null), buildWarning(affectedBookings, affectedUnassignedBookings), affectedBookings, affectedUnassignedBookings);
    }

    /** The unit's row, locked: two blocks of one room can't both find its days free. */
    private RoomUnitEntity lockForBlock(String roomUnitId) {
        return roomUnitRepository.findByIdForUpdate(roomUnitId).orElseThrow(() -> new NotFoundException("Room unit not found"));
    }

    /** Two blocks over one day mean that lifting one leaves the room off sale for a reason nobody sees. */
    private void requireNotBlockedAlready(RoomUnitEntity unit, LocalDate fromDate, LocalDate toDate, String exceptBlockId) {
        roomUnitBlockRepository
                .findByRoomUnitIdAndFromDateLessThanEqualAndToDateGreaterThanEqualOrderByFromDateAsc(unit.getId(), toDate, fromDate).stream()
                .filter(b -> !b.getId().equals(exceptBlockId))
                .findFirst()
                .ifPresent(b -> {
                    throw new ConflictException("Room " + unit.getLabel() + " is already blocked from " + DateText.date(b.getFromDate()) + " to "
                            + DateText.date(b.getToDate()) + " (" + b.getReason() + "). Choose other days, or remove that block first.");
                });
    }

    private static String buildWarning(List<RoomUnitBlockAffectedBooking> affectedBookings, List<RoomUnitBlockAffectedBooking> affectedUnassignedBookings) {
        if (affectedBookings.isEmpty() && affectedUnassignedBookings.isEmpty()) {
            return null;
        }
        StringBuilder warning = new StringBuilder();
        if (!affectedBookings.isEmpty()) {
            warning.append("This room has ").append(affectedBookings.size()).append(affectedBookings.size() == 1 ? " booking" : " bookings").append(" during the blocked range");
        }
        if (!affectedUnassignedBookings.isEmpty()) {
            if (!warning.isEmpty()) {
                warning.append(", and ");
            }
            warning
                    .append(affectedUnassignedBookings.size())
                    .append(affectedUnassignedBookings.size() == 1 ? " unassigned booking of this room type overlaps" : " unassigned bookings of this room type overlap")
                    .append(" it too - one fewer unit may not be enough for them");
        }
        warning.append(" - the block does not cancel or move any of them.");
        return warning.toString();
    }

    /**
     * {@code toDate} is passed where the finder's parameter name says {@code blockToDate} (and
     * {@code fromDate} for {@code blockFromDate}) - see
     * {@link BookingSegmentRepository#findByRoomUnitIdAndBooking_StatusNotAndCheckInLessThanEqualAndCheckOutGreaterThan}
     * for why this is {@code <=}/{@code >}, not the booking-vs-booking finders' {@code <}/{@code >}.
     */
    private List<RoomUnitBlockAffectedBooking> findAffectedBookings(String roomUnitId, LocalDate fromDate, LocalDate toDate) {
        List<BookingSegmentEntity> overlapping = segmentRepository
                .findByRoomUnitIdAndBooking_StatusNotAndCheckInLessThanEqualAndCheckOutGreaterThan(
                        roomUnitId, BookingStatus.CANCELLED, toDate, fromDate);
        List<RoomUnitBlockAffectedBooking> affected = new ArrayList<>(toAffectedBookings(overlapping));
        // A guest still in the room past check-out, or because their new one is not picked: no segment says they are in it.
        LocalDate today = LocalDate.now(clock);
        if (!fromDate.isAfter(today) && !toDate.isBefore(today)) {
            overstayRule.inHouseByRoomUnit().getOrDefault(roomUnitId, List.of()).stream()
                    .filter(g -> g.awaitingRoom() || g.overdue())
                    .map(OverstayRule.InHouseGuest::booking)
                    .filter(b -> affected.stream().noneMatch(a -> a.getBookingId().equals(b.getId())))
                    .forEach(b -> affected.add(new RoomUnitBlockAffectedBooking(
                            b.getId(), b.getGuestName(), b.getCheckIn().toString(), b.getCheckOut().toString(), b.getStatus())));
        }
        return affected;
    }

    /**
     * Same overlap rule as {@link #findAffectedBookings}, but type-level (by {@code roomId}, this
     * unit's room type) and restricted to bookings with no unit assigned yet - see {@link
     * BookingSegmentRepository#findByRoomIdAndRoomUnitIdIsNullAndBooking_StatusNotAndCheckInLessThanEqualAndCheckOutGreaterThan}.
     * These bookings don't occupy this specific unit, but blocking one more unit of the type can
     * leave too few free for them - the same oversell the availability engine already models by
     * not clamping {@code availableCount} at zero.
     */
    private List<RoomUnitBlockAffectedBooking> findAffectedUnassignedBookings(String roomId, LocalDate fromDate, LocalDate toDate) {
        List<BookingSegmentEntity> overlapping = segmentRepository
                .findByRoomIdAndRoomUnitIdIsNullAndBooking_StatusNotAndCheckInLessThanEqualAndCheckOutGreaterThan(
                        roomId, BookingStatus.CANCELLED, toDate, fromDate);
        return toAffectedBookings(overlapping);
    }

    private List<RoomUnitBlockAffectedBooking> toAffectedBookings(List<BookingSegmentEntity> overlapping) {
        List<String> bookingIds = overlapping.stream().map(BookingSegmentEntity::getBookingId).distinct().toList();

        return bookingIds.stream()
                .map(id -> bookingRepository.findById(id).orElseThrow(() -> new NotFoundException("Booking not found")))
                .map(b -> new RoomUnitBlockAffectedBooking(
                        b.getId(), b.getGuestName(), b.getCheckIn().toString(), b.getCheckOut().toString(), b.getStatus()))
                .toList();
    }

    @Transactional
    public void deleteBlock(String roomUnitId, String blockId) {
        RoomUnitBlockEntity block = roomUnitBlockRepository.findByIdAndRoomUnitId(blockId, roomUnitId)
                .orElseThrow(() -> new NotFoundException("Room unit or block not found"));
        roomUnitBlockRepository.delete(block);

        RoomUnitEntity unit = findEntity(roomUnitId);
        auditLogService.record(
                AuditAction.ROOM_UNIT_BLOCK_DELETED,
                AuditEntityType.ROOM_UNIT,
                roomUnitId,
                "Block on room " + unit.getLabel() + " (" + DateText.date(block.getFromDate()) + " to " + DateText.date(block.getToDate()) + ") removed");
    }

    private RoomUnitEntity findEntity(String id) {
        return roomUnitRepository.findById(id).orElseThrow(() -> new NotFoundException("Room unit not found"));
    }
}
