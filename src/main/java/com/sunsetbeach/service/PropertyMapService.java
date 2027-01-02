package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.MaintenanceTaskEntity;
import com.sunsetbeach.entity.PropertyMapEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitBlockEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.mapper.BookingMapper;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.MaintenanceTaskStatus;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.PendingRoomMove;
import com.sunsetbeach.model.PropertyMap;
import com.sunsetbeach.model.PropertyMapActiveBlock;
import com.sunsetbeach.model.PropertyMapArrivalWithoutRoom;
import com.sunsetbeach.model.PropertyMapCurrentBooking;
import com.sunsetbeach.model.PropertyMapHeldTonight;
import com.sunsetbeach.model.PropertyMapMaintenanceTask;
import com.sunsetbeach.model.PropertyMapUnit;
import com.sunsetbeach.model.PropertyMapWaitingArrival;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.MaintenanceTaskRepository;
import com.sunsetbeach.repository.PropertyMapRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitBlockRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.util.NaturalOrder;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * The front desk's visual map of the property - see the PropertyMap tag description in
 * openapi.yaml for what this screen is for and how it relates to TodayBoard/the booking
 * calendar. Reuses, rather than re-derives: {@link BookingFolioCalculator} for
 * the debt figure, {@link ImageUploadValidator} for the upload mechanism (same as
 * {@code RoomService.uploadImages}), and {@code BookingRepository}'s existing occupancy queries
 * (the same ones {@code BookingOccupancyService#getTodayBoard} uses) rather than new bespoke
 * repository methods.
 */
@Service
public class PropertyMapService {

    // Single row - see V29__property_map.sql.
    private static final String SINGLETON_ID = "default";

    private final RoomUnitRepository roomUnitRepository;
    private final RoomRepository roomRepository;
    private final RoomUnitBlockRepository roomUnitBlockRepository;
    private final BookingRepository bookingRepository;
    private final BookingFolioCalculator folioCalculator;
    private final PropertyMapRepository propertyMapRepository;
    private final MaintenanceTaskRepository maintenanceTaskRepository;
    private final ImageUploadValidator imageUploadValidator;
    private final AuditLogService auditLogService;
    private final Path uploadsRoot;
    private final Clock clock;
    private final OverstayRule overstayRule;
    private final BookingSegmentRepository segmentRepository;

    public PropertyMapService(
            RoomUnitRepository roomUnitRepository,
            RoomRepository roomRepository,
            RoomUnitBlockRepository roomUnitBlockRepository,
            BookingRepository bookingRepository,
            BookingFolioCalculator folioCalculator,
            PropertyMapRepository propertyMapRepository,
            MaintenanceTaskRepository maintenanceTaskRepository,
            ImageUploadValidator imageUploadValidator,
            AuditLogService auditLogService,
            Clock clock,
            OverstayRule overstayRule,
            BookingSegmentRepository segmentRepository,
            @Value("${app.uploads.root}") String uploadsRoot) {
        this.overstayRule = overstayRule;
        this.segmentRepository = segmentRepository;
        this.clock = clock;
        this.roomUnitRepository = roomUnitRepository;
        this.roomRepository = roomRepository;
        this.roomUnitBlockRepository = roomUnitBlockRepository;
        this.bookingRepository = bookingRepository;
        this.folioCalculator = folioCalculator;
        this.propertyMapRepository = propertyMapRepository;
        this.maintenanceTaskRepository = maintenanceTaskRepository;
        this.imageUploadValidator = imageUploadValidator;
        this.auditLogService = auditLogService;
        this.uploadsRoot = Path.of(uploadsRoot);
    }

    @Transactional(readOnly = true)
    public PropertyMap get() {
        List<RoomUnitEntity> units = roomUnitRepository.findAll().stream()
                .sorted(Comparator.comparing(RoomUnitEntity::getLabel, NaturalOrder.INSTANCE)).toList();
        Map<String, String> unitLabels = units.stream().collect(Collectors.toMap(RoomUnitEntity::getId, RoomUnitEntity::getLabel));
        Map<String, String> roomNames = roomRepository.findAll().stream().collect(Collectors.toMap(RoomEntity::getId, RoomEntity::getName));

        List<String> unitIds = units.stream().map(RoomUnitEntity::getId).toList();
        LocalDate today = LocalDate.now(clock);

        // Currently in-house, each under the room they are in today (not the booking's last room: a move planned for a
        // later night has not happened). Check-in's own question, so the map and the 409 can't disagree.
        Map<String, List<OverstayRule.InHouseGuest>> inHouse = overstayRule.inHouseByRoomUnit();

        // Expected to check in today, not checked in yet, under the room they would walk into today. In a unit that is
        // already occupied they are not the "current" booking but the one waiting for it (see toUnitDto).
        List<BookingEntity> arrivals =
                bookingRepository.findByOccupancyStatusAndStatusNotAndCheckInIs(OccupancyStatus.EXPECTED, BookingStatus.CANCELLED, today);
        Map<String, List<BookingSegmentEntity>> arrivalSegments = arrivals.isEmpty()
                ? Map.of()
                : segmentRepository.findByBookingIdIn(arrivals.stream().map(BookingEntity::getId).toList()).stream()
                        .collect(Collectors.groupingBy(BookingSegmentEntity::getBookingId));
        Map<String, BookingEntity> arrivingTodayByUnit = new HashMap<>();
        // An arrival whose first nights have no room is under no tile; the screen lists them to be given one.
        List<PropertyMapArrivalWithoutRoom> withoutRoom = new ArrayList<>();
        arrivals.stream().sorted(Comparator.comparing(BookingEntity::getGuestName).thenComparing(BookingEntity::getId)).forEach(b -> {
            List<BookingSegmentEntity> own = arrivalSegments.getOrDefault(b.getId(), List.of());
            String unitId = OverstayRule.unitOn(b, own, today, clock);
            if (unitId != null) {
                arrivingTodayByUnit.putIfAbsent(unitId, b);
            }
            BookingMapper.checkInRoomNeeded(b, own, roomNames::get, today)
                    .ifPresent(needed -> withoutRoom.add(new PropertyMapArrivalWithoutRoom(b.getId(), b.getGuestName(), needed)));
        });

        // Same repository method + single-day-range trick AvailabilityService#computeInventory
        // already uses to find blocks covering one date - no new query needed.
        List<RoomUnitBlockEntity> blocksToday = unitIds.isEmpty()
                ? List.of()
                : roomUnitBlockRepository.findByRoomUnitIdInAndFromDateLessThanEqualAndToDateGreaterThanEqual(unitIds, today, today);
        Map<String, RoomUnitBlockEntity> blockByUnit =
                blocksToday.stream().collect(Collectors.toMap(RoomUnitBlockEntity::getRoomUnitId, b -> b, (a, b) -> a));

        Map<String, PropertyMapMaintenanceTask> openTaskByUnit = computeOpenTaskByUnit(today);

        // The guest each tile stands for; one guest to a tile: of two, the one who was moved in, with the warning that names
        // the other. What they owe and where their stay goes next is read once for all of them.
        Map<String, BookingEntity> checkedInByUnit = new HashMap<>();
        inHouse.keySet().forEach(unitId -> OverstayRule.shownIn(inHouse, unitId).ifPresent(g -> checkedInByUnit.put(unitId, g.booking())));
        Map<String, BookingEntity> shown = new HashMap<>();
        checkedInByUnit.values().forEach(b -> shown.put(b.getId(), b));
        arrivingTodayByUnit.forEach((unitId, b) -> {
            if (!checkedInByUnit.containsKey(unitId)) {
                shown.put(b.getId(), b);
            }
        });
        Map<String, BookingFolioCalculator.FolioBreakdown> folios = folioCalculator.breakdowns(shown.values());
        Map<String, List<BookingSegmentEntity>> shownSegments = shown.isEmpty()
                ? Map.of()
                : segmentRepository.findByBookingIdIn(List.copyOf(shown.keySet())).stream()
                        .sorted(Comparator.comparing(BookingSegmentEntity::getCheckIn))
                        .collect(Collectors.groupingBy(BookingSegmentEntity::getBookingId));
        Function<BookingEntity, PropertyMapCurrentBooking> currentBooking = b -> toCurrentBookingDto(
                b, folios.get(b.getId()).balanceDue(), shownSegments.getOrDefault(b.getId(), List.of()), roomNames, unitLabels, today);

        List<PropertyMapUnit> unitDtos = units.stream()
                .map(unit -> toUnitDto(
                        unit, roomNames, inHouse, checkedInByUnit.get(unit.getId()), arrivingTodayByUnit.get(unit.getId()), currentBooking,
                        blockByUnit, openTaskByUnit))
                .toList();
        Map<String, PropertyMapHeldTonight> heldByUnit = heldTonightByUnit(today);
        unitDtos.stream()
                .filter(unit -> unit.getCurrentBooking() == null)
                .forEach(unit -> unit.setHeldTonight(heldByUnit.get(unit.getRoomUnitId())));

        PropertyMapEntity map = propertyMapRepository.findById(SINGLETON_ID).orElse(null);
        String imagePath = map != null ? map.getImagePath() : null;
        OffsetDateTime imageUpdatedAt = map != null ? TimestampFormat.toUtc(map.getUpdatedAt()) : null;

        return new PropertyMap(imagePath, imageUpdatedAt, unitDtos).arrivalsWithoutRoom(withoutRoom);
    }

    /**
     * The rooms a booking has tonight although its guest is not in the house. Availability counts the nights, not the
     * guest, so such a room is refused to anybody else - the map must not call it free.
     */
    private Map<String, PropertyMapHeldTonight> heldTonightByUnit(LocalDate today) {
        List<BookingSegmentEntity> tonight = segmentRepository
                .findByBooking_StatusNotAndCheckInLessThanAndCheckOutGreaterThan(BookingStatus.CANCELLED, today.plusDays(1), today).stream()
                .filter(segment -> segment.getRoomUnitId() != null)
                .toList();
        Map<String, BookingEntity> bookings = bookingRepository
                .findAllById(tonight.stream().map(BookingSegmentEntity::getBookingId).distinct().toList()).stream()
                .collect(Collectors.toMap(BookingEntity::getId, b -> b));
        Map<String, PropertyMapHeldTonight> held = new HashMap<>();
        for (BookingSegmentEntity segment : tonight) {
            BookingEntity booking = bookings.get(segment.getBookingId());
            if (booking != null && booking.getOccupancyStatus() != OccupancyStatus.CHECKED_IN) {
                held.putIfAbsent(
                        segment.getRoomUnitId(),
                        new PropertyMapHeldTonight(booking.getId(), booking.getGuestName(), heldMessage(booking, segment.getCheckOut())));
            }
        }
        return held;
    }

    private static String heldMessage(BookingEntity booking, LocalDate until) {
        String name = booking.getGuestName();
        String free = " To sell the room, cancel the booking or change its dates.";
        return switch (booking.getOccupancyStatus()) {
            case CHECKED_OUT -> name + " has checked out, but the booking still has this room until " + DateText.date(until) + ".";
            case NO_SHOW -> "Held until " + DateText.date(until) + " by the booking of " + name + ", marked no-show." + free;
            default -> "Held until " + DateText.date(until) + " for " + name + ", who was due on " + DateText.date(booking.getCheckIn())
                    + " and has not arrived." + free;
        };
    }

    private PropertyMapUnit toUnitDto(
            RoomUnitEntity unit,
            Map<String, String> roomNames,
            Map<String, List<OverstayRule.InHouseGuest>> inHouse,
            BookingEntity checkedIn,
            BookingEntity arrival,
            Function<BookingEntity, PropertyMapCurrentBooking> toCurrentBooking,
            Map<String, RoomUnitBlockEntity> blockByUnit,
            Map<String, PropertyMapMaintenanceTask> openTaskByUnit) {
        BookingEntity shown = checkedIn != null ? checkedIn : arrival;
        PropertyMapCurrentBooking currentBooking = shown == null ? null : toCurrentBooking.apply(shown);
        if (checkedIn != null) {
            OverstayRule.roomStillHeld(inHouse, checkedIn.getId())
                    .ifPresent(held -> currentBooking.setRoomStillHeld(BookingMapper.roomStillHeld(held, unit.getLabel())));
        }

        RoomUnitBlockEntity block = blockByUnit.get(unit.getId());
        PropertyMapActiveBlock activeBlock =
                block == null ? null : new PropertyMapActiveBlock(block.getReason(), block.getFromDate().toString(), block.getToDate().toString());

        PropertyMapUnit dto = new PropertyMapUnit(
                unit.getId(),
                unit.getRoomId(),
                roomNames.getOrDefault(unit.getRoomId(), ""),
                unit.getLabel(),
                unit.isActive(),
                unit.getHousekeepingStatus(),
                unit.getPositionX(),
                unit.getPositionY(),
                currentBooking,
                activeBlock,
                openTaskByUnit.get(unit.getId()));
        if (checkedIn != null && arrival != null) {
            dto.waitingArrival(new PropertyMapWaitingArrival(arrival.getId(), arrival.getGuestName()));
        }
        return dto;
    }

    /**
     * One entry per unit that has at least one OPEN/IN_PROGRESS task - computed fresh on every
     * read, not a stored alert (see PropertyMapMaintenanceTask's own doc). When a unit has more
     * than one open task, the one with blockExpired=true wins (if any), else the oldest -
     * {@link #preferMoreUrgent} implements that tie-break.
     */
    private Map<String, PropertyMapMaintenanceTask> computeOpenTaskByUnit(LocalDate today) {
        List<MaintenanceTaskEntity> openTasks =
                maintenanceTaskRepository.findByStatusIn(List.of(MaintenanceTaskStatus.OPEN, MaintenanceTaskStatus.IN_PROGRESS));
        if (openTasks.isEmpty()) {
            return Map.of();
        }

        List<String> blockIds = openTasks.stream().map(MaintenanceTaskEntity::getBlockId).filter(Objects::nonNull).distinct().toList();
        Map<String, RoomUnitBlockEntity> blocksById =
                blockIds.isEmpty() ? Map.of() : roomUnitBlockRepository.findAllById(blockIds).stream().collect(Collectors.toMap(RoomUnitBlockEntity::getId, b -> b));

        Map<String, MaintenanceTaskEntity> chosenByUnit = new HashMap<>();
        for (MaintenanceTaskEntity task : openTasks) {
            chosenByUnit.merge(task.getRoomUnitId(), task, (a, b) -> preferMoreUrgent(a, b, blocksById, today));
        }

        return chosenByUnit.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> toMaintenanceTaskDto(e.getValue(), blocksById, today)));
    }

    private static MaintenanceTaskEntity preferMoreUrgent(
            MaintenanceTaskEntity a, MaintenanceTaskEntity b, Map<String, RoomUnitBlockEntity> blocksById, LocalDate today) {
        boolean aExpired = blockExpired(a, blocksById, today);
        boolean bExpired = blockExpired(b, blocksById, today);
        if (aExpired != bExpired) {
            return aExpired ? a : b;
        }
        return a.getCreatedAt().isBefore(b.getCreatedAt()) ? a : b;
    }

    private static boolean blockExpired(MaintenanceTaskEntity task, Map<String, RoomUnitBlockEntity> blocksById, LocalDate today) {
        RoomUnitBlockEntity block = task.getBlockId() != null ? blocksById.get(task.getBlockId()) : null;
        return block != null && today.isAfter(block.getToDate());
    }

    private static PropertyMapMaintenanceTask toMaintenanceTaskDto(MaintenanceTaskEntity task, Map<String, RoomUnitBlockEntity> blocksById, LocalDate today) {
        return new PropertyMapMaintenanceTask(task.getId(), task.getDescription(), task.getStatus(), blockExpired(task, blocksById, today));
    }

    private PropertyMapCurrentBooking toCurrentBookingDto(
            BookingEntity booking,
            BigDecimal outstanding,
            List<BookingSegmentEntity> segments,
            Map<String, String> roomNames,
            Map<String, String> unitLabels,
            LocalDate today) {
        PendingRoomMove pending = BookingMapper.pendingRoomMove(
                        booking,
                        segments,
                        id -> roomNames.getOrDefault(id, ""),
                        unitLabels::get,
                        clock)
                .orElse(null);
        return new PropertyMapCurrentBooking(
                booking.getId(),
                booking.getGuestName(),
                booking.getCheckOut().toString(),
                booking.getOccupancyStatus(),
                BookingFolioCalculator.debtHasFallenDue(booking, outstanding, today),
                PriceFormat.asDecimalString(outstanding))
                .overdueDays(OverstayRule.overdueDays(booking, today))
                .pendingRoomMove(pending);
    }

    @Transactional
    public PropertyMap uploadImage(MultipartFile file) {
        ImageUploadValidator.ValidatedImage validated = imageUploadValidator.validate(file);

        Path dir = uploadsRoot.resolve("property-map");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create upload directory", e);
        }
        String filename = imageUploadValidator.randomFilename(validated.extension());
        try {
            Files.write(dir.resolve(filename), validated.bytes());
        } catch (IOException e) {
            throw new IllegalStateException("Could not write uploaded file", e);
        }

        PropertyMapEntity entity = propertyMapRepository.findById(SINGLETON_ID).orElseGet(PropertyMapEntity::new);
        entity.setId(SINGLETON_ID);
        String oldFilename = entity.getImagePath();
        StaffPrincipal actor = (StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        entity.setImagePath(filename);
        entity.setUpdatedByUserId(actor.id());
        propertyMapRepository.saveAndFlush(entity);

        // Best-effort: replacing the plan must never fail because the old file couldn't be
        // removed - matches RoomService.deleteImage's own best-effort disk cleanup.
        if (oldFilename != null) {
            try {
                Files.deleteIfExists(dir.resolve(oldFilename));
            } catch (IOException ignored) {
                // best-effort
            }
        }

        auditLogService.record(AuditAction.PROPERTY_MAP_IMAGE_UPDATED, AuditEntityType.PROPERTY_MAP, SINGLETON_ID, "Property map background image replaced");

        return get();
    }

    @Transactional(readOnly = true)
    public Resource resolveImage() {
        PropertyMapEntity entity =
                propertyMapRepository.findById(SINGLETON_ID).orElseThrow(() -> new NotFoundException("No property map image has been uploaded yet"));

        Path dir = uploadsRoot.resolve("property-map").toAbsolutePath().normalize();
        Path file = dir.resolve(entity.getImagePath()).normalize();
        if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
            throw new NotFoundException("No property map image has been uploaded yet");
        }

        try {
            Resource resource = new UrlResource(file.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new NotFoundException("No property map image has been uploaded yet");
            }
            return resource;
        } catch (MalformedURLException e) {
            throw new NotFoundException("No property map image has been uploaded yet");
        }
    }
}
