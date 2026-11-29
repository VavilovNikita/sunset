package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.RoomConflictKind;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * RoomConflict
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class RoomConflict {

  private RoomConflictKind kind;

  private Boolean informational;

  private String text;

  private String bookingId;

  private String roomLabel;

  private String roomName;

  public RoomConflict() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public RoomConflict(RoomConflictKind kind, Boolean informational, String text, String bookingId) {
    this.kind = kind;
    this.informational = informational;
    this.text = text;
    this.bookingId = bookingId;
  }

  public RoomConflict kind(RoomConflictKind kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @NotNull @Valid 
  @JsonProperty("kind")
  public RoomConflictKind getKind() {
    return kind;
  }

  public void setKind(RoomConflictKind kind) {
    this.kind = kind;
  }

  public RoomConflict informational(Boolean informational) {
    this.informational = informational;
    return this;
  }

  /**
   * True for an ordinary turnover (shown grey, not counted as a conflict).
   * @return informational
   */
  @NotNull 
  @JsonProperty("informational")
  public Boolean getInformational() {
    return informational;
  }

  public void setInformational(Boolean informational) {
    this.informational = informational;
  }

  public RoomConflict text(String text) {
    this.text = text;
    return this;
  }

  /**
   * The line to show.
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

  public RoomConflict bookingId(String bookingId) {
    this.bookingId = bookingId;
    return this;
  }

  /**
   * The booking to open - the guest who has to act, or whose room has to be picked.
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

  public RoomConflict roomLabel(String roomLabel) {
    this.roomLabel = roomLabel;
    return this;
  }

  /**
   * The room concerned; absent when there is none.
   * @return roomLabel
   */
  
  @JsonProperty("roomLabel")
  public String getRoomLabel() {
    return roomLabel;
  }

  public void setRoomLabel(String roomLabel) {
    this.roomLabel = roomLabel;
  }

  public RoomConflict roomName(String roomName) {
    this.roomName = roomName;
    return this;
  }

  /**
   * The room type, for a line about a stay with no room.
   * @return roomName
   */
  
  @JsonProperty("roomName")
  public String getRoomName() {
    return roomName;
  }

  public void setRoomName(String roomName) {
    this.roomName = roomName;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    RoomConflict roomConflict = (RoomConflict) o;
    return Objects.equals(this.kind, roomConflict.kind) &&
        Objects.equals(this.informational, roomConflict.informational) &&
        Objects.equals(this.text, roomConflict.text) &&
        Objects.equals(this.bookingId, roomConflict.bookingId) &&
        Objects.equals(this.roomLabel, roomConflict.roomLabel) &&
        Objects.equals(this.roomName, roomConflict.roomName);
  }

  @Override
  public int hashCode() {
    return Objects.hash(kind, informational, text, bookingId, roomLabel, roomName);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class RoomConflict {\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    informational: ").append(toIndentedString(informational)).append("\n");
    sb.append("    text: ").append("[REDACTED]").append("\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    roomLabel: ").append(toIndentedString(roomLabel)).append("\n");
    sb.append("    roomName: ").append(toIndentedString(roomName)).append("\n");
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

