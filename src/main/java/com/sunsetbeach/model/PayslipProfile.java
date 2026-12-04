package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipProfileLine;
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
 * An employee&#39;s payroll profile: what stays the same from one payslip to the next. Text fields are free text as printed (\&quot;Mr.Somchai Example\&quot;, \&quot;F&amp;B Dept.\&quot;); all are optional. With none set, &#x60;hasProfile&#x60; is false. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipProfile {

  private String employeeUserId;

  private String employeeName;

  private Boolean active;

  private Boolean hasProfile;

  private String displayName;

  private String department;

  private String position;

  private String joinDate;

  private String codeName;

  @Valid
  private List<@Valid PayslipProfileLine> standardLines = new ArrayList<>();

  public PayslipProfile() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipProfile(String employeeUserId, String employeeName, Boolean active, Boolean hasProfile, List<@Valid PayslipProfileLine> standardLines) {
    this.employeeUserId = employeeUserId;
    this.employeeName = employeeName;
    this.active = active;
    this.hasProfile = hasProfile;
    this.standardLines = standardLines;
  }

  public PayslipProfile employeeUserId(String employeeUserId) {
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

  public PayslipProfile employeeName(String employeeName) {
    this.employeeName = employeeName;
    return this;
  }

  /**
   * The name on the user record (full name, else name) - what a slip is prefilled with when no profile name is set.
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

  public PayslipProfile active(Boolean active) {
    this.active = active;
    return this;
  }

  /**
   * Get active
   * @return active
   */
  @NotNull 
  @JsonProperty("active")
  public Boolean getActive() {
    return active;
  }

  public void setActive(Boolean active) {
    this.active = active;
  }

  public PayslipProfile hasProfile(Boolean hasProfile) {
    this.hasProfile = hasProfile;
    return this;
  }

  /**
   * Get hasProfile
   * @return hasProfile
   */
  @NotNull 
  @JsonProperty("hasProfile")
  public Boolean getHasProfile() {
    return hasProfile;
  }

  public void setHasProfile(Boolean hasProfile) {
    this.hasProfile = hasProfile;
  }

  public PayslipProfile displayName(String displayName) {
    this.displayName = displayName;
    return this;
  }

  /**
   * The name as printed on the slip.
   * @return displayName
   */
  
  @JsonProperty("displayName")
  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public PayslipProfile department(String department) {
    this.department = department;
    return this;
  }

  /**
   * Get department
   * @return department
   */
  
  @JsonProperty("department")
  public String getDepartment() {
    return department;
  }

  public void setDepartment(String department) {
    this.department = department;
  }

  public PayslipProfile position(String position) {
    this.position = position;
    return this;
  }

  /**
   * Get position
   * @return position
   */
  
  @JsonProperty("position")
  public String getPosition() {
    return position;
  }

  public void setPosition(String position) {
    this.position = position;
  }

  public PayslipProfile joinDate(String joinDate) {
    this.joinDate = joinDate;
    return this;
  }

  /**
   * Get joinDate
   * @return joinDate
   */
  @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("joinDate")
  public String getJoinDate() {
    return joinDate;
  }

  public void setJoinDate(String joinDate) {
    this.joinDate = joinDate;
  }

  public PayslipProfile codeName(String codeName) {
    this.codeName = codeName;
    return this;
  }

  /**
   * Get codeName
   * @return codeName
   */
  
  @JsonProperty("codeName")
  public String getCodeName() {
    return codeName;
  }

  public void setCodeName(String codeName) {
    this.codeName = codeName;
  }

  public PayslipProfile standardLines(List<@Valid PayslipProfileLine> standardLines) {
    this.standardLines = standardLines;
    return this;
  }

  public PayslipProfile addStandardLinesItem(PayslipProfileLine standardLinesItem) {
    if (this.standardLines == null) {
      this.standardLines = new ArrayList<>();
    }
    this.standardLines.add(standardLinesItem);
    return this;
  }

  /**
   * Sorted income then deduction, in template order; labels the template no longer has last.
   * @return standardLines
   */
  @NotNull @Valid 
  @JsonProperty("standardLines")
  public List<@Valid PayslipProfileLine> getStandardLines() {
    return standardLines;
  }

  public void setStandardLines(List<@Valid PayslipProfileLine> standardLines) {
    this.standardLines = standardLines;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipProfile payslipProfile = (PayslipProfile) o;
    return Objects.equals(this.employeeUserId, payslipProfile.employeeUserId) &&
        Objects.equals(this.employeeName, payslipProfile.employeeName) &&
        Objects.equals(this.active, payslipProfile.active) &&
        Objects.equals(this.hasProfile, payslipProfile.hasProfile) &&
        Objects.equals(this.displayName, payslipProfile.displayName) &&
        Objects.equals(this.department, payslipProfile.department) &&
        Objects.equals(this.position, payslipProfile.position) &&
        Objects.equals(this.joinDate, payslipProfile.joinDate) &&
        Objects.equals(this.codeName, payslipProfile.codeName) &&
        Objects.equals(this.standardLines, payslipProfile.standardLines);
  }

  @Override
  public int hashCode() {
    return Objects.hash(employeeUserId, employeeName, active, hasProfile, displayName, department, position, joinDate, codeName, standardLines);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipProfile {\n");
    sb.append("    employeeUserId: ").append(toIndentedString(employeeUserId)).append("\n");
    sb.append("    employeeName: ").append(toIndentedString(employeeName)).append("\n");
    sb.append("    active: ").append(toIndentedString(active)).append("\n");
    sb.append("    hasProfile: ").append(toIndentedString(hasProfile)).append("\n");
    sb.append("    displayName: ").append(toIndentedString(displayName)).append("\n");
    sb.append("    department: ").append(toIndentedString(department)).append("\n");
    sb.append("    position: ").append(toIndentedString(position)).append("\n");
    sb.append("    joinDate: ").append(toIndentedString(joinDate)).append("\n");
    sb.append("    codeName: ").append(toIndentedString(codeName)).append("\n");
    sb.append("    standardLines: ").append(toIndentedString(standardLines)).append("\n");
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

