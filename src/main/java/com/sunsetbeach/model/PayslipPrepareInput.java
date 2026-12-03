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
 * PayslipPrepareInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipPrepareInput {

  private String period;

  public PayslipPrepareInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipPrepareInput(String period) {
    this.period = period;
  }

  public PayslipPrepareInput period(String period) {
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

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipPrepareInput payslipPrepareInput = (PayslipPrepareInput) o;
    return Objects.equals(this.period, payslipPrepareInput.period);
  }

  @Override
  public int hashCode() {
    return Objects.hash(period);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipPrepareInput {\n");
    sb.append("    period: ").append(toIndentedString(period)).append("\n");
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

