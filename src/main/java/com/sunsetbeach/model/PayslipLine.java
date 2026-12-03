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
 * One line of a slip. &#x60;label&#x60; is a frozen copy of the template&#39;s label; &#x60;displayLabel&#x60; is what is printed (\&quot;Other (uniform)\&quot; - the label with its note). &#x60;amount&#x60; is a decimal string with two decimals; a zero line prints \&quot;-\&quot;. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipLine {

  private String id;

  private PayslipSide side;

  private Integer position;

  private String label;

  private String displayLabel;

  private Boolean allowsNote;

  private String note;

  private String amount;

  public PayslipLine() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipLine(String id, PayslipSide side, Integer position, String label, String displayLabel, Boolean allowsNote, String amount) {
    this.id = id;
    this.side = side;
    this.position = position;
    this.label = label;
    this.displayLabel = displayLabel;
    this.allowsNote = allowsNote;
    this.amount = amount;
  }

  public PayslipLine id(String id) {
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

  public PayslipLine side(PayslipSide side) {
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

  public PayslipLine position(Integer position) {
    this.position = position;
    return this;
  }

  /**
   * Get position
   * @return position
   */
  @NotNull 
  @JsonProperty("position")
  public Integer getPosition() {
    return position;
  }

  public void setPosition(Integer position) {
    this.position = position;
  }

  public PayslipLine label(String label) {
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

  public PayslipLine displayLabel(String displayLabel) {
    this.displayLabel = displayLabel;
    return this;
  }

  /**
   * Get displayLabel
   * @return displayLabel
   */
  @NotNull 
  @JsonProperty("displayLabel")
  public String getDisplayLabel() {
    return displayLabel;
  }

  public void setDisplayLabel(String displayLabel) {
    this.displayLabel = displayLabel;
  }

  public PayslipLine allowsNote(Boolean allowsNote) {
    this.allowsNote = allowsNote;
    return this;
  }

  /**
   * Get allowsNote
   * @return allowsNote
   */
  @NotNull 
  @JsonProperty("allowsNote")
  public Boolean getAllowsNote() {
    return allowsNote;
  }

  public void setAllowsNote(Boolean allowsNote) {
    this.allowsNote = allowsNote;
  }

  public PayslipLine note(String note) {
    this.note = note;
    return this;
  }

  /**
   * Up to 60 characters, only on a line whose template allowed a note.
   * @return note
   */
  
  @JsonProperty("note")
  public String getNote() {
    return note;
  }

  public void setNote(String note) {
    this.note = note;
  }

  public PayslipLine amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * Get amount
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
    PayslipLine payslipLine = (PayslipLine) o;
    return Objects.equals(this.id, payslipLine.id) &&
        Objects.equals(this.side, payslipLine.side) &&
        Objects.equals(this.position, payslipLine.position) &&
        Objects.equals(this.label, payslipLine.label) &&
        Objects.equals(this.displayLabel, payslipLine.displayLabel) &&
        Objects.equals(this.allowsNote, payslipLine.allowsNote) &&
        Objects.equals(this.note, payslipLine.note) &&
        Objects.equals(this.amount, payslipLine.amount);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, side, position, label, displayLabel, allowsNote, note, amount);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipLine {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    side: ").append(toIndentedString(side)).append("\n");
    sb.append("    position: ").append(toIndentedString(position)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    displayLabel: ").append(toIndentedString(displayLabel)).append("\n");
    sb.append("    allowsNote: ").append(toIndentedString(allowsNote)).append("\n");
    sb.append("    note: ").append(toIndentedString(note)).append("\n");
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

