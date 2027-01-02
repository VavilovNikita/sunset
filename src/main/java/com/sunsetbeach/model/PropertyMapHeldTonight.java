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
 * PropertyMapHeldTonight
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PropertyMapHeldTonight {

  private String bookingId;

  private String guestName;

  private String message;

  public PropertyMapHeldTonight() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PropertyMapHeldTonight(String bookingId, String guestName, String message) {
    this.bookingId = bookingId;
    this.guestName = guestName;
    this.message = message;
  }

  public PropertyMapHeldTonight bookingId(String bookingId) {
    this.bookingId = bookingId;
    return this;
  }

  /**
   * Get bookingId
   * @return bookingId
   */
  @NotNull 
  @JsonProperty("bookingId")
  public String getBookingId() {
    return bookingId;
  }

  public void setBookingId(String bookingId) {
    this.bookingId = bookingId;
  }

  public PropertyMapHeldTonight guestName(String guestName) {
    this.guestName = guestName;
    return this;
  }

  /**
   * Get guestName
   * @return guestName
   */
  @NotNull 
  @JsonProperty("guestName")
  public String getGuestName() {
    return guestName;
  }

  public void setGuestName(String guestName) {
    this.guestName = guestName;
  }

  public PropertyMapHeldTonight message(String message) {
    this.message = message;
    return this;
  }

  /**
   * The sentence to show, with who holds the room, until when and why.
   * @return message
   */
  @NotNull 
  @JsonProperty("message")
  public String getMessage() {
    return message;
  }

  public void setMessage(String message) {
    this.message = message;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PropertyMapHeldTonight propertyMapHeldTonight = (PropertyMapHeldTonight) o;
    return Objects.equals(this.bookingId, propertyMapHeldTonight.bookingId) &&
        Objects.equals(this.guestName, propertyMapHeldTonight.guestName) &&
        Objects.equals(this.message, propertyMapHeldTonight.message);
  }

  @Override
  public int hashCode() {
    return Objects.hash(bookingId, guestName, message);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PropertyMapHeldTonight {\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    guestName: ").append(toIndentedString(guestName)).append("\n");
    sb.append("    message: ").append(toIndentedString(message)).append("\n");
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

