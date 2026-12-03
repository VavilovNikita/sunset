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
 * PayslipLineInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipLineInput {

  private String id;

  private String amount;

  private String note;

  public PayslipLineInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipLineInput(String id, String amount) {
    this.id = id;
    this.amount = amount;
  }

  public PayslipLineInput id(String id) {
    this.id = id;
    return this;
  }

  /**
   * Get id
   * @return id
   */
  @NotNull 
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public PayslipLineInput amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * A decimal string, 0 to 9,999,999.99, at most two decimals. Checked by the service so the refusal is in words.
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

  public PayslipLineInput note(String note) {
    this.note = note;
    return this;
  }

  /**
   * Up to 60 characters; blank = none.
   * @return note
   */
  
  @JsonProperty("note")
  public String getNote() {
    return note;
  }

  public void setNote(String note) {
    this.note = note;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipLineInput payslipLineInput = (PayslipLineInput) o;
    return Objects.equals(this.id, payslipLineInput.id) &&
        Objects.equals(this.amount, payslipLineInput.amount) &&
        Objects.equals(this.note, payslipLineInput.note);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, amount, note);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipLineInput {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    amount: ").append("[REDACTED]").append("\n");
    sb.append("    note: ").append(toIndentedString(note)).append("\n");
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

