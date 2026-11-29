package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonValue;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * `OVERSTAY_ARRIVAL` - a guest past check-out is in a room an arrival is due in; `ARRIVAL_ROOM_OCCUPIED` - somebody else is still in an arrival's room (waiting for a new room, or simply staying); `MOVE_ROOM_OCCUPIED` - a guest was moved into a room the earlier one has not left; `MOVE_WITHOUT_ROOM` - a move took effect with no room picked; `ARRIVAL_WITHOUT_ROOM` - an arrival has no room for tonight; `ARRIVAL_AFTER_DEPARTURE` - informational: an arrival's room has a guest due out today. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public enum RoomConflictKind {
  
  OVERSTAY_ARRIVAL("OVERSTAY_ARRIVAL"),
  
  ARRIVAL_ROOM_OCCUPIED("ARRIVAL_ROOM_OCCUPIED"),
  
  MOVE_ROOM_OCCUPIED("MOVE_ROOM_OCCUPIED"),
  
  MOVE_WITHOUT_ROOM("MOVE_WITHOUT_ROOM"),
  
  ARRIVAL_WITHOUT_ROOM("ARRIVAL_WITHOUT_ROOM"),
  
  ARRIVAL_AFTER_DEPARTURE("ARRIVAL_AFTER_DEPARTURE");

  private String value;

  RoomConflictKind(String value) {
    this.value = value;
  }

  @JsonValue
  public String getValue() {
    return value;
  }

  @Override
  public String toString() {
    return String.valueOf(value);
  }

  @JsonCreator
  public static RoomConflictKind fromValue(String value) {
    for (RoomConflictKind b : RoomConflictKind.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

