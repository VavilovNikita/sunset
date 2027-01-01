package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * WebBookingRequest
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class WebBookingRequest {

  private String bookingId;

  private String guestName;

  private String roomName;

  private String checkIn;

  private String checkOut;

  private Integer adults;

  private Integer children;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime requestedAt;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime cancelsAt;

  public WebBookingRequest() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public WebBookingRequest(String bookingId, String guestName, String roomName, String checkIn, String checkOut, Integer adults, Integer children, OffsetDateTime requestedAt, OffsetDateTime cancelsAt) {
    this.bookingId = bookingId;
    this.guestName = guestName;
    this.roomName = roomName;
    this.checkIn = checkIn;
    this.checkOut = checkOut;
    this.adults = adults;
    this.children = children;
    this.requestedAt = requestedAt;
    this.cancelsAt = cancelsAt;
  }

  public WebBookingRequest bookingId(String bookingId) {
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

  public WebBookingRequest guestName(String guestName) {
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

  public WebBookingRequest roomName(String roomName) {
    this.roomName = roomName;
    return this;
  }

  /**
   * The room type asked for.
   * @return roomName
   */
  @NotNull 
  @JsonProperty("roomName")
  public String getRoomName() {
    return roomName;
  }

  public void setRoomName(String roomName) {
    this.roomName = roomName;
  }

  public WebBookingRequest checkIn(String checkIn) {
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

  public WebBookingRequest checkOut(String checkOut) {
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

  public WebBookingRequest adults(Integer adults) {
    this.adults = adults;
    return this;
  }

  /**
   * Get adults
   * @return adults
   */
  @NotNull 
  @JsonProperty("adults")
  public Integer getAdults() {
    return adults;
  }

  public void setAdults(Integer adults) {
    this.adults = adults;
  }

  public WebBookingRequest children(Integer children) {
    this.children = children;
    return this;
  }

  /**
   * Get children
   * @return children
   */
  @NotNull 
  @JsonProperty("children")
  public Integer getChildren() {
    return children;
  }

  public void setChildren(Integer children) {
    this.children = children;
  }

  public WebBookingRequest requestedAt(OffsetDateTime requestedAt) {
    this.requestedAt = requestedAt;
    return this;
  }

  /**
   * Get requestedAt
   * @return requestedAt
   */
  @NotNull @Valid 
  @JsonProperty("requestedAt")
  public OffsetDateTime getRequestedAt() {
    return requestedAt;
  }

  public void setRequestedAt(OffsetDateTime requestedAt) {
    this.requestedAt = requestedAt;
  }

  public WebBookingRequest cancelsAt(OffsetDateTime cancelsAt) {
    this.cancelsAt = cancelsAt;
    return this;
  }

  /**
   * From this moment the system cancels it (within about 15 minutes) if it is still unanswered: the second business day after the request. 
   * @return cancelsAt
   */
  @NotNull @Valid 
  @JsonProperty("cancelsAt")
  public OffsetDateTime getCancelsAt() {
    return cancelsAt;
  }

  public void setCancelsAt(OffsetDateTime cancelsAt) {
    this.cancelsAt = cancelsAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    WebBookingRequest webBookingRequest = (WebBookingRequest) o;
    return Objects.equals(this.bookingId, webBookingRequest.bookingId) &&
        Objects.equals(this.guestName, webBookingRequest.guestName) &&
        Objects.equals(this.roomName, webBookingRequest.roomName) &&
        Objects.equals(this.checkIn, webBookingRequest.checkIn) &&
        Objects.equals(this.checkOut, webBookingRequest.checkOut) &&
        Objects.equals(this.adults, webBookingRequest.adults) &&
        Objects.equals(this.children, webBookingRequest.children) &&
        Objects.equals(this.requestedAt, webBookingRequest.requestedAt) &&
        Objects.equals(this.cancelsAt, webBookingRequest.cancelsAt);
  }

  @Override
  public int hashCode() {
    return Objects.hash(bookingId, guestName, roomName, checkIn, checkOut, adults, children, requestedAt, cancelsAt);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class WebBookingRequest {\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    guestName: ").append("[REDACTED]").append("\n");
    sb.append("    roomName: ").append(toIndentedString(roomName)).append("\n");
    sb.append("    checkIn: ").append(toIndentedString(checkIn)).append("\n");
    sb.append("    checkOut: ").append(toIndentedString(checkOut)).append("\n");
    sb.append("    adults: ").append(toIndentedString(adults)).append("\n");
    sb.append("    children: ").append(toIndentedString(children)).append("\n");
    sb.append("    requestedAt: ").append(toIndentedString(requestedAt)).append("\n");
    sb.append("    cancelsAt: ").append(toIndentedString(cancelsAt)).append("\n");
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

