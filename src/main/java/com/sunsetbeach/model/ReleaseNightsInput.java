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
 * ReleaseNightsInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class ReleaseNightsInput {

  private Boolean chargeUnusedNights;

  public ReleaseNightsInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ReleaseNightsInput(Boolean chargeUnusedNights) {
    this.chargeUnusedNights = chargeUnusedNights;
  }

  public ReleaseNightsInput chargeUnusedNights(Boolean chargeUnusedNights) {
    this.chargeUnusedNights = chargeUnusedNights;
    return this;
  }

  /**
   * Keep charging what the released nights were agreed at, as `Booking.earlyDepartureFee`.
   * @return chargeUnusedNights
   */
  @NotNull 
  @JsonProperty("chargeUnusedNights")
  public Boolean getChargeUnusedNights() {
    return chargeUnusedNights;
  }

  public void setChargeUnusedNights(Boolean chargeUnusedNights) {
    this.chargeUnusedNights = chargeUnusedNights;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ReleaseNightsInput releaseNightsInput = (ReleaseNightsInput) o;
    return Objects.equals(this.chargeUnusedNights, releaseNightsInput.chargeUnusedNights);
  }

  @Override
  public int hashCode() {
    return Objects.hash(chargeUnusedNights);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ReleaseNightsInput {\n");
    sb.append("    chargeUnusedNights: ").append(toIndentedString(chargeUnusedNights)).append("\n");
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

