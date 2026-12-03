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
 * PayslipTemplateLine
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipTemplateLine {

  private String label;

  private Boolean allowsNote;

  public PayslipTemplateLine() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipTemplateLine(String label, Boolean allowsNote) {
    this.label = com.sunsetbeach.util.NameText.strip(label);
    this.allowsNote = allowsNote;
  }

  public PayslipTemplateLine label(String label) {
    this.label = com.sunsetbeach.util.NameText.strip(label);
    return this;
  }

  /**
   * Get label
   * @return label
   */
  @NotNull @Size(min = 1, max = 60) 
  @JsonProperty("label")
  public String getLabel() {
    return label;
  }

  public void setLabel(String label) {
    this.label = com.sunsetbeach.util.NameText.strip(label);
  }

  public PayslipTemplateLine allowsNote(Boolean allowsNote) {
    this.allowsNote = allowsNote;
    return this;
  }

  /**
   * A line of this label may carry a short note printed after it (\"Other (uniform)\").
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

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipTemplateLine payslipTemplateLine = (PayslipTemplateLine) o;
    return Objects.equals(this.label, payslipTemplateLine.label) &&
        Objects.equals(this.allowsNote, payslipTemplateLine.allowsNote);
  }

  @Override
  public int hashCode() {
    return Objects.hash(label, allowsNote);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipTemplateLine {\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    allowsNote: ").append(toIndentedString(allowsNote)).append("\n");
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

