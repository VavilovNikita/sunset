package com.sunsetbeach.service;

import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.SqlStates;
import com.sunsetbeach.mapper.RoomMapper;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Room;
import com.sunsetbeach.model.RoomInput;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RoomService {


    private final RoomRepository roomRepository;
    private final RoomUnitRepository roomUnitRepository;
    private final RoomMapper roomMapper;
    private final Path uploadsRoot;
    private final AuditLogService auditLogService;
    private final ImageUploadValidator imageUploadValidator;

    public RoomService(
            RoomRepository roomRepository,
            RoomUnitRepository roomUnitRepository,
            RoomMapper roomMapper,
            @Value("${app.uploads.root}") String uploadsRoot,
            AuditLogService auditLogService,
            ImageUploadValidator imageUploadValidator) {
        this.roomRepository = roomRepository;
        this.roomUnitRepository = roomUnitRepository;
        this.roomMapper = roomMapper;
        this.uploadsRoot = Path.of(uploadsRoot);
        this.auditLogService = auditLogService;
        this.imageUploadValidator = imageUploadValidator;
    }

    @Transactional(readOnly = true)
    public List<Room> list() {
        Map<String, Long> activeUnitCounts = roomUnitRepository.countActiveGroupedByRoom().stream()
                .collect(Collectors.toMap(RoomUnitRepository.RoomActiveUnitCount::getRoomId, RoomUnitRepository.RoomActiveUnitCount::getActiveCount));
        // In the order they were added, which is the order the website shows them in.
        return roomRepository.findAll(Sort.by("createdAt", "id")).stream()
                .map(room -> roomMapper.toDto(room, activeUnitCounts.getOrDefault(room.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public Room getById(String id) {
        RoomEntity entity = roomRepository.findById(id).orElseThrow(() -> new NotFoundException("Room not found"));
        return roomMapper.toDto(entity);
    }

    @Transactional
    public Room create(RoomInput input) {
        requireNameFree(input.getName(), null);
        RoomEntity entity = new RoomEntity();
        roomMapper.applyInput(entity, input);
        // flush so @CreationTimestamp (populated at insert time) is on the object before mapping
        return roomMapper.toDto(saveRoomFlushed(entity, input.getName()));
    }

    @Transactional
    public Room update(String id, RoomInput input) {
        RoomEntity entity = roomRepository.findById(id).orElseThrow(() -> new NotFoundException("Room not found"));
        requireNameFree(input.getName(), id);
        BigDecimal oldBasePrice = entity.getBasePrice();
        roomMapper.applyInput(entity, input);
        RoomEntity saved = saveRoomFlushed(entity, input.getName());

        if (oldBasePrice.compareTo(saved.getBasePrice()) != 0) {
            // Both sides scaled to 2 decimal places before formatting: oldBasePrice comes off the
            // entity (DB numeric(_,2), always "1550.00"), but saved.getBasePrice() at this point is
            // still the raw value applyInput() copied from the request body (e.g. a bare "1500"
            // from JSON) - without normalizing, the summary read "changed from 1550.00 to 1500".
            auditLogService.record(
                    AuditAction.ROOM_PRICE_CHANGED,
                    AuditEntityType.ROOM,
                    saved.getId(),
                    "Base price for " + saved.getName() + " changed from "
                            + PriceFormat.baht(oldBasePrice) + " to "
                            + PriceFormat.baht(saved.getBasePrice()));
        }

        return roomMapper.toDto(saved);
    }

    /**
     * A room type's name is unique ignoring case and surrounding spaces (V138's index is the
     * guarantee under a race; this is the readable answer in the common case, and the only
     * guard on a database where V138 had to leave the index out because of older duplicates).
     */
    private void requireNameFree(String name, String excludeId) {
        if (roomRepository.existsByNormalizedName(name, excludeId)) {
            throw nameTaken(name);
        }
    }

    private RoomEntity saveRoomFlushed(RoomEntity entity, String name) {
        try {
            return roomRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            // The room table's only unique constraints are its primary key (a fresh random id) and
            // V138's name index, so a unique violation here is a concurrent same-name write. Not
            // re-queried: the failed statement already aborted this transaction.
            if (SqlStates.is(e, SqlStates.UNIQUE_VIOLATION)) {
                throw nameTaken(name);
            }
            throw e;
        }
    }

    private static ConflictException nameTaken(String name) {
        return new ConflictException("A room type named \"" + name.strip() + "\" already exists (names are compared ignoring case and spaces).");
    }

    @Transactional
    public void delete(String id) {
        // Modern Spring Data JPA's deleteById() silently no-ops on a missing row instead of
        // throwing EmptyResultDataAccessException, so existence has to be checked explicitly.
        String name = roomRepository.findById(id).orElseThrow(() -> new NotFoundException("Room not found")).getName();
        try {
            roomRepository.deleteById(id);
            roomRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This room has existing bookings or room units and can't be deleted.");
        }
        auditLogService.record(AuditAction.ROOM_DELETED, AuditEntityType.ROOM, id, "Room type " + name + " deleted");
    }

    @Transactional
    public Room uploadImages(String id, List<MultipartFile> files) {
        RoomEntity room = roomRepository.findById(id).orElseThrow(() -> new NotFoundException("Room not found"));

        if (files == null || files.isEmpty() || files.stream().allMatch(MultipartFile::isEmpty)) {
            throw new BadRequestException("No files provided");
        }

        // Validate every file before writing any of them - the first violation aborts the
        // whole request, so nothing should be left on disk from a rejected upload.
        List<ImageUploadValidator.ValidatedImage> validated = new ArrayList<>();
        for (MultipartFile file : files) {
            validated.add(imageUploadValidator.validate(file));
        }

        Path dir = uploadsRoot.resolve("rooms").resolve(room.getId());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create upload directory", e);
        }

        List<String> newPaths = new ArrayList<>();
        for (ImageUploadValidator.ValidatedImage image : validated) {
            String filename = imageUploadValidator.randomFilename(image.extension());
            try {
                Files.write(dir.resolve(filename), image.bytes());
            } catch (IOException e) {
                throw new IllegalStateException("Could not write uploaded file", e);
            }
            newPaths.add("/uploads/rooms/" + room.getId() + "/" + filename);
        }

        List<String> images = new ArrayList<>(List.of(room.getImages()));
        images.addAll(newPaths);
        room.setImages(images.toArray(new String[0]));

        return roomMapper.toDto(roomRepository.save(room));
    }

    /** The first photo is the one guests see on the rooms page; the others keep their order behind it. */
    @Transactional
    public Room makeFirstImage(String id, String imagePath) {
        RoomEntity room = roomRepository.findById(id).orElseThrow(() -> new NotFoundException("Room not found"));
        List<String> images = new ArrayList<>(List.of(room.getImages()));
        if (!images.remove(imagePath)) {
            throw new NotFoundException("This photo is no longer on the room");
        }
        if (imagePath.equals(room.getImages()[0])) {
            return roomMapper.toDto(room);
        }
        images.add(0, imagePath);
        room.setImages(images.toArray(new String[0]));
        RoomEntity saved = roomRepository.save(room);
        auditLogService.record(AuditAction.ROOM_FIRST_PHOTO_CHANGED, AuditEntityType.ROOM, id, "Room type " + room.getName() + ": first photo changed");
        return roomMapper.toDto(saved);
    }

    @Transactional
    public Room deleteImage(String id, String imagePath) {
        RoomEntity room = roomRepository.findById(id).orElseThrow(() -> new NotFoundException("Room not found"));

        List<String> remaining = new ArrayList<>();
        for (String path : room.getImages()) {
            if (!path.equals(imagePath)) {
                remaining.add(path);
            }
        }
        room.setImages(remaining.toArray(new String[0]));
        RoomEntity saved = roomRepository.save(room);

        deleteFileIfWithinRoomDirectory(room.getId(), imagePath);

        return roomMapper.toDto(saved);
    }

    /**
     * Best-effort disk cleanup for an image path just removed from {@code Room.images}. Mirrors
     * {@link RoomImageService#resolve}'s containment check (reject any path segment separator in
     * the filename outright, then require the resolved, normalized path to still live under this
     * room's own directory) rather than the plain string-prefix check this used to do, which a
     * path like {@code /uploads/rooms/{id}/../../../some-other-file} would pass without ever
     * actually resolving under this room's directory.
     */
    private void deleteFileIfWithinRoomDirectory(String roomId, String imagePath) {
        String prefix = "/uploads/rooms/" + roomId + "/";
        if (!imagePath.startsWith(prefix)) {
            return;
        }
        String filename = imagePath.substring(prefix.length());
        if (filename.contains("/") || filename.contains("\\")) {
            return;
        }

        Path roomDir = uploadsRoot.resolve("rooms").resolve(roomId).normalize();
        Path file = roomDir.resolve(filename).normalize();
        if (!file.startsWith(roomDir)) {
            return;
        }

        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // best-effort, matches the JS route's .catch(() => {})
        }
    }
}
