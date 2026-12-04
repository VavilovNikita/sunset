package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipProfile;
import com.sunsetbeach.model.PayslipTemplateLine;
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
 * PayslipProfileOverview
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipProfileOverview {

  @Valid
  private List<@Valid PayslipTemplateLine> incomeLines = new ArrayList<>();

  @Valid
  private List<@Valid PayslipTemplateLine> deductionLines = new ArrayList<>();

  @Valid
  private List<@Valid PayslipProfile> employees = new ArrayList<>();

  public PayslipProfileOverview() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipProfileOverview(List<@Valid PayslipTemplateLine> incomeLines, List<@Valid PayslipTemplateLine> deductionLines, List<@Valid PayslipProfile> employees) {
    this.incomeLines = incomeLines;
    this.deductionLines = deductionLines;
    this.employees = employees;
  }

  public PayslipProfileOverview incomeLines(List<@Valid PayslipTemplateLine> incomeLines) {
    this.incomeLines = incomeLines;
    return this;
  }

  public PayslipProfileOverview addIncomeLinesItem(PayslipTemplateLine incomeLinesItem) {
    if (this.incomeLines == null) {
      this.incomeLines = new ArrayList<>();
    }
    this.incomeLines.add(incomeLinesItem);
    return this;
  }

  /**
   * The template's current income lines - the rows of the amounts column.
   * @return incomeLines
   */
  @NotNull @Valid 
  @JsonProperty("incomeLines")
  public List<@Valid PayslipTemplateLine> getIncomeLines() {
    return incomeLines;
  }

  public void setIncomeLines(List<@Valid PayslipTemplateLine> incomeLines) {
    this.incomeLines = incomeLines;
  }

  public PayslipProfileOverview deductionLines(List<@Valid PayslipTemplateLine> deductionLines) {
    this.deductionLines = deductionLines;
    return this;
  }

  public PayslipProfileOverview addDeductionLinesItem(PayslipTemplateLine deductionLinesItem) {
    if (this.deductionLines == null) {
      this.deductionLines = new ArrayList<>();
    }
    this.deductionLines.add(deductionLinesItem);
    return this;
  }

  /**
   * Get deductionLines
   * @return deductionLines
   */
  @NotNull @Valid 
  @JsonProperty("deductionLines")
  public List<@Valid PayslipTemplateLine> getDeductionLines() {
    return deductionLines;
  }

  public void setDeductionLines(List<@Valid PayslipTemplateLine> deductionLines) {
    this.deductionLines = deductionLines;
  }

  public PayslipProfileOverview employees(List<@Valid PayslipProfile> employees) {
    this.employees = employees;
    return this;
  }

  public PayslipProfileOverview addEmployeesItem(PayslipProfile employeesItem) {
    if (this.employees == null) {
      this.employees = new ArrayList<>();
    }
    this.employees.add(employeesItem);
    return this;
  }

  /**
   * Get employees
   * @return employees
   */
  @NotNull @Valid 
  @JsonProperty("employees")
  public List<@Valid PayslipProfile> getEmployees() {
    return employees;
  }

  public void setEmployees(List<@Valid PayslipProfile> employees) {
    this.employees = employees;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipProfileOverview payslipProfileOverview = (PayslipProfileOverview) o;
    return Objects.equals(this.incomeLines, payslipProfileOverview.incomeLines) &&
        Objects.equals(this.deductionLines, payslipProfileOverview.deductionLines) &&
        Objects.equals(this.employees, payslipProfileOverview.employees);
  }

  @Override
  public int hashCode() {
    return Objects.hash(incomeLines, deductionLines, employees);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipProfileOverview {\n");
    sb.append("    incomeLines: ").append(toIndentedString(incomeLines)).append("\n");
    sb.append("    deductionLines: ").append(toIndentedString(deductionLines)).append("\n");
    sb.append("    employees: ").append(toIndentedString(employees)).append("\n");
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

