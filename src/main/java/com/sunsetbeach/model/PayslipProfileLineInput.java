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
 * PayslipProfileLineInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipProfileLineInput {

  private PayslipSide side;

  private String label;

  private String amount;

  public PayslipProfileLineInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipProfileLineInput(PayslipSide side, String label, String amount) {
    this.side = side;
    this.label = label;
    this.amount = amount;
  }

  public PayslipProfileLineInput side(PayslipSide side) {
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

  public PayslipProfileLineInput label(String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  @NotNull @Size(max = 60) 
  @JsonProperty("label")
  public String getLabel() {
    return label;
  }

  public void setLabel(String label) {
    this.label = label;
  }

  public PayslipProfileLineInput amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * A decimal string, 0 to 9,999,999.99, at most two decimals; blank = not a standard amount. Checked by the service so the refusal is in words.
   * @return amount
   */
  @NotNull 
  @JsonProperty("amount")
  public String getAmount() {
    return amount;
  }

  public void setAmount(String amount) {
    this.amount = amount;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipProfileLineInput payslipProfileLineInput = (PayslipProfileLineInput) o;
    return Objects.equals(this.side, payslipProfileLineInput.side) &&
        Objects.equals(this.label, payslipProfileLineInput.label) &&
        Objects.equals(this.amount, payslipProfileLineInput.amount);
  }

  @Override
  public int hashCode() {
    return Objects.hash(side, label, amount);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipProfileLineInput {\n");
    sb.append("    side: ").append(toIndentedString(side)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    amount: ").append("[REDACTED]").append("\n");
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

