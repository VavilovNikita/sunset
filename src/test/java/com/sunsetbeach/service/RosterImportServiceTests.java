package com.sunsetbeach.service;
import com.sunsetbeach.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.ShiftChangeRequestEntity;
import com.sunsetbeach.model.RosterImportKeptEntry;
import com.sunsetbeach.repository.ShiftChangeRequestRepository;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.FillColor;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RosterImportColorMappingInput;
import com.sunsetbeach.model.RosterImportNameMappingInput;
import com.sunsetbeach.model.RosterImportPreview;
import com.sunsetbeach.model.RosterImportResult;
import com.sunsetbeach.model.ShiftCode;
import com.sunsetbeach.model.ShiftCodeCreateInput;
import com.sunsetbeach.model.ShiftCodeKind;
import com.sunsetbeach.model.StaffArea;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.RosterEntryRepository;
import com.sunsetbeach.repository.RosterImportNameMappingRepository;
import com.sunsetbeach.repository.RosterImportShiftColorMappingRepository;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.rosterimport.ScheduleWorkbookBuilder;
import com.sunsetbeach.security.StaffPrincipal;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * {@link RosterImportService} against small, controlled synthetic workbooks built with {@link
 * ScheduleWorkbookBuilder} - parsing fidelity against the hotel's own real file is {@code
 * ScheduleWorkbookParserTests}' job; this covers the orchestration around it: mapping, the "9"
 * colour resolution (including the shape check at mapping time), commit, collision-skipping, and
 * commit's own idempotent-retry safety.
 */
@SpringBootTest
class RosterImportServiceTests extends AbstractIntegrationTest {

    @Autowired
    private RosterImportService rosterImportService;

    @Autowired
    private ShiftCodeService shiftCodeService;

    @Autowired
    private ShiftCodeRepository shiftCodeRepository;

    @Autowired
    private RosterEntryRepository rosterEntryRepository;

    @Autowired
    private RosterImportNameMappingRepository nameMappingRepository;

    @Autowired
    private RosterImportShiftColorMappingRepository colorMappingRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ShiftChangeRequestRepository shiftChangeRequestRepository;

    @Autowired
    private com.sunsetbeach.repository.NotificationRepository notificationRepository;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private final List<String> createdUserIds = new ArrayList<>();
    private final List<String> createdShiftCodeIds = new ArrayList<>();
    private UserEntity admin;

    @BeforeEach
    void setUpAdminAndSecurityContext() {
        admin = createUser(Role.ADMIN);
        StaffPrincipal principal = new StaffPrincipal(admin.getId(), admin.getEmail(), Role.ADMIN);
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        notificationRepository.deleteAll(notificationRepository.findAll().stream().filter(n -> createdUserIds.contains(n.getRecipientUserId())).toList());
        shiftChangeRequestRepository.deleteAll(
                shiftChangeRequestRepository.findAll().stream().filter(r -> createdUserIds.contains(r.getEmployeeUserId())).toList());
        rosterEntryRepository.deleteAll(rosterEntryRepository.findAll().stream().filter(e -> createdUserIds.contains(e.getEmployeeUserId())).toList());
        auditLogRepository.deleteAll(auditLogRepository.findAll().stream().filter(a -> createdUserIds.contains(a.getActorUserId())).toList());
        nameMappingRepository.deleteAll();
        colorMappingRepository.deleteAll();
        shiftCodeRepository.deleteAllById(createdShiftCodeIds);
        createdUserIds.forEach(userRepository::deleteById);
    }

