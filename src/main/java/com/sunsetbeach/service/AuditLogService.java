package com.sunsetbeach.service;

import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.AuditLogMapper;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.AuditLogEntry;
import com.sunsetbeach.model.AuditLogPage;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.IntegrationPrincipal;
import com.sunsetbeach.security.StaffPrincipal;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only, explicit audit trail for significant staff actions - written directly from the
 * service layer at the point of each mutation (see the {@code auditLogService.record(...)} call
 * sites across BookingService/OrderService/ShiftService/UserService/RoomService/PricingService/
 * RoomUnitService), not via Hibernate Envers: Envers' shadow-table-per-entity approach would
 * complicate this project's hand-written, carefully-ordered Flyway migrations for very little
 * benefit here, and an explicit call site lets each action describe itself in the language a
 * hotel manager would actually use, instead of a generic before/after entity diff.
 *
 * <h2>Why a summary sentence, not a snapshot or a field diff</h2>
 * Three shapes were considered for what a row stores:
 * <ul>
 *   <li><b>Full before/after entity snapshots</b> - the most complete option, but the table
 *       grows by roughly 2x the size of every mutated entity forever, most of which (ids,
 *       timestamps, unrelated fields) is never what anyone is trying to find out, and reading it
 *       means a developer-shaped JSON diff, not something a manager can read at a glance.</li>
 *   <li><b>Only the changed fields</b> - more compact than a full snapshot, but still a
 *       structured diff that needs a renderer to turn {@code {"status":{"from":"NEW","to":"PAID"}}}
 *       into a sentence - and by the time that renderer exists, it duplicates knowledge the
 *       service method already had at the exact moment it made the change.</li>
 *   <li><b>A human-readable summary, written where the change happens</b> - what this class
 *       uses. The service method already holds both the old and new values as local variables;
 *       writing "Status changed from NEW to PAID" there costs nothing extra and is exactly what
 *       a manager reading this table wants, not a JSON blob they'd need a developer to
 *       interpret.</li>
 * </ul>
 * The tradeoff, stated plainly: this is not a byte-for-byte reconstructable history of every
 * field on every entity - if a dispute needs the exact prior value of a field a summary didn't
 * mention, that value isn't recoverable from here. In exchange, the table stays small (a short
 * string per action, not a growing snapshot) and every row is readable without tooling. Given the
 * actual ask - who did what, when, chiefly around money and guest data - a precise sentence
 * written by the code that made the change covers that without the storage/readability cost of
 * the other two options.
 *
 * <h2>Growth</h2>
 * A small hotel produces on the order of a few dozen audited actions a day (bookings, POS orders,
 * shift closes) - even at 100/day that's ~36,500 rows/year, each a short row (a UUID, an email,
 * a sentence) - a few MB/year, nowhere near a scale where a single Postgres table with the
 * indexes in migration V16 needs partitioning or archival. What does need to scale is *reading*
 * it: {@code GET /audit-log} is paginated and filtered (actor, action, entity, date range)
 * precisely because "show me everything" stops being a usable page long before the table itself
 * becomes a storage problem.
 *
 * <h2>Never blocks the operation it describes</h2>
 * {@link #record} runs in its own transaction ({@link Propagation#REQUIRES_NEW}) and swallows
 * every exception itself - the same fail-open contract {@code EmailService}/{@code PrintService}
 * use for a send that must never fail the booking/order operation that triggered it. The
 * {@code REQUIRES_NEW} propagation is deliberate, not just the try/catch: a plain
 * {@code @Transactional} (joining the caller's transaction) risks a failure here marking the
 * *whole* transaction rollback-only at the database level, invisible to a try/catch in
 * application code, if Hibernate defers the actual flush past the point this method returns. A
 * separate transaction means a broken audit write can only ever fail its own tiny insert. Every
 * call site places {@code record(...)} as the last step of its method, after the real business
 * write has already succeeded - so the (much smaller, and now-mitigated) inverse risk, an audit
 * row surviving for an action whose surrounding transaction later fails for an unrelated reason,
 * essentially never arises in practice.
 *
 * <h2>System-initiated actions</h2>
 * {@link #record} always reads the acting user from {@link SecurityContextHolder}, which only
 * exists for an authenticated HTTP request - a {@code @Scheduled} sweep (e.g.
 * {@code BookingExpiryService}) runs on its own thread with no such context, so calling
 * {@link #record} there throws inside the try/catch and silently writes nothing.
 * {@link #recordSystemAction} is the alternative for exactly that case: it never touches
 * {@link SecurityContextHolder} and instead writes the fixed sentinel {@code actorUserId="SYSTEM"}
 * / {@code actorEmail="system@sunsetbeach.internal"}, with {@code actorRole} left {@code null}
 * (migration V100) - not a new {@code Role} value, since {@code Role} also drives the staff
 * authorization hierarchy and user-creation UI, and a sentinel there would need excluding from
 * every exhaustive switch/dropdown over it. A null {@code actorRole} is reserved for this path
 * only; nothing a real staff member does should ever produce one.
 *
 * <h2>A person acting through a channel with no security context</h2>
 * The staff Telegram bot is polled, so what someone does there (files a request, approves one) runs on the
 * poll thread with no {@link StaffPrincipal}. It is a real person's action, not the system's, so it is not
 * {@link #recordSystemAction}: {@link #recordAs} writes the entry under that person (id, email, role at the
 * moment) and appends {@code (via Telegram)}. {@link #runAs} binds the same actor to the current thread so
 * the audit calls inside the business code the bot reuses (e.g. {@code RosterService#moveEntry} when a
 * request is approved) are attributed to that person too instead of silently writing nothing.
 *
 * <h2>Integrations</h2>
 * A request authenticated as an {@link IntegrationPrincipal} (the SiteMinder import - see
 * {@code IntegrationKeyAuthFilter}) goes through the ordinary {@link #record}, which writes that
 * principal's own fixed actor ({@code "SITEMINDER"} / {@code "siteminder@sunsetbeach.internal"},
 * null role - it isn't staff either). This is what lets the import reuse the staff booking paths
 * unchanged: {@code BookingService#updateStatus} cancelling an imported booking writes the same
 * {@code BOOKING_STATUS_CHANGED} row it writes for a person, attributed to SiteMinder.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private static final String SYSTEM_ACTOR_USER_ID = "SYSTEM";
    private static final String SYSTEM_ACTOR_EMAIL = "system@sunsetbeach.internal";

    private final AuditLogRepository auditLogRepository;
    private final AuditLogMapper auditLogMapper;
    private final UserRepository userRepository;

    private final java.time.Clock clock;

    public AuditLogService(AuditLogRepository auditLogRepository, AuditLogMapper auditLogMapper, UserRepository userRepository, java.time.Clock clock) {
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.auditLogMapper = auditLogMapper;
        this.clock = clock;
    }

    /** A real person acting without a security context; {@code via} (nullable) names the channel, e.g. {@code Telegram}. */
    public record Actor(String userId, String email, Role role, String via) {
    }

    private static final ThreadLocal<Actor> BOUND_ACTOR = new ThreadLocal<>();

    /**
     * Runs {@code work} with {@code actor} bound to this thread: every {@link #record} inside it (in any
     * service it calls) is written under that person. Restores whatever was bound before.
     */
    public static <T> T runAs(Actor actor, java.util.function.Supplier<T> work) {
        Actor before = BOUND_ACTOR.get();
        BOUND_ACTOR.set(actor);
        try {
            return work.get();
        } finally {
            if (before == null) {
                BOUND_ACTOR.remove();
            } else {
                BOUND_ACTOR.set(before);
            }
        }
    }

    /** The same fail-open, {@code REQUIRES_NEW} write as {@link #record}, for a person with no security context. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAs(Actor actor, AuditAction action, AuditEntityType entityType, String entityId, String summary) {
        try {
            persist(actor.userId(), actor.email(), actor.role(), action, entityType, entityId, withVia(summary, actor));
        } catch (Exception e) {
            log.error(
                    "Failed to record audit log entry as {} (action={}, entityType={}, entityId={}, summary=\"{}\")",
                    actor.userId(),
                    action,
                    entityType,
                    entityId,
                    summary,
                    e);
        }
    }

    private static String withVia(String summary, Actor actor) {
        return actor.via() == null || actor.via().isBlank() ? summary : summary + " (via " + actor.via() + ")";
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditAction action, AuditEntityType entityType, String entityId, String summary) {
        try {
            Actor bound = BOUND_ACTOR.get();
            if (bound != null) {
                persist(bound.userId(), bound.email(), bound.role(), action, entityType, entityId, withVia(summary, bound));
                return;
            }
            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            if (principal instanceof IntegrationPrincipal integration) {
                persist(integration.auditActorId(), integration.auditActorEmail(), null, action, entityType, entityId, summary);
                return;
            }
            StaffPrincipal actor = (StaffPrincipal) principal;
            persist(actor.id(), actor.email(), actor.role(), action, entityType, entityId, summary);
        } catch (Exception e) {
            log.error(
                    "Failed to record audit log entry (action={}, entityType={}, entityId={}, summary=\"{}\")",
                    action,
                    entityType,
                    entityId,
                    summary,
                    e);
        }
    }

    /**
     * For a mutation with no authenticated {@link StaffPrincipal} to attribute it to - see this
     * class's own "System-initiated actions" javadoc section. Same fail-open/{@code REQUIRES_NEW}
     * contract as {@link #record}.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSystemAction(AuditAction action, AuditEntityType entityType, String entityId, String summary) {
        try {
            persist(SYSTEM_ACTOR_USER_ID, SYSTEM_ACTOR_EMAIL, null, action, entityType, entityId, summary);
        } catch (Exception e) {
            log.error(
                    "Failed to record system audit log entry (action={}, entityType={}, entityId={}, summary=\"{}\")",
                    action,
                    entityType,
                    entityId,
                    summary,
                    e);
        }
    }

    private void persist(
            String actorUserId,
            String actorEmail,
            Role actorRole,
            AuditAction action,
            AuditEntityType entityType,
            String entityId,
            String summary) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.setActorUserId(actorUserId);
        entry.setActorEmail(actorEmail);
        entry.setActorRole(actorRole);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setSummary(summary);
        auditLogRepository.save(entry);
    }

    /**
     * Entries about attendance, pay, sick leave, payslips, shift requests, weekly patterns, coverage rules and the
     * fingerprint terminals: what the MANAGER role may not see on its own screens (owner's decision, 21 December
     * 2026), so not in the history either. Shown to ADMIN only. A new action of that kind belongs here -
     * {@code AuditLogStaffDataTests} fails for one that looks like it and is missing.
     */
    static final Set<AuditAction> ADMIN_ONLY_ACTIONS = Collections.unmodifiableSet(EnumSet.of(
            AuditAction.ATTENDANCE_PUNCH_RECORDED,
            AuditAction.ATTENDANCE_PUNCH_CORRECTED,
            AuditAction.ATTENDANCE_DAY_CORRECTED,
            AuditAction.ATTENDANCE_DEVICE_CREATED,
            AuditAction.ATTENDANCE_DEVICE_UPDATED,
            AuditAction.ATTENDANCE_DEVICE_DELETED,
            AuditAction.USER_ENROLLMENT_NUMBER_CHANGED,
            AuditAction.USER_OVERTIME_ELIGIBILITY_CHANGED,
            AuditAction.EMPLOYEE_PAY_RATE_CHANGED,
            AuditAction.EMPLOYEE_PATTERN_CHANGED,
            AuditAction.STAFF_AREA_COVERAGE_RULE_CHANGED,
            AuditAction.ROSTER_ACTUALS_EXPORTED,
            AuditAction.ROSTER_MEDICAL_LEAVE_RECORDED,
            AuditAction.SHIFT_CODE_CERTIFICATE_CHANGED,
            AuditAction.MEDICAL_CERTIFICATE_CREATED,
            AuditAction.MEDICAL_CERTIFICATE_FILES_ADDED,
            AuditAction.MEDICAL_CERTIFICATE_UPDATED,
            AuditAction.MEDICAL_CERTIFICATE_DELETED,
            AuditAction.MEDICAL_CERTIFICATE_FILE_DELETED,
            AuditAction.MEDICAL_CERTIFICATE_FILE_DOWNLOADED,
            AuditAction.PAYSLIP_CREATED,
            AuditAction.PAYSLIP_UPDATED,
            AuditAction.PAYSLIP_ISSUED,
            AuditAction.PAYSLIP_VOIDED,
            AuditAction.PAYSLIP_DELETED,
            AuditAction.PAYSLIP_SETTINGS_UPDATED,
            AuditAction.PAYSLIP_PROFILE_UPDATED,
            AuditAction.SHIFT_CHANGE_REQUESTED,
            AuditAction.SHIFT_CHANGE_CANCELLED,
            AuditAction.SHIFT_CHANGE_APPROVED,
            AuditAction.SHIFT_CHANGE_REJECTED,
            AuditAction.SHIFT_CHANGE_EXPIRED,
            AuditAction.HR_VACATION_CHANGED));

    /** {@code callerIsAdmin} false leaves {@link #ADMIN_ONLY_ACTIONS} out of the page and of its total, whatever the filters. */
    @Transactional(readOnly = true)
    public AuditLogPage search(
            String actorEmail,
            AuditAction action,
            AuditEntityType entityType,
            String entityId,
            String from,
            String to,
            Integer page,
            Integer pageSize,
            boolean callerIsAdmin) {
        if (entityId != null && entityType == null) {
            throw ValidationException.field("entityId", "Choose a record type to look up one record.");
        }

        LocalDate fromDate = from != null ? HotelDay.requireSensible("from", LocalDate.parse(from)) : null;
        LocalDate toDate = to != null ? HotelDay.requireSensible("to", LocalDate.parse(to)) : null;
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BadRequestException("The To date can't be before the From date.");
        }

        int pageNumber = page != null ? page : 0;
        int size = pageSize != null ? pageSize : 50;
        HotelDay.requirePageInReach(pageNumber, size);

        Specification<AuditLogEntity> spec = buildSpecification(actorEmail, action, entityType, entityId, fromDate, toDate, clock.getZone());
        if (!callerIsAdmin) {
            spec = spec.and((root, query, cb) -> cb.not(root.get("action").in(ADMIN_ONLY_ACTIONS)));
        }
        Page<AuditLogEntity> result =
                auditLogRepository.findAll(spec, PageRequest.of(pageNumber, size, Sort.by(Sort.Direction.DESC, "createdAt")));

        // The name as it is now, for reading; who it was then stays recorded in actorEmail.
        Map<String, String> names = new HashMap<>();
        userRepository
                .findAllById(result.getContent().stream().map(AuditLogEntity::getActorUserId).distinct().toList())
                .stream()
                .filter(u -> u.getName() != null && !u.getName().isBlank())
                .forEach(u -> names.put(u.getId(), u.getName().trim()));
        List<AuditLogEntry> items = result.getContent().stream()
                .map(e -> auditLogMapper.toDto(e).actorName(names.get(e.getActorUserId())))
                .toList();
        return new AuditLogPage(items, pageNumber, size, (int) result.getTotalElements());
    }

    private static Specification<AuditLogEntity> buildSpecification(
            String actorEmail, AuditAction action, AuditEntityType entityType, String entityId, LocalDate from, LocalDate to, java.time.ZoneId zone) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (actorEmail != null && !actorEmail.isBlank()) {
                // The screen shows names, so a typed name finds the person's entries as well as their address does.
                String pattern = "%" + actorEmail.trim().toLowerCase(Locale.ROOT) + "%";
                Subquery<String> named = query.subquery(String.class);
                Root<UserEntity> user = named.from(UserEntity.class);
                named.select(user.get("id")).where(cb.like(cb.lower(user.get("name")), pattern));
                predicates.add(cb.or(cb.like(cb.lower(root.get("actorEmail")), pattern), root.get("actorUserId").in(named)));
            }
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }
            if (entityType != null) {
                predicates.add(cb.equal(root.get("entityType"), entityType));
            }
            if (entityId != null) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), HotelDay.startUtc(from, zone)));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), HotelDay.startUtc(to.plusDays(1), zone)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
