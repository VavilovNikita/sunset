package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * One file of a certificate - its metadata only; the content is a separate download.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class MedicalCertificateFile {

  private String id;

  private String originalName;

  private String contentType;

  private Long sizeBytes;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime uploadedAt;

  public MedicalCertificateFile() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public MedicalCertificateFile(String id, String originalName, String contentType, Long sizeBytes, OffsetDateTime uploadedAt) {
    this.id = id;
    this.originalName = originalName;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.uploadedAt = uploadedAt;
  }

  public MedicalCertificateFile id(String id) {
    this.id = id;
    return this;
  }

  /**
   * Get id
   * @return id
   */
  @NotNull 
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public MedicalCertificateFile originalName(String originalName) {
    this.originalName = originalName;
    return this;
  }

  /**
   * Get originalName
   * @return originalName
   */
  @NotNull 
  @JsonProperty("originalName")
  public String getOriginalName() {
    return originalName;
  }

  public void setOriginalName(String originalName) {
    this.originalName = originalName;
  }

  public MedicalCertificateFile contentType(String contentType) {
    this.contentType = contentType;
    return this;
  }

  /**
   * `application/pdf`, `image/jpeg` or `image/png`, found in the file's own bytes.
   * @return contentType
   */
  @NotNull 
  @JsonProperty("contentType")
  public String getContentType() {
    return contentType;
  }

  public void setContentType(String contentType) {
    this.contentType = contentType;
  }

  public MedicalCertificateFile sizeBytes(Long sizeBytes) {
    this.sizeBytes = sizeBytes;
    return this;
  }

  /**
   * Get sizeBytes
   * @return sizeBytes
   */
  @NotNull 
  @JsonProperty("sizeBytes")
  public Long getSizeBytes() {
    return sizeBytes;
  }

  public void setSizeBytes(Long sizeBytes) {
    this.sizeBytes = sizeBytes;
  }

  public MedicalCertificateFile uploadedAt(OffsetDateTime uploadedAt) {
    this.uploadedAt = uploadedAt;
    return this;
  }

  /**
   * Get uploadedAt
   * @return uploadedAt
   */
  @NotNull @Valid 
  @JsonProperty("uploadedAt")
  public OffsetDateTime getUploadedAt() {
    return uploadedAt;
  }

  public void setUploadedAt(OffsetDateTime uploadedAt) {
    this.uploadedAt = uploadedAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    MedicalCertificateFile medicalCertificateFile = (MedicalCertificateFile) o;
    return Objects.equals(this.id, medicalCertificateFile.id) &&
        Objects.equals(this.originalName, medicalCertificateFile.originalName) &&
        Objects.equals(this.contentType, medicalCertificateFile.contentType) &&
        Objects.equals(this.sizeBytes, medicalCertificateFile.sizeBytes) &&
        Objects.equals(this.uploadedAt, medicalCertificateFile.uploadedAt);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, originalName, contentType, sizeBytes, uploadedAt);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class MedicalCertificateFile {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    originalName: ").append("[REDACTED]").append("\n");
    sb.append("    contentType: ").append(toIndentedString(contentType)).append("\n");
    sb.append("    sizeBytes: ").append(toIndentedString(sizeBytes)).append("\n");
    sb.append("    uploadedAt: ").append(toIndentedString(uploadedAt)).append("\n");
    sb.append("}");
    return sb.toString();
  }

  /**
   * Convert the given object to string with each line indented by 4 spaces
   * (except the first line).
   */
  private String toIndentedString(Object o) {
    if (o == null) {
      return "null";
    }
    return o.toString().replace("\n", "\n    ");
  }
}

