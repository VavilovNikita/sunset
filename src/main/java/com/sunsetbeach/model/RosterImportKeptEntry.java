package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * An existing entry that \&quot;Replace this month\&quot; leaves as it is although the file says something else for that day (another code, or a day off): the entry is locked, or its code needs a medical certificate (sick leave - a fact the HR director recorded, with or without a certificate). A day where the file agrees with such an entry is counted as unchanged, not listed here. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class RosterImportKeptEntry {

  private String employeeName;

  private String date;

  private String existingShiftCode;

  private String existingShiftCodeDescription;

  /**
   * `LOCKED` wins when the entry is both locked and sick leave. `INACTIVE`: the entry belongs to a deactivated employee whose row in the file is empty all month - a deactivated employee keeps their entries; it takes precedence over the other two. 
   */
  public enum ReasonEnum {
    LOCKED("LOCKED"),
    
    SICK_LEAVE("SICK_LEAVE"),
    
    INACTIVE("INACTIVE");

    private String value;

    ReasonEnum(String value) {
      this.value = value;
    }

    @JsonValue
    public String getValue() {
      return value;
    }

    @Override
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static ReasonEnum fromValue(String value) {
      for (ReasonEnum b : ReasonEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private ReasonEnum reason;

  public RosterImportKeptEntry() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public RosterImportKeptEntry(String employeeName, String date, String existingShiftCode, String existingShiftCodeDescription, ReasonEnum reason) {
    this.employeeName = employeeName;
    this.date = date;
    this.existingShiftCode = existingShiftCode;
    this.existingShiftCodeDescription = existingShiftCodeDescription;
    this.reason = reason;
  }

  public RosterImportKeptEntry employeeName(String employeeName) {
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

  public RosterImportKeptEntry date(String date) {
    this.date = date;
    return this;
  }

  /**
   * Get date
   * @return date
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("date")
  public String getDate() {
    return date;
  }

  public void setDate(String date) {
    this.date = date;
  }

  public RosterImportKeptEntry existingShiftCode(String existingShiftCode) {
    this.existingShiftCode = existingShiftCode;
    return this;
  }

  /**
   * The code text of the entry that stays.
   * @return existingShiftCode
   */
  @NotNull 
  @JsonProperty("existingShiftCode")
  public String getExistingShiftCode() {
    return existingShiftCode;
  }

  public void setExistingShiftCode(String existingShiftCode) {
    this.existingShiftCode = existingShiftCode;
  }

  public RosterImportKeptEntry existingShiftCodeDescription(String existingShiftCodeDescription) {
    this.existingShiftCodeDescription = existingShiftCodeDescription;
    return this;
  }

  /**
   * Its hours, for display.
   * @return existingShiftCodeDescription
   */
  @NotNull 
  @JsonProperty("existingShiftCodeDescription")
  public String getExistingShiftCodeDescription() {
    return existingShiftCodeDescription;
  }

  public void setExistingShiftCodeDescription(String existingShiftCodeDescription) {
    this.existingShiftCodeDescription = existingShiftCodeDescription;
  }

  public RosterImportKeptEntry reason(ReasonEnum reason) {
    this.reason = reason;
    return this;
  }

  /**
   * `LOCKED` wins when the entry is both locked and sick leave. `INACTIVE`: the entry belongs to a deactivated employee whose row in the file is empty all month - a deactivated employee keeps their entries; it takes precedence over the other two. 
   * @return reason
   */
  @NotNull 
  @JsonProperty("reason")
  public ReasonEnum getReason() {
    return reason;
  }

  public void setReason(ReasonEnum reason) {
    this.reason = reason;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    RosterImportKeptEntry rosterImportKeptEntry = (RosterImportKeptEntry) o;
    return Objects.equals(this.employeeName, rosterImportKeptEntry.employeeName) &&
        Objects.equals(this.date, rosterImportKeptEntry.date) &&
        Objects.equals(this.existingShiftCode, rosterImportKeptEntry.existingShiftCode) &&
        Objects.equals(this.existingShiftCodeDescription, rosterImportKeptEntry.existingShiftCodeDescription) &&
        Objects.equals(this.reason, rosterImportKeptEntry.reason);
  }

  @Override
  public int hashCode() {
    return Objects.hash(employeeName, date, existingShiftCode, existingShiftCodeDescription, reason);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class RosterImportKeptEntry {\n");
    sb.append("    employeeName: ").append(toIndentedString(employeeName)).append("\n");
    sb.append("    date: ").append(toIndentedString(date)).append("\n");
    sb.append("    existingShiftCode: ").append(toIndentedString(existingShiftCode)).append("\n");
    sb.append("    existingShiftCodeDescription: ").append(toIndentedString(existingShiftCodeDescription)).append("\n");
    sb.append("    reason: ").append(toIndentedString(reason)).append("\n");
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

