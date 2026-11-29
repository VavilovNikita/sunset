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
 * Body of &#x60;PATCH /shift-codes/{id}/requires-certificate&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class ShiftCodeRequiresCertificateInput {

  private Boolean requiresCertificate;

  public ShiftCodeRequiresCertificateInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ShiftCodeRequiresCertificateInput(Boolean requiresCertificate) {
    this.requiresCertificate = requiresCertificate;
  }

  public ShiftCodeRequiresCertificateInput requiresCertificate(Boolean requiresCertificate) {
    this.requiresCertificate = requiresCertificate;
    return this;
  }

  /**
   * Get requiresCertificate
   * @return requiresCertificate
   */
  @NotNull 
  @JsonProperty("requiresCertificate")
  public Boolean getRequiresCertificate() {
    return requiresCertificate;
  }

  public void setRequiresCertificate(Boolean requiresCertificate) {
    this.requiresCertificate = requiresCertificate;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ShiftCodeRequiresCertificateInput shiftCodeRequiresCertificateInput = (ShiftCodeRequiresCertificateInput) o;
    return Objects.equals(this.requiresCertificate, shiftCodeRequiresCertificateInput.requiresCertificate);
  }

  @Override
  public int hashCode() {
    return Objects.hash(requiresCertificate);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ShiftCodeRequiresCertificateInput {\n");
    sb.append("    requiresCertificate: ").append(toIndentedString(requiresCertificate)).append("\n");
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

