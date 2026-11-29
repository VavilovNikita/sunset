package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.BookingExtensionBlockerAction;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * A booking holding nights an extension would add to its room, and what the server proposes for it. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class BookingExtensionBlocker {

  private String bookingId;

  private String segmentId;

  private String guestName;

  private BookingExtensionBlockerAction action;

  private String roomUnitId;

  private String text;

  public BookingExtensionBlocker() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public BookingExtensionBlocker(String bookingId, String segmentId, String guestName, BookingExtensionBlockerAction action, String text) {
    this.bookingId = bookingId;
    this.segmentId = segmentId;
    this.guestName = guestName;
    this.action = action;
    this.text = text;
  }

  public BookingExtensionBlocker bookingId(String bookingId) {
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

  public BookingExtensionBlocker segmentId(String segmentId) {
    this.segmentId = segmentId;
    return this;
  }

  /**
   * Get segmentId
   * @return segmentId
   */
  @NotNull 
  @JsonProperty("segmentId")
  public String getSegmentId() {
    return segmentId;
  }

  public void setSegmentId(String segmentId) {
    this.segmentId = segmentId;
  }

  public BookingExtensionBlocker guestName(String guestName) {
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

  public BookingExtensionBlocker action(BookingExtensionBlockerAction action) {
    this.action = action;
    return this;
  }

  /**
   * Get action
   * @return action
   */
  @NotNull @Valid 
  @JsonProperty("action")
  public BookingExtensionBlockerAction getAction() {
    return action;
  }

  public void setAction(BookingExtensionBlockerAction action) {
    this.action = action;
  }

  public BookingExtensionBlocker roomUnitId(String roomUnitId) {
    this.roomUnitId = roomUnitId;
    return this;
  }

  /**
   * The room it would move to - `MOVE` only.
   * @return roomUnitId
   */
  
  @JsonProperty("roomUnitId")
  public String getRoomUnitId() {
    return roomUnitId;
  }

  public void setRoomUnitId(String roomUnitId) {
    this.roomUnitId = roomUnitId;
  }

  public BookingExtensionBlocker text(String text) {
    this.text = text;
    return this;
  }

  /**
   * The line to show, e.g. \"Move Ann's booking to Room 104\".
   * @return text
   */
  @NotNull 
  @JsonProperty("text")
  public String getText() {
    return text;
  }

  public void setText(String text) {
    this.text = text;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    BookingExtensionBlocker bookingExtensionBlocker = (BookingExtensionBlocker) o;
    return Objects.equals(this.bookingId, bookingExtensionBlocker.bookingId) &&
        Objects.equals(this.segmentId, bookingExtensionBlocker.segmentId) &&
        Objects.equals(this.guestName, bookingExtensionBlocker.guestName) &&
        Objects.equals(this.action, bookingExtensionBlocker.action) &&
        Objects.equals(this.roomUnitId, bookingExtensionBlocker.roomUnitId) &&
        Objects.equals(this.text, bookingExtensionBlocker.text);
  }

  @Override
  public int hashCode() {
    return Objects.hash(bookingId, segmentId, guestName, action, roomUnitId, text);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class BookingExtensionBlocker {\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    segmentId: ").append(toIndentedString(segmentId)).append("\n");
    sb.append("    guestName: ").append("[REDACTED]").append("\n");
    sb.append("    action: ").append(toIndentedString(action)).append("\n");
    sb.append("    roomUnitId: ").append(toIndentedString(roomUnitId)).append("\n");
    sb.append("    text: ").append("[REDACTED]").append("\n");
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

