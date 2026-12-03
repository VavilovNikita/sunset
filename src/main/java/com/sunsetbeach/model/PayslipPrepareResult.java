package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipSummary;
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
 * PayslipPrepareResult
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipPrepareResult {

  @Valid
  private List<@Valid PayslipSummary> created = new ArrayList<>();

  public PayslipPrepareResult() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipPrepareResult(List<@Valid PayslipSummary> created) {
    this.created = created;
  }

  public PayslipPrepareResult created(List<@Valid PayslipSummary> created) {
    this.created = created;
    return this;
  }

  public PayslipPrepareResult addCreatedItem(PayslipSummary createdItem) {
    if (this.created == null) {
      this.created = new ArrayList<>();
    }
    this.created.add(createdItem);
    return this;
  }

  /**
   * Get created
   * @return created
   */
  @NotNull @Valid 
  @JsonProperty("created")
  public List<@Valid PayslipSummary> getCreated() {
    return created;
  }

  public void setCreated(List<@Valid PayslipSummary> created) {
    this.created = created;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipPrepareResult payslipPrepareResult = (PayslipPrepareResult) o;
    return Objects.equals(this.created, payslipPrepareResult.created);
  }

  @Override
  public int hashCode() {
    return Objects.hash(created);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipPrepareResult {\n");
    sb.append("    created: ").append(toIndentedString(created)).append("\n");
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

