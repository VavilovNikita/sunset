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
 * One standard amount - a template line (side + label) and the amount that line starts at on every new slip.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipProfileLine {

  private PayslipSide side;

  private String label;

  private String amount;

  private Boolean inTemplate;

  public PayslipProfileLine() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipProfileLine(PayslipSide side, String label, String amount, Boolean inTemplate) {
    this.side = side;
    this.label = label;
    this.amount = amount;
    this.inTemplate = inTemplate;
  }

  public PayslipProfileLine side(PayslipSide side) {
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

  public PayslipProfileLine label(String label) {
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

  public PayslipProfileLine amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * A decimal string with two decimals.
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

  public PayslipProfileLine inTemplate(Boolean inTemplate) {
    this.inTemplate = inTemplate;
    return this;
  }

  /**
   * False when the template no longer has this label - the amount is ignored when a slip is made.
   * @return inTemplate
   */
  @NotNull 
  @JsonProperty("inTemplate")
  public Boolean getInTemplate() {
    return inTemplate;
  }

  public void setInTemplate(Boolean inTemplate) {
    this.inTemplate = inTemplate;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipProfileLine payslipProfileLine = (PayslipProfileLine) o;
    return Objects.equals(this.side, payslipProfileLine.side) &&
        Objects.equals(this.label, payslipProfileLine.label) &&
        Objects.equals(this.amount, payslipProfileLine.amount) &&
        Objects.equals(this.inTemplate, payslipProfileLine.inTemplate);
  }

  @Override
  public int hashCode() {
    return Objects.hash(side, label, amount, inTemplate);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipProfileLine {\n");
    sb.append("    side: ").append(toIndentedString(side)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    amount: ").append("[REDACTED]").append("\n");
    sb.append("    inTemplate: ").append(toIndentedString(inTemplate)).append("\n");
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

