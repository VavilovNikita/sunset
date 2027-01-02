package com.sunsetbeach.service;

import com.sunsetbeach.entity.GuestEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.GuestMapper;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Guest;
import com.sunsetbeach.model.GuestCreateInput;
import com.sunsetbeach.model.GuestDetail;
import com.sunsetbeach.model.GuestMergeInput;
import com.sunsetbeach.model.GuestUpdateInput;
import com.sunsetbeach.repository.GuestAccountRepository;
import com.sunsetbeach.repository.GuestEmailLogRepository;
import com.sunsetbeach.repository.GuestRepository;
import com.sunsetbeach.util.SearchText;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuestService {

    private final GuestRepository guestRepository;
    private final GuestAccountRepository guestAccountRepository;
    private final GuestEmailLogRepository guestEmailLogRepository;
    private final GuestMapper guestMapper;
    private final BookingService bookingService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public GuestService(
            GuestRepository guestRepository,
            GuestAccountRepository guestAccountRepository,
            GuestEmailLogRepository guestEmailLogRepository,
            GuestMapper guestMapper,
            BookingService bookingService,
            AuditLogService auditLogService,
            Clock clock) {
        this.guestRepository = guestRepository;
        this.guestAccountRepository = guestAccountRepository;
        this.guestEmailLogRepository = guestEmailLogRepository;
        this.guestMapper = guestMapper;
        this.bookingService = bookingService;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    /**
     * {@code q} blank or omitted returns every guest, newest first - see the operation's own description in openapi.yaml
     * for why. Name, email or phone; names and numbers are compared as {@link SearchText} says.
     */
    @Transactional(readOnly = true)
    public List<Guest> search(String q) {
        Specification<GuestEntity> spec = (root, query, cb) -> q == null || q.isBlank()
                ? null
                : cb.or(
                        SearchText.nameMatches(cb, root.get("name"), q.trim()),
                        cb.like(cb.lower(root.get("email")), "%" + q.trim().toLowerCase(Locale.ROOT) + "%"),
                        SearchText.phoneMatches(cb, root.get("phone"), q));
        return guestRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt")).stream().map(guestMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public GuestDetail getDetail(String id) {
        GuestEntity entity = findEntity(id);
        return guestMapper.toDetailDto(
                entity,
                bookingService.listByGuestId(id),
                guestAccountRepository.findByGuestId(id).orElse(null),
                guestEmailLogRepository.findByGuestIdOrderBySentAtDesc(id));
    }

    @Transactional
    public Guest create(GuestCreateInput input) {
        GuestEntity entity = new GuestEntity();
        guestMapper.applyCreate(entity, input);
        requireDateOfBirthNotInFuture(entity);
        requireEmail(entity.getEmail());
        GuestEntity saved = guestRepository.saveAndFlush(entity);
        auditLogService.record(AuditAction.GUEST_CREATED, AuditEntityType.GUEST, saved.getId(), "Guest " + saved.getName() + " created");
        return guestMapper.toDto(saved);
    }

    @Transactional
    public Guest update(String id, GuestUpdateInput input) {
        GuestEntity entity = findEntity(id);
        String oldName = entity.getName();
        String oldEmail = entity.getEmail();
        boolean wasVip = entity.isVip();
        guestMapper.applyUpdate(entity, input);
        requireDateOfBirthNotInFuture(entity);
        // Only a changed one: a card with an old, broken address can still have its phone corrected.
        if (!java.util.Objects.equals(oldEmail, entity.getEmail())) {
            requireEmail(entity.getEmail());
        }
        GuestEntity saved = guestRepository.saveAndFlush(entity);
        boolean renamed = !oldName.equals(saved.getName());
        // A VIP change is called out on its own, same reasoning as UserService#updateName's
        // dedicated entry: it's the one field here someone scanning the log would look for.
        String vipChange = wasVip == saved.isVip() ? null : saved.isVip() ? "marked VIP" : "unmarked VIP";
        String summary;
        if (renamed) {
            summary = "Guest " + oldName + " renamed to " + saved.getName() + (vipChange != null ? "; " + vipChange : "");
        } else {
            summary = "Guest " + saved.getName() + " " + (vipChange != null ? vipChange : "updated");
        }
        auditLogService.record(AuditAction.GUEST_UPDATED, AuditEntityType.GUEST, saved.getId(), summary);
        return guestMapper.toDto(saved);
    }

    private static final java.util.regex.Pattern EMAIL = java.util.regex.Pattern.compile("[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+");

    private static void requireEmail(String email) {
        if (email != null && !email.isBlank() && !EMAIL.matcher(email.trim()).matches()) {
            throw ValidationException.field("email", "Invalid email");
        }
    }

    /** Today (hotel-local, via the shared {@link Clock}) is allowed; tomorrow is not. */
    private void requireDateOfBirthNotInFuture(GuestEntity entity) {
        if (entity.getDateOfBirth() != null && entity.getDateOfBirth().isAfter(LocalDate.now(clock))) {
            throw ValidationException.field("dateOfBirth", "Date of birth can't be in the future");
        }
    }

    /**
     * Blocked while any booking still references this guest - past or future, unlike
     * {@link RoomUnitService#delete}'s upcoming-only check - see the operation's own description
     * in openapi.yaml for why. No pre-check needed: {@code Booking.guestId}'s FK is RESTRICT,
     * so the database itself enforces this and the violation is translated here into a friendly
     * message, the same backstop pattern {@code RoomUnitService.delete} already uses.
     */
    @Transactional
    public void delete(String id) {
        GuestEntity entity = findEntity(id);
        try {
            guestRepository.delete(entity);
            guestRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This guest has bookings on record and can't be deleted.");
        }
        auditLogService.record(AuditAction.GUEST_DELETED, AuditEntityType.GUEST, id, "Guest " + entity.getName() + " deleted");
    }

    static final int MAX_NOTES_LENGTH = 2000;

    /**
     * {@code POST /guests/{id}/merge}: everything that points at the duplicate card is moved to {@code id}'s, and the
     * duplicate is deleted. Nothing typed on it is lost: what this card has no place for (a different email, its notes)
     * goes into the notes, and notes too long for the field refuse the merge instead of being cut.
     */
    @Transactional
    public Guest merge(String id, GuestMergeInput input) {
        String duplicateId = input.getDuplicateGuestId();
        if (id.equals(duplicateId)) {
            throw ValidationException.field("duplicateGuestId", "Choose another card: a card can't be merged into itself.");
        }
        Map<String, GuestEntity> cards = guestRepository.findByIdsForUpdate(List.of(id, duplicateId)).stream()
                .collect(Collectors.toMap(GuestEntity::getId, g -> g));
        GuestEntity kept = cards.get(id);
        GuestEntity duplicate = cards.get(duplicateId);
        if (kept == null || duplicate == null) {
            throw new NotFoundException("Guest not found");
        }
        if (guestAccountRepository.findByGuestId(id).isPresent() && guestAccountRepository.findByGuestId(duplicateId).isPresent()) {
            throw new ConflictException("Both cards have a guest account on the website, so they can't be merged.");
        }

        List<String> leftOver = new ArrayList<>();
        if (!SearchText.fold(kept.getName()).equals(SearchText.fold(duplicate.getName()))) {
            leftOver.add("name " + duplicate.getName());
        }
        if (kept.getEmail() == null) {
            kept.setEmail(duplicate.getEmail());
        } else if (duplicate.getEmail() != null && !kept.getEmail().trim().equalsIgnoreCase(duplicate.getEmail().trim())) {
            leftOver.add("email " + duplicate.getEmail());
        }
        if (kept.getPhone() == null) {
            kept.setPhone(duplicate.getPhone());
        } else if (duplicate.getPhone() != null && !kept.getPhone().equals(duplicate.getPhone())) {
            leftOver.add("phone " + duplicate.getPhone());
        }
        if (kept.getDateOfBirth() == null) {
            kept.setDateOfBirth(duplicate.getDateOfBirth());
        } else if (duplicate.getDateOfBirth() != null && !kept.getDateOfBirth().equals(duplicate.getDateOfBirth())) {
            leftOver.add("born " + DateText.date(duplicate.getDateOfBirth()));
        }
        String notes = Stream.of(kept.getNotes(), duplicate.getNotes(), leftOver.isEmpty() ? null : "From the merged card: " + String.join(", ", leftOver))
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n"));
        if (notes.length() > MAX_NOTES_LENGTH) {
            throw new ConflictException("The notes of the two cards together are longer than 2,000 characters. Shorten them first, then merge.");
        }
        kept.setNotes(notes.isEmpty() ? null : notes);
        kept.setVip(kept.isVip() || duplicate.isVip());
        LinkedHashSet<String> tags = new LinkedHashSet<>(Arrays.asList(kept.getTags()));
        tags.addAll(Arrays.asList(duplicate.getTags()));
        kept.setTags(tags.toArray(String[]::new));
        String duplicateName = duplicate.getName();
        guestRepository.saveAndFlush(kept);

        int bookings = guestRepository.moveBookings(duplicateId, id);
        guestRepository.moveAccount(duplicateId, id);
        guestRepository.moveEmailLog(duplicateId, id);
        guestRepository.deleteById(duplicateId);
        guestRepository.flush();
        GuestEntity saved = findEntity(id);
        auditLogService.record(
                AuditAction.GUESTS_MERGED, AuditEntityType.GUEST, id,
                "Guest card " + duplicateName + " merged into " + saved.getName() + " (" + bookings + " booking(s) moved), the duplicate card deleted");
        return guestMapper.toDto(saved);
    }

    private GuestEntity findEntity(String id) {
        return guestRepository.findById(id).orElseThrow(() -> new NotFoundException("Guest not found"));
    }
}
