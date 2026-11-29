package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.UuidGenerator;

/** One stored file of a {@link MedicalCertificateEntity}; the bytes are on disk, see {@code MedicalCertificateStorage}. */
@Entity
@Table(name = "MedicalCertificateFile")
public class MedicalCertificateFileEntity {

    @Id
    @UuidGenerator
    private String id;

    private String certificateId;

    private String storedName;

    private String originalName;

    private String contentType;

    private long sizeBytes;

    @UtcCreationTimestamp
    private LocalDateTime uploadedAt;

    public String getId() {
        return id;
    }

    public String getCertificateId() {
        return certificateId;
    }

    public void setCertificateId(String certificateId) {
        this.certificateId = certificateId;
    }

    public String getStoredName() {
        return storedName;
    }

    public void setStoredName(String storedName) {
        this.storedName = storedName;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }
}
