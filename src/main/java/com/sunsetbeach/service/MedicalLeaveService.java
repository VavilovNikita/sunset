package com.sunsetbeach.service;

import com.sunsetbeach.entity.ShiftCodeEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.RosterMedicalLeaveResult;
import com.sunsetbeach.repository.ShiftCodeRepository;
import com.sunsetbeach.repository.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * {@code POST /roster/medical-leave}: a period of sick leave in one transaction - the certificate (when files
 * came with it), the expiry of waiting shift requests on the days being replaced, and the days themselves.
 * The roster is written by {@link RosterService} only; this class decides who may, and in what order, and
 * what is said afterwards. Everything that tells someone (the audit log, the employee's bot message about an
 * expired request) happens after the commit, so nothing reports a change that did not happen.
 */
@Service
public class MedicalLeaveService {

    private final RosterService rosterService;
    private final MedicalCertificateService certificateService;
    private final MedicalCertificateStorage storage;
    private final ShiftChangeRequestService shiftRequestService;
    private final ShiftCodeRepository shiftCodeRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final TransactionTemplate tx;

    public MedicalLeaveService(
            RosterService rosterService,
            MedicalCertificateService certificateService,
            MedicalCertificateStorage storage,
            ShiftChangeRequestService shiftRequestService,
            ShiftCodeRepository shiftCodeRepository,
            UserRepository userRepository,
            AuditLogService auditLogService,
            PlatformTransactionManager transactionManager) {
        this.rosterService = rosterService;
        this.certificateService = certificateService;
        this.storage = storage;
        this.shiftRequestService = shiftRequestService;
        this.shiftCodeRepository = shiftCodeRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public RosterMedicalLeaveResult record(
            String employeeUserId, String fromDate, String toDate, String shiftCodeId, String note, List<MultipartFile> files,
            MedicalCertificateService.Access access, String actorUserId) {
        List<MultipartFile> chosen = storage.chosen(files);
        String cleanNote = MedicalCertificateService.cleanNote(note);
        // A manager records the days; what goes into a certificate is the HR director's and the administrators'.
        if (!chosen.isEmpty() || cleanNote != null) {
            access.requireFiles();
        }
        if (cleanNote != null && chosen.isEmpty()) {
            throw ValidationException.field("note", "The note is kept with the certificate - attach a file, or leave the note empty");
        }
        MedicalCertificateService.Period period = MedicalCertificateService.Period.parse(fromDate, toDate);
        UserEntity employee = userRepository.findById(employeeUserId).orElseThrow(() -> new NotFoundException("Employee not found"));
        if (!employee.isActive()) {
            throw ValidationException.field("employeeUserId", employee.getName() + " is deactivated - a shift can't be assigned to them");
        }
        ShiftCodeEntity code = shiftCodeRepository.findById(shiftCodeId).orElseThrow(() -> new NotFoundException("Shift code not found"));
        if (!code.isRequiresCertificate()) {
            throw ValidationException.field("shiftCodeId", "\"" + code.getCode() + "\" is not a code that needs a medical certificate");
        }
        if (!code.isActive()) {
            throw ValidationException.field("shiftCodeId", "This is a retired version of \"" + code.getCode() + "\" - choose the current one");
        }
        List<MedicalCertificateStorage.AcceptedFile> accepted = storage.accept(chosen);

        record Outcome(RosterService.MedicalLeaveDays days, String certificateId, List<String> expiredRequestIds) {}
        MedicalCertificateService.Written written = new MedicalCertificateService.Written();
        Outcome outcome;
        try {
            outcome = tx.execute(status -> {
                String certificateId = accepted.isEmpty()
                        ? null
                        : certificateService.store(employee.getId(), period, cleanNote, accepted, actorUserId, written).getId();
                // Requests first: an approval running now locks the request, then the entry - the same order here.
                List<String> expired = shiftRequestService.expireForRemovedEntries(
                        rosterService.entriesMedicalLeaveReplaces(employee.getId(), period.from(), period.to(), code), actorUserId);
                RosterService.MedicalLeaveDays days =
                        rosterService.recordMedicalLeave(employee.getId(), period.from(), period.to(), code.getId(), actorUserId);
                return new Outcome(days, certificateId, expired);
            });
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            certificateService.discardUnstored(written);
            throw new ConflictException("The roster changed while this was being saved - nothing was recorded. Open the month again and retry");
        } catch (RuntimeException e) {
            certificateService.discardUnstored(written);
            throw e;
        }

        RosterService.MedicalLeaveDays days = outcome.days();
        // Every day already had the code and nothing was attached: nothing happened, so nothing is recorded.
        if (!days.created().isEmpty() || !days.replaced().isEmpty() || outcome.certificateId() != null) {
            auditLogService.record(
                    AuditAction.ROSTER_MEDICAL_LEAVE_RECORDED, AuditEntityType.ROSTER_ENTRY, null,
                    summary(employee, code, period, days, accepted.size()));
        }
        if (outcome.certificateId() != null) {
            certificateService.auditCreated(outcome.certificateId(), employee, period, accepted.size());
        }
        shiftRequestService.announceExpired(outcome.expiredRequestIds(), actorUserId);

        RosterMedicalLeaveResult result = new RosterMedicalLeaveResult(
                text(days.created()), text(days.replaced()), text(days.unchanged()), text(days.unlocked()));
        if (outcome.certificateId() != null) {
            result.certificate(certificateService.get(outcome.certificateId(), access));
        }
        return result;
    }

    private static String summary(
            UserEntity employee, ShiftCodeEntity code, MedicalCertificateService.Period period, RosterService.MedicalLeaveDays days, int files) {
        StringBuilder text = new StringBuilder("Recorded ")
                .append(code.getCode()).append(" for ").append(employee.getName()).append(", ").append(period.words())
                .append(": ").append(count(days.created().size() + days.replaced().size())).append(" changed");
        if (!days.replaced().isEmpty()) {
            text.append(" (").append(days.replaced().size()).append(" replacing a shift)");
        }
        if (!days.unlocked().isEmpty()) {
            text.append("; the lock was overridden on ").append(days.unlocked().stream().map(DateText::date).collect(Collectors.joining(", ")));
        }
        if (!days.unchanged().isEmpty()) {
            text.append("; ").append(count(days.unchanged().size())).append(" already had it");
        }
        text.append("; ").append(files == 0 ? "no certificate attached" : "certificate attached, " + files + (files == 1 ? " file" : " files"));
        return text.toString();
    }

    private static String count(int days) {
        return days + (days == 1 ? " day" : " days");
    }

    private static List<String> text(List<LocalDate> dates) {
        return dates.stream().map(LocalDate::toString).toList();
    }
}
