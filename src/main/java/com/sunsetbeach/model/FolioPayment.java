package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.FolioPaymentKind;
import com.sunsetbeach.model.FolioPaymentMethod;
import java.time.OffsetDateTime;
import java.util.Arrays;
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
 * Money taken against a booking&#39;s folio, or a correction of it - room and POS room charges alike (see &#x60;BookingFolio&#x60; for how it&#39;s applied). Rows accumulate (a guest can pay part now, the rest later) and are never edited or deleted: a mistake is corrected by a &#x60;CANCELLATION&#x60; row (&#x60;POST .../folio-payments/{paymentId}/cancel&#x60;), money given back is a &#x60;REFUND&#x60; row (&#x60;POST .../folio-refunds&#x60;), both with a signed &#x60;amount&#x60;, so a plain sum of the rows is what the hotel holds for the booking. &#x60;shiftId&#x60; is the cash shift the row counts in: that shift&#39;s &#x60;ShiftTotals.folioCash&#x60;/&#x60;folioCard&#x60;/&#x60;folioOther&#x60; include it, and &#x60;folioCash&#x60; counts in its expected cash. For a payment or a refund it is the recorder&#39;s open shift, always present for &#x60;CASH&#x60;; for a cancellation it is the shift of the cancelled row while that shift is still open, and absent once it is closed (a closed shift keeps its figures). 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class FolioPayment {

  private String id;

  private String bookingId;

  private FolioPaymentKind kind;

  private FolioPaymentMethod method;

  private String amount;

  private JsonNullable<String> reason = JsonNullable.<String>undefined();

  private JsonNullable<String> cancelsPaymentId = JsonNullable.<String>undefined();

  private Boolean cancelled;

  private String recordedByUserId;

  private JsonNullable<String> shiftId = JsonNullable.<String>undefined();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  public FolioPayment() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public FolioPayment(String id, String bookingId, FolioPaymentKind kind, FolioPaymentMethod method, String amount, String recordedByUserId, OffsetDateTime createdAt) {
    this.id = id;
    this.bookingId = bookingId;
    this.kind = kind;
    this.method = method;
    this.amount = amount;
    this.recordedByUserId = recordedByUserId;
    this.createdAt = createdAt;
  }

  public FolioPayment id(String id) {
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

  public FolioPayment bookingId(String bookingId) {
    this.bookingId = bookingId;
    return this;
  }

  /**
   * Get bookingId
   * @return bookingId
   */
  @NotNull 
  @JsonProperty("bookingId")
  public String getBookingId() {
    return bookingId;
  }

  public void setBookingId(String bookingId) {
    this.bookingId = bookingId;
  }

  public FolioPayment kind(FolioPaymentKind kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @NotNull @Valid 
  @JsonProperty("kind")
  public FolioPaymentKind getKind() {
    return kind;
  }

  public void setKind(FolioPaymentKind kind) {
    this.kind = kind;
  }

  public FolioPayment method(FolioPaymentMethod method) {
    this.method = method;
    return this;
  }

  /**
   * Get method
   * @return method
   */
  @NotNull @Valid 
  @JsonProperty("method")
  public FolioPaymentMethod getMethod() {
    return method;
  }

  public void setMethod(FolioPaymentMethod method) {
    this.method = method;
  }

  public FolioPayment amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * Signed Decimal(10,2) rendered as a string: above zero for money taken, below zero for a refund and for the cancellation of a payment. 
   * @return amount
   */
  @NotNull 
  @JsonProperty("amount")
  public String getAmount() {
    return amount;
  }

  public void setAmount(String amount) {
    this.amount = amount;
  }

  public FolioPayment reason(String reason) {
    this.reason = JsonNullable.of(reason);
    return this;
  }

  /**
   * Why it was cancelled or refunded; null on an ordinary payment.
   * @return reason
   */
  
  @JsonProperty("reason")
  public JsonNullable<String> getReason() {
    return reason;
  }

  public void setReason(JsonNullable<String> reason) {
    this.reason = reason;
  }

  public FolioPayment cancelsPaymentId(String cancelsPaymentId) {
    this.cancelsPaymentId = JsonNullable.of(cancelsPaymentId);
    return this;
  }

  /**
   * On a `CANCELLATION`, the row it takes back.
   * @return cancelsPaymentId
   */
  
  @JsonProperty("cancelsPaymentId")
  public JsonNullable<String> getCancelsPaymentId() {
    return cancelsPaymentId;
  }

  public void setCancelsPaymentId(JsonNullable<String> cancelsPaymentId) {
    this.cancelsPaymentId = cancelsPaymentId;
  }

  public FolioPayment cancelled(Boolean cancelled) {
    this.cancelled = cancelled;
    return this;
  }

  /**
   * Whether this row has been cancelled by a later one.
   * @return cancelled
   */
  
  @JsonProperty("cancelled")
  public Boolean getCancelled() {
    return cancelled;
  }

  public void setCancelled(Boolean cancelled) {
    this.cancelled = cancelled;
  }

  public FolioPayment recordedByUserId(String recordedByUserId) {
    this.recordedByUserId = recordedByUserId;
    return this;
  }

  /**
   * Get recordedByUserId
   * @return recordedByUserId
   */
  @NotNull 
  @JsonProperty("recordedByUserId")
  public String getRecordedByUserId() {
    return recordedByUserId;
  }

  public void setRecordedByUserId(String recordedByUserId) {
    this.recordedByUserId = recordedByUserId;
  }

  public FolioPayment shiftId(String shiftId) {
    this.shiftId = JsonNullable.of(shiftId);
    return this;
  }

  /**
   * Get shiftId
   * @return shiftId
   */
  
  @JsonProperty("shiftId")
  public JsonNullable<String> getShiftId() {
    return shiftId;
  }

  public void setShiftId(JsonNullable<String> shiftId) {
    this.shiftId = shiftId;
  }

  public FolioPayment createdAt(OffsetDateTime createdAt) {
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
    FolioPayment folioPayment = (FolioPayment) o;
    return Objects.equals(this.id, folioPayment.id) &&
        Objects.equals(this.bookingId, folioPayment.bookingId) &&
        Objects.equals(this.kind, folioPayment.kind) &&
        Objects.equals(this.method, folioPayment.method) &&
        Objects.equals(this.amount, folioPayment.amount) &&
        equalsNullable(this.reason, folioPayment.reason) &&
        equalsNullable(this.cancelsPaymentId, folioPayment.cancelsPaymentId) &&
        Objects.equals(this.cancelled, folioPayment.cancelled) &&
        Objects.equals(this.recordedByUserId, folioPayment.recordedByUserId) &&
        equalsNullable(this.shiftId, folioPayment.shiftId) &&
        Objects.equals(this.createdAt, folioPayment.createdAt);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, bookingId, kind, method, amount, hashCodeNullable(reason), hashCodeNullable(cancelsPaymentId), cancelled, recordedByUserId, hashCodeNullable(shiftId), createdAt);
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
    sb.append("class FolioPayment {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    method: ").append(toIndentedString(method)).append("\n");
    sb.append("    amount: ").append(toIndentedString(amount)).append("\n");
    sb.append("    reason: ").append("[REDACTED]").append("\n");
    sb.append("    cancelsPaymentId: ").append(toIndentedString(cancelsPaymentId)).append("\n");
    sb.append("    cancelled: ").append(toIndentedString(cancelled)).append("\n");
    sb.append("    recordedByUserId: ").append(toIndentedString(recordedByUserId)).append("\n");
    sb.append("    shiftId: ").append(toIndentedString(shiftId)).append("\n");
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

