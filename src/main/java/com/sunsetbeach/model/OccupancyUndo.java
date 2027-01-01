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
 * What was done today (hotel date) and can still be undone by a MANAGER: the guest's check-in (`POST /bookings/{id}/check-in/undo`) or check-out (`POST /bookings/{id}/check-out/undo`). Absent on the booking when neither happened today. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public enum OccupancyUndo {
  
  IN("CHECK_IN"),
  
  OUT("CHECK_OUT");

  private String value;

  OccupancyUndo(String value) {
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
  public static OccupancyUndo fromValue(String value) {
    for (OccupancyUndo b : OccupancyUndo.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

