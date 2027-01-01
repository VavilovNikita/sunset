package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipIssueFailure;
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
 * PayslipIssueAllResult
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipIssueAllResult {

  private Integer issuedCount;

  @Valid
  private List<@Valid PayslipIssueFailure> failed = new ArrayList<>();

  public PayslipIssueAllResult() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipIssueAllResult(Integer issuedCount, List<@Valid PayslipIssueFailure> failed) {
    this.issuedCount = issuedCount;
    this.failed = failed;
  }

  public PayslipIssueAllResult issuedCount(Integer issuedCount) {
    this.issuedCount = issuedCount;
    return this;
  }

  /**
   * Get issuedCount
   * @return issuedCount
   */
  @NotNull 
  @JsonProperty("issuedCount")
  public Integer getIssuedCount() {
    return issuedCount;
  }

  public void setIssuedCount(Integer issuedCount) {
    this.issuedCount = issuedCount;
  }

  public PayslipIssueAllResult failed(List<@Valid PayslipIssueFailure> failed) {
    this.failed = failed;
    return this;
  }

  public PayslipIssueAllResult addFailedItem(PayslipIssueFailure failedItem) {
    if (this.failed == null) {
      this.failed = new ArrayList<>();
    }
    this.failed.add(failedItem);
    return this;
  }

  /**
   * Get failed
   * @return failed
   */
  @NotNull @Valid 
  @JsonProperty("failed")
  public List<@Valid PayslipIssueFailure> getFailed() {
    return failed;
  }

  public void setFailed(List<@Valid PayslipIssueFailure> failed) {
    this.failed = failed;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipIssueAllResult payslipIssueAllResult = (PayslipIssueAllResult) o;
    return Objects.equals(this.issuedCount, payslipIssueAllResult.issuedCount) &&
        Objects.equals(this.failed, payslipIssueAllResult.failed);
  }

  @Override
  public int hashCode() {
    return Objects.hash(issuedCount, failed);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipIssueAllResult {\n");
    sb.append("    issuedCount: ").append(toIndentedString(issuedCount)).append("\n");
    sb.append("    failed: ").append(toIndentedString(failed)).append("\n");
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

