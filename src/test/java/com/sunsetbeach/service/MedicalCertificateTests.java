package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.sunsetbeach.entity.MedicalCertificateEntity;
import com.sunsetbeach.entity.MedicalCertificateFileEntity;
import com.sunsetbeach.entity.RosterEntryEntity;
import com.sunsetbeach.entity.ShiftChangeRequestEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RosterEntry;
import com.sunsetbeach.model.RosterEntryCreateInput;
import com.sunsetbeach.model.ShiftChangeRequestChannel;
import com.sunsetbeach.model.ShiftChangeRequestType;
import com.sunsetbeach.model.ShiftCode;
import com.sunsetbeach.model.ShiftCodeCreateInput;
import com.sunsetbeach.model.ShiftCodeKind;
import com.sunsetbeach.model.ShiftCodeVersionInput;
import com.sunsetbeach.repository.MedicalCertificateFileRepository;
import com.sunsetbeach.repository.MedicalCertificateRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.security.StaffPrincipal;
import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Medical certificates and the sick-leave write, through the real filter chain. The tests are the ones that
 * would catch a leak (who gets a file, what a log or a message says, a public path) or a silent wrong result
 * (a half-written period, a certificate shown on the wrong day, a shift request left waiting). Shares the
 * notification tests' context: the bot message about a replaced shift is part of what is checked.
 */
class MedicalCertificateTests extends NotificationTestBase {

