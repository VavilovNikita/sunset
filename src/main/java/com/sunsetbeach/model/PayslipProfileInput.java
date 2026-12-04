package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipProfileLineInput;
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
 * Body of &#x60;PUT /payslips/profiles/{employeeUserId}&#x60; - the whole profile. A field left out is cleared.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipProfileInput {

  private String displayName;

  private String department;

  private String position;

  private String joinDate;

  private String codeName;

  @Valid
  private List<@Valid PayslipProfileLineInput> standardLines = new ArrayList<>();

  public PayslipProfileInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipProfileInput(List<@Valid PayslipProfileLineInput> standardLines) {
    this.standardLines = standardLines;
  }

  public PayslipProfileInput displayName(String displayName) {
    this.displayName = com.sunsetbeach.util.NameText.strip(displayName);
    return this;
  }

  /**
   * Get displayName
   * @return displayName
   */
  @Size(max = 80) 
  @JsonProperty("displayName")
  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = com.sunsetbeach.util.NameText.strip(displayName);
  }

  public PayslipProfileInput department(String department) {
    this.department = com.sunsetbeach.util.NameText.strip(department);
    return this;
  }

  /**
   * Get department
   * @return department
   */
  @Size(max = 80) 
  @JsonProperty("department")
  public String getDepartment() {
    return department;
  }

  public void setDepartment(String department) {
    this.department = com.sunsetbeach.util.NameText.strip(department);
  }

  public PayslipProfileInput position(String position) {
    this.position = com.sunsetbeach.util.NameText.strip(position);
    return this;
  }

  /**
   * Get position
   * @return position
   */
  @Size(max = 80) 
  @JsonProperty("position")
  public String getPosition() {
    return position;
  }

  public void setPosition(String position) {
    this.position = com.sunsetbeach.util.NameText.strip(position);
  }

  public PayslipProfileInput joinDate(String joinDate) {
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

  public PayslipProfileInput codeName(String codeName) {
    this.codeName = com.sunsetbeach.util.NameText.strip(codeName);
    return this;
  }

  /**
   * Get codeName
   * @return codeName
   */
  @Size(max = 80) 
  @JsonProperty("codeName")
  public String getCodeName() {
    return codeName;
  }

  public void setCodeName(String codeName) {
    this.codeName = com.sunsetbeach.util.NameText.strip(codeName);
  }

  public PayslipProfileInput standardLines(List<@Valid PayslipProfileLineInput> standardLines) {
    this.standardLines = standardLines;
    return this;
  }

  public PayslipProfileInput addStandardLinesItem(PayslipProfileLineInput standardLinesItem) {
    if (this.standardLines == null) {
      this.standardLines = new ArrayList<>();
    }
    this.standardLines.add(standardLinesItem);
    return this;
  }

  /**
   * Get standardLines
   * @return standardLines
   */
  @NotNull @Valid @Size(max = 60) 
  @JsonProperty("standardLines")
  public List<@Valid PayslipProfileLineInput> getStandardLines() {
    return standardLines;
  }

  public void setStandardLines(List<@Valid PayslipProfileLineInput> standardLines) {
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
    PayslipProfileInput payslipProfileInput = (PayslipProfileInput) o;
    return Objects.equals(this.displayName, payslipProfileInput.displayName) &&
        Objects.equals(this.department, payslipProfileInput.department) &&
        Objects.equals(this.position, payslipProfileInput.position) &&
        Objects.equals(this.joinDate, payslipProfileInput.joinDate) &&
        Objects.equals(this.codeName, payslipProfileInput.codeName) &&
        Objects.equals(this.standardLines, payslipProfileInput.standardLines);
  }

  @Override
  public int hashCode() {
    return Objects.hash(displayName, department, position, joinDate, codeName, standardLines);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipProfileInput {\n");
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

