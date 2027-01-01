package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BreakfastRate;
import com.sunsetbeach.model.FolioPaymentInput;
import java.util.Arrays;
import org.openapitools.jackson.nullable.JsonNullable;
import java.util.NoSuchElementException;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Body of &#x60;PATCH /bookings/{id}&#x60;. Every field is optional and an omitted one is left as it is. A form sends only what was changed in it: one opened before a payment and saved after it must not carry the old status back. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class BookingStatusInput {

  private BookingStatus status;

  private String guestName;

  private JsonNullable<@jakarta.validation.constraints.Email String> guestEmail = JsonNullable.<String>undefined();

  private JsonNullable<@Size(min = 5, max = 40) String> guestPhone = JsonNullable.<String>undefined();

  private JsonNullable<@Size(max = 500) String> paymentNote = JsonNullable.<String>undefined();

  private BookingChannel channel;

  private BookingPurpose purpose;

  private Integer adults;

  private Integer children;

  private JsonNullable<@Min(0) @Max(50) Integer> breakfastGuests = JsonNullable.<Integer>undefined();

  private JsonNullable<BreakfastRate> breakfastRate = JsonNullable.<BreakfastRate>undefined();

  private JsonNullable<@Size(max = 1000) String> notes = JsonNullable.<String>undefined();

  private JsonNullable<@Size(max = 500) String> cancellationReason = JsonNullable.<String>undefined();

  private FolioPaymentInput payment;

  public BookingStatusInput status(BookingStatus status) {
    this.status = status;
    return this;
  }

  /**
   * Optional. Omitted leaves the status as it is.
   * @return status
   */
  @Valid 
  @JsonProperty("status")
  public BookingStatus getStatus() {
    return status;
  }

  public void setStatus(BookingStatus status) {
    this.status = status;
  }

  public BookingStatusInput guestName(String guestName) {
    this.guestName = com.sunsetbeach.util.NameText.strip(guestName);
    return this;
  }

  /**
   * Optional. Corrects the name on this booking; omitted leaves it. The linked `Guest` card is not changed. 
   * @return guestName
   */
  @Size(min = 2, max = 120) 
  @JsonProperty("guestName")
  public String getGuestName() {
    return guestName;
  }

  public void setGuestName(String guestName) {
    this.guestName = com.sunsetbeach.util.NameText.strip(guestName);
  }

  public BookingStatusInput guestEmail(String guestEmail) {
    this.guestEmail = JsonNullable.of(guestEmail);
    return this;
  }

  /**
   * Optional. Omitted leaves it as it is, `null` clears it. The audit entry says it changed, never the address.
   * @return guestEmail
   */
  @jakarta.validation.constraints.Email 
  @JsonProperty("guestEmail")
  public JsonNullable<@jakarta.validation.constraints.Email String> getGuestEmail() {
    return guestEmail;
  }

  public void setGuestEmail(JsonNullable<String> guestEmail) {
    this.guestEmail = guestEmail;
  }

  public BookingStatusInput guestPhone(String guestPhone) {
    this.guestPhone = JsonNullable.of(guestPhone);
    return this;
  }

  /**
   * Optional. Omitted leaves it as it is, `null` clears it. The audit entry says it changed, never the number.
   * @return guestPhone
   */
  @Size(min = 5, max = 40) 
  @JsonProperty("guestPhone")
  public JsonNullable<@Size(min = 5, max = 40) String> getGuestPhone() {
    return guestPhone;
  }

  public void setGuestPhone(JsonNullable<String> guestPhone) {
    this.guestPhone = guestPhone;
  }

  public BookingStatusInput paymentNote(String paymentNote) {
    this.paymentNote = JsonNullable.of(paymentNote);
    return this;
  }

  /**
   * Get paymentNote
   * @return paymentNote
   */
  @Size(max = 500) 
  @JsonProperty("paymentNote")
  public JsonNullable<@Size(max = 500) String> getPaymentNote() {
    return paymentNote;
  }

  public void setPaymentNote(JsonNullable<String> paymentNote) {
    this.paymentNote = paymentNote;
  }

  public BookingStatusInput channel(BookingChannel channel) {
    this.channel = channel;
    return this;
  }

  /**
   * Get channel
   * @return channel
   */
  @Valid 
  @JsonProperty("channel")
  public BookingChannel getChannel() {
    return channel;
  }

  public void setChannel(BookingChannel channel) {
    this.channel = channel;
  }

  public BookingStatusInput purpose(BookingPurpose purpose) {
    this.purpose = purpose;
    return this;
  }

  /**
   * Get purpose
   * @return purpose
   */
  @Valid 
  @JsonProperty("purpose")
  public BookingPurpose getPurpose() {
    return purpose;
  }

  public void setPurpose(BookingPurpose purpose) {
    this.purpose = purpose;
  }

  public BookingStatusInput adults(Integer adults) {
    this.adults = adults;
    return this;
  }

  /**
   * Optional. Omitted leaves the adult count as it is; present sets it. Not nullable.
   * minimum: 1
   * @return adults
   */
  @Min(1) 
  @JsonProperty("adults")
  public Integer getAdults() {
    return adults;
  }

  public void setAdults(Integer adults) {
    this.adults = adults;
  }

  public BookingStatusInput children(Integer children) {
    this.children = children;
    return this;
  }

  /**
   * Optional. Omitted leaves the child count as it is; present sets it. Not nullable.
   * minimum: 0
   * @return children
   */
  @Min(0) 
  @JsonProperty("children")
  public Integer getChildren() {
    return children;
  }

  public void setChildren(Integer children) {
    this.children = children;
  }

  public BookingStatusInput breakfastGuests(Integer breakfastGuests) {
    this.breakfastGuests = JsonNullable.of(breakfastGuests);
    return this;
  }

  /**
   * Optional. Breakfast guests per night (the booking tracker deducts breakfast from the package). Omitted leaves it as it is, `null` clears it. More than 0 needs a `breakfastRate` (400), and no more than adults + children. CASHIER+, like the rest of this form; changes are audited. 
   * minimum: 0
   * maximum: 50
   * @return breakfastGuests
   */
  @Min(0) @Max(50) 
  @JsonProperty("breakfastGuests")
  public JsonNullable<@Min(0) @Max(50) Integer> getBreakfastGuests() {
    return breakfastGuests;
  }

  public void setBreakfastGuests(JsonNullable<Integer> breakfastGuests) {
    this.breakfastGuests = breakfastGuests;
  }

  public BookingStatusInput breakfastRate(BreakfastRate breakfastRate) {
    this.breakfastRate = JsonNullable.of(breakfastRate);
    return this;
  }

  /**
   * Optional. Omitted leaves it as it is, `null` clears it.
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

  public BookingStatusInput notes(String notes) {
    this.notes = JsonNullable.of(notes);
    return this;
  }

  /**
   * Optional. The booking's staff notes (`Booking.notes`). Omitted leaves them as they are, `null` or a blank string clears them, anything else replaces them (trimmed, at most 1000 characters - 400 on this field otherwise). CASHIER+, like the rest of this form. The audit entry says that notes were set, changed or removed, never what they say. 
   * @return notes
   */
  @Size(max = 1000) 
  @JsonProperty("notes")
  public JsonNullable<@Size(max = 1000) String> getNotes() {
    return notes;
  }

  public void setNotes(JsonNullable<String> notes) {
    this.notes = notes;
  }

  public BookingStatusInput cancellationReason(String cancellationReason) {
    this.cancellationReason = JsonNullable.of(cancellationReason);
    return this;
  }

  /**
   * Why the booking is being cancelled. Read only when this request moves the booking into `CANCELLED` (ignored otherwise); stored as `Booking.cancellationReason` and repeated in that status change's audit entry. Optional at the API so system paths (the SiteMinder import, the expiry sweep) keep working; the admin screens require it before they send a cancel. 
   * @return cancellationReason
   */
  @Size(max = 500) 
  @JsonProperty("cancellationReason")
  public JsonNullable<@Size(max = 500) String> getCancellationReason() {
    return cancellationReason;
  }

  public void setCancellationReason(JsonNullable<String> cancellationReason) {
    this.cancellationReason = cancellationReason;
  }

  public BookingStatusInput payment(FolioPaymentInput payment) {
    this.payment = payment;
    return this;
  }

  /**
   * The payment that settles the booking, recorded in the same transaction as the status change. Read only on a change into `PAID`. A booking cannot become `PAID` while `BookingFolio.balanceDue` (computed as if the booking were not yet paid) is above zero unless this carries a payment of exactly that amount - otherwise 409. When nothing is owed it is optional and, if sent, recorded like any folio payment (and rejected the same way if it would overpay). 
   * @return payment
   */
  @Valid 
  @JsonProperty("payment")
  public FolioPaymentInput getPayment() {
    return payment;
  }

  public void setPayment(FolioPaymentInput payment) {
    this.payment = payment;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    BookingStatusInput bookingStatusInput = (BookingStatusInput) o;
    return Objects.equals(this.status, bookingStatusInput.status) &&
        Objects.equals(this.guestName, bookingStatusInput.guestName) &&
        equalsNullable(this.guestEmail, bookingStatusInput.guestEmail) &&
        equalsNullable(this.guestPhone, bookingStatusInput.guestPhone) &&
        equalsNullable(this.paymentNote, bookingStatusInput.paymentNote) &&
        Objects.equals(this.channel, bookingStatusInput.channel) &&
        Objects.equals(this.purpose, bookingStatusInput.purpose) &&
        Objects.equals(this.adults, bookingStatusInput.adults) &&
        Objects.equals(this.children, bookingStatusInput.children) &&
        equalsNullable(this.breakfastGuests, bookingStatusInput.breakfastGuests) &&
        equalsNullable(this.breakfastRate, bookingStatusInput.breakfastRate) &&
        equalsNullable(this.notes, bookingStatusInput.notes) &&
        equalsNullable(this.cancellationReason, bookingStatusInput.cancellationReason) &&
        Objects.equals(this.payment, bookingStatusInput.payment);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(status, guestName, hashCodeNullable(guestEmail), hashCodeNullable(guestPhone), hashCodeNullable(paymentNote), channel, purpose, adults, children, hashCodeNullable(breakfastGuests), hashCodeNullable(breakfastRate), hashCodeNullable(notes), hashCodeNullable(cancellationReason), payment);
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
    sb.append("class BookingStatusInput {\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    guestName: ").append(toIndentedString(guestName)).append("\n");
    sb.append("    guestEmail: ").append("[REDACTED]").append("\n");
    sb.append("    guestPhone: ").append("[REDACTED]").append("\n");
    sb.append("    paymentNote: ").append("[REDACTED]").append("\n");
    sb.append("    channel: ").append(toIndentedString(channel)).append("\n");
    sb.append("    purpose: ").append(toIndentedString(purpose)).append("\n");
    sb.append("    adults: ").append(toIndentedString(adults)).append("\n");
    sb.append("    children: ").append(toIndentedString(children)).append("\n");
    sb.append("    breakfastGuests: ").append(toIndentedString(breakfastGuests)).append("\n");
    sb.append("    breakfastRate: ").append(toIndentedString(breakfastRate)).append("\n");
    sb.append("    notes: ").append("[REDACTED]").append("\n");
    sb.append("    cancellationReason: ").append(toIndentedString(cancellationReason)).append("\n");
    sb.append("    payment: ").append(toIndentedString(payment)).append("\n");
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

