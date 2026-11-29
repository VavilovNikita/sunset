package com.sunsetbeach.service;

import com.sunsetbeach.entity.MedicalCertificateEntity;
import com.sunsetbeach.entity.MedicalCertificateFileEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ForbiddenException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.MedicalCertificate;
import com.sunsetbeach.model.MedicalCertificateFile;
import com.sunsetbeach.model.MedicalCertificateUpdateInput;
import com.sunsetbeach.repository.MedicalCertificateFileRepository;
import com.sunsetbeach.repository.MedicalCertificateRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.util.NameText;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Medical certificates: filed for an employee and a period, kept until an administrator removes one - there is
 * no sweep, and neither a removed sick day nor a deactivated employee touches them.
 *
 * <p>Who may do what is checked here, not only at the route (which admits MANAGER+ and the HR job function to
 * the whole resource): a manager sees that a certificate exists - whose, which dates, who uploaded it, how many
 * files - and nothing it holds. The note, the file names, adding and opening are the HR director's and
 * administrators'; deleting is administrators' only ({@link Access}). Every certificate that leaves this class
 * goes through {@link #toDtos}, which is the one place the note and the files are left out.
 *
 * <p>Audit entries name the employee, the dates and the number of files - never the note or a file name, which
 * can carry a diagnosis - and are written after the change has committed.
 */
@Service
public class MedicalCertificateService {

    public static final int MAX_PERIOD_DAYS = 90;
    public static final int MAX_NOTE_LENGTH = 300;

    private static final Logger log = LoggerFactory.getLogger(MedicalCertificateService.class);

    /** What the caller may do with certificates beyond seeing that they exist. */
    public record Access(boolean mayHandleFiles, boolean admin) {
        void requireFiles() {
            if (!mayHandleFiles) {
                throw new ForbiddenException("Only the HR director and administrators can add, change or open medical certificates");
            }
        }

        void requireAdmin() {
            if (!admin) {
                throw new ForbiddenException("Only an administrator can delete a medical certificate or its files");
            }
        }
    }

    /** A certificate's period: both ends inclusive, in order, at most {@link #MAX_PERIOD_DAYS} days. */
    public record Period(LocalDate from, LocalDate to) {
        static Period of(LocalDate from, LocalDate to) {
            if (to.isBefore(from)) {
                throw ValidationException.field("toDate", "The last day can't be before the first day");
            }
            if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_PERIOD_DAYS) {
                throw ValidationException.field("toDate", "A period can be at most " + MAX_PERIOD_DAYS + " days");
            }
            return new Period(from, to);
        }

        static Period parse(String from, String to) {
            return of(LocalDate.parse(from), LocalDate.parse(to));
        }

        /** "3 Dec 2026" or "3 Dec 2026 to 5 Dec 2026". */
        String words() {
            return from.equals(to) ? DateText.date(from) : DateText.date(from) + " to " + DateText.date(to);
        }
    }

    public record Download(Resource resource, String fileName, String contentType) {}

    /** The names an upload has put on disk, so a transaction that fails can take them back. */
    public static final class Written {
        private String certificateId;
        private final List<String> storedNames = new ArrayList<>();
    }

    private final MedicalCertificateRepository certificateRepository;
    private final MedicalCertificateFileRepository fileRepository;
    private final UserRepository userRepository;
    private final MedicalCertificateStorage storage;
    private final AuditLogService auditLogService;
    private final TransactionTemplate tx;

    public MedicalCertificateService(
            MedicalCertificateRepository certificateRepository,
            MedicalCertificateFileRepository fileRepository,
            UserRepository userRepository,
            MedicalCertificateStorage storage,
            AuditLogService auditLogService,
            PlatformTransactionManager transactionManager) {
        this.certificateRepository = certificateRepository;
        this.fileRepository = fileRepository;
        this.userRepository = userRepository;
        this.storage = storage;
        this.auditLogService = auditLogService;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public List<MedicalCertificate> list(String employeeUserId, String fromText, String toText, Access access) {
        LocalDate from = fromText == null ? null : LocalDate.parse(fromText);
        LocalDate to = toText == null ? null : LocalDate.parse(toText);
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("from must be on or before to");
        }
        Specification<MedicalCertificateEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (employeeUserId != null && !employeeUserId.isBlank()) {
                predicates.add(cb.equal(root.get("employeeUserId"), employeeUserId));
            }
            // Overlap: the period ends on or after the range starts, and starts on or before it ends.
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("toDate"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<LocalDate>get("fromDate"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return toDtos(certificateRepository.findAll(spec, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))), access);
    }

    public MedicalCertificate create(
            String employeeUserId, String fromDate, String toDate, String note, List<MultipartFile> files, Access access, String actorUserId) {
        access.requireFiles();
        Period period = Period.parse(fromDate, toDate);
        String cleanNote = cleanNote(note);
        UserEntity employee = userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found"));
        List<MedicalCertificateStorage.AcceptedFile> accepted = acceptAtLeastOne(files);

        Written written = new Written();
        MedicalCertificateEntity saved;
        try {
            saved = tx.execute(status -> store(employee.getId(), period, cleanNote, accepted, actorUserId, written));
        } catch (RuntimeException e) {
            discardUnstored(written);
            throw e;
        }
        auditCreated(saved.getId(), employee, period, accepted.size());
        return get(saved.getId(), access);
    }

    /**
     * The certificate and its files, inside the caller's transaction: the files are on disk before it commits,
     * and {@code written} is what {@link #discardUnstored} takes back if it does not.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MedicalCertificateEntity store(
            String employeeUserId, Period period, String note, List<MedicalCertificateStorage.AcceptedFile> files, String actorUserId, Written written) {
        MedicalCertificateEntity certificate = new MedicalCertificateEntity();
        certificate.setEmployeeUserId(employeeUserId);
        certificate.setFromDate(period.from());
        certificate.setToDate(period.to());
        certificate.setNote(note);
        certificate.setUploadedByUserId(actorUserId);
        MedicalCertificateEntity saved = certificateRepository.saveAndFlush(certificate);
        storeFiles(saved.getId(), files, written);
        return saved;
    }

    private void storeFiles(String certificateId, List<MedicalCertificateStorage.AcceptedFile> files, Written written) {
        written.certificateId = certificateId;
        for (MedicalCertificateStorage.AcceptedFile file : files) {
            String storedName = storage.write(certificateId, file);
            written.storedNames.add(storedName);
            MedicalCertificateFileEntity row = new MedicalCertificateFileEntity();
            row.setCertificateId(certificateId);
            row.setStoredName(storedName);
            row.setOriginalName(file.originalName());
            row.setContentType(file.contentType());
            row.setSizeBytes(file.bytes().length);
            fileRepository.saveAndFlush(row);
        }
    }

    /** Removes from disk whatever {@code written} lists that no committed row names. */
    public void discardUnstored(Written written) {
        for (String storedName : written.storedNames) {
            try {
                if (!fileRepository.existsByCertificateIdAndStoredName(written.certificateId, storedName)) {
                    storage.delete(written.certificateId, storedName);
                }
            } catch (RuntimeException e) {
                // The failure that brought us here is the one to report; an orphaned file is harmless.
                log.error("Could not clean up after a failed upload to medical certificate {}", written.certificateId, e);
            }
        }
    }

    public MedicalCertificate addFiles(String certificateId, List<MultipartFile> files, Access access) {
        access.requireFiles();
        List<MedicalCertificateStorage.AcceptedFile> accepted = acceptAtLeastOne(files);
        Written written = new Written();
        MedicalCertificateEntity certificate;
        try {
            certificate = tx.execute(status -> {
                MedicalCertificateEntity locked = lock(certificateId);
                storeFiles(locked.getId(), accepted, written);
                return locked;
            });
        } catch (RuntimeException e) {
            discardUnstored(written);
            throw e;
        }
        MedicalCertificate dto = get(certificateId, access);
        auditLogService.record(
                AuditAction.MEDICAL_CERTIFICATE_FILES_ADDED, AuditEntityType.MEDICAL_CERTIFICATE, certificateId,
                "Added " + files(accepted.size()) + " to " + describe(certificate) + "; " + files(dto.getFileCount()) + " now");
        return dto;
    }

    public MedicalCertificate update(String certificateId, MedicalCertificateUpdateInput input, Access access) {
        access.requireFiles();
        String change = tx.execute(status -> {
            MedicalCertificateEntity certificate = lock(certificateId);
            Period before = new Period(certificate.getFromDate(), certificate.getToDate());
            Period after = Period.of(
                    input.getFromDate() == null ? before.from() : LocalDate.parse(input.getFromDate()),
                    input.getToDate() == null ? before.to() : LocalDate.parse(input.getToDate()));
            String oldNote = certificate.getNote();
            String newNote = input.getNote().isPresent() ? cleanNote(input.getNote().get()) : oldNote;
            if (after.equals(before) && Objects.equals(oldNote, newNote)) {
                return "";
            }
            certificate.setFromDate(after.from());
            certificate.setToDate(after.to());
            certificate.setNote(newNote);
            certificateRepository.saveAndFlush(certificate);
            String noteChange = Objects.equals(oldNote, newNote) ? null : oldNote == null ? "note added" : newNote == null ? "note removed" : "note changed";
            return "Changed " + describe(certificate) + ": "
                    + Stream.of(after.equals(before) ? null : "period was " + before.words(), noteChange)
                            .filter(Objects::nonNull)
                            .collect(Collectors.joining("; "));
        });
        if (!change.isEmpty()) {
            auditLogService.record(AuditAction.MEDICAL_CERTIFICATE_UPDATED, AuditEntityType.MEDICAL_CERTIFICATE, certificateId, change);
        }
        return get(certificateId, access);
    }

    public void delete(String certificateId, Access access) {
        access.requireAdmin();
        record Removed(String summary, List<String> storedNames) {}
        Removed removed = tx.execute(status -> {
            MedicalCertificateEntity certificate = lock(certificateId);
            List<MedicalCertificateFileEntity> rows = fileRepository.findByCertificateIdOrderByUploadedAtAscIdAsc(certificateId);
            String summary = "Deleted " + describe(certificate) + ", " + files(rows.size());
            fileRepository.deleteAll(rows);
            fileRepository.flush();
            certificateRepository.delete(certificate);
            certificateRepository.flush();
            return new Removed(summary, rows.stream().map(MedicalCertificateFileEntity::getStoredName).toList());
        });
        // Only once the rows are gone for good: a rollback must not leave a certificate without its files.
        removed.storedNames().forEach(name -> storage.delete(certificateId, name));
        auditLogService.record(AuditAction.MEDICAL_CERTIFICATE_DELETED, AuditEntityType.MEDICAL_CERTIFICATE, certificateId, removed.summary());
    }

    public MedicalCertificate deleteFile(String certificateId, String fileId, Access access) {
        access.requireAdmin();
        record Removed(String summary, String storedName) {}
        Removed removed = tx.execute(status -> {
            MedicalCertificateEntity certificate = lock(certificateId);
            MedicalCertificateFileEntity row = file(certificateId, fileId);
            int count = fileRepository.findByCertificateIdOrderByUploadedAtAscIdAsc(certificateId).size();
            if (count == 1) {
                throw new ConflictException("This is the certificate's only file - delete the whole certificate instead");
            }
            fileRepository.delete(row);
            fileRepository.flush();
            return new Removed("Deleted a file from " + describe(certificate) + "; " + files(count - 1) + " left", row.getStoredName());
        });
        storage.delete(certificateId, removed.storedName());
        auditLogService.record(AuditAction.MEDICAL_CERTIFICATE_FILE_DELETED, AuditEntityType.MEDICAL_CERTIFICATE, certificateId, removed.summary());
        return get(certificateId, access);
    }

    /** The file's content, for the HR director or an administrator. Who opened it is recorded. */
    public Download download(String certificateId, String fileId, Access access) {
        access.requireFiles();
        MedicalCertificateEntity certificate =
                certificateRepository.findById(certificateId).orElseThrow(() -> new NotFoundException("Certificate not found"));
        MedicalCertificateFileEntity row = file(certificateId, fileId);
        Resource resource = storage.resolve(certificate.getId(), row.getStoredName());
        int count = fileRepository.findByCertificateIdOrderByUploadedAtAscIdAsc(certificateId).size();
        auditLogService.record(
                AuditAction.MEDICAL_CERTIFICATE_FILE_DOWNLOADED, AuditEntityType.MEDICAL_CERTIFICATE, certificateId,
                "Opened a file of " + describe(certificate) + ", which has " + files(count));
        return new Download(resource, row.getOriginalName(), row.getContentType());
    }

    public MedicalCertificate get(String certificateId, Access access) {
        MedicalCertificateEntity certificate =
                certificateRepository.findById(certificateId).orElseThrow(() -> new NotFoundException("Certificate not found"));
        return toDtos(List.of(certificate), access).get(0);
    }

    public void auditCreated(String certificateId, UserEntity employee, Period period, int fileCount) {
        auditLogService.record(
                AuditAction.MEDICAL_CERTIFICATE_CREATED, AuditEntityType.MEDICAL_CERTIFICATE, certificateId,
                "Uploaded a medical certificate for " + employee.getName() + " (" + period.words() + "), " + files(fileCount));
    }

    /** Trimmed; blank is no note; at most {@link #MAX_NOTE_LENGTH} characters. */
    static String cleanNote(String note) {
        if (note == null) {
            return null;
        }
        String clean = NameText.strip(note);
        if (clean.isEmpty()) {
            return null;
        }
        if (clean.codePointCount(0, clean.length()) > MAX_NOTE_LENGTH) {
            throw ValidationException.field("note", "A note can be at most " + MAX_NOTE_LENGTH + " characters");
        }
        return clean;
    }

    private List<MedicalCertificateStorage.AcceptedFile> acceptAtLeastOne(List<MultipartFile> files) {
        List<MultipartFile> chosen = storage.chosen(files);
        if (chosen.isEmpty()) {
            throw ValidationException.field("files", "Choose at least one file");
        }
        return storage.accept(chosen);
    }

    private MedicalCertificateEntity lock(String certificateId) {
        return certificateRepository.findByIdForUpdate(certificateId).orElseThrow(() -> new NotFoundException("Certificate not found"));
    }

    private MedicalCertificateFileEntity file(String certificateId, String fileId) {
        return fileRepository.findByIdAndCertificateId(fileId, certificateId).orElseThrow(() -> new NotFoundException("File not found"));
    }

    /** "the medical certificate of Anna (3 Dec 2026 to 5 Dec 2026)" - all an audit entry says about one. */
    private String describe(MedicalCertificateEntity certificate) {
        String name = userRepository.findById(certificate.getEmployeeUserId()).map(UserEntity::getName).orElse("an employee");
        return "the medical certificate of " + name + " (" + new Period(certificate.getFromDate(), certificate.getToDate()).words() + ")";
    }

    private static String files(int count) {
        return count + (count == 1 ? " file" : " files");
    }

    /** The note and the files only for who may handle them; otherwise both are null, which leaves them out of the JSON. */
    private List<MedicalCertificate> toDtos(List<MedicalCertificateEntity> certificates, Access access) {
        if (certificates.isEmpty()) {
            return List.of();
        }
        Map<String, UserEntity> users = userRepository
                .findAllById(certificates.stream()
                        .flatMap(c -> Stream.of(c.getEmployeeUserId(), c.getUploadedByUserId()))
                        .distinct()
                        .toList())
                .stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));
        Map<String, List<MedicalCertificateFileEntity>> filesByCertificate = fileRepository
                .findByCertificateIdInOrderByUploadedAtAscIdAsc(certificates.stream().map(MedicalCertificateEntity::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(MedicalCertificateFileEntity::getCertificateId));
        return certificates.stream().map(c -> {
            UserEntity employee = users.get(c.getEmployeeUserId());
            UserEntity uploader = users.get(c.getUploadedByUserId());
            List<MedicalCertificateFileEntity> stored = filesByCertificate.getOrDefault(c.getId(), List.of());
            MedicalCertificate dto = new MedicalCertificate(
                    c.getId(), c.getEmployeeUserId(), employee == null ? "" : employee.getName(), c.getFromDate().toString(),
                    c.getToDate().toString(), c.getUploadedByUserId(), uploader == null ? "" : uploader.getName(),
                    TimestampFormat.toUtc(c.getCreatedAt()), stored.size());
            if (access.mayHandleFiles()) {
                dto.setNote(c.getNote());
                dto.setFiles(stored.stream()
                        .map(f -> new MedicalCertificateFile(
                                f.getId(), f.getOriginalName(), f.getContentType(), f.getSizeBytes(), TimestampFormat.toUtc(f.getUploadedAt())))
                        .toList());
            } else {
                dto.setFiles(null);
            }
            return dto;
        }).toList();
    }
}
