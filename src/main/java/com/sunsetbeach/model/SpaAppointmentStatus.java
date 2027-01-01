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
 * Forward-only from `BOOKED`: `PATCH /spa-appointments/{id}/status` accepts `COMPLETED`/`CANCELLED`/`NO_SHOW` as targets, never between the three end states; a manager may put a `COMPLETED`/`NO_SHOW` one back to `BOOKED` on the day it was marked. `BOOKED` and `COMPLETED` both hold their slot - see `SpaAppointment`'s own description of the exclusion constraints, scoped `WHERE status IN ('BOOKED', 'COMPLETED')` - completing a treatment must not free its table/therapist while it's still running. Only `CANCELLED`/`NO_SHOW` release the slot for a new booking of the same table/therapist/time. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public enum SpaAppointmentStatus {
  
  BOOKED("BOOKED"),
  
  COMPLETED("COMPLETED"),
  
  CANCELLED("CANCELLED"),
  
  NO_SHOW("NO_SHOW");

  private String value;

  SpaAppointmentStatus(String value) {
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
  public static SpaAppointmentStatus fromValue(String value) {
    for (SpaAppointmentStatus b : SpaAppointmentStatus.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