    private UserEntity createUser(Role role) {
        UserEntity user = new UserEntity();
        user.setEmail("roster-import-test-" + UUID.randomUUID() + "@example.com");
        user.setName(user.getEmail());
        user.setPasswordHash(passwordEncoder.encode("irrelevant1"));
        user.setRole(role);
        user.setActive(true);
        UserEntity saved = userRepository.saveAndFlush(user);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private ShiftCode createCode(StaffArea area, String code, boolean countsAsWorked, String start1, String end1, String start2, String end2) {
        ShiftCodeKind kind;
        if (start2 != null) {
            kind = ShiftCodeKind.SPLIT;
        } else if (start1 != null) {
            kind = start1.compareTo("12:00") < 0 ? ShiftCodeKind.MORNING : ShiftCodeKind.EVENING;
        } else {
            kind = countsAsWorked ? ShiftCodeKind.OPEN_SCHEDULE : ShiftCodeKind.ABSENCE;
        }
        ShiftCodeCreateInput input = new ShiftCodeCreateInput(code, kind, countsAsWorked, true, "2020-01-01").staffArea(area);
        if (start1 != null) {
            input.startTime1(start1).endTime1(end1);
        }
        if (start2 != null) {
            input.startTime2(start2).endTime2(end2);
        }
        ShiftCode saved = shiftCodeService.create(input, admin.getId());
        createdShiftCodeIds.add(saved.getId());
        return saved;
    }

    private MockMultipartFile syntheticFile() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2)
                .department("Front Office")
                .person("Alice", "9", "PH")
                .nineFill("Alice", 0, true)
                .department("Kitchen")
                .person("Bob", "9", null)
                .nineFill("Bob", 0, false)
                .stopMarker()
                .build();
        return new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", in.readAllBytes());
    }

    @Test
    void preview_freshUpload_nothingMappedYet() throws IOException {
        createCode(StaffArea.FRONT_OFFICE, "PH", false, null, null, null, null);

        RosterImportPreview preview = rosterImportService.preview(syntheticFile(), 2026, 1);

        assertThat(preview.getIssues()).isEmpty();
        assertThat(preview.getNames()).extracting(n -> n.getRawName()).containsExactlyInAnyOrder("Alice", "Bob");
        assertThat(preview.getNames()).allMatch(n -> !n.getMapped());
        assertThat(preview.getCodes()).anySatisfy(c -> {
            assertThat(c.getRawCode()).isEqualTo("PH");
            assertThat(c.getResolved()).isTrue(); // PH's own ShiftCode already exists, no ambiguity to resolve
        });
        assertThat(preview.getCodes()).anySatisfy(c -> {
            assertThat(c.getRawCode()).isEqualTo("9");
            assertThat(c.getFillColor().get()).isEqualTo(FillColor.YELLOW);
            assertThat(c.getResolved()).isFalse();
        });
        assertThat(preview.getCodes()).anySatisfy(c -> {
            assertThat(c.getRawCode()).isEqualTo("9");
            assertThat(c.getFillColor().get()).isEqualTo(FillColor.BLUE);
            assertThat(c.getResolved()).isFalse();
        });
        // Two entries here because the two cells are different *colours* (Alice's yellow, Bob's
        // blue) - not because they're in different departments. Grouping is by (rawCode,
        // fillColor) only; see fullFlow_... below for the case that actually tests area-independence.
        assertThat(preview.getCodes().stream().filter(c -> c.getRawCode().equals("9")).count()).isEqualTo(2);
        assertThat(preview.getEntriesToCreate()).isEqualTo(0);
        assertThat(preview.getCanCommit()).isFalse();
    }

    @Test
    void colorMapping_shapeMismatch_isRejectedAtMappingTime() throws IOException {
        // A single-interval shift code offered for the YELLOW (single-shift) colour is fine...
        ShiftCode singleShift = createCode(StaffArea.FRONT_OFFICE, "9", true, "09:00", "18:00", null, null);
        rosterImportService.createColorMapping(new RosterImportColorMappingInput("9", FillColor.YELLOW, singleShift.getId()), admin.getId());

        // ...but offering that same single-interval code for BLUE (which means split) must be refused, not silently accepted.
        assertThatThrownBy(() -> rosterImportService.createColorMapping(
                new RosterImportColorMappingInput("9", FillColor.BLUE, singleShift.getId()), admin.getId()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("split");
    }

    /**
     * The whole point of keying this mapping globally: a colour is resolved once and serves every
     * department, not once per department. Two different areas both use the yellow "9" here - a
     * single mapping (against a shared ShiftCode, so both areas' own resolveActive lookups find
     * it) is enough for both to come back resolved, and neither name needs a second colour
     * mapping created for it.
     */
    @Test
    void colorMapping_resolvesAcrossDifferentAreasFromOneMapping() throws IOException {
        ShiftCode sharedSingleNine = createCode(null, "9", true, "09:00", "18:00", null, null);
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1)
                .department("Front Office")
                .person("Carol", "9")
                .nineFill("Carol", 0, true)
                .department("Admin")
                .person("Dave", "9")
                .nineFill("Dave", 0, true)
                .stopMarker()
                .build();
        MockMultipartFile file = new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", in.readAllBytes());
        UserEntity carol = createUser(Role.WAITER);
        UserEntity dave = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Carol").employeeUserId(carol.getId()), admin.getId());
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Dave").employeeUserId(dave.getId()), admin.getId());

        // One mapping call, made with Front Office's own shift code in mind...
        rosterImportService.createColorMapping(new RosterImportColorMappingInput("9", FillColor.YELLOW, sharedSingleNine.getId()), admin.getId());

        // ...and Admin's identically-coloured "9" is already resolved too, no second call needed.
        RosterImportPreview preview = rosterImportService.preview(file, 2026, 1);
        assertThat(preview.getCodes()).hasSize(1);
        assertThat(preview.getCodes().get(0).getResolved()).isTrue();
        assertThat(preview.getCodes().get(0).getOccurrences()).isEqualTo(2);
        assertThat(preview.getCanCommit()).isTrue();
        assertThat(preview.getEntriesToCreate()).isEqualTo(2);
    }

    @Test
    void fullFlow_previewMapCommit_thenRetryIsIdempotentViaCollisions() throws IOException {
        createCode(StaffArea.FRONT_OFFICE, "PH", false, null, null, null, null);
        ShiftCode frontOfficeNine = createCode(StaffArea.FRONT_OFFICE, "9", true, "09:00", "18:00", null, null);
        ShiftCode kitchenSplitNine = createCode(StaffArea.KITCHEN, "9B", true, "09:00", "13:00", "16:00", "21:00");
        UserEntity existingAlice = createUser(Role.WAITER);

        RosterImportPreview firstPreview = rosterImportService.preview(syntheticFile(), 2026, 1);
        String importId = firstPreview.getImportId();

        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(existingAlice.getId()), admin.getId());
        var bobMapping = rosterImportService.createNameMapping(new RosterImportNameMappingInput("Bob").newEmployeeName("Bob Created On The Spot"), admin.getId());
        createdUserIds.add(bobMapping.getEmployeeUserId());
        rosterImportService.createColorMapping(new RosterImportColorMappingInput("9", FillColor.YELLOW, frontOfficeNine.getId()), admin.getId());
        rosterImportService.createColorMapping(new RosterImportColorMappingInput("9", FillColor.BLUE, kitchenSplitNine.getId()), admin.getId());

        RosterImportPreview resolvedPreview = rosterImportService.preview(syntheticFile(), 2026, 1);
        assertThat(resolvedPreview.getCanCommit()).isTrue();
        assertThat(resolvedPreview.getEntriesToCreate()).isEqualTo(3); // Alice's 2 cells, Bob's 1 (his day 2 is a day off)

        RosterImportResult result = rosterImportService.commit(importId, admin.getId());
        assertThat(result.getCreated()).isEqualTo(3);
        assertThat(result.getSkippedCollisions()).isEqualTo(0);

        List<RosterEntryEntity> aliceEntries = rosterEntryRepository.findByEmployeeUserIdAndDateBetween(
                existingAlice.getId(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        assertThat(aliceEntries).hasSize(2);
        assertThat(aliceEntries).extracting(e -> e.getShiftCodeId()).contains(frontOfficeNine.getId());
        // Mapped to an existing account with no department - the sheet's department row fills it.
        assertThat(userRepository.findById(existingAlice.getId()).orElseThrow().getStaffArea()).isEqualTo(StaffArea.FRONT_OFFICE);

        List<AuditLogEntity> auditEntries =
                auditLogRepository.findAll().stream().filter(a -> a.getAction() == AuditAction.ROSTER_MONTH_IMPORTED && a.getActorUserId().equals(admin.getId())).toList();
        assertThat(auditEntries).hasSize(1);
        assertThat(auditEntries.get(0).getSummary()).contains("Jan 2026").contains("3");

        // Re-committing the same staged file (a retry after a lost response, or just running it
        // again by mistake) must not duplicate anything - every cell now collides instead.
        RosterImportResult retryResult = rosterImportService.commit(importId, admin.getId());
        assertThat(retryResult.getCreated()).isEqualTo(0);
        assertThat(retryResult.getSkippedCollisions()).isEqualTo(3);
        List<RosterEntryEntity> aliceEntriesAfterRetry = rosterEntryRepository.findByEmployeeUserIdAndDateBetween(
                existingAlice.getId(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        assertThat(aliceEntriesAfterRetry).hasSize(2); // still 2, not 4
    }

    @Test
    void commit_stillUnresolved_refuses() throws IOException {
        RosterImportPreview preview = rosterImportService.preview(syntheticFile(), 2026, 1);

        assertThatThrownBy(() -> rosterImportService.commit(preview.getImportId(), admin.getId())).isInstanceOf(BadRequestException.class);
    }

    @Test
    void commit_unknownImportId_isNotFound() {
        assertThatThrownBy(() -> rosterImportService.commit("does-not-exist", admin.getId())).isInstanceOf(NotFoundException.class);
    }

    // ---- "Replace this month with the file" ----------------------------------------------------------

    private MockMultipartFile replaceFile(String aliceCode1, String aliceCode2, String aliceCode3, String aliceCode4, String aliceCode5)
            throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2, 3, 4, 5)
                .department("Front Office")
                .person("Alice", aliceCode1, aliceCode2, aliceCode3, aliceCode4, aliceCode5)
                .stopMarker()
                .build();
        return new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", in.readAllBytes());
    }

    private RosterEntryEntity entry(UserEntity user, int day, ShiftCode code, boolean locked, String note) {
        RosterEntryEntity e = new RosterEntryEntity();
        e.setEmployeeUserId(user.getId());
        e.setDate(LocalDate.of(2026, 1, day));
        e.setShiftCodeId(code.getId());
        e.setLocked(locked);
        e.setNote(note);
        e.setCreatedByUserId(admin.getId());
        return rosterEntryRepository.saveAndFlush(e);
    }

    private List<RosterEntryEntity> januaryOf(UserEntity user) {
        return rosterEntryRepository.findByEmployeeUserIdAndDateBetween(user.getId(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)).stream()
                .sorted(java.util.Comparator.comparing(RosterEntryEntity::getDate)).toList();
    }

    @Test
    void replaceMonth_makesTheMonthMatchTheFile_exceptLockedAndSickLeave() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        ShiftCode late = createCode(StaffArea.FRONT_OFFICE, "L", true, "15:00", "23:00", null, null);
        ShiftCode sick = createCode(StaffArea.FRONT_OFFICE, "MC", false, null, null, null, null);
        shiftCodeService.updateRequiresCertificate(sick.getId(), true);
        UserEntity alice = createUser(Role.WAITER);
        UserEntity bob = createUser(Role.WAITER); // not in the file at all
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());

        RosterEntryEntity same = entry(alice, 1, early, false, "keep this note");
        entry(alice, 2, early, false, null); // the file says L
        RosterEntryEntity dayOffInFile = entry(alice, 3, late, false, null); // the file has nothing
        RosterEntryEntity sickDay = entry(alice, 4, sick, false, null); // no certificate on file - still sick leave
        RosterEntryEntity lockedDay = entry(alice, 5, late, true, null);
        RosterEntryEntity bobsEntry = entry(bob, 1, early, false, null);
        ShiftChangeRequestEntity request = new ShiftChangeRequestEntity();
        request.setEmployeeUserId(alice.getId());
        request.setRosterEntryId(dayOffInFile.getId());
        request.setType("DELETE");
        request.setChannel("ADMIN_UI");
        request.setShiftDate(dayOffInFile.getDate());
        request.setShiftCodeId(late.getId());
        request.setShiftCode("L");
        request.setReason("test");
        request = shiftChangeRequestRepository.saveAndFlush(request);

        // file: E, L, (off), E, (off)
        RosterImportPreview preview = rosterImportService.preview(replaceFile("E", "L", null, "E", null), 2026, 1, true);
        assertThat(preview.getReplaceMonth()).isTrue();
        assertThat(preview.getCanCommit()).isTrue();
        assertThat(preview.getCollisions()).isEmpty();
        assertThat(preview.getEntriesToCreate()).isEqualTo(1);
        assertThat(preview.getEntriesToRemove()).isEqualTo(2); // day 2 (replaced) and day 3 (off)
        assertThat(preview.getEntriesUnchanged()).isEqualTo(1);
        assertThat(preview.getKept()).extracting(RosterImportKeptEntry::getReason)
                .containsExactlyInAnyOrder(RosterImportKeptEntry.ReasonEnum.SICK_LEAVE, RosterImportKeptEntry.ReasonEnum.LOCKED);
        // A preview writes nothing.
        assertThat(januaryOf(alice)).hasSize(5);
        assertThat(rosterEntryRepository.findById(dayOffInFile.getId())).isPresent();

        RosterImportResult result = rosterImportService.commit(preview.getImportId(), admin.getId());
        assertThat(result.getCreated()).isEqualTo(1);
        assertThat(result.getRemoved()).isEqualTo(2);
        assertThat(result.getUnchanged()).isEqualTo(1);
        assertThat(result.getKept()).isEqualTo(2);

        List<RosterEntryEntity> after = januaryOf(alice);
        assertThat(after).hasSize(4); // days 1, 2, 4, 5
        assertThat(after.get(0).getId()).isEqualTo(same.getId()); // same code: the very row, note and all
        assertThat(after.get(0).getNote()).isEqualTo("keep this note");
        assertThat(after.get(1).getShiftCodeId()).isEqualTo(late.getId()); // replaced
        assertThat(after.get(2).getId()).isEqualTo(sickDay.getId());
        assertThat(after.get(3).getId()).isEqualTo(lockedDay.getId());
        assertThat(rosterEntryRepository.findById(dayOffInFile.getId())).isEmpty();
        assertThat(rosterEntryRepository.findById(bobsEntry.getId())).isPresent(); // not in the file: not touched

        ShiftChangeRequestEntity expired = shiftChangeRequestRepository.findById(request.getId()).orElseThrow();
        assertThat(expired.getStatus()).isEqualTo("EXPIRED");

        List<AuditLogEntity> audits = auditLogRepository.findAll().stream()
                .filter(a -> a.getAction() == AuditAction.ROSTER_MONTH_IMPORTED && a.getActorUserId().equals(admin.getId())).toList();
        assertThat(audits).hasSize(1);
        assertThat(audits.get(0).getSummary()).startsWith("Replaced Jan 2026 schedule: 1 created, 2 removed, 1 unchanged, 2 kept");

        // Running it again changes nothing: everything now matches (or is kept).
        RosterImportPreview again = rosterImportService.preview(replaceFile("E", "L", null, "E", null), 2026, 1, true);
        RosterImportResult second = rosterImportService.commit(again.getImportId(), admin.getId());
        assertThat(second.getCreated()).isZero();
        assertThat(second.getRemoved()).isZero();
        assertThat(second.getUnchanged()).isEqualTo(2);
        assertThat(januaryOf(alice)).hasSize(4);
    }

    @Test
    void replaceMonth_fileAgreeingWithSickLeaveOrLock_isUnchangedNotKept() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        ShiftCode sick = createCode(StaffArea.FRONT_OFFICE, "MC", false, null, null, null, null);
        shiftCodeService.updateRequiresCertificate(sick.getId(), true);
        UserEntity alice = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        entry(alice, 1, sick, false, null);
        entry(alice, 2, early, true, null);

        RosterImportPreview preview = rosterImportService.preview(replaceFile("MC", "E", null, null, null), 2026, 1, true);

        assertThat(preview.getEntriesUnchanged()).isEqualTo(2);
        assertThat(preview.getKept()).isEmpty();
        assertThat(preview.getEntriesToRemove()).isZero();
    }

    @Test
    void replaceMonth_deactivatedEmployeeInTheFile_refusesTheWholeCommitAndRemovesNothing() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        ShiftCode late = createCode(StaffArea.FRONT_OFFICE, "L", true, "15:00", "23:00", null, null);
        UserEntity alice = createUser(Role.WAITER);
        UserEntity carol = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Carol").employeeUserId(carol.getId()), admin.getId());
        entry(alice, 1, early, false, null);
        entry(alice, 2, late, false, null);
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2)
                .department("Front Office")
                .person("Alice", "L", "L")
                .person("Carol", "E", null)
                .stopMarker()
                .build();
        MockMultipartFile file = new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", in.readAllBytes());
        RosterImportPreview preview = rosterImportService.preview(file, 2026, 1, true);
        carol.setActive(false);
        userRepository.saveAndFlush(carol);

        assertThatThrownBy(() -> rosterImportService.commit(preview.getImportId(), admin.getId())).isInstanceOf(BadRequestException.class);

        List<RosterEntryEntity> after = januaryOf(alice);
        assertThat(after).extracting(RosterEntryEntity::getShiftCodeId).containsExactly(early.getId(), late.getId());
    }

    private MockMultipartFile fileWithAnEmptyRow() throws IOException {
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2, 3, 4, 5)
                .department("Front Office")
                .person("Alice", "E", "E", "E")
                .person("Away", null, null, null)
                .stopMarker()
                .build();
        return new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", in.readAllBytes());
    }

    /** A sheet of days 1-5 says nothing about the 6th: in replace mode that day used to be emptied. */
    @Test
    void replaceMonth_daysTheSheetHasNoColumnFor_keepTheirShifts_andAreNamed() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        UserEntity alice = createUser(Role.WAITER);
        UserEntity away = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Away").employeeUserId(away.getId()), admin.getId());
        entry(away, 1, early, false, null);
        entry(away, 6, early, false, null);

        RosterImportPreview preview = rosterImportService.preview(fileWithAnEmptyRow(), 2026, 1, true);
        assertThat(preview.getMissingDays()).hasSize(26).startsWith(6);
        assertThat(preview.getEntriesToRemove()).isEqualTo(1);
        rosterImportService.commit(preview.getImportId(), admin.getId());

        assertThat(januaryOf(away)).extracting(e -> e.getDate().getDayOfMonth()).containsExactly(6);
    }

    @Test
    void aCodeInSmallLetters_isTheCode_andAnUnknownOneIsOneLine() throws IOException {
        createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        UserEntity alice = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        InputStream in = new ScheduleWorkbookBuilder("Jan26", 1, 2, 3, 4, 5)
                .department("Front Office").person("Alice", "e", "Q7", "Q7", "Q7", "Q7").stopMarker().build();

        RosterImportPreview preview = rosterImportService.preview(
                new MockMultipartFile("file", "schedule.xlsx", "application/vnd.openxmlformats", in.readAllBytes()), 2026, 1);

        assertThat(preview.getEntriesToCreate()).isEqualTo(1);
        assertThat(preview.getIssues()).singleElement().satisfies(i -> assertThat(i.getMessage())
                .contains("Unknown code \"Q7\" for Front office").contains("4 cells"));
    }

    @Test
    void replaceMonth_aPersonWhoseRowIsEmptyAllMonth_losesTheirShifts_exceptLockedAndSickLeave() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        ShiftCode sick = createCode(StaffArea.FRONT_OFFICE, "MC", false, null, null, null, null);
        shiftCodeService.updateRequiresCertificate(sick.getId(), true);
        UserEntity alice = createUser(Role.WAITER);
        UserEntity away = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        entry(away, 1, early, false, null);
        entry(away, 2, sick, false, null);
        entry(away, 3, early, true, null);
        entry(away, 5, early, false, null);

        // Unmapped empty row: a name to map, so the import cannot be committed yet - in replace mode only.
        RosterImportPreview unmapped = rosterImportService.preview(fileWithAnEmptyRow(), 2026, 1, true);
        assertThat(unmapped.getCanCommit()).isFalse();
        assertThat(unmapped.getNames()).anySatisfy(n -> {
            assertThat(n.getRawName()).isEqualTo("Away");
            assertThat(n.getOccurrences()).isZero();
            assertThat(n.getMapped()).isFalse();
        });
        RosterImportPreview ordinary = rosterImportService.preview(fileWithAnEmptyRow(), 2026, 1);
        assertThat(ordinary.getNames()).extracting(n -> n.getRawName()).containsExactly("Alice");

        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Away").employeeUserId(away.getId()), admin.getId());

        // The ordinary mode changes nothing for them.
        RosterImportPreview plain = rosterImportService.preview(fileWithAnEmptyRow(), 2026, 1);
        rosterImportService.commit(plain.getImportId(), admin.getId());
        assertThat(januaryOf(away)).hasSize(4);

        RosterImportPreview preview = rosterImportService.preview(fileWithAnEmptyRow(), 2026, 1, true);
        assertThat(preview.getCanCommit()).isTrue();
        assertThat(preview.getEntriesToRemove()).isEqualTo(2); // days 1 and 5
        assertThat(preview.getKept()).extracting(RosterImportKeptEntry::getReason)
                .containsExactlyInAnyOrder(RosterImportKeptEntry.ReasonEnum.SICK_LEAVE, RosterImportKeptEntry.ReasonEnum.LOCKED);
        assertThat(januaryOf(away)).hasSize(4); // a preview writes nothing

        RosterImportResult result = rosterImportService.commit(preview.getImportId(), admin.getId());
        assertThat(result.getRemoved()).isEqualTo(2);
        assertThat(januaryOf(away)).extracting(e -> e.getDate().getDayOfMonth()).containsExactly(2, 3);
    }

    @Test
    void replaceMonth_aDeactivatedPersonWithAnEmptyRow_commitsAndKeepsTheirShifts() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        UserEntity alice = createUser(Role.WAITER);
        UserEntity away = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Away").employeeUserId(away.getId()), admin.getId());
        entry(away, 1, early, false, null);
        away.setActive(false);
        userRepository.saveAndFlush(away);

        RosterImportPreview preview = rosterImportService.preview(fileWithAnEmptyRow(), 2026, 1, true);
        assertThat(preview.getEntriesToRemove()).isZero();
        assertThat(preview.getKept()).singleElement().satisfies(k -> assertThat(k.getReason()).isEqualTo(RosterImportKeptEntry.ReasonEnum.INACTIVE));

        RosterImportResult result = rosterImportService.commit(preview.getImportId(), admin.getId());
        assertThat(result.getRemoved()).isZero();
        assertThat(result.getKept()).isEqualTo(1);
        assertThat(januaryOf(away)).hasSize(1);
        assertThat(januaryOf(alice)).hasSize(3);
    }

    @Test
    void withoutTheOption_anExistingEntryIsStillACollision() throws IOException {
        ShiftCode early = createCode(StaffArea.FRONT_OFFICE, "E", true, "07:00", "15:00", null, null);
        createCode(StaffArea.FRONT_OFFICE, "L", true, "15:00", "23:00", null, null);
        UserEntity alice = createUser(Role.WAITER);
        rosterImportService.createNameMapping(new RosterImportNameMappingInput("Alice").employeeUserId(alice.getId()), admin.getId());
        entry(alice, 1, early, false, null);

        RosterImportPreview preview = rosterImportService.preview(replaceFile("L", null, null, null, null), 2026, 1);

        assertThat(preview.getReplaceMonth()).isFalse();
        assertThat(preview.getCollisions()).hasSize(1);
        assertThat(preview.getEntriesToRemove()).isZero();
        RosterImportResult result = rosterImportService.commit(preview.getImportId(), admin.getId());
        assertThat(result.getRemoved()).isZero();
        assertThat(result.getSkippedCollisions()).isEqualTo(1);
        assertThat(januaryOf(alice).get(0).getShiftCodeId()).isEqualTo(early.getId());
    }
}
