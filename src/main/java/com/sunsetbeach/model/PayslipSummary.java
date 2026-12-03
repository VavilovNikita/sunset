package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.PayslipStatus;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * One row of &#x60;GET /payslips&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipSummary {

  private String id;

  private String employeeUserId;

  private String employeeName;

  private String department;

  private String period;

  private PayslipStatus status;

  private String netIncome;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime issuedAt;

  public PayslipSummary() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipSummary(String id, String employeeUserId, String employeeName, String period, PayslipStatus status, String netIncome) {
    this.id = id;
    this.employeeUserId = employeeUserId;
    this.employeeName = employeeName;
    this.period = period;
    this.status = status;
    this.netIncome = netIncome;
  }

  public PayslipSummary id(String id) {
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

  public PayslipSummary employeeUserId(String employeeUserId) {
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

  public PayslipSummary employeeName(String employeeName) {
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

  public PayslipSummary department(String department) {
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

  public PayslipSummary period(String period) {
    this.period = period;
    return this;
  }

  /**
   * Get period
   * @return period
   */
  @NotNull 
  @JsonProperty("period")
  public String getPeriod() {
    return period;
  }

  public void setPeriod(String period) {
    this.period = period;
  }

  public PayslipSummary status(PayslipStatus status) {
    this.status = status;
    return this;
  }

  /**
   * Get status
   * @return status
   */
  @NotNull @Valid 
  @JsonProperty("status")
  public PayslipStatus getStatus() {
    return status;
  }

  public void setStatus(PayslipStatus status) {
    this.status = status;
  }

  public PayslipSummary netIncome(String netIncome) {
    this.netIncome = netIncome;
    return this;
  }

  /**
   * Get netIncome
   * @return netIncome
   */
  @NotNull 
  @JsonProperty("netIncome")
  public String getNetIncome() {
    return netIncome;
  }

  public void setNetIncome(String netIncome) {
    this.netIncome = netIncome;
  }

  public PayslipSummary issuedAt(OffsetDateTime issuedAt) {
    this.issuedAt = issuedAt;
    return this;
  }

  /**
   * Get issuedAt
   * @return issuedAt
   */
  @Valid 
  @JsonProperty("issuedAt")
  public OffsetDateTime getIssuedAt() {
    return issuedAt;
  }

  public void setIssuedAt(OffsetDateTime issuedAt) {
    this.issuedAt = issuedAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipSummary payslipSummary = (PayslipSummary) o;
    return Objects.equals(this.id, payslipSummary.id) &&
        Objects.equals(this.employeeUserId, payslipSummary.employeeUserId) &&
        Objects.equals(this.employeeName, payslipSummary.employeeName) &&
        Objects.equals(this.department, payslipSummary.department) &&
        Objects.equals(this.period, payslipSummary.period) &&
        Objects.equals(this.status, payslipSummary.status) &&
        Objects.equals(this.netIncome, payslipSummary.netIncome) &&
        Objects.equals(this.issuedAt, payslipSummary.issuedAt);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, employeeUserId, employeeName, department, period, status, netIncome, issuedAt);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipSummary {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    employeeUserId: ").append(toIndentedString(employeeUserId)).append("\n");
    sb.append("    employeeName: ").append(toIndentedString(employeeName)).append("\n");
    sb.append("    department: ").append(toIndentedString(department)).append("\n");
    sb.append("    period: ").append(toIndentedString(period)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    netIncome: ").append("[REDACTED]").append("\n");
    sb.append("    issuedAt: ").append(toIndentedString(issuedAt)).append("\n");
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

