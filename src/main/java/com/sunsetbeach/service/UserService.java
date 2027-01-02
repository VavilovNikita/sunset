package com.sunsetbeach.service;

import com.sunsetbeach.entity.SpaAppointmentEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.UnauthorizedException;
import com.sunsetbeach.mapper.UserMapper;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.JobFunction;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.model.StaffArea;
import com.sunsetbeach.model.User;
import com.sunsetbeach.model.UserCreateInput;
import com.sunsetbeach.model.UserFunctionsUpdateInput;
import com.sunsetbeach.model.UserUpdateResult;
import com.sunsetbeach.model.UserRoleUpdateInput;
import com.sunsetbeach.repository.SpaAppointmentRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.util.NaturalOrder;
import com.sunsetbeach.util.UserNames;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final SpaAppointmentRepository spaAppointmentRepository;
    private final Clock clock;
    private final NotificationChannelService notificationChannelService;

    public UserService(
            UserRepository userRepository,
            UserMapper userMapper,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService,
            SpaAppointmentRepository spaAppointmentRepository,
            NotificationChannelService notificationChannelService,
            Clock clock) {
        this.clock = clock;
        this.notificationChannelService = notificationChannelService;
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.spaAppointmentRepository = spaAppointmentRepository;
    }

    @Transactional(readOnly = true)
    public List<User> list() {
        return userRepository.findAll().stream().sorted(Comparator.comparing(UserNames::of, NaturalOrder.INSTANCE)).map(userMapper::toDto).toList();
    }

    /**
     * {@code email}/{@code password} travel together or not at all - a staff member who never
     * signs in (most of the roster: cooks, housekeepers, anyone who exists so the roster/
     * attendance/pay-rate records have someone to point at) gets neither, rather than a
     * fabricated mailbox and a password nobody knows. Can't be expressed as openapi.yaml
     * `required` (there's no "exactly one of A and B, or neither" in JSON Schema without an
     * awkward `oneOf`/`not` combination that would produce a worse error message than this one
     * check), so it's validated here instead. See {@link #grantCredentials} for turning a
     * no-login account into a login-capable one later, without recreating it.
     */
    @Transactional
    public User create(UserCreateInput input) {
        if ((input.getEmail() == null) != (input.getPassword() == null)) {
            throw new BadRequestException("email and password must both be present or both be absent");
        }

        UserEntity entity = new UserEntity();
        entity.setName(input.getName().trim());
        entity.setFullName(normalizeFullName(input.getFullName().orElse(null)));
        if (input.getEmail() != null) {
            entity.setEmail(newLoginEmail(input.getEmail()));
            entity.setPasswordHash(passwordEncoder.encode(input.getPassword()));
        }
        entity.setRole(input.getRole() != null ? input.getRole() : Role.WAITER);
        entity.setOvertimeEligible(input.getOvertimeEligible() != null ? input.getOvertimeEligible() : true);
        entity.setEnrollmentNumber(input.getEnrollmentNumber());
        entity.setStaffArea(input.getStaffArea());
        if (input.getFunctions() != null) {
            String[] functions = functionValues(input.getFunctions());
            requireSingleHrHolder(entity, functions, true);
            entity.setJobFunctions(functions);
        }

        UserEntity saved;
        try {
            saved = userRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            throw conflictForUniqueViolation(e);
        }
        auditLogService.record(
                AuditAction.USER_CREATED, AuditEntityType.USER, saved.getId(),
                "User " + saved.getName() + " created with role " + saved.getRole().getValue()
                        + (saved.getEmail() != null ? " (" + saved.getEmail() + ")" : " (no login credentials)")
                        + (saved.getJobFunctions().length > 0 ? ", functions " + describeFunctions(saved.getJobFunctions()) : ""));
        return userMapper.toDto(saved);
    }

    /** Stored in lower case, so the unique index on the column also refuses the same address in other letters. */
    private String newLoginEmail(String typed) {
        String email = typed.trim().toLowerCase(java.util.Locale.ROOT);
        if (!userRepository.findByEmailIgnoreCase(email).isEmpty()) {
            throw new ConflictException("A user with that email already exists");
        }
        return email;
    }

    /**
     * {@code User} has two independent unique columns (email, enrollmentNumber) that can each
     * reject a {@code saveAndFlush} - distinguishes which one actually fired by the violated
     * constraint's own name, read from the driver's own root-cause message via Spring's {@code
     * getMostSpecificCause()} (the same "recognise by the structured fact, not by guessing"
     * instinct as {@code SqlStates}, just at the constraint-name granularity that SQLSTATE alone
     * can't give here - both violations share the same SQLSTATE, 23505).
     */
    private static ConflictException conflictForUniqueViolation(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains("User_enrollmentNumber_key")
                ? new ConflictException("This enrollment number is already assigned to another employee")
                : new ConflictException("A user with that email already exists");
    }

    /**
     * {@code PATCH /users/{id}/credentials} - the no-login-to-login transition named in
     * {@link #create}'s own comment (a dishwasher who becomes a receptionist). Only valid while
     * the target has no email yet; changing an *existing* login email is {@link #updateEmail}.
     */
    @Transactional
    public User grantCredentials(String id, String email, String password) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        if (entity.getEmail() != null) {
            throw new ConflictException("This user already has login credentials");
        }

        entity.setEmail(newLoginEmail(email));
        entity.setPasswordHash(passwordEncoder.encode(password));

        UserEntity saved;
        try {
            saved = userRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("A user with that email already exists");
        }
        auditLogService.record(
                AuditAction.USER_CREDENTIALS_GRANTED, AuditEntityType.USER, saved.getId(),
                "Login credentials granted to " + saved.getName() + " (" + saved.getEmail() + ")");
        return userMapper.toDto(saved);
    }

    /**
     * {@code PATCH /users/{id}/email} - an administrator corrects or replaces the address a person
     * signs in with; the password stays. Every token already issued stops working, as after
     * {@link #resetPassword}. The same address again changes nothing and signs nobody out.
     */
    @Transactional
    public User updateEmail(String id, String email) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        String previous = entity.getEmail();
        if (previous == null) {
            throw new ConflictException("This user has no login yet. Grant login access instead.");
        }
        String wanted = email.trim().toLowerCase(java.util.Locale.ROOT);
        if (wanted.equals(previous)) {
            return userMapper.toDto(entity);
        }
        if (userRepository.findByEmailIgnoreCase(wanted).stream().anyMatch(other -> !other.getId().equals(id))) {
            throw new ConflictException("A user with that email already exists");
        }
        entity.setEmail(wanted);
        entity.setTokenVersion(entity.getTokenVersion() + 1);
        UserEntity saved;
        try {
            saved = userRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("A user with that email already exists");
        }
        auditLogService.record(
                AuditAction.USER_EMAIL_CHANGED, AuditEntityType.USER, saved.getId(),
                "Email of " + saved.getName() + " changed from " + previous + " to " + saved.getEmail());
        return userMapper.toDto(saved);
    }

    /** {@code POST /auth/sign-out-everywhere} - the caller's own tokens, all of them. */
    @Transactional
    public void signOutEverywhere(String id) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        entity.setTokenVersion(entity.getTokenVersion() + 1);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_SIGNED_OUT_EVERYWHERE, AuditEntityType.USER, saved.getId(),
                saved.getName() + " signed out on all devices");
    }

    @Transactional
    public User updateRole(String id, String callerId, UserRoleUpdateInput input) {
        if (id.equals(callerId)) {
            throw new BadRequestException("You can't change your own role");
        }

        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        Role oldRole = entity.getRole();
        entity.setRole(input.getRole());
        // A token issued before this change still carries the old role in its own "role" claim
        // (JwtAuthFilter builds authorities from the token, not a fresh DB read) - bumping
        // tokenVersion is what forces that token to fail verification on its next request so a
        // re-login is required to pick up the new role.
        entity.setTokenVersion(entity.getTokenVersion() + 1);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_ROLE_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Role for " + saved.getEmail() + " changed from " + oldRole.getValue() + " to " + saved.getRole().getValue());
        return userMapper.toDto(saved);
    }

    /**
     * {@code PATCH /users/{id}/functions} - job functions are a second, independent
     * authorization axis alongside {@link Role} (see {@link JobFunction}), so unlike
     * {@link #updateRole}/{@link #setActive}/{@link #resetPassword} this does NOT bump
     * {@code tokenVersion}: {@link com.sunsetbeach.security.JwtAuthFilter} already re-reads this
     * user's row on every request (to check {@code active}/{@code tokenVersion}) and grants
     * {@code FUNCTION_<name>} authorities straight from that fresh read, not from the JWT's own
     * claims the way {@code role} is - so a change here is already enforced on the very next
     * request without forcing a re-login. Full replace, not incremental: the input is the
     * complete desired set. No self-change restriction - unlike role/active, this can't lock the
     * caller out of anything.
     */
    @Transactional
    public UserUpdateResult updateFunctions(String id, UserFunctionsUpdateInput input) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        String[] oldFunctions = entity.getJobFunctions();
        String[] newFunctions = functionValues(input.getFunctions());
        requireSingleHrHolder(entity, newFunctions, entity.isActive());
        entity.setJobFunctions(newFunctions);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_FUNCTIONS_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Job functions for " + saved.getEmail() + " changed from " + describeFunctions(oldFunctions) + " to " + describeFunctions(newFunctions));

        boolean wasTherapist = Arrays.asList(oldFunctions).contains(JobFunction.THERAPIST.getValue());
        boolean stillTherapist = Arrays.asList(newFunctions).contains(JobFunction.THERAPIST.getValue());
        String warning = wasTherapist && !stillTherapist ? futureBookedAppointmentWarning(saved.getId()) : null;
        return new UserUpdateResult(userMapper.toDto(saved), warning);
    }

    /**
     * At most one <em>active</em> user holds {@link JobFunction#HR}: requests to move a shift go to one
     * person. The functions live in a {@code TEXT[]}, so no index can say "at most one"; instead every change
     * that could add a holder first takes a transaction-scoped advisory lock and counts under it, so two
     * simultaneous assignments can't both pass (the second waits for the first to commit, then sees it).
     */
    private void requireSingleHrHolder(UserEntity candidate, String[] functions, boolean active) {
        if (!active || !Arrays.asList(functions).contains(JobFunction.HR.getValue())) {
            return;
        }
        userRepository.lockHrAssignment();
        userRepository.findActiveHrHolders().stream()
                .filter(other -> !other.getId().equals(candidate.getId()))
                .findFirst()
                .ifPresent(other -> {
                    throw new ConflictException("The HR function is already assigned to " + other.getName() + " - remove it from them first");
                });
    }

    private static String[] functionValues(List<JobFunction> functions) {
        return new LinkedHashSet<>(functions).stream().map(JobFunction::getValue).toArray(String[]::new);
    }

    private static String describeFunctions(String[] functions) {
        return functions.length == 0 ? "none" : String.join(", ", functions);
    }

    /**
     * Self-service password change for {@code PATCH /auth/password} - unlike {@link #resetPassword},
     * requires the caller to prove they know the current password. Returns the entity (not the
     * DTO) so the caller can read the bumped {@code tokenVersion} to issue a fresh token for the
     * session making this request.
     */
    @Transactional
    public UserEntity changeOwnPassword(String id, String currentPassword, String newPassword) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        if (!passwordEncoder.matches(currentPassword, entity.getPasswordHash())) {
            throw new UnauthorizedException("Current password is incorrect");
        }
        entity.setPasswordHash(passwordEncoder.encode(newPassword));
        entity.setTokenVersion(entity.getTokenVersion() + 1);
        UserEntity saved = userRepository.saveAndFlush(entity);
        auditLogService.record(AuditAction.USER_PASSWORD_RESET, AuditEntityType.USER, saved.getId(), saved.getName() + " changed their own password");
        return saved;
    }

    /**
     * Administrative reset for {@code PATCH /users/{id}/password} - ADMIN only, no current-password
     * check (this exists specifically for when the current password can't be trusted, e.g. a
     * suspected compromise). Bumps {@code tokenVersion}, immediately invalidating every token
     * already issued to this user.
     */
    @Transactional
    public User resetPassword(String id, String newPassword) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        entity.setPasswordHash(passwordEncoder.encode(newPassword));
        entity.setTokenVersion(entity.getTokenVersion() + 1);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_PASSWORD_RESET, AuditEntityType.USER, saved.getId(), "Password reset for " + saved.getEmail() + " by an administrator");
        return userMapper.toDto(saved);
    }

    /**
     * Enables/disables a staff account for {@code PATCH /users/{id}/active} - the closest thing
     * this stateless-JWT system has to revoking access on termination: JwtAuthFilter rejects
     * every request bearing this user's token on the very next request once disabled, regardless
     * of the token's remaining validity window. Mirrors {@link #updateRole}'s self-protection -
     * an admin can't lock themselves out by disabling their own account.
     */
    @Transactional
    public UserUpdateResult setActive(String id, String callerId, boolean active) {
        if (id.equals(callerId) && !active) {
            throw new BadRequestException("You can't disable your own account");
        }

        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        // Bringing back a deactivated HR holder must not create a second active one.
        requireSingleHrHolder(entity, entity.getJobFunctions(), active);
        entity.setActive(active);
        entity.setTokenVersion(entity.getTokenVersion() + 1);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_ACTIVE_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "User " + saved.getEmail() + " " + (active ? "re-enabled" : "disabled"));
        // A deactivated person receives nothing any more: their messenger link goes with the account.
        if (!active) {
            notificationChannelService.onUserDeactivated(saved);
        }

        String warning = !active ? futureBookedAppointmentWarning(saved.getId()) : null;
        return new UserUpdateResult(userMapper.toDto(saved), warning);
    }

    /**
     * {@code PATCH /users/{id}/overtime-eligibility} - see {@code User.overtimeEligible}'s own
     * openapi.yaml description for why this is a flag on the person rather than something
     * derived from a shift code. Like {@link #updateFunctions} and unlike
     * {@link #updateRole}/{@link #setActive}, this doesn't touch authentication at all: no
     * {@code tokenVersion} bump, no self-change restriction - there is nothing here a caller
     * could use to lock themselves out of anything.
     */
    @Transactional
    public User updateOvertimeEligible(String id, boolean overtimeEligible) {
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        entity.setOvertimeEligible(overtimeEligible);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_OVERTIME_ELIGIBILITY_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Overtime eligibility for " + saved.getName() + " set to " + saved.isOvertimeEligible());
        return userMapper.toDto(saved);
    }

    /**
     * {@code PATCH /users/{id}/name} - see {@code User.name}'s own openapi.yaml description: a
     * rename is retroactive everywhere {@code name} is read live (punch logs, roster grid), which
     * is the point for a typo fix or legal name change. Trimmed and checked for blank here as
     * well as by the schema's {@code minLength}, which a whitespace-only value would pass. No
     * {@code tokenVersion} bump, no self-change restriction - {@code name} isn't a JWT claim.
     */
    @Transactional
    public User updateName(String id, String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException("name must not be blank");
        }
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        String previous = entity.getName();
        entity.setName(trimmed);
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_NAME_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Renamed " + previous + " to " + saved.getName());
        return userMapper.toDto(saved);
    }

    /**
     * {@code PATCH /users/{id}/full-name} - see {@code User.fullName}'s own openapi.yaml
     * description. {@code fullName} must actually be present in the body (a string to assign, or
     * explicit {@code null} to clear) - same "a JsonNullable left undefined has no sensible no-op
     * interpretation" reasoning as {@link #updateEnrollmentNumber}. No {@code tokenVersion} bump,
     * no self-change restriction - like overtimeEligible, this doesn't touch authentication.
     */
    @Transactional
    public User updateFullName(String id, JsonNullable<String> fullName) {
        if (!fullName.isPresent()) {
            throw new BadRequestException("The full name must be given (send null to clear it)");
        }
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        entity.setFullName(normalizeFullName(fullName.get()));
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_FULL_NAME_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Full name for " + saved.getName() + " set to " + (saved.getFullName() != null ? saved.getFullName() : "none"));
        return userMapper.toDto(saved);
    }

    /** Trimmed; blank means unset, so a cleared text field stores null rather than "". */
    private static String normalizeFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        return fullName.trim();
    }

    /**
     * {@code PATCH /users/{id}/enrollment-number} - see {@code User.enrollmentNumber}'s own
     * openapi.yaml description for what a fingerprint terminal needs this for. {@code
     * enrollmentNumber} must actually be present in the body (a number to assign, or explicit
     * {@code null} to clear) - a {@code JsonNullable} left undefined means the caller omitted the
     * field entirely, which this endpoint has no sensible no-op interpretation for. No {@code
     * tokenVersion} bump, no self-change restriction - like functions/overtimeEligible, this
     * doesn't touch authentication.
     */
    @Transactional
    public User updateEnrollmentNumber(String id, JsonNullable<Integer> enrollmentNumber) {
        if (!enrollmentNumber.isPresent()) {
            throw new BadRequestException("The enrollment number must be given (send null to clear it)");
        }
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        entity.setEnrollmentNumber(enrollmentNumber.get());
        UserEntity saved;
        try {
            saved = userRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("This enrollment number is already assigned to another employee");
        }
        auditLogService.record(
                AuditAction.USER_ENROLLMENT_NUMBER_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Enrollment number for " + saved.getName() + " set to "
                        + (saved.getEnrollmentNumber() != null ? saved.getEnrollmentNumber() : "none"));
        return userMapper.toDto(saved);
    }

    /**
     * {@code PATCH /users/{id}/staff-area} - see {@code User.staffArea}'s own openapi.yaml
     * description for why this lives on the person rather than only on an {@code EmployeePattern}.
     * {@code staffArea} must actually be present in the body (an area to assign, or explicit
     * {@code null} to clear) - same "a JsonNullable left undefined has no sensible no-op
     * interpretation" reasoning as {@link #updateEnrollmentNumber}. No {@code tokenVersion} bump,
     * no self-change restriction - like functions/overtimeEligible, this doesn't touch
     * authentication.
     */
    @Transactional
    public User updateStaffArea(String id, JsonNullable<StaffArea> staffArea) {
        if (!staffArea.isPresent()) {
            throw new BadRequestException("The department must be given (send null to clear it)");
        }
        UserEntity entity = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        entity.setStaffArea(staffArea.get());
        UserEntity saved = userRepository.save(entity);
        auditLogService.record(
                AuditAction.USER_STAFF_AREA_CHANGED,
                AuditEntityType.USER,
                saved.getId(),
                "Staff area for " + saved.getName() + " set to " + (saved.getStaffArea() != null ? saved.getStaffArea().getValue() : "none"));
        return userMapper.toDto(saved);
    }

    /**
     * Warn-don't-block (see CLAUDE.md's Failure handling section): disabling a therapist, or
     * removing THERAPIST from them, never cancels or reassigns their future appointments
     * automatically - nothing in this system cascades a staff change onto dependent records
     * today, same as a cancelled/shortened booking not cascading onto its own spa appointments
     * (see SpaAppointmentService). This only surfaces the gap so a manager notices it.
     */
    private String futureBookedAppointmentWarning(String therapistUserId) {
        List<SpaAppointmentEntity> future = spaAppointmentRepository.findByTherapistUserIdAndStatusAndDateGreaterThanEqual(
                therapistUserId, SpaAppointmentStatus.BOOKED, LocalDate.now(clock));
        if (future.isEmpty()) {
            return null;
        }
        return "This user has " + future.size() + " upcoming spa appointment(s) still assigned to them - "
                + "they are not automatically cancelled or reassigned.";
    }
}
