package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.MedicalCertificateFile;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * A medical certificate kept for one employee and a period of hotel dates (both ends inclusive, at most 90 days). It stands on its own: removing a roster day never removes it, and nothing deletes it automatically. &#x60;note&#x60; and &#x60;files&#x60; are health data, present only for the &#x60;HR&#x60; job function and ADMIN; for anyone else the two properties are absent. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class MedicalCertificate {

  private String id;

  private String employeeUserId;

  private String employeeName;

  private String fromDate;

  private String toDate;

  private String note;

  private String uploadedByUserId;

  private String uploadedByName;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  private Integer fileCount;

  @Valid
  private List<@Valid MedicalCertificateFile> files = new ArrayList<>();

  public MedicalCertificate() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public MedicalCertificate(String id, String employeeUserId, String employeeName, String fromDate, String toDate, String uploadedByUserId, String uploadedByName, OffsetDateTime createdAt, Integer fileCount) {
    this.id = id;
    this.employeeUserId = employeeUserId;
    this.employeeName = employeeName;
    this.fromDate = fromDate;
    this.toDate = toDate;
    this.uploadedByUserId = uploadedByUserId;
    this.uploadedByName = uploadedByName;
    this.createdAt = createdAt;
    this.fileCount = fileCount;
  }

  public MedicalCertificate id(String id) {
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

  public MedicalCertificate employeeUserId(String employeeUserId) {
    this.employeeUserId = employeeUserId;
    return this;
  }

  /**
   * Get employeeUserId
   * @return employeeUserId
   */
  @NotNull 
  @JsonProperty("employeeUserId")
  public String getEmployeeUserId() {
    return employeeUserId;
  }

  public void setEmployeeUserId(String employeeUserId) {
    this.employeeUserId = employeeUserId;
  }

  public MedicalCertificate employeeName(String employeeName) {
    this.employeeName = employeeName;
    return this;
  }

  /**
   * Get employeeName
   * @return employeeName
   */
  @NotNull 
  @JsonProperty("employeeName")
  public String getEmployeeName() {
    return employeeName;
  }

  public void setEmployeeName(String employeeName) {
    this.employeeName = employeeName;
  }

  public MedicalCertificate fromDate(String fromDate) {
    this.fromDate = fromDate;
    return this;
  }

  /**
   * Get fromDate
   * @return fromDate
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("fromDate")
  public String getFromDate() {
    return fromDate;
  }

  public void setFromDate(String fromDate) {
    this.fromDate = fromDate;
  }

  public MedicalCertificate toDate(String toDate) {
    this.toDate = toDate;
    return this;
  }

  /**
   * Get toDate
   * @return toDate
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("toDate")
  public String getToDate() {
    return toDate;
  }

  public void setToDate(String toDate) {
    this.toDate = toDate;
  }

  public MedicalCertificate note(String note) {
    this.note = note;
    return this;
  }

  /**
   * `HR` and ADMIN only. Absent when there is no note, and absent for anyone else.
   * @return note
   */
  @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
  
  @JsonProperty("note")
  public String getNote() {
    return note;
  }

  public void setNote(String note) {
    this.note = note;
  }

  public MedicalCertificate uploadedByUserId(String uploadedByUserId) {
    this.uploadedByUserId = uploadedByUserId;
    return this;
  }

  /**
   * Get uploadedByUserId
   * @return uploadedByUserId
   */
  @NotNull 
  @JsonProperty("uploadedByUserId")
  public String getUploadedByUserId() {
    return uploadedByUserId;
  }

  public void setUploadedByUserId(String uploadedByUserId) {
    this.uploadedByUserId = uploadedByUserId;
  }

  public MedicalCertificate uploadedByName(String uploadedByName) {
    this.uploadedByName = uploadedByName;
    return this;
  }

  /**
   * Get uploadedByName
   * @return uploadedByName
   */
  @NotNull 
  @JsonProperty("uploadedByName")
  public String getUploadedByName() {
    return uploadedByName;
  }

  public void setUploadedByName(String uploadedByName) {
    this.uploadedByName = uploadedByName;
  }

  public MedicalCertificate createdAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
    return this;
  }

  /**
   * Get createdAt
   * @return createdAt
   */
  @NotNull @Valid 
  @JsonProperty("createdAt")
  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public MedicalCertificate fileCount(Integer fileCount) {
    this.fileCount = fileCount;
    return this;
  }

  /**
   * How many files the certificate holds. For every reader.
   * @return fileCount
   */
  @NotNull 
  @JsonProperty("fileCount")
  public Integer getFileCount() {
    return fileCount;
  }

  public void setFileCount(Integer fileCount) {
    this.fileCount = fileCount;
  }

  public MedicalCertificate files(List<@Valid MedicalCertificateFile> files) {
    this.files = files;
    return this;
  }

  public MedicalCertificate addFilesItem(MedicalCertificateFile filesItem) {
    if (this.files == null) {
      this.files = new ArrayList<>();
    }
    this.files.add(filesItem);
    return this;
  }

  /**
   * `HR` and ADMIN only; absent for anyone else, who gets `fileCount` alone.
   * @return files
   */
  @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
  @Valid 
  @JsonProperty("files")
  public List<@Valid MedicalCertificateFile> getFiles() {
    return files;
  }

  public void setFiles(List<@Valid MedicalCertificateFile> files) {
    this.files = files;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    MedicalCertificate medicalCertificate = (MedicalCertificate) o;
    return Objects.equals(this.id, medicalCertificate.id) &&
        Objects.equals(this.employeeUserId, medicalCertificate.employeeUserId) &&
        Objects.equals(this.employeeName, medicalCertificate.employeeName) &&
        Objects.equals(this.fromDate, medicalCertificate.fromDate) &&
        Objects.equals(this.toDate, medicalCertificate.toDate) &&
        Objects.equals(this.note, medicalCertificate.note) &&
        Objects.equals(this.uploadedByUserId, medicalCertificate.uploadedByUserId) &&
        Objects.equals(this.uploadedByName, medicalCertificate.uploadedByName) &&
        Objects.equals(this.createdAt, medicalCertificate.createdAt) &&
        Objects.equals(this.fileCount, medicalCertificate.fileCount) &&
        Objects.equals(this.files, medicalCertificate.files);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, employeeUserId, employeeName, fromDate, toDate, note, uploadedByUserId, uploadedByName, createdAt, fileCount, files);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class MedicalCertificate {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    employeeUserId: ").append(toIndentedString(employeeUserId)).append("\n");
    sb.append("    employeeName: ").append(toIndentedString(employeeName)).append("\n");
    sb.append("    fromDate: ").append(toIndentedString(fromDate)).append("\n");
    sb.append("    toDate: ").append(toIndentedString(toDate)).append("\n");
    sb.append("    note: ").append("[REDACTED]").append("\n");
    sb.append("    uploadedByUserId: ").append(toIndentedString(uploadedByUserId)).append("\n");
    sb.append("    uploadedByName: ").append(toIndentedString(uploadedByName)).append("\n");
    sb.append("    createdAt: ").append(toIndentedString(createdAt)).append("\n");
    sb.append("    fileCount: ").append(toIndentedString(fileCount)).append("\n");
    sb.append("    files: ").append(toIndentedString(files)).append("\n");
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

