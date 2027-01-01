package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * PayslipIssueAllInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipIssueAllInput {

  private String period;

  private Integer expectedDrafts;

  public PayslipIssueAllInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipIssueAllInput(String period, Integer expectedDrafts) {
    this.period = period;
    this.expectedDrafts = expectedDrafts;
  }

  public PayslipIssueAllInput period(String period) {
    this.period = period;
    return this;
  }

  /**
   * Get period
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

  public PayslipIssueAllInput expectedDrafts(Integer expectedDrafts) {
    this.expectedDrafts = expectedDrafts;
    return this;
  }

  /**
   * How many drafts the person confirmed.
   * minimum: 1
   * @return expectedDrafts
   */
  @NotNull @Min(1) 
  @JsonProperty("expectedDrafts")
  public Integer getExpectedDrafts() {
    return expectedDrafts;
  }

  public void setExpectedDrafts(Integer expectedDrafts) {
    this.expectedDrafts = expectedDrafts;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipIssueAllInput payslipIssueAllInput = (PayslipIssueAllInput) o;
    return Objects.equals(this.period, payslipIssueAllInput.period) &&
        Objects.equals(this.expectedDrafts, payslipIssueAllInput.expectedDrafts);
  }

  @Override
  public int hashCode() {
    return Objects.hash(period, expectedDrafts);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipIssueAllInput {\n");
    sb.append("    period: ").append(toIndentedString(period)).append("\n");
    sb.append("    expectedDrafts: ").append(toIndentedString(expectedDrafts)).append("\n");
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

