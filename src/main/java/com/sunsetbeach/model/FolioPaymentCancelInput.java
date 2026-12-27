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
 * Body of &#x60;POST /bookings/{id}/folio-payments/{paymentId}/cancel&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class FolioPaymentCancelInput {

  private String reason;

  public FolioPaymentCancelInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public FolioPaymentCancelInput(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
  }

  public FolioPaymentCancelInput reason(String reason) {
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
    FolioPaymentCancelInput folioPaymentCancelInput = (FolioPaymentCancelInput) o;
    return Objects.equals(this.reason, folioPaymentCancelInput.reason);
  }

  @Override
  public int hashCode() {
    return Objects.hash(reason);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class FolioPaymentCancelInput {\n");
    sb.append("    reason: ").append("[REDACTED]").append("\n");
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

