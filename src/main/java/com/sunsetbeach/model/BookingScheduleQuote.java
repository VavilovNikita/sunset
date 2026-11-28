package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Response of &#x60;POST /bookings/{id}/schedule/quote&#x60; - a non-mutating preview of what &#x60;PATCH /bookings/{id}/schedule&#x60; would do with the same request body - and of &#x60;POST /bookings/{id}/relocate/quote&#x60;, reused as-is rather than duplicated: there, &#x60;totalPrice&#x60; is the whole booking&#39;s new total after the relocation and &#x60;nights&#x60; describes the new segment being created. &#x60;totalPrice&#x60; is always computed (pure arithmetic over &#x60;RatePlan&#x60;/&#x60;Room.basePrice&#x60; for the requested dates, independent of availability); &#x60;available&#x60;/&#x60;reason&#x60; report whether applying this exact change would currently succeed. This is advisory, not a lock - the apply call re-validates from scratch inside its own &#x60;Serializable&#x60; transaction, so a &#x60;true&#x60; here can still lose a race to a concurrent change made between preview and apply. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class BookingScheduleQuote {

  private String totalPrice;

  private Integer nights;

  private Boolean available;

  private JsonNullable<String> reason = JsonNullable.<String>undefined();

  private Boolean relocateFirst;

  private Boolean reopensPaid;

  private String paidWarning;

  public BookingScheduleQuote() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public BookingScheduleQuote(String totalPrice, Integer nights, Boolean available, String reason) {
    this.totalPrice = totalPrice;
    this.nights = nights;
    this.available = available;
    this.reason = JsonNullable.of(reason);
  }

  public BookingScheduleQuote totalPrice(String totalPrice) {
    this.totalPrice = totalPrice;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string, recomputed for the requested `checkIn`/`checkOut`.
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

  public BookingScheduleQuote nights(Integer nights) {
    this.nights = nights;
    return this;
  }

  /**
   * Get nights
   * @return nights
   */
  @NotNull 
  @JsonProperty("nights")
  public Integer getNights() {
    return nights;
  }

  public void setNights(Integer nights) {
    this.nights = nights;
  }

  public BookingScheduleQuote available(Boolean available) {
    this.available = available;
    return this;
  }

  /**
   * Get available
   * @return available
   */
  @NotNull 
  @JsonProperty("available")
  public Boolean getAvailable() {
    return available;
  }

  public void setAvailable(Boolean available) {
    this.available = available;
  }

  public BookingScheduleQuote reason(String reason) {
    this.reason = JsonNullable.of(reason);
    return this;
  }

  /**
   * Set when `available` is `false` - the same wording `PATCH /bookings/{id}/schedule` would reject with.
   * @return reason
   */
  @NotNull 
  @JsonProperty("reason")
  public JsonNullable<String> getReason() {
    return reason;
  }

  public void setReason(JsonNullable<String> reason) {
    this.reason = reason;
  }

  public BookingScheduleQuote relocateFirst(Boolean relocateFirst) {
    this.relocateFirst = relocateFirst;
    return this;
  }

  /**
   * True when the way on is to move this guest to another room first: a later departure in the room the stay already has, into nights another booking holds there. `reason` then names who has it and from when; a client shows that sentence with a link to relocating this booking. Absent otherwise. 
   * @return relocateFirst
   */
  
  @JsonProperty("relocateFirst")
  public Boolean getRelocateFirst() {
    return relocateFirst;
  }

  public void setRelocateFirst(Boolean relocateFirst) {
    this.relocateFirst = relocateFirst;
  }

  public BookingScheduleQuote reopensPaid(Boolean reopensPaid) {
    this.reopensPaid = reopensPaid;
    return this;
  }

  /**
   * True when this change would reopen a booking whose room is marked `PAID` (its price grows past what was paid, so it goes back to `CONFIRMED` and the guest owes the difference). Absent for a booking that is not `PAID` or whose price does not change. 
   * @return reopensPaid
   */
  
  @JsonProperty("reopensPaid")
  public Boolean getReopensPaid() {
    return reopensPaid;
  }

  public void setReopensPaid(Boolean reopensPaid) {
    this.reopensPaid = reopensPaid;
  }

  public BookingScheduleQuote paidWarning(String paidWarning) {
    this.paidWarning = paidWarning;
    return this;
  }

  /**
   * Server-worded sentence for the confirm dialog, present together with `reopensPaid` or when a `PAID` booking's price drops (\"the room stays paid, credit ...\"). 
   * @return paidWarning
   */
  
  @JsonProperty("paidWarning")
  public String getPaidWarning() {
    return paidWarning;
  }

  public void setPaidWarning(String paidWarning) {
    this.paidWarning = paidWarning;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    BookingScheduleQuote bookingScheduleQuote = (BookingScheduleQuote) o;
    return Objects.equals(this.totalPrice, bookingScheduleQuote.totalPrice) &&
        Objects.equals(this.nights, bookingScheduleQuote.nights) &&
        Objects.equals(this.available, bookingScheduleQuote.available) &&
        Objects.equals(this.reason, bookingScheduleQuote.reason) &&
        Objects.equals(this.relocateFirst, bookingScheduleQuote.relocateFirst) &&
        Objects.equals(this.reopensPaid, bookingScheduleQuote.reopensPaid) &&
        Objects.equals(this.paidWarning, bookingScheduleQuote.paidWarning);
  }

  @Override
  public int hashCode() {
    return Objects.hash(totalPrice, nights, available, reason, relocateFirst, reopensPaid, paidWarning);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class BookingScheduleQuote {\n");
    sb.append("    totalPrice: ").append(toIndentedString(totalPrice)).append("\n");
    sb.append("    nights: ").append(toIndentedString(nights)).append("\n");
    sb.append("    available: ").append(toIndentedString(available)).append("\n");
    sb.append("    reason: ").append(toIndentedString(reason)).append("\n");
    sb.append("    relocateFirst: ").append(toIndentedString(relocateFirst)).append("\n");
    sb.append("    reopensPaid: ").append(toIndentedString(reopensPaid)).append("\n");
    sb.append("    paidWarning: ").append(toIndentedString(paidWarning)).append("\n");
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

