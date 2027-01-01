package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.NightAuditBooking;
import com.sunsetbeach.model.NightAuditClosure;
import com.sunsetbeach.model.OccupancyReportRow;
import com.sunsetbeach.model.OpenBookingOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * &#x60;GET /night-audit&#x60; - see that operation for what each list contains.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class NightAudit {

  private String date;

  @Valid
  private List<@Valid NightAuditBooking> missedArrivals = new ArrayList<>();

  @Valid
  private List<@Valid NightAuditBooking> notArrived = new ArrayList<>();

  @Valid
  private List<@Valid NightAuditBooking> missedDepartures = new ArrayList<>();

  @Valid
  private List<@Valid NightAuditBooking> unpaidBalances = new ArrayList<>();

  @Valid
  private List<@Valid OpenBookingOrder> unpaidOrders = new ArrayList<>();

  private OccupancyReportRow snapshot;

  private Integer blockedRooms;

  private JsonNullable<NightAuditClosure> closure = JsonNullable.<NightAuditClosure>undefined();

  public NightAudit() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public NightAudit(String date, List<@Valid NightAuditBooking> missedArrivals, List<@Valid NightAuditBooking> notArrived, List<@Valid NightAuditBooking> missedDepartures, List<@Valid NightAuditBooking> unpaidBalances, OccupancyReportRow snapshot, NightAuditClosure closure) {
    this.date = date;
    this.missedArrivals = missedArrivals;
    this.notArrived = notArrived;
    this.missedDepartures = missedDepartures;
    this.unpaidBalances = unpaidBalances;
    this.snapshot = snapshot;
    this.closure = JsonNullable.of(closure);
  }

  public NightAudit date(String date) {
    this.date = date;
    return this;
  }

  /**
   * Get date
   * @return date
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("date")
  public String getDate() {
    return date;
  }

  public void setDate(String date) {
    this.date = date;
  }

  public NightAudit missedArrivals(List<@Valid NightAuditBooking> missedArrivals) {
    this.missedArrivals = missedArrivals;
    return this;
  }

  public NightAudit addMissedArrivalsItem(NightAuditBooking missedArrivalsItem) {
    if (this.missedArrivals == null) {
      this.missedArrivals = new ArrayList<>();
    }
    this.missedArrivals.add(missedArrivalsItem);
    return this;
  }

  /**
   * Arrivals still expected (`occupancyStatus` `EXPECTED`, not cancelled) whose stay is not over yet. Sorted by `checkIn`, oldest first. 
   * @return missedArrivals
   */
  @NotNull @Valid 
  @JsonProperty("missedArrivals")
  public List<@Valid NightAuditBooking> getMissedArrivals() {
    return missedArrivals;
  }

  public void setMissedArrivals(List<@Valid NightAuditBooking> missedArrivals) {
    this.missedArrivals = missedArrivals;
  }

  public NightAudit notArrived(List<@Valid NightAuditBooking> notArrived) {
    this.notArrived = notArrived;
    return this;
  }

  public NightAudit addNotArrivedItem(NightAuditBooking notArrivedItem) {
    if (this.notArrived == null) {
      this.notArrived = new ArrayList<>();
    }
    this.notArrived.add(notArrivedItem);
    return this;
  }

  /**
   * Stays whose dates have passed (`checkOut` before `date`) and whose guest never checked in - still `EXPECTED`, not `NO_SHOW`, not cancelled. The room is **not** a debt for them (`balanceDue` counts only other charges); the screen asks the desk to mark each one no-show or cancel it. Sorted by `checkIn`, oldest first. 
   * @return notArrived
   */
  @NotNull @Valid 
  @JsonProperty("notArrived")
  public List<@Valid NightAuditBooking> getNotArrived() {
    return notArrived;
  }

  public void setNotArrived(List<@Valid NightAuditBooking> notArrived) {
    this.notArrived = notArrived;
  }

  public NightAudit missedDepartures(List<@Valid NightAuditBooking> missedDepartures) {
    this.missedDepartures = missedDepartures;
    return this;
  }

  public NightAudit addMissedDeparturesItem(NightAuditBooking missedDeparturesItem) {
    if (this.missedDepartures == null) {
      this.missedDepartures = new ArrayList<>();
    }
    this.missedDepartures.add(missedDeparturesItem);
    return this;
  }

  /**
   * Sorted by `checkOut`, oldest first.
   * @return missedDepartures
   */
  @NotNull @Valid 
  @JsonProperty("missedDepartures")
  public List<@Valid NightAuditBooking> getMissedDepartures() {
    return missedDepartures;
  }

  public void setMissedDepartures(List<@Valid NightAuditBooking> missedDepartures) {
    this.missedDepartures = missedDepartures;
  }

  public NightAudit unpaidBalances(List<@Valid NightAuditBooking> unpaidBalances) {
    this.unpaidBalances = unpaidBalances;
    return this;
  }

  public NightAudit addUnpaidBalancesItem(NightAuditBooking unpaidBalancesItem) {
    if (this.unpaidBalances == null) {
      this.unpaidBalances = new ArrayList<>();
    }
    this.unpaidBalances.add(unpaidBalancesItem);
    return this;
  }

  /**
   * Bookings whose stay is over (checked out, or `checkOut` on or before `date` and not still checked in) or that are `CANCELLED`, and that still owe money (a no-show or a never-arrived past stay owes no room - only other charges) (`balanceDue` above zero) - whatever their `status`. Sorted by `checkOut`, oldest first. Each row carries `balanceDue`. 
   * @return unpaidBalances
   */
  @NotNull @Valid 
  @JsonProperty("unpaidBalances")
  public List<@Valid NightAuditBooking> getUnpaidBalances() {
    return unpaidBalances;
  }

  public void setUnpaidBalances(List<@Valid NightAuditBooking> unpaidBalances) {
    this.unpaidBalances = unpaidBalances;
  }

  public NightAudit unpaidOrders(List<@Valid OpenBookingOrder> unpaidOrders) {
    this.unpaidOrders = unpaidOrders;
    return this;
  }

  public NightAudit addUnpaidOrdersItem(OpenBookingOrder unpaidOrdersItem) {
    if (this.unpaidOrders == null) {
      this.unpaidOrders = new ArrayList<>();
    }
    this.unpaidOrders.add(unpaidOrdersItem);
    return this;
  }

  /**
   * Orders of a booking (room service) still open although the guest is no longer checked in: they are on no folio and can't be charged to the room any more, so somebody has to collect or cancel them. As of now, whatever the reviewed date. Oldest first. 
   * @return unpaidOrders
   */
  @Valid 
  @JsonProperty("unpaidOrders")
  public List<@Valid OpenBookingOrder> getUnpaidOrders() {
    return unpaidOrders;
  }

  public void setUnpaidOrders(List<@Valid OpenBookingOrder> unpaidOrders) {
    this.unpaidOrders = unpaidOrders;
  }

  public NightAudit snapshot(OccupancyReportRow snapshot) {
    this.snapshot = snapshot;
    return this;
  }

  /**
   * Get snapshot
   * @return snapshot
   */
  @NotNull @Valid 
  @JsonProperty("snapshot")
  public OccupancyReportRow getSnapshot() {
    return snapshot;
  }

  public void setSnapshot(OccupancyReportRow snapshot) {
    this.snapshot = snapshot;
  }

  public NightAudit blockedRooms(Integer blockedRooms) {
    this.blockedRooms = blockedRooms;
    return this;
  }

  /**
   * Active rooms blocked on this night, already taken off `snapshot.roomNightsAvailable`.
   * @return blockedRooms
   */
  
  @JsonProperty("blockedRooms")
  public Integer getBlockedRooms() {
    return blockedRooms;
  }

  public void setBlockedRooms(Integer blockedRooms) {
    this.blockedRooms = blockedRooms;
  }

  public NightAudit closure(NightAuditClosure closure) {
    this.closure = JsonNullable.of(closure);
    return this;
  }

  /**
   * This date's closure, or null if nobody has closed it yet.
   * @return closure
   */
  @NotNull @Valid 
  @JsonProperty("closure")
  public JsonNullable<NightAuditClosure> getClosure() {
    return closure;
  }

  public void setClosure(JsonNullable<NightAuditClosure> closure) {
    this.closure = closure;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    NightAudit nightAudit = (NightAudit) o;
    return Objects.equals(this.date, nightAudit.date) &&
        Objects.equals(this.missedArrivals, nightAudit.missedArrivals) &&
        Objects.equals(this.notArrived, nightAudit.notArrived) &&
        Objects.equals(this.missedDepartures, nightAudit.missedDepartures) &&
        Objects.equals(this.unpaidBalances, nightAudit.unpaidBalances) &&
        Objects.equals(this.unpaidOrders, nightAudit.unpaidOrders) &&
        Objects.equals(this.snapshot, nightAudit.snapshot) &&
        Objects.equals(this.blockedRooms, nightAudit.blockedRooms) &&
        Objects.equals(this.closure, nightAudit.closure);
  }

  @Override
  public int hashCode() {
    return Objects.hash(date, missedArrivals, notArrived, missedDepartures, unpaidBalances, unpaidOrders, snapshot, blockedRooms, closure);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class NightAudit {\n");
    sb.append("    date: ").append(toIndentedString(date)).append("\n");
    sb.append("    missedArrivals: ").append(toIndentedString(missedArrivals)).append("\n");
    sb.append("    notArrived: ").append(toIndentedString(notArrived)).append("\n");
    sb.append("    missedDepartures: ").append(toIndentedString(missedDepartures)).append("\n");
    sb.append("    unpaidBalances: ").append(toIndentedString(unpaidBalances)).append("\n");
    sb.append("    unpaidOrders: ").append(toIndentedString(unpaidOrders)).append("\n");
    sb.append("    snapshot: ").append(toIndentedString(snapshot)).append("\n");
    sb.append("    blockedRooms: ").append(toIndentedString(blockedRooms)).append("\n");
    sb.append("    closure: ").append(toIndentedString(closure)).append("\n");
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

