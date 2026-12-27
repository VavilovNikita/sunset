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
 * An &#x60;OPEN&#x60; or &#x60;SENT&#x60; POS order that belongs to a booking (&#x60;Order.bookingId&#x60;) and has not been paid.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class OpenBookingOrder {

  private String id;

  private Long number;

  private String total;

  private String bookingId;

  private String guestName;

  public OpenBookingOrder() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public OpenBookingOrder(String id, Long number, String total, String bookingId, String guestName) {
    this.id = id;
    this.number = number;
    this.total = total;
    this.bookingId = bookingId;
    this.guestName = guestName;
  }

  public OpenBookingOrder id(String id) {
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

  public OpenBookingOrder number(Long number) {
    this.number = number;
    return this;
  }

  /**
   * `Order.number`.
   * @return number
   */
  @NotNull 
  @JsonProperty("number")
  public Long getNumber() {
    return number;
  }

  public void setNumber(Long number) {
    this.number = number;
  }

  public OpenBookingOrder total(String total) {
    this.total = total;
    return this;
  }

  /**
   * Decimal(10,2) as a string - `Order.total` now.
   * @return total
   */
  @NotNull 
  @JsonProperty("total")
  public String getTotal() {
    return total;
  }

  public void setTotal(String total) {
    this.total = total;
  }

  public OpenBookingOrder bookingId(String bookingId) {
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

  public OpenBookingOrder guestName(String guestName) {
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

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    OpenBookingOrder openBookingOrder = (OpenBookingOrder) o;
    return Objects.equals(this.id, openBookingOrder.id) &&
        Objects.equals(this.number, openBookingOrder.number) &&
        Objects.equals(this.total, openBookingOrder.total) &&
        Objects.equals(this.bookingId, openBookingOrder.bookingId) &&
        Objects.equals(this.guestName, openBookingOrder.guestName);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, number, total, bookingId, guestName);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class OpenBookingOrder {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    number: ").append(toIndentedString(number)).append("\n");
    sb.append("    total: ").append(toIndentedString(total)).append("\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    guestName: ").append("[REDACTED]").append("\n");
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