    private static final byte[] PDF = "%PDF-1.7\nnot a real document\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};
    private static final byte[] EXE = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};
    private static final String NOTE = "Dengue fever, strict bed rest";
    private static final String FILE_NAME = "dengue-result.pdf";

    private static final LocalDate D1 = TODAY.plusDays(2);
    private static final LocalDate D2 = TODAY.plusDays(3);
    private static final LocalDate D3 = TODAY.plusDays(4);
    private static final LocalDate D4 = TODAY.plusDays(5);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MedicalCertificateRepository certificateRepository;
    @Autowired private MedicalCertificateFileRepository certificateFileRepository;
    @Autowired private MedicalCertificateStorage storage;
    @Autowired private ShiftChangeRequestService requestService;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Value("${app.uploads.root}") private String uploadsRoot;

    private UserEntity admin;
    private UserEntity manager;
    private UserEntity hr;
    private UserEntity employee;
    private ShiftCode worked;
    private ShiftCode mc;
    private ShiftCode dayOff;

    @BeforeEach
    void people() {
        admin = user("Ada Admin", Role.ADMIN);
        manager = user("Mia Manager", Role.MANAGER);
        hr = user("Hana HR", Role.WAITER, "HR");
        employee = user("Eve Employee", Role.WAITER);
        worked = shiftCode("09:00", "18:00", manager);
        mc = absence("MC", true);
        dayOff = absence("PH", false);
    }

    @AfterEach
    void removeCertificates() throws IOException {
        for (MedicalCertificateEntity c : certificateRepository.findAll()) {
            if (userIds.contains(c.getEmployeeUserId())) {
                certificateFileRepository.deleteAll(certificateFileRepository.findByCertificateIdOrderByUploadedAtAscIdAsc(c.getId()));
                certificateRepository.delete(c);
                deleteTree(certificateRoot().resolve(c.getId()));
            }
        }
        auditLogRepository.deleteAll(auditLogRepository.findAll().stream().filter(a -> userIds.contains(a.getActorUserId())).toList());
    }

    // ---- helpers -----------------------------------------------------------------------------------------

    private ShiftCode absence(String prefix, boolean requiresCertificate) {
        ShiftCode code = shiftCodeService.create(
                new ShiftCodeCreateInput(prefix + UUID.randomUUID().toString().substring(0, 5), ShiftCodeKind.ABSENCE, false, true, "2020-01-01")
                        .requiresCertificate(requiresCertificate),
                manager.getId());
        shiftCodeIds.add(code.getId());
        return code;
    }

    private RosterEntryEntity entry(UserEntity who, LocalDate date, ShiftCode code) {
        actAs(manager);
        rosterService.createEntry(new RosterEntryCreateInput(who.getId(), date.toString(), code.getId()), manager.getId());
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        rosterChangeMarkRepository.deleteAll(rosterChangeMarkRepository.findAll().stream().filter(m -> m.getEmployeeUserId().equals(who.getId())).toList());
        return rosterEntryRepository.findByEmployeeUserIdAndDate(who.getId(), date).orElseThrow();
    }

    private <T extends AbstractMockHttpServletRequestBuilder<?>> T as(T request, UserEntity who) {
        request.header("Authorization", "Bearer " + jwtService.issue(new StaffPrincipal(who.getId(), who.getEmail(), who.getRole())));
        return request;
    }

    private MockHttpServletResponse send(AbstractMockHttpServletRequestBuilder<?> request, UserEntity who) throws Exception {
        return mockMvc.perform(as(request, who)).andReturn().getResponse();
    }

    private static MockMultipartFile file(String name, byte[] content) {
        // The client's own content type is deliberately a lie: only the bytes may decide.
        return new MockMultipartFile("files", name, "text/html", content);
    }

    private MockMultipartHttpServletRequestBuilder upload(LocalDate from, LocalDate to, String note, MockMultipartFile... files) {
        MockMultipartHttpServletRequestBuilder request = multipart(HttpMethod.POST, "/medical-certificates");
        request.param("employeeUserId", employee.getId()).param("fromDate", from.toString()).param("toDate", to.toString());
        if (note != null) {
            request.param("note", note);
        }
        Arrays.stream(files).forEach(request::file);
        return request;
    }

    private MockMultipartHttpServletRequestBuilder sickLeave(ShiftCode code, LocalDate from, LocalDate to, String note, MockMultipartFile... files) {
        MockMultipartHttpServletRequestBuilder request = multipart(HttpMethod.POST, "/roster/medical-leave");
        request.param("employeeUserId", employee.getId()).param("fromDate", from.toString()).param("toDate", to.toString())
                .param("shiftCodeId", code.getId());
        if (note != null) {
            request.param("note", note);
        }
        Arrays.stream(files).forEach(request::file);
        return request;
    }

    private JsonNode json(MockHttpServletResponse response) throws Exception {
        return objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
    }

    /** A certificate filed by the HR director, with these files. */
    private JsonNode certificate(LocalDate from, LocalDate to, String note, MockMultipartFile... files) throws Exception {
        MockHttpServletResponse response = send(upload(from, to, note, files), hr);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        return json(response);
    }

    private static String id(JsonNode node) {
        return node.get("id").asString();
    }

    private static String fileUrl(JsonNode certificate, int index) {
        return "/medical-certificates/" + id(certificate) + "/files/" + id(certificate.get("files").get(index));
    }

    private Path certificateRoot() {
        return Path.of(uploadsRoot).toAbsolutePath().normalize().resolve("medical-certificates");
    }

    private List<Path> filesOnDisk() throws IOException {
        if (!Files.isDirectory(certificateRoot())) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(certificateRoot())) {
            return files.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }

    private long certificatesOfEmployee() {
        return certificateRepository.findAll().stream().filter(c -> c.getEmployeeUserId().equals(employee.getId())).count();
    }

    private String codeOn(LocalDate date) {
        return rosterEntryRepository.findByEmployeeUserIdAndDate(employee.getId(), date).map(RosterEntryEntity::getShiftCodeId).orElse(null);
    }

    private List<com.sunsetbeach.entity.AuditLogEntity> auditOfPeople() {
        return auditLogRepository.findAll().stream().filter(a -> userIds.contains(a.getActorUserId())).toList();
    }

    // ---- who may do what ---------------------------------------------------------------------------------

    @Test
    void theHrDirectorAndAdministratorsOpenFiles_aManagerOnlySeesThatTheyExist() throws Exception {
        JsonNode certificate = certificate(D1, D2, NOTE, file(FILE_NAME, PDF));

        MockHttpServletResponse list = send(get("/medical-certificates").param("employeeUserId", employee.getId()), manager);
        assertThat(list.getStatus()).isEqualTo(200);
        assertThat(json(list).get(0).get("fileCount").asInt()).isEqualTo(1);

        assertThat(send(get(fileUrl(certificate, 0)), manager).getStatus()).isEqualTo(403);
        assertThat(send(upload(D1, D2, null, file("a.pdf", PDF)), manager).getStatus()).isEqualTo(403);
        assertThat(send(multipart(HttpMethod.POST, "/medical-certificates/" + id(certificate) + "/files").file(file("a.pdf", PDF)), manager)
                .getStatus()).isEqualTo(403);
        assertThat(send(patch("/medical-certificates/" + id(certificate)).contentType(MediaType.APPLICATION_JSON).content("{\"note\":null}"), manager)
                .getStatus()).isEqualTo(403);
        assertThat(certificatesOfEmployee()).isEqualTo(1);

        for (UserEntity reader : List.of(hr, admin)) {
            MockHttpServletResponse download = send(get(fileUrl(certificate, 0)), reader);
            assertThat(download.getStatus()).isEqualTo(200);
            assertThat(download.getContentAsByteArray()).isEqualTo(PDF);
            assertThat(download.getContentType()).isEqualTo("application/pdf");
            assertThat(download.getHeader("Content-Disposition")).startsWith("attachment").contains("dengue-result.pdf");
            assertThat(download.getHeader("Cache-Control")).isEqualTo("no-store");
            assertThat(download.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        }
        // Who opened whose certificate - the manager's refused attempt is not an opening.
        assertThat(auditOfPeople()).filteredOn(a -> a.getAction() == AuditAction.MEDICAL_CERTIFICATE_FILE_DOWNLOADED)
                .extracting(com.sunsetbeach.entity.AuditLogEntity::getActorUserId)
                .containsExactlyInAnyOrder(hr.getId(), admin.getId());
    }

    @Test
    void aManagerWithoutHrGetsNoNoteAndNoFileNameInAnyResponse() throws Exception {
        entry(employee, D1, mc);
        JsonNode certificate = certificate(D1, D2, NOTE, file(FILE_NAME, PDF), file("dengue-followup.png", PNG));
        certificate(D3, D3, null, file(FILE_NAME, PDF));
        String base = "/medical-certificates/" + id(certificate);

        MockHttpServletResponse list = send(get("/medical-certificates").param("employeeUserId", employee.getId()), manager);

        assertThat(list.getStatus()).isEqualTo(200);
        assertThat(json(list)).hasSize(2).allSatisfy(c -> {
            // Left out altogether: not null, not an empty list, not a placeholder.
            assertThat(c.has("note")).isFalse();
            assertThat(c.has("files")).isFalse();
            assertThat(c.propertyNames()).containsExactlyInAnyOrder(
                    "id", "employeeUserId", "employeeName", "fromDate", "toDate", "uploadedByUserId", "uploadedByName", "createdAt", "fileCount");
        });
        assertThat(json(list).valueStream().map(c -> c.get("fileCount").asInt())).containsExactlyInAnyOrder(1, 2);

        // Everything else a manager can ask about it, refusals included.
        List<MockHttpServletResponse> responses = new ArrayList<>(List.of(list));
        for (AbstractMockHttpServletRequestBuilder<?> request : List.<AbstractMockHttpServletRequestBuilder<?>>of(
                get("/medical-certificates"), get("/roster?year=2033&month=5"), get("/audit-log?entityType=MEDICAL_CERTIFICATE"),
                sickLeave(mc, D1, D1, null), upload(D1, D1, null, file("a.pdf", PDF)), get(fileUrl(certificate, 0)),
                patch(base).contentType(MediaType.APPLICATION_JSON).content("{}"), delete(base), delete(fileUrl(certificate, 0)))) {
            responses.add(send(request, manager));
        }
        for (MockHttpServletResponse response : responses) {
            assertThat(response.getContentAsString(StandardCharsets.UTF_8).toLowerCase()).doesNotContain("dengue");
            assertThat(String.valueOf(response.getHeader("Content-Disposition"))).doesNotContain("dengue");
        }

        // The HR director, an administrator, and a manager who is also the HR director get both.
        UserEntity hrManager = user("Harriet", Role.MANAGER, "HR");
        for (UserEntity reader : List.of(hr, admin, hrManager)) {
            JsonNode full = json(send(get("/medical-certificates").param("employeeUserId", employee.getId()).param("to", D2.toString()), reader)).get(0);
            assertThat(full.get("note").asString()).isEqualTo(NOTE);
            assertThat(full.get("fileCount").asInt()).isEqualTo(2);
            assertThat(full.get("files").valueStream().map(f -> f.get("originalName").asString()))
                    .containsExactlyInAnyOrder(FILE_NAME, "dengue-followup.png");
        }
    }

    @Test
    void theMigrationFlagsEveryVersionOfMc_andRunningItAgainTouchesNothing() throws IOException {
        String sql = new String(
                getClass().getResourceAsStream("/db/migration/V170__medical_certificate_flag_on_every_mc_version.sql").readAllBytes(),
                StandardCharsets.UTF_8);
        String retired = version("mc", ShiftCodeKind.ABSENCE, false, null, "2019-01-01", false);
        String beforeKind = version(" Mc ", null, false, null, "2019-02-01", false);
        String active = version("MC", ShiftCodeKind.ABSENCE, true, null, "2019-03-01", true);
        String worked = version("MC", ShiftCodeKind.MORNING, false, "09:00", "2018-01-01", false);
        String other = version("MCX", ShiftCodeKind.ABSENCE, false, null, "2019-01-01", false);

        jdbc.execute(sql);

        for (String id : List.of(retired, beforeKind, active)) {
            assertThat(shiftCodeRepository.findById(id).orElseThrow()).satisfies(c -> {
                assertThat(c.isRequiresCertificate()).as(c.getCode() + " " + c.getEffectiveFrom()).isTrue();
                assertThat(c.getKind()).isEqualTo(ShiftCodeKind.ABSENCE);
            });
        }
        assertThat(shiftCodeRepository.findById(worked).orElseThrow().isRequiresCertificate()).isFalse();
        assertThat(shiftCodeRepository.findById(other).orElseThrow().isRequiresCertificate()).isFalse();

        // A row Postgres rewrote gets a new xmin, so an unchanged list means the second run updated no row.
        String versions = "SELECT id || ':' || xmin::text FROM \"ShiftCode\" ORDER BY id";
        List<String> after = jdbc.queryForList(versions, String.class);
        jdbc.execute(sql);
        assertThat(jdbc.queryForList(versions, String.class)).isEqualTo(after);
    }

    private String version(String code, ShiftCodeKind kind, boolean requiresCertificate, String start, String effectiveFrom, boolean current) {
        com.sunsetbeach.entity.ShiftCodeEntity entity = new com.sunsetbeach.entity.ShiftCodeEntity();
        entity.setCode(code);
        entity.setKind(kind);
        entity.setRequiresCertificate(requiresCertificate);
        if (start != null) {
            entity.setStartTime1(java.time.LocalTime.parse(start));
            entity.setEndTime1(java.time.LocalTime.parse(start).plusHours(8));
            entity.setCountsAsWorked(true);
        }
        entity.setPaid(true);
        entity.setEffectiveFrom(LocalDate.parse(effectiveFrom));
        entity.setActive(current);
        entity.setCreatedByUserId(manager.getId());
        String id = shiftCodeRepository.saveAndFlush(entity).getId();
        shiftCodeIds.add(id);
        return id;
    }

    @Test
    void withoutManagerRankOrTheHrFunction_everythingIsRefused() throws Exception {
        JsonNode certificate = certificate(D1, D1, null, file("a.pdf", PDF));
        RosterEntryEntity sickDay = entry(employee, D1, mc);
        String base = "/medical-certificates/" + id(certificate);

        for (UserEntity nobody : List.of(user("Cass Cashier", Role.CASHIER), user("Wim Waiter", Role.WAITER, "ENGINEER", "THERAPIST"))) {
            for (AbstractMockHttpServletRequestBuilder<?> request : List.of(
                    get("/medical-certificates"), upload(D1, D1, null, file("b.pdf", PDF)),
                    multipart(HttpMethod.POST, base + "/files").file(file("b.pdf", PDF)),
                    get(fileUrl(certificate, 0)),
                    patch(base).contentType(MediaType.APPLICATION_JSON).content("{}"),
                    delete(base), delete(fileUrl(certificate, 0)),
                    sickLeave(mc, D2, D2, null), delete("/roster/entries/" + sickDay.getId()))) {
                assertThat(send(request, nobody).getStatus()).as(nobody.getName() + " " + request.buildRequest(null).getRequestURI()).isEqualTo(403);
            }
        }
        assertThat(codeOn(D1)).isEqualTo(mc.getId());
        assertThat(codeOn(D2)).isNull();
        assertThat(certificatesOfEmployee()).isEqualTo(1);
    }

    @Test
    void onlyAnAdministratorDeletes_andTheFilesLeaveTheDisk() throws Exception {
        JsonNode certificate = certificate(D1, D2, null, file("a.pdf", PDF), file("b.png", PNG));
        String base = "/medical-certificates/" + id(certificate);
        Path directory = certificateRoot().resolve(id(certificate));
        assertThat(filesOnDisk().stream().filter(p -> p.startsWith(directory))).hasSize(2);

        for (UserEntity notAdmin : List.of(hr, manager)) {
            assertThat(send(delete(base), notAdmin).getStatus()).isEqualTo(403);
            assertThat(send(delete(fileUrl(certificate, 0)), notAdmin).getStatus()).isEqualTo(403);
        }
        assertThat(filesOnDisk().stream().filter(p -> p.startsWith(directory))).hasSize(2);

        MockHttpServletResponse oneGone = send(delete(fileUrl(certificate, 0)), admin);
        assertThat(oneGone.getStatus()).isEqualTo(200);
        assertThat(json(oneGone).get("files")).hasSize(1);
        assertThat(filesOnDisk().stream().filter(p -> p.startsWith(directory))).hasSize(1);
        // A certificate is never left with nothing in it.
        assertThat(send(delete(fileUrl(json(oneGone), 0)), admin).getStatus()).isEqualTo(409);

        assertThat(send(delete(base), admin).getStatus()).isEqualTo(200);
        assertThat(certificatesOfEmployee()).isZero();
        assertThat(directory).doesNotExist();
        assertThat(auditOfPeople()).extracting(com.sunsetbeach.entity.AuditLogEntity::getAction)
                .contains(AuditAction.MEDICAL_CERTIFICATE_FILE_DELETED, AuditAction.MEDICAL_CERTIFICATE_DELETED);
    }

    @Test
    void nothingUnderThePublicUploadsPath_servesACertificate() throws Exception {
        JsonNode certificate = certificate(D1, D1, null, file("a.pdf", PDF));
        String stored = certificateFileRepository.findByCertificateIdOrderByUploadedAtAscIdAsc(id(certificate)).get(0).getStoredName();
        assertThat(certificateRoot().resolve(id(certificate)).resolve(stored)).isRegularFile();

        for (String path : List.of(
                "/uploads/medical-certificates/" + id(certificate) + "/" + stored,
                "/uploads/rooms/medical-certificates/" + stored,
                "/uploads/rooms/" + id(certificate) + "/" + stored)) {
            MockHttpServletResponse response = mockMvc.perform(get(path)).andReturn().getResponse();
            assertThat(response.getStatus()).as(path).isEqualTo(404);
        }
    }

    @Test
    void aDownloadStaysInsideTheCertificatesOwnRecordedFiles() throws Exception {
        JsonNode certificate = certificate(D1, D1, null, file("a.pdf", PDF));
        JsonNode other = certificate(D2, D2, null, file("b.pdf", PDF));
        Path directory = certificateRoot().resolve(id(certificate));
        Files.write(directory.resolve("stray.pdf"), PDF);
        String base = "/medical-certificates/" + id(certificate) + "/files/";

        // A file lying in the folder but in no row, and another certificate's file.
        assertThat(send(get(base + "stray.pdf"), hr).getStatus()).isEqualTo(404);
        assertThat(send(get(base + id(other.get("files").get(0))), hr).getStatus()).isEqualTo(404);
        assertThat(send(get("/medical-certificates/nope/files/" + id(certificate.get("files").get(0))), hr).getStatus()).isEqualTo(404);
        // "../" in the address never reaches a file (the firewall refuses an encoded slash before any controller).
        MockHttpServletResponse traversal = send(get(base + "{fileId}", "../../secret.txt"), hr);
        assertThat(traversal.getStatus()).isBetween(400, 404);

        // Even a row that points outside the folder is not followed.
        Path secret = Path.of(uploadsRoot).toAbsolutePath().normalize().resolve("medical-secret-" + UUID.randomUUID() + ".txt");
        Files.writeString(secret, "secret");
        try {
            jdbc.update("UPDATE \"MedicalCertificateFile\" SET \"storedName\" = ? WHERE \"certificateId\" = ?",
                    "../../" + secret.getFileName(), id(certificate));
            MockHttpServletResponse response = send(get(fileUrl(certificate, 0)), hr);
            assertThat(response.getStatus()).isEqualTo(404);
            assertThatThrownBy(() -> storage.resolve("..", secret.getFileName().toString())).isInstanceOf(NotFoundException.class);
        } finally {
            Files.delete(secret);
            Files.delete(directory.resolve("stray.pdf"));
        }
    }

    // ---- what is accepted --------------------------------------------------------------------------------

    @Test
    void theTypeComesFromTheBytes_andARefusedUploadStoresNothing() throws Exception {
        List<Path> before = filesOnDisk();
        for (MockMultipartFile[] bad : List.of(
                new MockMultipartFile[] {file("certificate.pdf", EXE)},
                new MockMultipartFile[] {file("scan.jpg", "<html></html>".getBytes(StandardCharsets.US_ASCII))},
                new MockMultipartFile[] {file("empty.pdf", new byte[0])},
                new MockMultipartFile[] {file("big.pdf", Arrays.copyOf(PDF, 11 * 1024 * 1024))},
                new MockMultipartFile[] {file("good.pdf", PDF), file("bad.pdf", EXE)},
                new MockMultipartFile[] {file("1.pdf", PDF), file("2.pdf", PDF), file("3.pdf", PDF), file("4.pdf", PDF), file("5.pdf", PDF), file("6.pdf", PDF)},
                new MockMultipartFile[] {})) {
            MockHttpServletResponse response = send(upload(D1, D1, null, bad), hr);
            assertThat(response.getStatus()).as(bad.length == 0 ? "no file" : bad[bad.length - 1].getOriginalFilename()).isEqualTo(400);
            assertThat(json(response).get("error").get("fieldErrors").has("files")).isTrue();
        }
        assertThat(certificatesOfEmployee()).isZero();
        assertThat(filesOnDisk()).isEqualTo(before);

        JsonNode certificate = certificate(D1, D1, null,
                file("scan.pdf", PNG), file("..\\..\\photo.JPEG", JPEG), file("report.exe", PDF), file("1.pdf", PDF), file("2.pdf", PDF));
        assertThat(certificate.get("files").valueStream().map(f -> f.get("originalName").asString() + " " + f.get("contentType").asString()))
                .containsExactlyInAnyOrder(
                        "scan.pdf.png image/png", "photo.JPEG image/jpeg", "report.exe.pdf application/pdf", "1.pdf application/pdf", "2.pdf application/pdf");
    }

    @Test
    void aDownloadNameLosesPathsAndInvisibleCharacters_andKeepsThai() {
        MedicalCertificateStorage.Kind pdf = MedicalCertificateStorage.Kind.PDF;
        assertThat(MedicalCertificateStorage.safeName("C:\\temp\\../ใบรับรองแพทย์.pdf", pdf)).isEqualTo("ใบรับรองแพทย์.pdf");
        assertThat(MedicalCertificateStorage.safeName("a\r\nb\"‮c.pdf", pdf)).isEqualTo("abc.pdf");
        assertThat(MedicalCertificateStorage.safeName("..", pdf)).isEqualTo("certificate.pdf");
        assertThat(MedicalCertificateStorage.safeName(null, pdf)).isEqualTo("certificate.pdf");
        assertThat(MedicalCertificateStorage.safeName("x".repeat(400) + ".pdf", pdf)).hasSize(150).endsWith(".pdf");
    }

    @Test
    void periodAndNoteAreChecked_andADeactivatedEmployeesCertificateCanStillBeFiled() throws Exception {
        assertThat(send(upload(D2, D1, null, file("a.pdf", PDF)), hr).getStatus()).isEqualTo(400);
        assertThat(send(upload(D1, D1.plusDays(90), null, file("a.pdf", PDF)), hr).getStatus()).isEqualTo(400);
        assertThat(send(upload(D1, D1, "x".repeat(301), file("a.pdf", PDF)), hr).getStatus()).isEqualTo(400);
        employee.setActive(false);
        employee = userRepository.saveAndFlush(employee);

        JsonNode certificate = certificate(D1, D1.plusDays(89), "  " + "x".repeat(300) + "  ", file("a.pdf", PDF));

        assertThat(certificate.get("note").asString()).hasSize(300);
        String base = "/medical-certificates/" + id(certificate);
        assertThat(send(patch(base).contentType(MediaType.APPLICATION_JSON).content("{\"toDate\":\"" + D1.plusDays(90) + "\"}"), hr).getStatus())
                .isEqualTo(400);
        MockHttpServletResponse changed = send(patch(base).contentType(MediaType.APPLICATION_JSON).content("{\"toDate\":\"" + D2 + "\"}"), hr);
        assertThat(json(changed).get("note").asString()).as("an omitted note is kept").hasSize(300);
        MockHttpServletResponse cleared = send(patch(base).contentType(MediaType.APPLICATION_JSON).content("{\"note\":null}"), admin);
        assertThat(json(cleared).hasNonNull("note")).isFalse();
        assertThat(json(cleared).get("toDate").asString()).isEqualTo(D2.toString());
    }

    // ---- recording sick leave ----------------------------------------------------------------------------

    @Test
    void sickLeave_replacesShiftsLockedOnesToo_andLeavesDaysThatAlreadyHaveTheCode() throws Exception {
        entry(employee, D1, worked);
        RosterEntryEntity locked = entry(employee, D2, worked);
        actAs(manager);
        rosterService.setLocked(locked.getId(), true);
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        RosterEntryEntity already = entry(employee, D3, mc);

        MockHttpServletResponse response = send(sickLeave(mc, D1, D4, NOTE, file(FILE_NAME, PDF)), hr);

        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        JsonNode result = json(response);
        assertThat(dates(result, "createdDates")).containsExactly(D4.toString());
        assertThat(dates(result, "replacedDates")).containsExactly(D1.toString(), D2.toString());
        assertThat(dates(result, "unchangedDates")).containsExactly(D3.toString());
        assertThat(dates(result, "unlockedDates")).containsExactly(D2.toString());
        assertThat(result.get("certificate").get("fromDate").asString()).isEqualTo(D1.toString());
        assertThat(result.get("certificate").get("toDate").asString()).isEqualTo(D4.toString());
        for (LocalDate day : List.of(D1, D2, D3, D4)) {
            assertThat(codeOn(day)).as(day.toString()).isEqualTo(mc.getId());
        }
        assertThat(rosterEntryRepository.findByEmployeeUserIdAndDate(employee.getId(), D3).orElseThrow().getId()).isEqualTo(already.getId());
        assertThat(auditOfPeople()).filteredOn(a -> a.getAction() == AuditAction.ROSTER_MEDICAL_LEAVE_RECORDED).singleElement().satisfies(a -> {
            assertThat(a.getActorUserId()).isEqualTo(hr.getId());
            assertThat(a.getSummary()).contains("Eve Employee").contains("3 days changed").contains("lock was overridden").contains("1 file");
        });
        assertThat(auditOfPeople()).extracting(com.sunsetbeach.entity.AuditLogEntity::getAction).contains(AuditAction.MEDICAL_CERTIFICATE_CREATED);
    }

    @Test
    void sickLeave_aManagerRecordsTheDaysButCannotAttach() throws Exception {
        assertThat(send(sickLeave(mc, D1, D1, null, file("a.pdf", PDF)), manager).getStatus()).isEqualTo(403);
        assertThat(send(sickLeave(mc, D1, D1, NOTE), manager).getStatus()).isEqualTo(403);
        assertThat(codeOn(D1)).isNull();

        // A form with no file chosen still sends one empty, unnamed part.
        assertThat(send(sickLeave(mc, D1, D1, null, file("", new byte[0])), manager).getStatus()).isEqualTo(200);
        assertThat(codeOn(D1)).isEqualTo(mc.getId());
        assertThat(certificatesOfEmployee()).isZero();
    }

    @Test
    void sickLeave_refusals_changeNothing() throws Exception {
        entry(employee, D1, worked);
        List<Path> before = filesOnDisk();
        ShiftCode retired = absence("MC", true);
        ShiftCodeVersionInput terms = new ShiftCodeVersionInput(ShiftCodeKind.ABSENCE, false, false).effectiveFrom("2021-01-01");
        shiftCodeIds.add(shiftCodeService.createVersion(retired.getId(), terms, manager.getId()).getId());

        for (MockMultipartHttpServletRequestBuilder request : List.of(
                sickLeave(dayOff, D1, D2, null), sickLeave(worked, D1, D2, null), sickLeave(retired, D1, D2, null),
                sickLeave(mc, D2, D1, null), sickLeave(mc, D1, D1.plusDays(90), null),
                sickLeave(mc, D1, D2, NOTE), sickLeave(mc, D1, D2, null, file("a.pdf", PDF), file("b.pdf", EXE)))) {
            assertThat(send(request, hr).getStatus()).isEqualTo(400);
        }
        employee.setActive(false);
        employee = userRepository.saveAndFlush(employee);
        assertThat(send(sickLeave(mc, D1, D2, null), hr).getStatus()).isEqualTo(400);

        assertThat(codeOn(D1)).isEqualTo(worked.getId());
        assertThat(codeOn(D2)).isNull();
        assertThat(certificatesOfEmployee()).isZero();
        assertThat(filesOnDisk()).isEqualTo(before);
    }

    @Test
    void sickLeave_failingHalfWay_leavesTheRosterTheRequestAndTheDiskAsTheyWere() throws Exception {
        RosterEntryEntity first = entry(employee, D1, worked);
        ShiftChangeRequestEntity request = requestService.submit(
                employee, first.getId(), ShiftChangeRequestType.DELETE, null, "family", ShiftChangeRequestChannel.ADMIN_UI);
        List<Path> before = filesOnDisk();
        // The third day cannot be written: everything before it has to go back, the files already on disk included.
        jdbc.execute("ALTER TABLE \"RosterEntry\" ADD CONSTRAINT medical_test_refuses CHECK (NOT (\"employeeUserId\" = '"
                + employee.getId() + "' AND date = '" + D3 + "')) NOT VALID");
        try {
            MockHttpServletResponse response = send(sickLeave(mc, D1, D3, NOTE, file(FILE_NAME, PDF)), hr);

            assertThat(response.getStatus()).isEqualTo(409);
        } finally {
            jdbc.execute("ALTER TABLE \"RosterEntry\" DROP CONSTRAINT medical_test_refuses");
        }
        assertThat(rosterEntryRepository.findByEmployeeUserIdAndDate(employee.getId(), D1).orElseThrow().getId()).isEqualTo(first.getId());
        assertThat(codeOn(D2)).isNull();
        assertThat(certificatesOfEmployee()).isZero();
        assertThat(filesOnDisk()).isEqualTo(before);
        assertThat(shiftRequestRepository.findById(request.getId()).orElseThrow().getStatus()).isEqualTo("PENDING");
        assertThat(notificationsOf(employee, "SHIFT_REQUEST_EXPIRED")).isEmpty();
        assertThat(auditOfPeople()).extracting(com.sunsetbeach.entity.AuditLogEntity::getAction)
                .doesNotContain(AuditAction.ROSTER_MEDICAL_LEAVE_RECORDED, AuditAction.MEDICAL_CERTIFICATE_CREATED);
    }

    @Test
    void aWaitingShiftRequestOnAReplacedDayExpires_andNothingTheEmployeeReadsIsMedical() throws Exception {
        botSettings(s -> s.setRosterChangeEnabled(true));
        link(employee);
        RosterEntryEntity shift = entry(employee, D1, worked);
        ShiftChangeRequestEntity request = requestService.submit(
                employee, shift.getId(), ShiftChangeRequestType.DELETE, null, "family", ShiftChangeRequestChannel.ADMIN_UI);

        assertThat(send(sickLeave(mc, D1, D1, NOTE, file(FILE_NAME, PDF)), hr).getStatus()).isEqualTo(200);

        ShiftChangeRequestEntity after = shiftRequestRepository.findById(request.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo("EXPIRED");
        assertThat(after.getExpiredReason()).isEqualTo(ShiftRequestExpiry.ENTRY_GONE.name());
        assertThat(after.getDecidedByUserId()).isEqualTo(hr.getId());
        assertThat(notificationsOf(employee, "SHIFT_REQUEST_EXPIRED")).singleElement().satisfies(n ->
                assertThat(n.getText()).contains("The shift was removed from the roster").endsWith("The request was not applied."));

        clock.set(DAY + "T10:30");
        scanService.runOnce();
        assertThat(notificationsOf(employee, "ROSTER_CHANGED")).singleElement().satisfies(n ->
                assertThat(n.getText()).contains("-> " + mc.getCode()));
        assertThat(notificationsOf(employee)).allSatisfy(n ->
                assertThat(n.getText().toLowerCase()).doesNotContain("dengue", "medical", "sick", "certificate"));
    }

    @Test
    void theHrDirectorsOnlyOtherRosterWriteIsTakingSickLeaveBack() throws Exception {
        RosterEntryEntity shift = entry(employee, D1, worked);
        RosterEntryEntity sickDay = entry(employee, D2, mc);
        RosterEntryEntity lockedSickDay = entry(employee, D3, mc);
        actAs(manager);
        rosterService.setLocked(lockedSickDay.getId(), true);
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        JsonNode certificate = certificate(D2, D2, null, file("a.pdf", PDF));
        String shiftUrl = "/roster/entries/" + shift.getId();
        String sickUrl = "/roster/entries/" + sickDay.getId();

        for (AbstractMockHttpServletRequestBuilder<?> request : List.of(
                post("/roster/entries").content("{\"employeeUserId\":\"" + employee.getId() + "\",\"date\":\"" + D4 + "\",\"shiftCodeId\":\"" + mc.getId() + "\"}"),
                patch(sickUrl + "/date").content("{\"date\":\"" + D4 + "\"}"),
                patch(sickUrl + "/employee").content("{\"employeeUserId\":\"" + manager.getId() + "\"}"),
                post(sickUrl + "/swap").content("{\"otherEntryId\":\"" + shift.getId() + "\"}"),
                patch(sickUrl + "/lock").content("{\"locked\":true}"),
                delete(shiftUrl),
                post("/roster/generate?year=2033&month=5"), post("/roster/copy").content("{\"year\":2033,\"month\":7}"),
                patch("/shift-codes/" + dayOff.getId() + "/requires-certificate").content("{\"requiresCertificate\":true}"))) {
            request.contentType(MediaType.APPLICATION_JSON);
            assertThat(send(request, hr).getStatus()).as(request.buildRequest(null).getRequestURI()).isEqualTo(403);
        }
        assertThat(codeOn(D1)).isEqualTo(worked.getId());
        assertThat(codeOn(D4)).isNull();

        // A lock holds against a removal, as for anyone.
        assertThat(send(delete("/roster/entries/" + lockedSickDay.getId()), hr).getStatus()).isEqualTo(400);
        assertThat(send(delete(sickUrl), hr).getStatus()).isEqualTo(200);
        assertThat(codeOn(D2)).isNull();
        assertThat(certificateRepository.findById(id(certificate))).as("the certificate stays").isPresent();
        assertThat(auditOfPeople()).anySatisfy(a -> assertThat(a.getSummary()).startsWith("Removed Eve Employee's " + mc.getCode()));
        // A manager still removes any entry.
        assertThat(send(delete(shiftUrl), manager).getStatus()).isEqualTo(200);
    }

    // ---- the roster grid ---------------------------------------------------------------------------------

    @Test
    void theMonthNamesTheNewestCoveringCertificate_onlyOnCodesThatNeedOne() throws Exception {
        entry(employee, D1, mc);
        entry(employee, D2, mc);
        entry(employee, D3, worked);
        certificate(D1, D3, null, file("old.pdf", PDF));
        JsonNode newer = certificate(D1, D1, null, file("new.pdf", PDF));
        // Someone else's certificate on the same day covers nothing of this employee's.
        UserEntity colleague = user("Cole Colleague", Role.WAITER);
        entry(colleague, D4, mc);
        certificate(D4, D4, null, file("c.pdf", PDF));

        MockHttpServletResponse response = send(get("/roster?year=2033&month=5"), manager);

        assertThat(response.getStatus()).isEqualTo(200);
        List<JsonNode> entries = json(response).get("entries").valueStream().filter(e -> userIds.contains(e.get("employeeUserId").asString())).toList();
        assertThat(entryOn(entries, employee, D1).get("certificateId").asString()).isEqualTo(id(newer));
        assertThat(entryOn(entries, employee, D2).hasNonNull("certificateId")).isTrue();
        assertThat(entryOn(entries, employee, D3).hasNonNull("certificateId")).isFalse();
        assertThat(entryOn(entries, colleague, D4).hasNonNull("certificateId")).isFalse();
    }

    @Test
    void theMonthsCertificatesCostOneQuery_howeverManyDaysThereAre() throws Exception {
        LocalDate july = LocalDate.parse("2033-07-04");
        entry(employee, july, worked);
        long without = statementsFor(2033, 7);

        entry(employee, july.plusDays(1), mc);
        long withOne = statementsFor(2033, 7);
        for (int i = 2; i < 12; i++) {
            entry(employee, july.plusDays(i), mc);
        }
        certificate(july, july.plusDays(5), null, file("a.pdf", PDF));
        certificate(july.plusDays(6), july.plusDays(8), null, file("b.pdf", PDF));
        long withMany = statementsFor(2033, 7);

        assertThat(withOne).isEqualTo(without + 1);
        assertThat(withMany).isEqualTo(without + 1);
        assertThat(rosterService.getMonth(2033, 7).getEntries()).filteredOn(e -> e.getCertificateId() != null)
                .extracting(RosterEntry::getDate).hasSize(8);
    }

    private long statementsFor(int year, int month) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            long before = statistics.getPrepareStatementCount();
            rosterService.getMonth(year, month);
            return statistics.getPrepareStatementCount() - before;
        } finally {
            statistics.setStatisticsEnabled(enabled);
        }
    }

    private static JsonNode entryOn(List<JsonNode> entries, UserEntity who, LocalDate date) {
        return entries.stream()
                .filter(e -> e.get("employeeUserId").asString().equals(who.getId()) && e.get("date").asString().equals(date.toString()))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> dates(JsonNode node, String field) {
        List<String> dates = new ArrayList<>();
        node.get(field).forEach(d -> dates.add(d.asString()));
        return dates;
    }

    // ---- the audit log -----------------------------------------------------------------------------------

    @Test
    void noAuditEntryCarriesTheNoteOrAFileName() throws Exception {
        JsonNode certificate = certificate(D1, D2, NOTE, file(FILE_NAME, PDF));
        String base = "/medical-certificates/" + id(certificate);
        send(multipart(HttpMethod.POST, base + "/files").file(file("dengue-followup.png", PNG)), hr);
        send(patch(base).contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Dengue, second visit\",\"toDate\":\"" + D3 + "\"}"), hr);
        send(get(fileUrl(certificate, 0)), hr);
        send(delete(fileUrl(certificate, 0)), admin);
        send(delete(base), admin);

        assertThat(auditOfPeople()).filteredOn(a -> a.getEntityType() == AuditEntityType.MEDICAL_CERTIFICATE)
                .extracting(com.sunsetbeach.entity.AuditLogEntity::getAction)
                .containsExactlyInAnyOrder(
                        AuditAction.MEDICAL_CERTIFICATE_CREATED, AuditAction.MEDICAL_CERTIFICATE_FILES_ADDED, AuditAction.MEDICAL_CERTIFICATE_UPDATED,
                        AuditAction.MEDICAL_CERTIFICATE_FILE_DOWNLOADED, AuditAction.MEDICAL_CERTIFICATE_FILE_DELETED,
                        AuditAction.MEDICAL_CERTIFICATE_DELETED);
        assertThat(auditOfPeople()).allSatisfy(a ->
                assertThat(a.getSummary().toLowerCase()).doesNotContain("dengue", ".pdf", ".png"));
        assertThat(auditOfPeople()).filteredOn(a -> a.getEntityType() == AuditEntityType.MEDICAL_CERTIFICATE)
                .allSatisfy(a -> assertThat(a.getSummary()).contains("Eve Employee"));
    }

    // ---- the shift code flag -----------------------------------------------------------------------------

    @Test
    void theFlagBelongsToAbsenceCodes_andFollowsACodeIntoItsNewVersions() {
        assertThatThrownBy(() -> shiftCodeService.updateRequiresCertificate(worked.getId(), true)).isInstanceOf(ValidationException.class);

        actAs(manager);
        assertThat(shiftCodeService.updateRequiresCertificate(dayOff.getId(), true).getRequiresCertificate()).isTrue();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        // A new version that says nothing keeps it; one that stops being an absence code drops it.
        ShiftCode kept = shiftCodeService.createVersion(
                mc.getId(), new ShiftCodeVersionInput(ShiftCodeKind.ABSENCE, false, false).effectiveFrom("2021-01-01"), manager.getId());
        shiftCodeIds.add(kept.getId());
        assertThat(kept.getRequiresCertificate()).isTrue();
        ShiftCode redefined = shiftCodeService.create(
                new ShiftCodeCreateInput(kept.getCode(), ShiftCodeKind.ABSENCE, false, true, "2022-01-01"), manager.getId());
        shiftCodeIds.add(redefined.getId());
        assertThat(redefined.getRequiresCertificate()).isTrue();
        assertThatThrownBy(() -> shiftCodeService.createVersion(redefined.getId(),
                new ShiftCodeVersionInput(ShiftCodeKind.OPEN_SCHEDULE, true, true).effectiveFrom("2023-01-01").requiresCertificate(true), manager.getId()))
                .isInstanceOf(ValidationException.class);
        ShiftCode open = shiftCodeService.createVersion(redefined.getId(),
                new ShiftCodeVersionInput(ShiftCodeKind.OPEN_SCHEDULE, true, true).effectiveFrom("2023-01-01"), manager.getId());
        shiftCodeIds.add(open.getId());
        assertThat(open.getRequiresCertificate()).isFalse();
    }

    @Test
    void toStringHidesTheNoteAndTheFileName() {
        com.sunsetbeach.model.MedicalCertificate certificate = new com.sunsetbeach.model.MedicalCertificate().note(NOTE)
                .files(List.of(new com.sunsetbeach.model.MedicalCertificateFile().originalName(FILE_NAME)));
        assertThat(certificate.toString()).doesNotContain(NOTE).doesNotContain(FILE_NAME);
        assertThat(new com.sunsetbeach.model.MedicalCertificateUpdateInput().note(NOTE).toString()).doesNotContain(NOTE);
    }
}
