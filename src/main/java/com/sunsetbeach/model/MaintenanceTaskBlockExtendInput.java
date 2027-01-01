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
 * Body of &#x60;PATCH /maintenance-tasks/{id}/block&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class MaintenanceTaskBlockExtendInput {

  private String toDate;

  public MaintenanceTaskBlockExtendInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public MaintenanceTaskBlockExtendInput(String toDate) {
    this.toDate = toDate;
  }

  public MaintenanceTaskBlockExtendInput toDate(String toDate) {
    this.toDate = toDate;
    return this;
  }

  /**
   * The new last day (inclusive).
   * @return toDate
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("toDate")
  public String getToDate() {
    return toDate;
  }

  public void setToDate(String toDate) {
    this.toDate = toDate;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    MaintenanceTaskBlockExtendInput maintenanceTaskBlockExtendInput = (MaintenanceTaskBlockExtendInput) o;
    return Objects.equals(this.toDate, maintenanceTaskBlockExtendInput.toDate);
  }

  @Override
  public int hashCode() {
    return Objects.hash(toDate);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class MaintenanceTaskBlockExtendInput {\n");
    sb.append("    toDate: ").append(toIndentedString(toDate)).append("\n");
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

