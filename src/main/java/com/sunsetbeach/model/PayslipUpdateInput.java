package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipLineInput;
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
 * Body of &#x60;PATCH /payslips/{id}&#x60;: the whole editable content. A snapshot field left out is cleared; &#x60;lines&#x60; names every line of the slip once. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipUpdateInput {

  private String employeeName;

  private String department;

  private String position;

  private String joinDate;

  private String codeName;

  @Valid
  private List<@Valid PayslipLineInput> lines = new ArrayList<>();

  public PayslipUpdateInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipUpdateInput(String employeeName, List<@Valid PayslipLineInput> lines) {
    this.employeeName = com.sunsetbeach.util.NameText.strip(employeeName);
    this.lines = lines;
  }

  public PayslipUpdateInput employeeName(String employeeName) {
    this.employeeName = com.sunsetbeach.util.NameText.strip(employeeName);
    return this;
  }

  /**
   * Get employeeName
   * @return employeeName
   */
  @NotNull @Size(min = 1, max = 120) 
  @JsonProperty("employeeName")
  public String getEmployeeName() {
    return employeeName;
  }

  public void setEmployeeName(String employeeName) {
    this.employeeName = com.sunsetbeach.util.NameText.strip(employeeName);
  }

  public PayslipUpdateInput department(String department) {
    this.department = department;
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
    this.department = department;
  }

  public PayslipUpdateInput position(String position) {
    this.position = position;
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
    this.position = position;
  }

  public PayslipUpdateInput joinDate(String joinDate) {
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

  public PayslipUpdateInput codeName(String codeName) {
    this.codeName = codeName;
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
    this.codeName = codeName;
  }

  public PayslipUpdateInput lines(List<@Valid PayslipLineInput> lines) {
    this.lines = lines;
    return this;
  }

  public PayslipUpdateInput addLinesItem(PayslipLineInput linesItem) {
    if (this.lines == null) {
      this.lines = new ArrayList<>();
    }
    this.lines.add(linesItem);
    return this;
  }

  /**
   * Get lines
   * @return lines
   */
  @NotNull @Valid 
  @JsonProperty("lines")
  public List<@Valid PayslipLineInput> getLines() {
    return lines;
  }

  public void setLines(List<@Valid PayslipLineInput> lines) {
    this.lines = lines;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipUpdateInput payslipUpdateInput = (PayslipUpdateInput) o;
    return Objects.equals(this.employeeName, payslipUpdateInput.employeeName) &&
        Objects.equals(this.department, payslipUpdateInput.department) &&
        Objects.equals(this.position, payslipUpdateInput.position) &&
        Objects.equals(this.joinDate, payslipUpdateInput.joinDate) &&
        Objects.equals(this.codeName, payslipUpdateInput.codeName) &&
        Objects.equals(this.lines, payslipUpdateInput.lines);
  }

  @Override
  public int hashCode() {
    return Objects.hash(employeeName, department, position, joinDate, codeName, lines);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipUpdateInput {\n");
    sb.append("    employeeName: ").append(toIndentedString(employeeName)).append("\n");
    sb.append("    department: ").append(toIndentedString(department)).append("\n");
    sb.append("    position: ").append(toIndentedString(position)).append("\n");
    sb.append("    joinDate: ").append(toIndentedString(joinDate)).append("\n");
    sb.append("    codeName: ").append(toIndentedString(codeName)).append("\n");
    sb.append("    lines: ").append(toIndentedString(lines)).append("\n");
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

