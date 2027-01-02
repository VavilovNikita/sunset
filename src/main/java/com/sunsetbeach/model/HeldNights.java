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
 * The nights from today on that a booking still holds although its guest has checked out. The room can&#39;t be sold for them until they are released (&#x60;POST /bookings/{id}/release-nights&#x60;). 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class HeldNights {

  private String from;

  private String to;

  private Integer nights;

  private String amount;

  public HeldNights() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public HeldNights(String from, String to, Integer nights, String amount) {
    this.from = from;
    this.to = to;
    this.nights = nights;
    this.amount = amount;
  }

  public HeldNights from(String from) {
    this.from = from;
    return this;
  }

  /**
   * The new `checkOut` after a release - the first night it frees.
   * @return from
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("from")
  public String getFrom() {
    return from;
  }

  public void setFrom(String from) {
    this.from = from;
  }

  public HeldNights to(String to) {
    this.to = to;
    return this;
  }

  /**
   * The booking's `checkOut` now.
   * @return to
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("to")
  public String getTo() {
    return to;
  }

  public void setTo(String to) {
    this.to = to;
  }

  public HeldNights nights(Integer nights) {
    this.nights = nights;
    return this;
  }

  /**
   * Get nights
   * @return nights
   */
  @NotNull 
  @JsonProperty("nights")
  public Integer getNights() {
    return nights;
  }

  public void setNights(Integer nights) {
    this.nights = nights;
  }

  public HeldNights amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * What these nights were agreed at, as a decimal string.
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
    HeldNights heldNights = (HeldNights) o;
    return Objects.equals(this.from, heldNights.from) &&
        Objects.equals(this.to, heldNights.to) &&
        Objects.equals(this.nights, heldNights.nights) &&
        Objects.equals(this.amount, heldNights.amount);
  }

  @Override
  public int hashCode() {
    return Objects.hash(from, to, nights, amount);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class HeldNights {\n");
    sb.append("    from: ").append(toIndentedString(from)).append("\n");
    sb.append("    to: ").append(toIndentedString(to)).append("\n");
    sb.append("    nights: ").append(toIndentedString(nights)).append("\n");
    sb.append("    amount: ").append(toIndentedString(amount)).append("\n");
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

