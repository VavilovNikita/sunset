package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.OccupancyStatus;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * The guest-facing projection of &#x60;Booking&#x60; returned by &#x60;GET /guest/bookings&#x60; - deliberately not &#x60;Booking&#x60; itself, the same \&quot;narrow, guest-facing DTO\&quot; discipline as &#x60;GuestOrderView&#x60;. Never carries &#x60;paymentNote&#x60;, &#x60;source&#x60;, &#x60;expiryReminderSent&#x60;, &#x60;guestId&#x60;/&#x60;guest&#x60;, &#x60;roomUnitId&#x60;/&#x60;roomUnit&#x60;, or occupancy timestamps - none of that is this guest&#39;s business or safe to hand back to their own phone. &#x60;occupancyStatus&#x60; is the one exception - exposed specifically so the frontend can show \&quot;order room service\&quot; only on a &#x60;CHECKED_IN&#x60; booking; this is a UI convenience only, never the actual gate (every &#x60;GuestOrder&#x60; write re-checks &#x60;Booking.occupancyStatus&#x60; itself - see that tag&#39;s own description). 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class GuestBookingView {

  private String id;

  private String roomName;

  private JsonNullable<String> roomLabel = JsonNullable.<String>undefined();

  private String checkIn;

  private String checkOut;

  private String totalPrice;

  private BookingStatus status;

  private OccupancyStatus occupancyStatus;

  private Integer adults;

  private Integer children;

  private String balanceDue;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  public GuestBookingView() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public GuestBookingView(String id, String roomName, String roomLabel, String checkIn, String checkOut, String totalPrice, BookingStatus status, OccupancyStatus occupancyStatus, Integer adults, Integer children, OffsetDateTime createdAt) {
    this.id = id;
    this.roomName = roomName;
    this.roomLabel = JsonNullable.of(roomLabel);
    this.checkIn = checkIn;
    this.checkOut = checkOut;
    this.totalPrice = totalPrice;
    this.status = status;
    this.occupancyStatus = occupancyStatus;
    this.adults = adults;
    this.children = children;
    this.createdAt = createdAt;
  }

  public GuestBookingView id(String id) {
    this.id = id;
    return this;
  }

  /**
   * Get id
   * @return id
   */
  @NotNull 
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public GuestBookingView roomName(String roomName) {
    this.roomName = roomName;
    return this;
  }

  /**
   * `Room.name` (the room *type*) at read time - denormalized, not frozen (same convention as `SpaAppointmentTreatment.currentPrice`), since a room type's name is cosmetic, not an agreed term.
   * @return roomName
   */
  @NotNull 
  @JsonProperty("roomName")
  public String getRoomName() {
    return roomName;
  }

  public void setRoomName(String roomName) {
    this.roomName = roomName;
  }

  public GuestBookingView roomLabel(String roomLabel) {
    this.roomLabel = JsonNullable.of(roomLabel);
    return this;
  }

  /**
   * The assigned physical room's own `RoomUnit.label` (e.g. `\"204\"`) at read time, same denormalized-not-frozen convention as `roomName` - distinct from it, since `roomName` is the room *type*. `null` if this booking has no room unit assigned yet. 
   * @return roomLabel
   */
  @NotNull 
  @JsonProperty("roomLabel")
  public JsonNullable<String> getRoomLabel() {
    return roomLabel;
  }

  public void setRoomLabel(JsonNullable<String> roomLabel) {
    this.roomLabel = roomLabel;
  }

  public GuestBookingView checkIn(String checkIn) {
    this.checkIn = checkIn;
    return this;
  }

  /**
   * Get checkIn
   * @return checkIn
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("checkIn")
  public String getCheckIn() {
    return checkIn;
  }

  public void setCheckIn(String checkIn) {
    this.checkIn = checkIn;
  }

  public GuestBookingView checkOut(String checkOut) {
    this.checkOut = checkOut;
    return this;
  }

  /**
   * Get checkOut
   * @return checkOut
   */
  @NotNull @Pattern(regexp = "^\\d{4}-\\d{2}-\\d{2}$") 
  @JsonProperty("checkOut")
  public String getCheckOut() {
    return checkOut;
  }

  public void setCheckOut(String checkOut) {
    this.checkOut = checkOut;
  }

  public GuestBookingView totalPrice(String totalPrice) {
    this.totalPrice = totalPrice;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string, e.g. `\"4500.00\"` - same server-computed total as `Booking.totalPrice`.
   * @return totalPrice
   */
  @NotNull 
  @JsonProperty("totalPrice")
  public String getTotalPrice() {
    return totalPrice;
  }

  public void setTotalPrice(String totalPrice) {
    this.totalPrice = totalPrice;
  }

  public GuestBookingView status(BookingStatus status) {
    this.status = status;
    return this;
  }

  /**
   * Get status
   * @return status
   */
  @NotNull @Valid 
  @JsonProperty("status")
  public BookingStatus getStatus() {
    return status;
  }

  public void setStatus(BookingStatus status) {
    this.status = status;
  }

  public GuestBookingView occupancyStatus(OccupancyStatus occupancyStatus) {
    this.occupancyStatus = occupancyStatus;
    return this;
  }

  /**
   * Get occupancyStatus
   * @return occupancyStatus
   */
  @NotNull @Valid 
  @JsonProperty("occupancyStatus")
  public OccupancyStatus getOccupancyStatus() {
    return occupancyStatus;
  }

  public void setOccupancyStatus(OccupancyStatus occupancyStatus) {
    this.occupancyStatus = occupancyStatus;
  }

  public GuestBookingView adults(Integer adults) {
    this.adults = adults;
    return this;
  }

  /**
   * Adults in the party, as on the booking.
   * @return adults
   */
  @NotNull 
  @JsonProperty("adults")
  public Integer getAdults() {
    return adults;
  }

  public void setAdults(Integer adults) {
    this.adults = adults;
  }

  public GuestBookingView children(Integer children) {
    this.children = children;
    return this;
  }

  /**
   * Children in the party, as on the booking.
   * @return children
   */
  @NotNull 
  @JsonProperty("children")
  public Integer getChildren() {
    return children;
  }

  public void setChildren(Integer children) {
    this.children = children;
  }

  public GuestBookingView balanceDue(String balanceDue) {
    this.balanceDue = balanceDue;
    return this;
  }

  /**
   * What is still to be paid, everything charged to the room included - the folio's own figure. Only while the guest is in the house (`CHECKED_IN`): absent otherwise, before arrival nothing has been charged yet beyond the price already shown. 
   * @return balanceDue
   */
  
  @JsonProperty("balanceDue")
  public String getBalanceDue() {
    return balanceDue;
  }

  public void setBalanceDue(String balanceDue) {
    this.balanceDue = balanceDue;
  }

  public GuestBookingView createdAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
    return this;
  }

  /**
   * Get createdAt
   * @return createdAt
   */
  @NotNull @Valid 
  @JsonProperty("createdAt")
  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    GuestBookingView guestBookingView = (GuestBookingView) o;
    return Objects.equals(this.id, guestBookingView.id) &&
        Objects.equals(this.roomName, guestBookingView.roomName) &&
        Objects.equals(this.roomLabel, guestBookingView.roomLabel) &&
        Objects.equals(this.checkIn, guestBookingView.checkIn) &&
        Objects.equals(this.checkOut, guestBookingView.checkOut) &&
        Objects.equals(this.totalPrice, guestBookingView.totalPrice) &&
        Objects.equals(this.status, guestBookingView.status) &&
        Objects.equals(this.occupancyStatus, guestBookingView.occupancyStatus) &&
        Objects.equals(this.adults, guestBookingView.adults) &&
        Objects.equals(this.children, guestBookingView.children) &&
        Objects.equals(this.balanceDue, guestBookingView.balanceDue) &&
        Objects.equals(this.createdAt, guestBookingView.createdAt);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, roomName, roomLabel, checkIn, checkOut, totalPrice, status, occupancyStatus, adults, children, balanceDue, createdAt);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class GuestBookingView {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    roomName: ").append(toIndentedString(roomName)).append("\n");
    sb.append("    roomLabel: ").append(toIndentedString(roomLabel)).append("\n");
    sb.append("    checkIn: ").append(toIndentedString(checkIn)).append("\n");
    sb.append("    checkOut: ").append(toIndentedString(checkOut)).append("\n");
    sb.append("    totalPrice: ").append(toIndentedString(totalPrice)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    occupancyStatus: ").append(toIndentedString(occupancyStatus)).append("\n");
    sb.append("    adults: ").append(toIndentedString(adults)).append("\n");
    sb.append("    children: ").append(toIndentedString(children)).append("\n");
    sb.append("    balanceDue: ").append(toIndentedString(balanceDue)).append("\n");
    sb.append("    createdAt: ").append(toIndentedString(createdAt)).append("\n");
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

