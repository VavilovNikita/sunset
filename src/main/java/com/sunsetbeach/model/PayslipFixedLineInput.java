package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.PayslipSide;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * PayslipFixedLineInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipFixedLineInput {

  private PayslipSide side;

  private String label;

  public PayslipFixedLineInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipFixedLineInput(PayslipSide side, String label) {
    this.side = side;
    this.label = label;
  }

  public PayslipFixedLineInput side(PayslipSide side) {
    this.side = side;
    return this;
  }

  /**
   * Get side
   * @return side
   */
  @NotNull @Valid 
  @JsonProperty("side")
  public PayslipSide getSide() {
    return side;
  }

  public void setSide(PayslipSide side) {
    this.side = side;
  }

  public PayslipFixedLineInput label(String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  @NotNull 
  @JsonProperty("label")
  public String getLabel() {
    return label;
  }

  public void setLabel(String label) {
    this.label = label;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipFixedLineInput payslipFixedLineInput = (PayslipFixedLineInput) o;
    return Objects.equals(this.side, payslipFixedLineInput.side) &&
        Objects.equals(this.label, payslipFixedLineInput.label);
  }

  @Override
  public int hashCode() {
    return Objects.hash(side, label);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipFixedLineInput {\n");
    sb.append("    side: ").append(toIndentedString(side)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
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

