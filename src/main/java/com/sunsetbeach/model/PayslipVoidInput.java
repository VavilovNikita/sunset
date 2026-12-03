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
 * PayslipVoidInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipVoidInput {

  private String reason;

  public PayslipVoidInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipVoidInput(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
  }

  public PayslipVoidInput reason(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
    return this;
  }

  /**
   * Get reason
   * @return reason
   */
  @NotNull @Size(min = 1, max = 300) 
  @JsonProperty("reason")
  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipVoidInput payslipVoidInput = (PayslipVoidInput) o;
    return Objects.equals(this.reason, payslipVoidInput.reason);
  }

  @Override
  public int hashCode() {
    return Objects.hash(reason);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipVoidInput {\n");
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

