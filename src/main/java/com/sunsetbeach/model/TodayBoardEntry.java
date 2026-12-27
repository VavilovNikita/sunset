package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.PendingRoomMove;
import com.sunsetbeach.model.RoomStillHeld;
import com.sunsetbeach.model.TodayBoardRoomOccupant;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * One row of &#x60;GET /bookings/today&#x60;. Whether a room still needs assigning (&#x60;booking.roomUnitId&#x60;) or cleaning (&#x60;booking.roomUnit.housekeepingStatus&#x60;) is already on the embedded &#x60;Booking&#x60; - this only adds what isn&#39;t: the folio balance, which needs its own payment lookup per booking. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class TodayBoardEntry {

  private PendingRoomMove pendingRoomMove;

  private Booking booking;

  private String outstandingBalance;

  private Integer overstayNights;

  private Boolean overstayIncludesTonight;

  private Integer overdueDays;

  private TodayBoardRoomOccupant roomOccupant;

  private String dueYesterday;

  private RoomStillHeld roomStillHeld;

  public TodayBoardEntry() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public TodayBoardEntry(Booking booking, String outstandingBalance) {
    this.booking = booking;
    this.outstandingBalance = outstandingBalance;
  }

  public TodayBoardEntry pendingRoomMove(PendingRoomMove pendingRoomMove) {
    this.pendingRoomMove = pendingRoomMove;
    return this;
  }

  /**
   * Get pendingRoomMove
   * @return pendingRoomMove
   */
  @Valid 
  @JsonProperty("pendingRoomMove")
  public PendingRoomMove getPendingRoomMove() {
    return pendingRoomMove;
  }

  public void setPendingRoomMove(PendingRoomMove pendingRoomMove) {
    this.pendingRoomMove = pendingRoomMove;
  }

  public TodayBoardEntry booking(Booking booking) {
    this.booking = booking;
    return this;
  }

  /**
   * Get booking
   * @return booking
   */
  @NotNull @Valid 
  @JsonProperty("booking")
  public Booking getBooking() {
    return booking;
  }

  public void setBooking(Booking booking) {
    this.booking = booking;
  }

  public TodayBoardEntry outstandingBalance(String outstandingBalance) {
    this.outstandingBalance = outstandingBalance;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string. Same meaning as `CheckOutResult.outstandingBalance`.
   * @return outstandingBalance
   */
  @NotNull 
  @JsonProperty("outstandingBalance")
  public String getOutstandingBalance() {
    return outstandingBalance;
  }

  public void setOutstandingBalance(String outstandingBalance) {
    this.outstandingBalance = outstandingBalance;
  }

  public TodayBoardEntry overstayNights(Integer overstayNights) {
    this.overstayNights = overstayNights;
    return this;
  }

  /**
   * The nights charged to this booking as overstay (`BookingFolio.overstayNights`) - the one number to show next to the guest; `overdueDays` is the age of the missed departure and is not the same count. 
   * minimum: 0
   * @return overstayNights
   */
  @Min(0) 
  @JsonProperty("overstayNights")
  public Integer getOverstayNights() {
    return overstayNights;
  }

  public void setOverstayNights(Integer overstayNights) {
    this.overstayNights = overstayNights;
  }

  public TodayBoardEntry overstayIncludesTonight(Boolean overstayIncludesTonight) {
    this.overstayIncludesTonight = overstayIncludesTonight;
    return this;
  }

  /**
   * True when tonight's night is one of `overstayNights` (the guest is still in the house and tonight has accrued).
   * @return overstayIncludesTonight
   */
  
  @JsonProperty("overstayIncludesTonight")
  public Boolean getOverstayIncludesTonight() {
    return overstayIncludesTonight;
  }

  public void setOverstayIncludesTonight(Boolean overstayIncludesTonight) {
    this.overstayIncludesTonight = overstayIncludesTonight;
  }

  public TodayBoardEntry overdueDays(Integer overdueDays) {
    this.overdueDays = overdueDays;
    return this;
  }

  /**
   * How many days past `checkOut` a still-`CHECKED_IN` guest is (`0` when not overdue). The one rule for this lives in `OverstayRule` - an overdue guest is still in the house and still occupies their room tonight, on every screen. Same figure the night audit's missed departures show. 
   * @return overdueDays
   */
  
  @JsonProperty("overdueDays")
  public Integer getOverdueDays() {
    return overdueDays;
  }

  public void setOverdueDays(Integer overdueDays) {
    this.overdueDays = overdueDays;
  }

  public TodayBoardEntry roomOccupant(TodayBoardRoomOccupant roomOccupant) {
    this.roomOccupant = roomOccupant;
    return this;
  }

  /**
   * Get roomOccupant
   * @return roomOccupant
   */
  @Valid 
  @JsonProperty("roomOccupant")
  public TodayBoardRoomOccupant getRoomOccupant() {
    return roomOccupant;
  }

  public void setRoomOccupant(TodayBoardRoomOccupant roomOccupant) {
    this.roomOccupant = roomOccupant;
  }

  public TodayBoardEntry dueYesterday(String dueYesterday) {
    this.dueYesterday = dueYesterday;
    return this;
  }

  /**
   * `arrivingToday` only: the line to show for a guest who was due yesterday and has not arrived, listed until 06:00 because they may still come during the night (\"Was due yesterday (26 Dec 2026)\"). Absent for a guest due today. 
   * @return dueYesterday
   */
  
  @JsonProperty("dueYesterday")
  public String getDueYesterday() {
    return dueYesterday;
  }

  public void setDueYesterday(String dueYesterday) {
    this.dueYesterday = dueYesterday;
  }

  public TodayBoardEntry roomStillHeld(RoomStillHeld roomStillHeld) {
    this.roomStillHeld = roomStillHeld;
    return this;
  }

  /**
   * Get roomStillHeld
   * @return roomStillHeld
   */
  @Valid 
  @JsonProperty("roomStillHeld")
  public RoomStillHeld getRoomStillHeld() {
    return roomStillHeld;
  }

  public void setRoomStillHeld(RoomStillHeld roomStillHeld) {
    this.roomStillHeld = roomStillHeld;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    TodayBoardEntry todayBoardEntry = (TodayBoardEntry) o;
    return Objects.equals(this.pendingRoomMove, todayBoardEntry.pendingRoomMove) &&
        Objects.equals(this.booking, todayBoardEntry.booking) &&
        Objects.equals(this.outstandingBalance, todayBoardEntry.outstandingBalance) &&
        Objects.equals(this.overstayNights, todayBoardEntry.overstayNights) &&
        Objects.equals(this.overstayIncludesTonight, todayBoardEntry.overstayIncludesTonight) &&
        Objects.equals(this.overdueDays, todayBoardEntry.overdueDays) &&
        Objects.equals(this.roomOccupant, todayBoardEntry.roomOccupant) &&
        Objects.equals(this.dueYesterday, todayBoardEntry.dueYesterday) &&
        Objects.equals(this.roomStillHeld, todayBoardEntry.roomStillHeld);
  }

  @Override
  public int hashCode() {
    return Objects.hash(pendingRoomMove, booking, outstandingBalance, overstayNights, overstayIncludesTonight, overdueDays, roomOccupant, dueYesterday, roomStillHeld);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class TodayBoardEntry {\n");
    sb.append("    pendingRoomMove: ").append(toIndentedString(pendingRoomMove)).append("\n");
    sb.append("    booking: ").append(toIndentedString(booking)).append("\n");
    sb.append("    outstandingBalance: ").append(toIndentedString(outstandingBalance)).append("\n");
    sb.append("    overstayNights: ").append(toIndentedString(overstayNights)).append("\n");
    sb.append("    overstayIncludesTonight: ").append(toIndentedString(overstayIncludesTonight)).append("\n");
    sb.append("    overdueDays: ").append(toIndentedString(overdueDays)).append("\n");
    sb.append("    roomOccupant: ").append(toIndentedString(roomOccupant)).append("\n");
    sb.append("    dueYesterday: ").append(toIndentedString(dueYesterday)).append("\n");
    sb.append("    roomStillHeld: ").append(toIndentedString(roomStillHeld)).append("\n");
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

