package com.sunsetbeach.repository;

import com.sunsetbeach.entity.MedicalCertificateFileEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalCertificateFileRepository extends JpaRepository<MedicalCertificateFileEntity, String> {

    List<MedicalCertificateFileEntity> findByCertificateIdOrderByUploadedAtAscIdAsc(String certificateId);

    List<MedicalCertificateFileEntity> findByCertificateIdInOrderByUploadedAtAscIdAsc(Collection<String> certificateIds);

    /** A file is only ever addressed together with its certificate. */
    Optional<MedicalCertificateFileEntity> findByIdAndCertificateId(String id, String certificateId);

    boolean existsByCertificateIdAndStoredName(String certificateId, String storedName);
}
