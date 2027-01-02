package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BookingSegment;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BreakfastRate;
import com.sunsetbeach.model.CheckInRoomNeeded;
import com.sunsetbeach.model.Guest;
import com.sunsetbeach.model.HeldNights;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.OccupancyUndo;
import com.sunsetbeach.model.PendingRoomMove;
import com.sunsetbeach.model.Room;
import com.sunsetbeach.model.RoomStillHeld;
import com.sunsetbeach.model.RoomUnit;
import com.sunsetbeach.model.SettlementStatus;
import com.sunsetbeach.model.StayStatus;
import com.sunsetbeach.model.TodayBoardRoomOccupant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.format.annotation.DateTimeFormat;
import java.util.NoSuchElementException;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Raw Prisma &#x60;Booking&#x60; row with &#x60;room&#x60; included. &#x60;totalPrice&#x60; serializes as a **string** (Prisma &#x60;Decimal&#x60;). &#x60;createdAt&#x60;/&#x60;updatedAt&#x60; are ISO-8601 datetime strings (real timestamps, not calendar days). &#x60;checkIn&#x60;/&#x60;checkOut&#x60; are plain &#x60;YYYY-MM-DD&#x60; dates, the same convention as &#x60;BookingSegment&#x60;/&#x60;CalendarBooking&#x60;/every other schema below that names a stay date - they used to serialize as a datetime with a legacy &#x60;T00:00:00.000Z&#x60; time component (a Prisma &#x60;Date&#x60;-object artifact), which caused three separate incidents (a dashboard revenue bug, and two near-misses while building the booking calendar) before the format was unified here. &#x60;roomUnitId&#x60;/&#x60;roomUnit&#x60; are null until a physical room is assigned via &#x60;PUT /bookings/{id}/room-unit&#x60;, or after a relocation that didn&#39;t name a specific unit for the new leg.  &#x60;guestName&#x60;/&#x60;guestEmail&#x60;/&#x60;guestPhone&#x60; are a frozen snapshot of what was given when the booking was made (same \&quot;agreed terms are frozen\&quot; convention as &#x60;BookingSegmentNightlyRate&#x60;, &#x60;OrderItem.unitPrice&#x60;, &#x60;Order.openedByEmail&#x60;) - they never change when &#x60;guest&#x60;/&#x60;guestId&#x60; is set or changed, and a booking that has never been linked to a &#x60;Guest&#x60; reads and behaves identically to one that has (see &#x60;PUT /bookings/{id}/guest&#x60; and the &#x60;Guest&#x60; schema for why the two are deliberately independent). &#x60;guestId&#x60;/&#x60;guest&#x60; are null until reception links one - most bookings, most of the time, especially a booking still fresh off the public site (that flow never touches this link at all).  &#x60;roomId&#x60;/&#x60;room&#x60;/&#x60;roomUnitId&#x60;/&#x60;roomUnit&#x60;/&#x60;checkIn&#x60;/&#x60;checkOut&#x60;/&#x60;totalPrice&#x60; are all derived from &#x60;segments&#x60; (the *last* segment&#39;s room, for roomId/roomUnitId/room/roomUnit; the first segment&#39;s checkIn and the last segment&#39;s checkOut; the sum of every segment&#39;s totalPrice) - they exist so every reader that only cares about \&quot;what room is this guest in right now\&quot; doesn&#39;t need to know segments exist at all. &#x60;roomId&#x60;/&#x60;room&#x60; are **not** \&quot;what was originally booked\&quot; - &#x60;POST /bookings/{id}/relocate&#x60; can move a booking to a different room *type* mid-stay (an upgrade, downgrade, or a move off a broken room, all ordinary front-desk operations), and once that happens these fields track the guest&#39;s current/most recent room, not their first one. Anything that needs the room at a specific point in the stay - a report broken out by leg, an original-type audit trail - must read &#x60;segments&#x60; directly; nothing else on this object preserves that history. A booking that has never been relocated has exactly one segment and these values equal that segment&#39;s own fields exactly - segments are not a special case that only shows up for split bookings. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class Booking {

  private String id;

  private String roomId;

  private Room room;

  private JsonNullable<String> roomUnitId = JsonNullable.<String>undefined();

  private RoomUnit roomUnit;

  private String guestName;

  private String guestEmail;

  private String guestPhone;

  private JsonNullable<String> guestId = JsonNullable.<String>undefined();

  private Guest guest;

  private String checkIn;

  private String checkOut;

  private String totalPrice;

  private String earlyDepartureFee;

  private String balanceDue;

  private Boolean owes;

  private BookingStatus status;

  private BookingChannel channel;

  private BookingPurpose purpose;

  private Integer adults;

  private Integer children;

  private JsonNullable<String> paymentNote = JsonNullable.<String>undefined();

  private JsonNullable<String> notes = JsonNullable.<String>undefined();

  private OccupancyStatus occupancyStatus;

  private StayStatus stayStatus;

  private SettlementStatus settlement;

  private String creditBalance;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private JsonNullable<OffsetDateTime> checkedInAt = JsonNullable.<OffsetDateTime>undefined();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private JsonNullable<OffsetDateTime> checkedOutAt = JsonNullable.<OffsetDateTime>undefined();

  private JsonNullable<Integer> breakfastGuests = JsonNullable.<Integer>undefined();

  private JsonNullable<BreakfastRate> breakfastRate = JsonNullable.<BreakfastRate>undefined();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private JsonNullable<OffsetDateTime> bookedAt = JsonNullable.<OffsetDateTime>undefined();

  private JsonNullable<String> externalReference = JsonNullable.<String>undefined();

  private JsonNullable<String> externalChannel = JsonNullable.<String>undefined();

  private JsonNullable<String> cancellationReason = JsonNullable.<String>undefined();

  @Valid
  private List<@Valid BookingSegment> segments = new ArrayList<>();

  private String currentSegmentId;

  private CheckInRoomNeeded checkInRoomNeeded;

  private String roomSegmentId;

  private PendingRoomMove pendingRoomMove;

  private RoomStillHeld roomStillHeld;

  private HeldNights heldNights;

  private OccupancyUndo occupancyUndo;

  private String checkInClosedReason;

  private String spaUnavailableReason;

  private TodayBoardRoomOccupant roomOccupant;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime updatedAt;

  private String warning;

  private String roomMoveNote;

  public Booking() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public Booking(String id, String roomId, Room room, String roomUnitId, RoomUnit roomUnit, String guestName, String guestEmail, String guestPhone, String guestId, Guest guest, String checkIn, String checkOut, String totalPrice, BookingStatus status, BookingChannel channel, BookingPurpose purpose, Integer adults, Integer children, String paymentNote, OccupancyStatus occupancyStatus, OffsetDateTime checkedInAt, OffsetDateTime checkedOutAt, String externalReference, String externalChannel, String cancellationReason, List<@Valid BookingSegment> segments, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
    this.id = id;
    this.roomId = roomId;
    this.room = room;
    this.roomUnitId = JsonNullable.of(roomUnitId);
    this.roomUnit = roomUnit;
    this.guestName = guestName;
    this.guestEmail = guestEmail;
    this.guestPhone = guestPhone;
    this.guestId = JsonNullable.of(guestId);
    this.guest = guest;
    this.checkIn = checkIn;
    this.checkOut = checkOut;
    this.totalPrice = totalPrice;
    this.status = status;
    this.channel = channel;
    this.purpose = purpose;
    this.adults = adults;
    this.children = children;
    this.paymentNote = JsonNullable.of(paymentNote);
    this.occupancyStatus = occupancyStatus;
    this.checkedInAt = JsonNullable.of(checkedInAt);
    this.checkedOutAt = JsonNullable.of(checkedOutAt);
    this.externalReference = JsonNullable.of(externalReference);
    this.externalChannel = JsonNullable.of(externalChannel);
    this.cancellationReason = JsonNullable.of(cancellationReason);
    this.segments = segments;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public Booking id(String id) {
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

  public Booking roomId(String roomId) {
    this.roomId = roomId;
    return this;
  }

  /**
   * Get roomId
   * @return roomId
   */
  @NotNull 
  @JsonProperty("roomId")
  public String getRoomId() {
    return roomId;
  }

  public void setRoomId(String roomId) {
    this.roomId = roomId;
  }

  public Booking room(Room room) {
    this.room = room;
    return this;
  }

  /**
   * Get room
   * @return room
   */
  @NotNull @Valid 
  @JsonProperty("room")
  public Room getRoom() {
    return room;
  }

  public void setRoom(Room room) {
    this.room = room;
  }

  public Booking roomUnitId(String roomUnitId) {
    this.roomUnitId = JsonNullable.of(roomUnitId);
    return this;
  }

  /**
   * Get roomUnitId
   * @return roomUnitId
   */
  @NotNull 
  @JsonProperty("roomUnitId")
  public JsonNullable<String> getRoomUnitId() {
    return roomUnitId;
  }

  public void setRoomUnitId(JsonNullable<String> roomUnitId) {
    this.roomUnitId = roomUnitId;
  }

  public Booking roomUnit(RoomUnit roomUnit) {
    this.roomUnit = roomUnit;
    return this;
  }

  /**
   * Get roomUnit
   * @return roomUnit
   */
  @NotNull @Valid 
  @JsonProperty("roomUnit")
  public RoomUnit getRoomUnit() {
    return roomUnit;
  }

  public void setRoomUnit(RoomUnit roomUnit) {
    this.roomUnit = roomUnit;
  }

  public Booking guestName(String guestName) {
    this.guestName = guestName;
    return this;
  }

  /**
   * Get guestName
   * @return guestName
   */
  @NotNull 
  @JsonProperty("guestName")
  public String getGuestName() {
    return guestName;
  }

  public void setGuestName(String guestName) {
    this.guestName = guestName;
  }

  public Booking guestEmail(String guestEmail) {
    this.guestEmail = guestEmail;
    return this;
  }

  /**
   * Get guestEmail
   * @return guestEmail
   */
  @NotNull 
  @JsonProperty("guestEmail")
  public String getGuestEmail() {
    return guestEmail;
  }

  public void setGuestEmail(String guestEmail) {
    this.guestEmail = guestEmail;
  }

  public Booking guestPhone(String guestPhone) {
    this.guestPhone = guestPhone;
    return this;
  }

  /**
   * Get guestPhone
   * @return guestPhone
   */
  @NotNull 
  @JsonProperty("guestPhone")
  public String getGuestPhone() {
    return guestPhone;
  }

  public void setGuestPhone(String guestPhone) {
    this.guestPhone = guestPhone;
  }

  public Booking guestId(String guestId) {
    this.guestId = JsonNullable.of(guestId);
    return this;
  }

  /**
   * Set automatically at creation when `guestEmail` matches exactly one `Guest` card (trimmed, case-insensitive) - or, when it matches none, to a card created from this booking's own guest fields. Left null when the email is missing or matches several cards. Correctable afterwards with `PUT /bookings/{id}/guest`. 
   * @return guestId
   */
  @NotNull 
  @JsonProperty("guestId")
  public JsonNullable<String> getGuestId() {
    return guestId;
  }

  public void setGuestId(JsonNullable<String> guestId) {
    this.guestId = guestId;
  }

  public Booking guest(Guest guest) {
    this.guest = guest;
    return this;
  }

  /**
   * Get guest
   * @return guest
   */
  @NotNull @Valid 
  @JsonProperty("guest")
  public Guest getGuest() {
    return guest;
  }

  public void setGuest(Guest guest) {
    this.guest = guest;
  }

  public Booking checkIn(String checkIn) {
    this.checkIn = checkIn;
    return this;
  }

  /**
   * Plain date, same format as `BookingSegment.checkIn`/`CalendarBooking.checkIn` - see this schema's own description.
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

  public Booking checkOut(String checkOut) {
    this.checkOut = checkOut;
    return this;
  }

  /**
   * Plain date, same format as `BookingSegment.checkOut`/`CalendarBooking.checkOut` - see this schema's own description.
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

  public Booking totalPrice(String totalPrice) {
    this.totalPrice = totalPrice;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string, e.g. `\"4500.00\"`. Server-computed from this system's rates, never taken from a staff or public request. The one exception is a booking imported from SiteMinder (`externalReference` set), whose price is the total the guest agreed on the OTA - see `POST /integrations/siteminder/reservations`. The nights actually stayed only - see `earlyDepartureFee`. 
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

  public Booking earlyDepartureFee(String earlyDepartureFee) {
    this.earlyDepartureFee = earlyDepartureFee;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string, `\"0.00\"` unless an early checkout released nights and staff chose to charge them anyway (`CheckOutInput.chargeUnusedNights`). Owed on top of `totalPrice` - see `BookingFolio`. 
   * @return earlyDepartureFee
   */
  
  @JsonProperty("earlyDepartureFee")
  public String getEarlyDepartureFee() {
    return earlyDepartureFee;
  }

  public void setEarlyDepartureFee(String earlyDepartureFee) {
    this.earlyDepartureFee = earlyDepartureFee;
  }

  public Booking balanceDue(String balanceDue) {
    this.balanceDue = balanceDue;
    return this;
  }

  /**
   * What the guest still owes on this booking right now - `BookingFolio.balanceDue`, computed by the server in one place (`BookingFolioCalculator`) and sent on every booking, whatever its `status` or `occupancyStatus`: a checked-out booking, a `NEW` one whose dates have passed and a `CANCELLED` one with POS charges can all owe money. Decimal(10,2) rendered as a string, never below `\"0.00\"`. A client shows its \"Owes\" badge from `owes` and never works the balance out itself. A guest marked `NO_SHOW` owes nothing for the room - only other charges on the booking count. 
   * @return balanceDue
   */
  
  @JsonProperty("balanceDue")
  public String getBalanceDue() {
    return balanceDue;
  }

  public void setBalanceDue(String balanceDue) {
    this.balanceDue = balanceDue;
  }

  public Booking owes(Boolean owes) {
    this.owes = owes;
    return this;
  }

  /**
   * Whether `balanceDue` is a debt that has already fallen due - the one flag a client shows its \"Owes\" badge from. `true` only when `balanceDue` is above zero **and** the guest is in the house or gone (`occupancyStatus` `CHECKED_IN`, including a stay past its `checkOut`, or `CHECKED_OUT`), the booking is `CANCELLED` (what remains is charges), or the stay's dates are over. `false` for a booking that has not arrived yet, however unpaid - that money is still to be collected, not owed. 
   * @return owes
   */
  
  @JsonProperty("owes")
  public Boolean getOwes() {
    return owes;
  }

  public void setOwes(Boolean owes) {
    this.owes = owes;
  }

  public Booking status(BookingStatus status) {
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

  public Booking channel(BookingChannel channel) {
    this.channel = channel;
    return this;
  }

  /**
   * Get channel
   * @return channel
   */
  @NotNull @Valid 
  @JsonProperty("channel")
  public BookingChannel getChannel() {
    return channel;
  }

  public void setChannel(BookingChannel channel) {
    this.channel = channel;
  }

  public Booking purpose(BookingPurpose purpose) {
    this.purpose = purpose;
    return this;
  }

  /**
   * Get purpose
   * @return purpose
   */
  @NotNull @Valid 
  @JsonProperty("purpose")
  public BookingPurpose getPurpose() {
    return purpose;
  }

  public void setPurpose(BookingPurpose purpose) {
    this.purpose = purpose;
  }

  public Booking adults(Integer adults) {
    this.adults = adults;
    return this;
  }

  /**
   * Adults in the party, at least 1. Bookings made before this field existed read 1 - an assumed default, not a recorded count. 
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

  public Booking children(Integer children) {
    this.children = children;
    return this;
  }

  /**
   * Children in the party. Bookings made before this field existed read 0.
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

  public Booking paymentNote(String paymentNote) {
    this.paymentNote = JsonNullable.of(paymentNote);
    return this;
  }

  /**
   * Get paymentNote
   * @return paymentNote
   */
  @NotNull 
  @JsonProperty("paymentNote")
  public JsonNullable<String> getPaymentNote() {
    return paymentNote;
  }

  public void setPaymentNote(JsonNullable<String> paymentNote) {
    this.paymentNote = paymentNote;
  }

  public Booking notes(String notes) {
    this.notes = JsonNullable.of(notes);
    return this;
  }

  /**
   * Staff notes for this stay (airport pickup, allergies, special requests), up to 1000 characters; null when there are none. About the stay, unlike `paymentNote` (about the payment) and `Guest.notes` (about the person). Staff-only: never in a guest-facing response. The SiteMinder import neither sets nor clears it. 
   * @return notes
   */
  
  @JsonProperty("notes")
  public JsonNullable<String> getNotes() {
    return notes;
  }

  public void setNotes(JsonNullable<String> notes) {
    this.notes = notes;
  }

  public Booking occupancyStatus(OccupancyStatus occupancyStatus) {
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

  public Booking stayStatus(StayStatus stayStatus) {
    this.stayStatus = stayStatus;
    return this;
  }

  /**
   * Get stayStatus
   * @return stayStatus
   */
  @Valid 
  @JsonProperty("stayStatus")
  public StayStatus getStayStatus() {
    return stayStatus;
  }

  public void setStayStatus(StayStatus stayStatus) {
    this.stayStatus = stayStatus;
  }

  public Booking settlement(SettlementStatus settlement) {
    this.settlement = settlement;
    return this;
  }

  /**
   * Get settlement
   * @return settlement
   */
  @Valid 
  @JsonProperty("settlement")
  public SettlementStatus getSettlement() {
    return settlement;
  }

  public void setSettlement(SettlementStatus settlement) {
    this.settlement = settlement;
  }

  public Booking creditBalance(String creditBalance) {
    this.creditBalance = creditBalance;
    return this;
  }

  /**
   * Decimal(10,2) string, `BookingFolio.creditBalance` - what was collected beyond what was charged (`settlement` `CREDIT`); \"0.00\" otherwise.
   * @return creditBalance
   */
  
  @JsonProperty("creditBalance")
  public String getCreditBalance() {
    return creditBalance;
  }

  public void setCreditBalance(String creditBalance) {
    this.creditBalance = creditBalance;
  }

  public Booking checkedInAt(OffsetDateTime checkedInAt) {
    this.checkedInAt = JsonNullable.of(checkedInAt);
    return this;
  }

  /**
   * Get checkedInAt
   * @return checkedInAt
   */
  @NotNull @Valid 
  @JsonProperty("checkedInAt")
  public JsonNullable<OffsetDateTime> getCheckedInAt() {
    return checkedInAt;
  }

  public void setCheckedInAt(JsonNullable<OffsetDateTime> checkedInAt) {
    this.checkedInAt = checkedInAt;
  }

  public Booking checkedOutAt(OffsetDateTime checkedOutAt) {
    this.checkedOutAt = JsonNullable.of(checkedOutAt);
    return this;
  }

  /**
   * Get checkedOutAt
   * @return checkedOutAt
   */
  @NotNull @Valid 
  @JsonProperty("checkedOutAt")
  public JsonNullable<OffsetDateTime> getCheckedOutAt() {
    return checkedOutAt;
  }

  public void setCheckedOutAt(JsonNullable<OffsetDateTime> checkedOutAt) {
    this.checkedOutAt = checkedOutAt;
  }

  public Booking breakfastGuests(Integer breakfastGuests) {
    this.breakfastGuests = JsonNullable.of(breakfastGuests);
    return this;
  }

  /**
   * Breakfast guests per night, when staff recorded it; null otherwise (no breakfast is deducted in the booking tracker).
   * @return breakfastGuests
   */
  
  @JsonProperty("breakfastGuests")
  public JsonNullable<Integer> getBreakfastGuests() {
    return breakfastGuests;
  }

  public void setBreakfastGuests(JsonNullable<Integer> breakfastGuests) {
    this.breakfastGuests = breakfastGuests;
  }

  public Booking breakfastRate(BreakfastRate breakfastRate) {
    this.breakfastRate = JsonNullable.of(breakfastRate);
    return this;
  }

  /**
   * Baht per guest per night; null when no breakfast is recorded.
   * @return breakfastRate
   */
  @Valid 
  @JsonProperty("breakfastRate")
  public JsonNullable<BreakfastRate> getBreakfastRate() {
    return breakfastRate;
  }

  public void setBreakfastRate(JsonNullable<BreakfastRate> breakfastRate) {
    this.breakfastRate = breakfastRate;
  }

  public Booking bookedAt(OffsetDateTime bookedAt) {
    this.bookedAt = JsonNullable.of(bookedAt);
    return this;
  }

  /**
   * SiteMinder's \"booked on\" time for an imported booking that has it; null otherwise (the booking tracker then uses `createdAt`).
   * @return bookedAt
   */
  @Valid 
  @JsonProperty("bookedAt")
  public JsonNullable<OffsetDateTime> getBookedAt() {
    return bookedAt;
  }

  public void setBookedAt(JsonNullable<OffsetDateTime> bookedAt) {
    this.bookedAt = bookedAt;
  }

  public Booking externalReference(String externalReference) {
    this.externalReference = JsonNullable.of(externalReference);
    return this;
  }

  /**
   * SiteMinder's booking reference for a booking imported from SiteMinder; null for every other booking.
   * @return externalReference
   */
  @NotNull 
  @JsonProperty("externalReference")
  public JsonNullable<String> getExternalReference() {
    return externalReference;
  }

  public void setExternalReference(JsonNullable<String> externalReference) {
    this.externalReference = externalReference;
  }

  public Booking externalChannel(String externalChannel) {
    this.externalChannel = JsonNullable.of(externalChannel);
    return this;
  }

  /**
   * For a SiteMinder import, the channel name exactly as SiteMinder showed it - what `channel` was mapped from, and the only record of which OTA an `OTHER` booking came through. Null for every other booking. 
   * @return externalChannel
   */
  @NotNull 
  @JsonProperty("externalChannel")
  public JsonNullable<String> getExternalChannel() {
    return externalChannel;
  }

  public void setExternalChannel(JsonNullable<String> externalChannel) {
    this.externalChannel = externalChannel;
  }

  public Booking cancellationReason(String cancellationReason) {
    this.cancellationReason = JsonNullable.of(cancellationReason);
    return this;
  }

  /**
   * The reason staff gave when this booking was cancelled (`BookingStatusInput.cancellationReason`). Set only while `status` is `CANCELLED` (a cancelled booking is never moved out of it). Null for a cancellation without a reason (the SiteMinder import, the unconfirmed-booking expiry sweep) and for cancellations made before this field existed - their reason, if any, is only in the audit log. 
   * @return cancellationReason
   */
  @NotNull 
  @JsonProperty("cancellationReason")
  public JsonNullable<String> getCancellationReason() {
    return cancellationReason;
  }

  public void setCancellationReason(JsonNullable<String> cancellationReason) {
    this.cancellationReason = cancellationReason;
  }

  public Booking segments(List<@Valid BookingSegment> segments) {
    this.segments = segments;
    return this;
  }

  public Booking addSegmentsItem(BookingSegment segmentsItem) {
    if (this.segments == null) {
      this.segments = new ArrayList<>();
    }
    this.segments.add(segmentsItem);
    return this;
  }

  /**
   * The booking's stay broken into room legs, ordered by `checkIn` ascending. See `BookingSegment`'s description.
   * @return segments
   */
  @NotNull @Valid @Size(min = 1) 
  @JsonProperty("segments")
  public List<@Valid BookingSegment> getSegments() {
    return segments;
  }

  public void setSegments(List<@Valid BookingSegment> segments) {
    this.segments = segments;
  }

  public Booking currentSegmentId(String currentSegmentId) {
    this.currentSegmentId = currentSegmentId;
    return this;
  }

  /**
   * The `segments` entry the stay is in today (hotel date): the one holding tonight; before the first night the first; from the departure day on the last. For a guest in the house its room is where they are now - `roomUnit` is the *last* segment's room, which a move planned for a later night has not reached yet. 
   * @return currentSegmentId
   */
  
  @JsonProperty("currentSegmentId")
  public String getCurrentSegmentId() {
    return currentSegmentId;
  }

  public void setCurrentSegmentId(String currentSegmentId) {
    this.currentSegmentId = currentSegmentId;
  }

  public Booking checkInRoomNeeded(CheckInRoomNeeded checkInRoomNeeded) {
    this.checkInRoomNeeded = checkInRoomNeeded;
    return this;
  }

  /**
   * Get checkInRoomNeeded
   * @return checkInRoomNeeded
   */
  @Valid 
  @JsonProperty("checkInRoomNeeded")
  public CheckInRoomNeeded getCheckInRoomNeeded() {
    return checkInRoomNeeded;
  }

  public void setCheckInRoomNeeded(CheckInRoomNeeded checkInRoomNeeded) {
    this.checkInRoomNeeded = checkInRoomNeeded;
  }

  public Booking roomSegmentId(String roomSegmentId) {
    this.roomSegmentId = roomSegmentId;
    return this;
  }

  /**
   * The `segments` entry whose room the stay is in today: `currentSegmentId`, except for a checked-in guest whose part of the stay holding today has begun with no room picked - then the earlier part whose room they are still in. Show this one's room as where the guest is. 
   * @return roomSegmentId
   */
  
  @JsonProperty("roomSegmentId")
  public String getRoomSegmentId() {
    return roomSegmentId;
  }

  public void setRoomSegmentId(String roomSegmentId) {
    this.roomSegmentId = roomSegmentId;
  }

  public Booking pendingRoomMove(PendingRoomMove pendingRoomMove) {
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

  public Booking roomStillHeld(RoomStillHeld roomStillHeld) {
    this.roomStillHeld = roomStillHeld;
    return this;
  }

  /**
   * Only on `GET /bookings/{id}`, for a guest in the house; absent otherwise and in lists.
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

  public Booking heldNights(HeldNights heldNights) {
    this.heldNights = heldNights;
    return this;
  }

  /**
   * Only on `GET /bookings/{id}`, for a checked-out booking that still holds nights from today on. Absent otherwise.
   * @return heldNights
   */
  @Valid 
  @JsonProperty("heldNights")
  public HeldNights getHeldNights() {
    return heldNights;
  }

  public void setHeldNights(HeldNights heldNights) {
    this.heldNights = heldNights;
  }

  public Booking occupancyUndo(OccupancyUndo occupancyUndo) {
    this.occupancyUndo = occupancyUndo;
    return this;
  }

  /**
   * Get occupancyUndo
   * @return occupancyUndo
   */
  @Valid 
  @JsonProperty("occupancyUndo")
  public OccupancyUndo getOccupancyUndo() {
    return occupancyUndo;
  }

  public void setOccupancyUndo(OccupancyUndo occupancyUndo) {
    this.occupancyUndo = occupancyUndo;
  }

  public Booking checkInClosedReason(String checkInClosedReason) {
    this.checkInClosedReason = checkInClosedReason;
    return this;
  }

  /**
   * Present when this booking can no longer be checked in because its stay is over: the guest never arrived (`EXPECTED` or `NO_SHOW`, not cancelled) and the hotel date is past `checkOut`. The text is `POST /bookings/{id}/check-in`'s 409, ready to show in place of the button; changing the dates clears it. Absent otherwise. 
   * @return checkInClosedReason
   */
  
  @JsonProperty("checkInClosedReason")
  public String getCheckInClosedReason() {
    return checkInClosedReason;
  }

  public void setCheckInClosedReason(String checkInClosedReason) {
    this.checkInClosedReason = checkInClosedReason;
  }

  public Booking spaUnavailableReason(String spaUnavailableReason) {
    this.spaUnavailableReason = spaUnavailableReason;
    return this;
  }

  /**
   * Only on `GET /bookings?spaDate=...`, for a booking that is still servable but whose stay does not include that day (a guest who stayed on past check-out, or a date before arrival): a short sentence in words, e.g. \"Stay ends 11 Dec - extend the stay first\". The spa refuses such a booking until the stay is changed. Absent when the booking can be booked for that day, and everywhere else. 
   * @return spaUnavailableReason
   */
  
  @JsonProperty("spaUnavailableReason")
  public String getSpaUnavailableReason() {
    return spaUnavailableReason;
  }

  public void setSpaUnavailableReason(String spaUnavailableReason) {
    this.spaUnavailableReason = spaUnavailableReason;
  }

  public Booking roomOccupant(TodayBoardRoomOccupant roomOccupant) {
    this.roomOccupant = roomOccupant;
    return this;
  }

  /**
   * Only on `GET /bookings/{id}`, for a booking that can be checked in today (not cancelled, not checked in yet, a room assigned, `checkIn` not in the future) whose room still has another guest checked into it. Absent otherwise, and absent from every list. 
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

  public Booking createdAt(OffsetDateTime createdAt) {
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

  public Booking updatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
    return this;
  }

  /**
   * Get updatedAt
   * @return updatedAt
   */
  @NotNull @Valid 
  @JsonProperty("updatedAt")
  public OffsetDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  public Booking warning(String warning) {
    this.warning = warning;
    return this;
  }

  /**
   * Present only on the response to `POST /bookings/staff`, `PATCH /bookings/{id}/status` and `GET /bookings/{id}`, when front desk should look twice: on create, a party larger than the room type sleeps (adults + children over `Room.capacity`; an extra bed is a real thing staff do, so it warns, where the public `POST /bookings` refuses); on a cancelled booking, a `BOOKED` spa appointment whose order is already paid, which the cancellation left untouched (refund it and cancel the appointment by hand). Never stored: the cancelled-booking warning is read fresh on each `GET /bookings/{id}`, so it goes away on its own once the paid appointment is dealt with, and it is absent from lists. 
   * @return warning
   */
  
  @JsonProperty("warning")
  public String getWarning() {
    return warning;
  }

  public void setWarning(String warning) {
    this.warning = warning;
  }

  public Booking roomMoveNote(String roomMoveNote) {
    this.roomMoveNote = roomMoveNote;
    return this;
  }

  /**
   * Only on the response to a room change that was made from today - `PUT /bookings/{id}/room-unit`, `PUT /bookings/{id}/segments/{segmentId}/room-unit`, `PATCH /bookings/{id}/schedule`, `POST /bookings/{id}/schedule/rearrange` and the swap: \"Moved from today; earlier nights stay in Room 5\". Ready to show as it is. Never stored. 
   * @return roomMoveNote
   */
  
  @JsonProperty("roomMoveNote")
  public String getRoomMoveNote() {
    return roomMoveNote;
  }

  public void setRoomMoveNote(String roomMoveNote) {
    this.roomMoveNote = roomMoveNote;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    Booking booking = (Booking) o;
    return Objects.equals(this.id, booking.id) &&
        Objects.equals(this.roomId, booking.roomId) &&
        Objects.equals(this.room, booking.room) &&
        Objects.equals(this.roomUnitId, booking.roomUnitId) &&
        Objects.equals(this.roomUnit, booking.roomUnit) &&
        Objects.equals(this.guestName, booking.guestName) &&
        Objects.equals(this.guestEmail, booking.guestEmail) &&
        Objects.equals(this.guestPhone, booking.guestPhone) &&
        Objects.equals(this.guestId, booking.guestId) &&
        Objects.equals(this.guest, booking.guest) &&
        Objects.equals(this.checkIn, booking.checkIn) &&
        Objects.equals(this.checkOut, booking.checkOut) &&
        Objects.equals(this.totalPrice, booking.totalPrice) &&
        Objects.equals(this.earlyDepartureFee, booking.earlyDepartureFee) &&
        Objects.equals(this.balanceDue, booking.balanceDue) &&
        Objects.equals(this.owes, booking.owes) &&
        Objects.equals(this.status, booking.status) &&
        Objects.equals(this.channel, booking.channel) &&
        Objects.equals(this.purpose, booking.purpose) &&
        Objects.equals(this.adults, booking.adults) &&
        Objects.equals(this.children, booking.children) &&
        Objects.equals(this.paymentNote, booking.paymentNote) &&
        equalsNullable(this.notes, booking.notes) &&
        Objects.equals(this.occupancyStatus, booking.occupancyStatus) &&
        Objects.equals(this.stayStatus, booking.stayStatus) &&
        Objects.equals(this.settlement, booking.settlement) &&
        Objects.equals(this.creditBalance, booking.creditBalance) &&
        Objects.equals(this.checkedInAt, booking.checkedInAt) &&
        Objects.equals(this.checkedOutAt, booking.checkedOutAt) &&
        equalsNullable(this.breakfastGuests, booking.breakfastGuests) &&
        equalsNullable(this.breakfastRate, booking.breakfastRate) &&
        equalsNullable(this.bookedAt, booking.bookedAt) &&
        Objects.equals(this.externalReference, booking.externalReference) &&
        Objects.equals(this.externalChannel, booking.externalChannel) &&
        Objects.equals(this.cancellationReason, booking.cancellationReason) &&
        Objects.equals(this.segments, booking.segments) &&
        Objects.equals(this.currentSegmentId, booking.currentSegmentId) &&
        Objects.equals(this.checkInRoomNeeded, booking.checkInRoomNeeded) &&
        Objects.equals(this.roomSegmentId, booking.roomSegmentId) &&
        Objects.equals(this.pendingRoomMove, booking.pendingRoomMove) &&
        Objects.equals(this.roomStillHeld, booking.roomStillHeld) &&
        Objects.equals(this.heldNights, booking.heldNights) &&
        Objects.equals(this.occupancyUndo, booking.occupancyUndo) &&
        Objects.equals(this.checkInClosedReason, booking.checkInClosedReason) &&
        Objects.equals(this.spaUnavailableReason, booking.spaUnavailableReason) &&
        Objects.equals(this.roomOccupant, booking.roomOccupant) &&
        Objects.equals(this.createdAt, booking.createdAt) &&
        Objects.equals(this.updatedAt, booking.updatedAt) &&
        Objects.equals(this.warning, booking.warning) &&
        Objects.equals(this.roomMoveNote, booking.roomMoveNote);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, roomId, room, roomUnitId, roomUnit, guestName, guestEmail, guestPhone, guestId, guest, checkIn, checkOut, totalPrice, earlyDepartureFee, balanceDue, owes, status, channel, purpose, adults, children, paymentNote, hashCodeNullable(notes), occupancyStatus, stayStatus, settlement, creditBalance, checkedInAt, checkedOutAt, hashCodeNullable(breakfastGuests), hashCodeNullable(breakfastRate), hashCodeNullable(bookedAt), externalReference, externalChannel, cancellationReason, segments, currentSegmentId, checkInRoomNeeded, roomSegmentId, pendingRoomMove, roomStillHeld, heldNights, occupancyUndo, checkInClosedReason, spaUnavailableReason, roomOccupant, createdAt, updatedAt, warning, roomMoveNote);
  }

  private static <T> int hashCodeNullable(JsonNullable<T> a) {
    if (a == null) {
      return 1;
    }
    return a.isPresent() ? Arrays.deepHashCode(new Object[]{a.get()}) : 31;
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class Booking {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    roomId: ").append(toIndentedString(roomId)).append("\n");
    sb.append("    room: ").append(toIndentedString(room)).append("\n");
    sb.append("    roomUnitId: ").append(toIndentedString(roomUnitId)).append("\n");
    sb.append("    roomUnit: ").append(toIndentedString(roomUnit)).append("\n");
    sb.append("    guestName: ").append(toIndentedString(guestName)).append("\n");
    sb.append("    guestEmail: ").append("[REDACTED]").append("\n");
    sb.append("    guestPhone: ").append("[REDACTED]").append("\n");
    sb.append("    guestId: ").append(toIndentedString(guestId)).append("\n");
    sb.append("    guest: ").append(toIndentedString(guest)).append("\n");
    sb.append("    checkIn: ").append(toIndentedString(checkIn)).append("\n");
    sb.append("    checkOut: ").append(toIndentedString(checkOut)).append("\n");
    sb.append("    totalPrice: ").append(toIndentedString(totalPrice)).append("\n");
    sb.append("    earlyDepartureFee: ").append(toIndentedString(earlyDepartureFee)).append("\n");
    sb.append("    balanceDue: ").append(toIndentedString(balanceDue)).append("\n");
    sb.append("    owes: ").append(toIndentedString(owes)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    channel: ").append(toIndentedString(channel)).append("\n");
    sb.append("    purpose: ").append(toIndentedString(purpose)).append("\n");
    sb.append("    adults: ").append(toIndentedString(adults)).append("\n");
    sb.append("    children: ").append(toIndentedString(children)).append("\n");
    sb.append("    paymentNote: ").append("[REDACTED]").append("\n");
    sb.append("    notes: ").append("[REDACTED]").append("\n");
    sb.append("    occupancyStatus: ").append(toIndentedString(occupancyStatus)).append("\n");
    sb.append("    stayStatus: ").append(toIndentedString(stayStatus)).append("\n");
    sb.append("    settlement: ").append(toIndentedString(settlement)).append("\n");
    sb.append("    creditBalance: ").append(toIndentedString(creditBalance)).append("\n");
    sb.append("    checkedInAt: ").append(toIndentedString(checkedInAt)).append("\n");
    sb.append("    checkedOutAt: ").append(toIndentedString(checkedOutAt)).append("\n");
    sb.append("    breakfastGuests: ").append(toIndentedString(breakfastGuests)).append("\n");
    sb.append("    breakfastRate: ").append(toIndentedString(breakfastRate)).append("\n");
    sb.append("    bookedAt: ").append(toIndentedString(bookedAt)).append("\n");
    sb.append("    externalReference: ").append(toIndentedString(externalReference)).append("\n");
    sb.append("    externalChannel: ").append(toIndentedString(externalChannel)).append("\n");
    sb.append("    cancellationReason: ").append(toIndentedString(cancellationReason)).append("\n");
    sb.append("    segments: ").append(toIndentedString(segments)).append("\n");
    sb.append("    currentSegmentId: ").append(toIndentedString(currentSegmentId)).append("\n");
    sb.append("    checkInRoomNeeded: ").append(toIndentedString(checkInRoomNeeded)).append("\n");
    sb.append("    roomSegmentId: ").append(toIndentedString(roomSegmentId)).append("\n");
    sb.append("    pendingRoomMove: ").append(toIndentedString(pendingRoomMove)).append("\n");
    sb.append("    roomStillHeld: ").append(toIndentedString(roomStillHeld)).append("\n");
    sb.append("    heldNights: ").append(toIndentedString(heldNights)).append("\n");
    sb.append("    occupancyUndo: ").append(toIndentedString(occupancyUndo)).append("\n");
    sb.append("    checkInClosedReason: ").append(toIndentedString(checkInClosedReason)).append("\n");
    sb.append("    spaUnavailableReason: ").append(toIndentedString(spaUnavailableReason)).append("\n");
    sb.append("    roomOccupant: ").append(toIndentedString(roomOccupant)).append("\n");
    sb.append("    createdAt: ").append(toIndentedString(createdAt)).append("\n");
    sb.append("    updatedAt: ").append(toIndentedString(updatedAt)).append("\n");
    sb.append("    warning: ").append(toIndentedString(warning)).append("\n");
    sb.append("    roomMoveNote: ").append(toIndentedString(roomMoveNote)).append("\n");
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

