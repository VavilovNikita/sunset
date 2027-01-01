package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.BlockResponsibleFunction;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Body of &#x60;POST /room-units/{id}/blocks&#x60;. &#x60;toDate&#x60; may not have passed already (400), and the room may not have another block on any of these days (409, naming it). 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class RoomUnitBlockInput {

  private String fromDate;

  private String toDate;

  private String reason;

  private BlockResponsibleFunction responsibleFunction;

  public RoomUnitBlockInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public RoomUnitBlockInput(String fromDate, String toDate, String reason) {
    this.fromDate = fromDate;
    this.toDate = toDate;
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
  }

  public RoomUnitBlockInput fromDate(String fromDate) {
    this.fromDate = fromDate;
    return this;
  }

  /**
   * Get fromDate
   * @return fromDate
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("fromDate")
  public String getFromDate() {
    return fromDate;
  }

  public void setFromDate(String fromDate) {
    this.fromDate = fromDate;
  }

  public RoomUnitBlockInput toDate(String toDate) {
    this.toDate = toDate;
    return this;
  }

  /**
   * Get toDate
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

  public RoomUnitBlockInput reason(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
    return this;
  }

  /**
   * Get reason
   * @return reason
   */
  @NotNull @Size(min = 1) 
  @JsonProperty("reason")
  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
  }

  public RoomUnitBlockInput responsibleFunction(BlockResponsibleFunction responsibleFunction) {
    this.responsibleFunction = responsibleFunction;
    return this;
  }

  /**
   * Get responsibleFunction
   * @return responsibleFunction
   */
  @Valid 
  @JsonProperty("responsibleFunction")
  public BlockResponsibleFunction getResponsibleFunction() {
    return responsibleFunction;
  }

  public void setResponsibleFunction(BlockResponsibleFunction responsibleFunction) {
    this.responsibleFunction = responsibleFunction;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    RoomUnitBlockInput roomUnitBlockInput = (RoomUnitBlockInput) o;
    return Objects.equals(this.fromDate, roomUnitBlockInput.fromDate) &&
        Objects.equals(this.toDate, roomUnitBlockInput.toDate) &&
        Objects.equals(this.reason, roomUnitBlockInput.reason) &&
        Objects.equals(this.responsibleFunction, roomUnitBlockInput.responsibleFunction);
  }

  @Override
  public int hashCode() {
    return Objects.hash(fromDate, toDate, reason, responsibleFunction);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class RoomUnitBlockInput {\n");
    sb.append("    fromDate: ").append(toIndentedString(fromDate)).append("\n");
    sb.append("    toDate: ").append(toIndentedString(toDate)).append("\n");
    sb.append("    reason: ").append(toIndentedString(reason)).append("\n");
    sb.append("    responsibleFunction: ").append(toIndentedString(responsibleFunction)).append("\n");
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

