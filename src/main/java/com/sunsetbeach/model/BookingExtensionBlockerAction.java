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
 * `MOVE` - not arrived, a free room of the type takes it; `UNASSIGN` - not arrived, no single room is free but the type has space, so it is left without one for now; `OPEN_BOOKING` - the guest has arrived (a move of theirs planned into this room): a person has to open that booking. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public enum BookingExtensionBlockerAction {
  
  MOVE("MOVE"),
  
  UNASSIGN("UNASSIGN"),
  
  OPEN_BOOKING("OPEN_BOOKING");

  private String value;

  BookingExtensionBlockerAction(String value) {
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
  public static BookingExtensionBlockerAction fromValue(String value) {
    for (BookingExtensionBlockerAction b : BookingExtensionBlockerAction.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

