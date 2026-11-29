package com.sunsetbeach.controller;

import com.sunsetbeach.api.MedicalCertificatesApi;
import com.sunsetbeach.model.MedicalCertificate;
import com.sunsetbeach.model.MedicalCertificateUpdateInput;
import com.sunsetbeach.model.OkTrue;
import com.sunsetbeach.security.StaffPrincipal;
import com.sunsetbeach.service.MedicalCertificateService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class MedicalCertificateController implements MedicalCertificatesApi {

    private final MedicalCertificateService service;

    public MedicalCertificateController(MedicalCertificateService service) {
        this.service = service;
    }

    @Override
    public ResponseEntity<List<MedicalCertificate>> listMedicalCertificates(String employeeUserId, String from, String to) {
        return ResponseEntity.ok(service.list(employeeUserId, from, to, CertificateAccess.ofCaller()));
    }

    @Override
    public ResponseEntity<MedicalCertificate> createMedicalCertificate(
            String employeeUserId, String fromDate, String toDate, String note, List<MultipartFile> files) {
        String callerId = ((StaffPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).id();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(employeeUserId, fromDate, toDate, note, files, CertificateAccess.ofCaller(), callerId));
    }

    @Override
    public ResponseEntity<MedicalCertificate> addMedicalCertificateFiles(String id, List<MultipartFile> files) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addFiles(id, files, CertificateAccess.ofCaller()));
    }

    @Override
    public ResponseEntity<MedicalCertificate> updateMedicalCertificate(String id, MedicalCertificateUpdateInput input) {
        return ResponseEntity.ok(service.update(id, input, CertificateAccess.ofCaller()));
    }

    @Override
    public ResponseEntity<OkTrue> deleteMedicalCertificate(String id) {
        service.delete(id, CertificateAccess.ofCaller());
        return ResponseEntity.ok(new OkTrue(true));
    }

    @Override
    public ResponseEntity<MedicalCertificate> deleteMedicalCertificateFile(String id, String fileId) {
        return ResponseEntity.ok(service.deleteFile(id, fileId, CertificateAccess.ofCaller()));
    }

    /** Health data: an attachment that no cache keeps and no browser guesses the type of. */
    @Override
    public ResponseEntity<Resource> downloadMedicalCertificateFile(String id, String fileId) {
        MedicalCertificateService.Download file = service.download(id, fileId, CertificateAccess.ofCaller());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }
}
