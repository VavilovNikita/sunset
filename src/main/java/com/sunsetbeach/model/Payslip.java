package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.PayslipLine;
import com.sunsetbeach.model.PayslipPrefillSource;
import com.sunsetbeach.model.PayslipStatus;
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
 * One employee&#39;s month as printed. The employee block and the company block are copies taken when the slip was made (the company block again when it was issued). &#x60;totalIncome&#x60;, &#x60;totalDeduction&#x60; and &#x60;netIncome&#x60; are computed by the server from the lines on every read - a client never sums. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class Payslip {

  private String id;

  private String employeeUserId;

  private String period;

  private String employeeName;

  private String department;

  private String position;

  private String joinDate;

  private String codeName;

  private String title;

  private String companyNameTh;

  private String addressTh;

  private String addressEn;

  private PayslipStatus status;

  @Valid
  private List<@Valid PayslipLine> lines = new ArrayList<>();

  private String totalIncome;

  private String totalDeduction;

  private String netIncome;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime issuedAt;

  private String issuedByName;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime voidedAt;

  private String voidedByName;

  private String voidReason;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime updatedAt;

  private PayslipPrefillSource prefilledFrom;

  public Payslip() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public Payslip(String id, String employeeUserId, String period, String employeeName, String title, String companyNameTh, String addressTh, String addressEn, PayslipStatus status, List<@Valid PayslipLine> lines, String totalIncome, String totalDeduction, String netIncome, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
    this.id = id;
    this.employeeUserId = employeeUserId;
    this.period = period;
    this.employeeName = employeeName;
    this.title = title;
    this.companyNameTh = companyNameTh;
    this.addressTh = addressTh;
    this.addressEn = addressEn;
    this.status = status;
    this.lines = lines;
    this.totalIncome = totalIncome;
    this.totalDeduction = totalDeduction;
    this.netIncome = netIncome;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public Payslip id(String id) {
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

  public Payslip employeeUserId(String employeeUserId) {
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

  public Payslip period(String period) {
    this.period = period;
    return this;
  }

  /**
   * The month, `YYYY-MM`.
   * @return period
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}$") 
  @JsonProperty("period")
  public String getPeriod() {
    return period;
  }

  public void setPeriod(String period) {
    this.period = period;
  }

  public Payslip employeeName(String employeeName) {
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

  public Payslip department(String department) {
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

  public Payslip position(String position) {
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

  public Payslip joinDate(String joinDate) {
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

  public Payslip codeName(String codeName) {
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

  public Payslip title(String title) {
    this.title = title;
    return this;
  }

  /**
   * Get title
   * @return title
   */
  @NotNull 
  @JsonProperty("title")
  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public Payslip companyNameTh(String companyNameTh) {
    this.companyNameTh = companyNameTh;
    return this;
  }

  /**
   * Get companyNameTh
   * @return companyNameTh
   */
  @NotNull 
  @JsonProperty("companyNameTh")
  public String getCompanyNameTh() {
    return companyNameTh;
  }

  public void setCompanyNameTh(String companyNameTh) {
    this.companyNameTh = companyNameTh;
  }

  public Payslip addressTh(String addressTh) {
    this.addressTh = addressTh;
    return this;
  }

  /**
   * Get addressTh
   * @return addressTh
   */
  @NotNull 
  @JsonProperty("addressTh")
  public String getAddressTh() {
    return addressTh;
  }

  public void setAddressTh(String addressTh) {
    this.addressTh = addressTh;
  }

  public Payslip addressEn(String addressEn) {
    this.addressEn = addressEn;
    return this;
  }

  /**
   * Get addressEn
   * @return addressEn
   */
  @NotNull 
  @JsonProperty("addressEn")
  public String getAddressEn() {
    return addressEn;
  }

  public void setAddressEn(String addressEn) {
    this.addressEn = addressEn;
  }

  public Payslip status(PayslipStatus status) {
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

  public Payslip lines(List<@Valid PayslipLine> lines) {
    this.lines = lines;
    return this;
  }

  public Payslip addLinesItem(PayslipLine linesItem) {
    if (this.lines == null) {
      this.lines = new ArrayList<>();
    }
    this.lines.add(linesItem);
    return this;
  }

  /**
   * Income lines then deduction lines, each in template order.
   * @return lines
   */
  @NotNull @Valid 
  @JsonProperty("lines")
  public List<@Valid PayslipLine> getLines() {
    return lines;
  }

  public void setLines(List<@Valid PayslipLine> lines) {
    this.lines = lines;
  }

  public Payslip totalIncome(String totalIncome) {
    this.totalIncome = totalIncome;
    return this;
  }

  /**
   * Get totalIncome
   * @return totalIncome
   */
  @NotNull 
  @JsonProperty("totalIncome")
  public String getTotalIncome() {
    return totalIncome;
  }

  public void setTotalIncome(String totalIncome) {
    this.totalIncome = totalIncome;
  }

  public Payslip totalDeduction(String totalDeduction) {
    this.totalDeduction = totalDeduction;
    return this;
  }

  /**
   * Get totalDeduction
   * @return totalDeduction
   */
  @NotNull 
  @JsonProperty("totalDeduction")
  public String getTotalDeduction() {
    return totalDeduction;
  }

  public void setTotalDeduction(String totalDeduction) {
    this.totalDeduction = totalDeduction;
  }

  public Payslip netIncome(String netIncome) {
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

  public Payslip issuedAt(OffsetDateTime issuedAt) {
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

  public Payslip issuedByName(String issuedByName) {
    this.issuedByName = issuedByName;
    return this;
  }

  /**
   * Get issuedByName
   * @return issuedByName
   */
  
  @JsonProperty("issuedByName")
  public String getIssuedByName() {
    return issuedByName;
  }

  public void setIssuedByName(String issuedByName) {
    this.issuedByName = issuedByName;
  }

  public Payslip voidedAt(OffsetDateTime voidedAt) {
    this.voidedAt = voidedAt;
    return this;
  }

  /**
   * Get voidedAt
   * @return voidedAt
   */
  @Valid 
  @JsonProperty("voidedAt")
  public OffsetDateTime getVoidedAt() {
    return voidedAt;
  }

  public void setVoidedAt(OffsetDateTime voidedAt) {
    this.voidedAt = voidedAt;
  }

  public Payslip voidedByName(String voidedByName) {
    this.voidedByName = voidedByName;
    return this;
  }

  /**
   * Get voidedByName
   * @return voidedByName
   */
  
  @JsonProperty("voidedByName")
  public String getVoidedByName() {
    return voidedByName;
  }

  public void setVoidedByName(String voidedByName) {
    this.voidedByName = voidedByName;
  }

  public Payslip voidReason(String voidReason) {
    this.voidReason = voidReason;
    return this;
  }

  /**
   * Get voidReason
   * @return voidReason
   */
  
  @JsonProperty("voidReason")
  public String getVoidReason() {
    return voidReason;
  }

  public void setVoidReason(String voidReason) {
    this.voidReason = voidReason;
  }

  public Payslip createdAt(OffsetDateTime createdAt) {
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

  public Payslip updatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
    return this;
  }

  /**
   * Get updatedAt
   * @return updatedAt
   */
  @NotNull @Valid 
  @JsonProperty("updatedAt")
  public OffsetDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  public Payslip prefilledFrom(PayslipPrefillSource prefilledFrom) {
    this.prefilledFrom = prefilledFrom;
    return this;
  }

  /**
   * Get prefilledFrom
   * @return prefilledFrom
   */
  @Valid 
  @JsonProperty("prefilledFrom")
  public PayslipPrefillSource getPrefilledFrom() {
    return prefilledFrom;
  }

  public void setPrefilledFrom(PayslipPrefillSource prefilledFrom) {
    this.prefilledFrom = prefilledFrom;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    Payslip payslip = (Payslip) o;
    return Objects.equals(this.id, payslip.id) &&
        Objects.equals(this.employeeUserId, payslip.employeeUserId) &&
        Objects.equals(this.period, payslip.period) &&
        Objects.equals(this.employeeName, payslip.employeeName) &&
        Objects.equals(this.department, payslip.department) &&
        Objects.equals(this.position, payslip.position) &&
        Objects.equals(this.joinDate, payslip.joinDate) &&
        Objects.equals(this.codeName, payslip.codeName) &&
        Objects.equals(this.title, payslip.title) &&
        Objects.equals(this.companyNameTh, payslip.companyNameTh) &&
        Objects.equals(this.addressTh, payslip.addressTh) &&
        Objects.equals(this.addressEn, payslip.addressEn) &&
        Objects.equals(this.status, payslip.status) &&
        Objects.equals(this.lines, payslip.lines) &&
        Objects.equals(this.totalIncome, payslip.totalIncome) &&
        Objects.equals(this.totalDeduction, payslip.totalDeduction) &&
        Objects.equals(this.netIncome, payslip.netIncome) &&
        Objects.equals(this.issuedAt, payslip.issuedAt) &&
        Objects.equals(this.issuedByName, payslip.issuedByName) &&
        Objects.equals(this.voidedAt, payslip.voidedAt) &&
        Objects.equals(this.voidedByName, payslip.voidedByName) &&
        Objects.equals(this.voidReason, payslip.voidReason) &&
        Objects.equals(this.createdAt, payslip.createdAt) &&
        Objects.equals(this.updatedAt, payslip.updatedAt) &&
        Objects.equals(this.prefilledFrom, payslip.prefilledFrom);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, employeeUserId, period, employeeName, department, position, joinDate, codeName, title, companyNameTh, addressTh, addressEn, status, lines, totalIncome, totalDeduction, netIncome, issuedAt, issuedByName, voidedAt, voidedByName, voidReason, createdAt, updatedAt, prefilledFrom);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class Payslip {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    employeeUserId: ").append(toIndentedString(employeeUserId)).append("\n");
    sb.append("    period: ").append(toIndentedString(period)).append("\n");
    sb.append("    employeeName: ").append(toIndentedString(employeeName)).append("\n");
    sb.append("    department: ").append(toIndentedString(department)).append("\n");
    sb.append("    position: ").append(toIndentedString(position)).append("\n");
    sb.append("    joinDate: ").append(toIndentedString(joinDate)).append("\n");
    sb.append("    codeName: ").append(toIndentedString(codeName)).append("\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    companyNameTh: ").append(toIndentedString(companyNameTh)).append("\n");
    sb.append("    addressTh: ").append(toIndentedString(addressTh)).append("\n");
    sb.append("    addressEn: ").append(toIndentedString(addressEn)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    lines: ").append(toIndentedString(lines)).append("\n");
    sb.append("    totalIncome: ").append("[REDACTED]").append("\n");
    sb.append("    totalDeduction: ").append("[REDACTED]").append("\n");
    sb.append("    netIncome: ").append("[REDACTED]").append("\n");
    sb.append("    issuedAt: ").append(toIndentedString(issuedAt)).append("\n");
    sb.append("    issuedByName: ").append(toIndentedString(issuedByName)).append("\n");
    sb.append("    voidedAt: ").append(toIndentedString(voidedAt)).append("\n");
    sb.append("    voidedByName: ").append(toIndentedString(voidedByName)).append("\n");
    sb.append("    voidReason: ").append(toIndentedString(voidReason)).append("\n");
    sb.append("    createdAt: ").append(toIndentedString(createdAt)).append("\n");
    sb.append("    updatedAt: ").append(toIndentedString(updatedAt)).append("\n");
    sb.append("    prefilledFrom: ").append(toIndentedString(prefilledFrom)).append("\n");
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

