package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipFixedLineInput;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * PayslipSaveAsProfileInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipSaveAsProfileInput {

  @Valid
  private List<@Valid PayslipFixedLineInput> fixedLines = new ArrayList<>();

  public PayslipSaveAsProfileInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipSaveAsProfileInput(List<@Valid PayslipFixedLineInput> fixedLines) {
    this.fixedLines = fixedLines;
  }

  public PayslipSaveAsProfileInput fixedLines(List<@Valid PayslipFixedLineInput> fixedLines) {
    this.fixedLines = fixedLines;
    return this;
  }

  public PayslipSaveAsProfileInput addFixedLinesItem(PayslipFixedLineInput fixedLinesItem) {
    if (this.fixedLines == null) {
      this.fixedLines = new ArrayList<>();
    }
    this.fixedLines.add(fixedLinesItem);
    return this;
  }

  /**
   * The lines of this slip that are the same every month (side + label).
   * @return fixedLines
   */
  @NotNull @Valid @Size(max = 60) 
  @JsonProperty("fixedLines")
  public List<@Valid PayslipFixedLineInput> getFixedLines() {
    return fixedLines;
  }

  public void setFixedLines(List<@Valid PayslipFixedLineInput> fixedLines) {
    this.fixedLines = fixedLines;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipSaveAsProfileInput payslipSaveAsProfileInput = (PayslipSaveAsProfileInput) o;
    return Objects.equals(this.fixedLines, payslipSaveAsProfileInput.fixedLines);
  }

  @Override
  public int hashCode() {
    return Objects.hash(fixedLines);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipSaveAsProfileInput {\n");
    sb.append("    fixedLines: ").append(toIndentedString(fixedLines)).append("\n");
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

