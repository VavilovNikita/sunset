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
 * Which kind of record `AuditLogEntry.entityId` refers to. Paired with `entityId` to look up one record's own history (e.g. a booking's). Values are SCREAMING_SNAKE_CASE, not the PascalCase entity class names, deliberately: Spring MVC's default `@RequestParam` enum conversion for a query parameter (unlike Jackson's JSON body deserialization) uses the enum constant's own `name()`, not a custom `@JsonValue` - a PascalCase value here would deserialize correctly in a JSON response body but fail to bind as a query parameter (`entityType=Booking` 400s while `entityType=BOOKING` works), which is exactly the asymmetry every other enum in this API avoids by keeping its JSON value identical to its Java constant name. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public enum AuditEntityType {
  
  BOOKING("BOOKING"),
  
  ROOM("ROOM"),
  
  ORDER("ORDER"),
  
  SHIFT("SHIFT"),
  
  USER("USER"),
  
  ROOM_UNIT("ROOM_UNIT"),
  
  PROPERTY_MAP("PROPERTY_MAP"),
  
  PRINT_JOB("PRINT_JOB"),
  
  MAINTENANCE_TASK("MAINTENANCE_TASK"),
  
  TABLE("TABLE"),
  
  SPA_APPOINTMENT("SPA_APPOINTMENT"),
  
  GUEST("GUEST"),
  
  SPA_MAP("SPA_MAP"),
  
  SHIFT_CODE("SHIFT_CODE"),
  
  ROSTER_ENTRY("ROSTER_ENTRY"),
  
  STAFF_AREA_COVERAGE_RULE("STAFF_AREA_COVERAGE_RULE"),
  
  ATTENDANCE_PUNCH("ATTENDANCE_PUNCH"),
  
  EMPLOYEE_PAY_RATE("EMPLOYEE_PAY_RATE"),
  
  ATTENDANCE_DEVICE("ATTENDANCE_DEVICE"),
  
  MENU_ITEM("MENU_ITEM"),
  
  PAYMENT("PAYMENT"),
  
  SETTINGS("SETTINGS"),
  
  NIGHT_AUDIT("NIGHT_AUDIT"),
  
  LEDGER_ENTRY("LEDGER_ENTRY"),
  
  LEDGER_ACCOUNT("LEDGER_ACCOUNT"),
  
  SITEMINDER_ROOM_TYPE_MAPPING("SITEMINDER_ROOM_TYPE_MAPPING"),
  
  RESTAURANT_MAP("RESTAURANT_MAP"),
  
  GYM_DEVICE("GYM_DEVICE"),
  
  GYM_RESERVATION("GYM_RESERVATION"),
  
  GYM_HALL_SETTINGS("GYM_HALL_SETTINGS"),
  
  LIGHTING_DEVICE("LIGHTING_DEVICE"),
  
  SHIFT_CHANGE_REQUEST("SHIFT_CHANGE_REQUEST"),
  
  MEDICAL_CERTIFICATE("MEDICAL_CERTIFICATE"),
  
  PAYSLIP("PAYSLIP"),
  
  PRINTER("PRINTER");

  private String value;

  AuditEntityType(String value) {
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
  public static AuditEntityType fromValue(String value) {
    for (AuditEntityType b : AuditEntityType.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

