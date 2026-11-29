package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.MedicalCertificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * What &#x60;POST /roster/medical-leave&#x60; did, day by day.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class RosterMedicalLeaveResult {

  @Valid
  private List<String> createdDates = new ArrayList<>();

  @Valid
  private List<String> replacedDates = new ArrayList<>();

  @Valid
  private List<String> unchangedDates = new ArrayList<>();

  @Valid
  private List<String> unlockedDates = new ArrayList<>();

  private MedicalCertificate certificate;

  public RosterMedicalLeaveResult() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public RosterMedicalLeaveResult(List<String> createdDates, List<String> replacedDates, List<String> unchangedDates, List<String> unlockedDates) {
    this.createdDates = createdDates;
    this.replacedDates = replacedDates;
    this.unchangedDates = unchangedDates;
    this.unlockedDates = unlockedDates;
  }

  public RosterMedicalLeaveResult createdDates(List<String> createdDates) {
    this.createdDates = createdDates;
    return this;
  }

  public RosterMedicalLeaveResult addCreatedDatesItem(String createdDatesItem) {
    if (this.createdDates == null) {
      this.createdDates = new ArrayList<>();
    }
    this.createdDates.add(createdDatesItem);
    return this;
  }

  /**
   * Days that had no entry and have one now.
   * @return createdDates
   */
  @NotNull 
  @JsonProperty("createdDates")
  public List<String> getCreatedDates() {
    return createdDates;
  }

  public void setCreatedDates(List<String> createdDates) {
    this.createdDates = createdDates;
  }

  public RosterMedicalLeaveResult replacedDates(List<String> replacedDates) {
    this.replacedDates = replacedDates;
    return this;
  }

  public RosterMedicalLeaveResult addReplacedDatesItem(String replacedDatesItem) {
    if (this.replacedDates == null) {
      this.replacedDates = new ArrayList<>();
    }
    this.replacedDates.add(replacedDatesItem);
    return this;
  }

  /**
   * Days whose entry with another code was replaced.
   * @return replacedDates
   */
  @NotNull 
  @JsonProperty("replacedDates")
  public List<String> getReplacedDates() {
    return replacedDates;
  }

  public void setReplacedDates(List<String> replacedDates) {
    this.replacedDates = replacedDates;
  }

  public RosterMedicalLeaveResult unchangedDates(List<String> unchangedDates) {
    this.unchangedDates = unchangedDates;
    return this;
  }

  public RosterMedicalLeaveResult addUnchangedDatesItem(String unchangedDatesItem) {
    if (this.unchangedDates == null) {
      this.unchangedDates = new ArrayList<>();
    }
    this.unchangedDates.add(unchangedDatesItem);
    return this;
  }

  /**
   * Days that already had the code.
   * @return unchangedDates
   */
  @NotNull 
  @JsonProperty("unchangedDates")
  public List<String> getUnchangedDates() {
    return unchangedDates;
  }

  public void setUnchangedDates(List<String> unchangedDates) {
    this.unchangedDates = unchangedDates;
  }

  public RosterMedicalLeaveResult unlockedDates(List<String> unlockedDates) {
    this.unlockedDates = unlockedDates;
    return this;
  }

  public RosterMedicalLeaveResult addUnlockedDatesItem(String unlockedDatesItem) {
    if (this.unlockedDates == null) {
      this.unlockedDates = new ArrayList<>();
    }
    this.unlockedDates.add(unlockedDatesItem);
    return this;
  }

  /**
   * The replaced days whose entry was locked (\"do not move\").
   * @return unlockedDates
   */
  @NotNull 
  @JsonProperty("unlockedDates")
  public List<String> getUnlockedDates() {
    return unlockedDates;
  }

  public void setUnlockedDates(List<String> unlockedDates) {
    this.unlockedDates = unlockedDates;
  }

  public RosterMedicalLeaveResult certificate(MedicalCertificate certificate) {
    this.certificate = certificate;
    return this;
  }

  /**
   * Get certificate
   * @return certificate
   */
  @Valid 
  @JsonProperty("certificate")
  public MedicalCertificate getCertificate() {
    return certificate;
  }

  public void setCertificate(MedicalCertificate certificate) {
    this.certificate = certificate;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    RosterMedicalLeaveResult rosterMedicalLeaveResult = (RosterMedicalLeaveResult) o;
    return Objects.equals(this.createdDates, rosterMedicalLeaveResult.createdDates) &&
        Objects.equals(this.replacedDates, rosterMedicalLeaveResult.replacedDates) &&
        Objects.equals(this.unchangedDates, rosterMedicalLeaveResult.unchangedDates) &&
        Objects.equals(this.unlockedDates, rosterMedicalLeaveResult.unlockedDates) &&
        Objects.equals(this.certificate, rosterMedicalLeaveResult.certificate);
  }

  @Override
  public int hashCode() {
    return Objects.hash(createdDates, replacedDates, unchangedDates, unlockedDates, certificate);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class RosterMedicalLeaveResult {\n");
    sb.append("    createdDates: ").append(toIndentedString(createdDates)).append("\n");
    sb.append("    replacedDates: ").append(toIndentedString(replacedDates)).append("\n");
    sb.append("    unchangedDates: ").append(toIndentedString(unchangedDates)).append("\n");
    sb.append("    unlockedDates: ").append(toIndentedString(unlockedDates)).append("\n");
    sb.append("    certificate: ").append(toIndentedString(certificate)).append("\n");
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

