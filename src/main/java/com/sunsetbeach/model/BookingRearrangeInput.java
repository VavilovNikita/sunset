package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.BookingRearrangeStep;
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
 * The schedule change of a quote with &#x60;canRearrange&#x60;, and its &#x60;blockers&#x60; as they were shown.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class BookingRearrangeInput {

  private String checkIn;

  private String checkOut;

  private String roomUnitId;

  @Valid
  private List<@Valid BookingRearrangeStep> steps = new ArrayList<>();

  public BookingRearrangeInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public BookingRearrangeInput(String checkIn, String checkOut, String roomUnitId, List<@Valid BookingRearrangeStep> steps) {
    this.checkIn = checkIn;
    this.checkOut = checkOut;
    this.roomUnitId = roomUnitId;
    this.steps = steps;
  }

  public BookingRearrangeInput checkIn(String checkIn) {
    this.checkIn = checkIn;
    return this;
  }

  /**
   * Get checkIn
   * @return checkIn
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("checkIn")
  public String getCheckIn() {
    return checkIn;
  }

  public void setCheckIn(String checkIn) {
    this.checkIn = checkIn;
  }

  public BookingRearrangeInput checkOut(String checkOut) {
    this.checkOut = checkOut;
    return this;
  }

  /**
   * Get checkOut
   * @return checkOut
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("checkOut")
  public String getCheckOut() {
    return checkOut;
  }

  public void setCheckOut(String checkOut) {
    this.checkOut = checkOut;
  }

  public BookingRearrangeInput roomUnitId(String roomUnitId) {
    this.roomUnitId = roomUnitId;
    return this;
  }

  /**
   * The room the stay keeps and is extended in.
   * @return roomUnitId
   */
  @NotNull 
  @JsonProperty("roomUnitId")
  public String getRoomUnitId() {
    return roomUnitId;
  }

  public void setRoomUnitId(String roomUnitId) {
    this.roomUnitId = roomUnitId;
  }

  public BookingRearrangeInput steps(List<@Valid BookingRearrangeStep> steps) {
    this.steps = steps;
    return this;
  }

  public BookingRearrangeInput addStepsItem(BookingRearrangeStep stepsItem) {
    if (this.steps == null) {
      this.steps = new ArrayList<>();
    }
    this.steps.add(stepsItem);
    return this;
  }

  /**
   * Get steps
   * @return steps
   */
  @NotNull @Valid @Size(min = 1) 
  @JsonProperty("steps")
  public List<@Valid BookingRearrangeStep> getSteps() {
    return steps;
  }

  public void setSteps(List<@Valid BookingRearrangeStep> steps) {
    this.steps = steps;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    BookingRearrangeInput bookingRearrangeInput = (BookingRearrangeInput) o;
    return Objects.equals(this.checkIn, bookingRearrangeInput.checkIn) &&
        Objects.equals(this.checkOut, bookingRearrangeInput.checkOut) &&
        Objects.equals(this.roomUnitId, bookingRearrangeInput.roomUnitId) &&
        Objects.equals(this.steps, bookingRearrangeInput.steps);
  }

  @Override
  public int hashCode() {
    return Objects.hash(checkIn, checkOut, roomUnitId, steps);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class BookingRearrangeInput {\n");
    sb.append("    checkIn: ").append(toIndentedString(checkIn)).append("\n");
    sb.append("    checkOut: ").append(toIndentedString(checkOut)).append("\n");
    sb.append("    roomUnitId: ").append(toIndentedString(roomUnitId)).append("\n");
    sb.append("    steps: ").append(toIndentedString(steps)).append("\n");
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

