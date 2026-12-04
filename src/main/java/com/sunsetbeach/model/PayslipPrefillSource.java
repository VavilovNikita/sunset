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
 * Where a new draft's content came from, in the order tried: `EMPLOYEE_DEFAULTS` (the employee has a payroll profile with something in it), `PREVIOUS_SLIP` (their latest non-void slip), `EMPLOYEE_RECORD` (the user record). Per field the profile's value wins where it is set; the amounts come from the profile's standard amounts if it has any, otherwise from the previous slip. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public enum PayslipPrefillSource {
  
  EMPLOYEE_DEFAULTS("EMPLOYEE_DEFAULTS"),
  
  PREVIOUS_SLIP("PREVIOUS_SLIP"),
  
  EMPLOYEE_RECORD("EMPLOYEE_RECORD");

  private String value;

  PayslipPrefillSource(String value) {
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
  public static PayslipPrefillSource fromValue(String value) {
    for (PayslipPrefillSource b : PayslipPrefillSource.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

