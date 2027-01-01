package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.OrderItem;
import com.sunsetbeach.model.OrderItemVoid;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.model.PaymentMethod;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * &#x60;total&#x60; is always server-computed from &#x60;items&#x60; — never taken from the client (same rule as &#x60;Booking.totalPrice&#x60;). &#x60;paymentMethod&#x60; is a convenience denormalization of the &#x60;Payment&#x60; this order settled with (there&#39;s at most one - see &#x60;Payment_unique_per_order&#x60;); it&#39;s &#x60;null&#x60; for anything still &#x60;OPEN&#x60;/&#x60;SENT&#x60;/&#x60;CANCELLED&#x60;, and set once and never changed once the order is &#x60;PAID&#x60;. Exists so a closed-order list/detail view can show how it was paid without a second round trip - there&#39;s no &#x60;GET /payments/{id}&#x60; or &#x60;?orderId&#x3D;&#x60; filter on &#x60;Payment&#x60; to fetch it separately. &#x60;openedByEmail&#x60; is the same kind of denormalization of &#x60;openedByUserId&#x60; that &#x60;ShiftListItem.openedByEmail&#x60; is of &#x60;Shift.openedByUserId&#x60; - a MANAGER building the staff filter on &#x60;GET /orders&#x60; can&#39;t fall back to &#x60;GET /users&#x60; (ADMIN-only) the way a CASHIER+ page elsewhere in this API can. &#x60;openedByUserId&#x60; is &#x60;null&#x60; exactly for a room-service order (see the &#x60;GuestOrder&#x60; tag) - a guest has no &#x60;User&#x60; row to point at; &#x60;openedByEmail&#x60; still reads a non-null, human label in that case (see &#x60;OrderService#resolveEmail&#x60;&#39;s own comment), never &#x60;null&#x60;. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class Order {

  private String id;

  private Long number;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private JsonNullable<OffsetDateTime> closedAt = JsonNullable.<OffsetDateTime>undefined();

  private JsonNullable<String> spaAppointmentId = JsonNullable.<String>undefined();

  @Valid
  private List<@Valid OrderItemVoid> voids = new ArrayList<>();

  private JsonNullable<String> tableId = JsonNullable.<String>undefined();

  private JsonNullable<String> bookingId = JsonNullable.<String>undefined();

  private JsonNullable<String> guestName = JsonNullable.<String>undefined();

  private OrderStatus status;

  private JsonNullable<String> openedByUserId = JsonNullable.<String>undefined();

  private String openedByEmail;

  private String openedByName;

  private String total;

  private JsonNullable<String> note = JsonNullable.<String>undefined();

  @Valid
  private List<@Valid OrderItem> items = new ArrayList<>();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime updatedAt;

  private JsonNullable<PaymentMethod> paymentMethod = JsonNullable.<PaymentMethod>undefined();

  private String roomLabel;

  private String printWarning;

  private JsonNullable<String> guestAccessToken = JsonNullable.<String>undefined();

  public Order() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public Order(String id, Long number, OffsetDateTime closedAt, String spaAppointmentId, List<@Valid OrderItemVoid> voids, String tableId, String bookingId, String guestName, OrderStatus status, String openedByUserId, String openedByEmail, String total, String note, List<@Valid OrderItem> items, OffsetDateTime createdAt, OffsetDateTime updatedAt, PaymentMethod paymentMethod, String guestAccessToken) {
    this.id = id;
    this.number = number;
    this.closedAt = JsonNullable.of(closedAt);
    this.spaAppointmentId = JsonNullable.of(spaAppointmentId);
    this.voids = voids;
    this.tableId = JsonNullable.of(tableId);
    this.bookingId = JsonNullable.of(bookingId);
    this.guestName = JsonNullable.of(guestName);
    this.status = status;
    this.openedByUserId = JsonNullable.of(openedByUserId);
    this.openedByEmail = openedByEmail;
    this.total = total;
    this.note = JsonNullable.of(note);
    this.items = items;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
    this.paymentMethod = JsonNullable.of(paymentMethod);
    this.guestAccessToken = JsonNullable.of(guestAccessToken);
  }

  public Order id(String id) {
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

  public Order number(Long number) {
    this.number = number;
    return this;
  }

  /**
   * Human-readable receipt number - one global, monotonically increasing sequence assigned by the database at insert (orders that existed before it were numbered in the order they were opened). Printed on every ticket/pre-bill/receipt and shown next to `id`, never instead of it: `id` stays the key every reference uses. 
   * @return number
   */
  @NotNull 
  @JsonProperty("number")
  public Long getNumber() {
    return number;
  }

  public void setNumber(Long number) {
    this.number = number;
  }

  public Order closedAt(OffsetDateTime closedAt) {
    this.closedAt = JsonNullable.of(closedAt);
    return this;
  }

  /**
   * When the order left the floor - the `Payment`'s time for `PAID`, the last update (the cancellation itself) for `CANCELLED`, `null` while `OPEN`/`SENT`. What `GET /orders?dateBasis=CLOSED` filters on. 
   * @return closedAt
   */
  @NotNull @Valid 
  @JsonProperty("closedAt")
  public JsonNullable<OffsetDateTime> getClosedAt() {
    return closedAt;
  }

  public void setClosedAt(JsonNullable<OffsetDateTime> closedAt) {
    this.closedAt = closedAt;
  }

  public Order spaAppointmentId(String spaAppointmentId) {
    this.spaAppointmentId = JsonNullable.of(spaAppointmentId);
    return this;
  }

  /**
   * The spa appointment this order bills (`SpaAppointment.orderId` read back the other way), or `null`. Read-only here - the link is made on `POST /orders` or by the auto-link, see `OrderCreateInput.spaAppointmentId`. Lets a list of open tickets mark a spa order without a lookup per row. 
   * @return spaAppointmentId
   */
  @NotNull 
  @JsonProperty("spaAppointmentId")
  public JsonNullable<String> getSpaAppointmentId() {
    return spaAppointmentId;
  }

  public void setSpaAppointmentId(JsonNullable<String> spaAppointmentId) {
    this.spaAppointmentId = spaAppointmentId;
  }

  public Order voids(List<@Valid OrderItemVoid> voids) {
    this.voids = voids;
    return this;
  }

  public Order addVoidsItem(OrderItemVoid voidsItem) {
    if (this.voids == null) {
      this.voids = new ArrayList<>();
    }
    this.voids.add(voidsItem);
    return this;
  }

  /**
   * Lines (or parts of lines) voided after being sent - see `POST /orders/{id}/items/{itemId}/void`. Never part of `items` or `total`.
   * @return voids
   */
  @NotNull @Valid 
  @JsonProperty("voids")
  public List<@Valid OrderItemVoid> getVoids() {
    return voids;
  }

  public void setVoids(List<@Valid OrderItemVoid> voids) {
    this.voids = voids;
  }

  public Order tableId(String tableId) {
    this.tableId = JsonNullable.of(tableId);
    return this;
  }

  /**
   * Get tableId
   * @return tableId
   */
  @NotNull 
  @JsonProperty("tableId")
  public JsonNullable<String> getTableId() {
    return tableId;
  }

  public void setTableId(JsonNullable<String> tableId) {
    this.tableId = tableId;
  }

  public Order bookingId(String bookingId) {
    this.bookingId = JsonNullable.of(bookingId);
    return this;
  }

  /**
   * Settable only via `OrderCreateInput.bookingId` at creation. The spa billing door (`billSpaAppointment`, `lib/spaOrderClient.ts`) sends it as a pre-fill convenience - \"which guest is this treatment for\"; room-service ordering (`GuestOrder`) always sends it, since it's how a room-service order is defined - see that tag's own description. Most other order creation paths never send it, so it reads null everywhere else. Either way, it is *not* the record of what a closed order was charged to - that's `Payment.bookingId` (see that field's own description), set independently at `POST /orders/{id}/close` and never mirrored back here. Money reads (a booking's folio, its room-charges list) and the spa auto-link's booking axis both go through `Payment.bookingId` for exactly this reason - never this field. The one live reader of this field is the \"Linked booking\" link on the admin order ticket, a plain navigation convenience back to the booking a spa-billed order was opened for; it is not a billing signal. 
   * @return bookingId
   */
  @NotNull 
  @JsonProperty("bookingId")
  public JsonNullable<String> getBookingId() {
    return bookingId;
  }

  public void setBookingId(JsonNullable<String> bookingId) {
    this.bookingId = bookingId;
  }

  public Order guestName(String guestName) {
    this.guestName = JsonNullable.of(guestName);
    return this;
  }

  /**
   * Get guestName
   * @return guestName
   */
  @NotNull 
  @JsonProperty("guestName")
  public JsonNullable<String> getGuestName() {
    return guestName;
  }

  public void setGuestName(JsonNullable<String> guestName) {
    this.guestName = guestName;
  }

  public Order status(OrderStatus status) {
    this.status = status;
    return this;
  }

  /**
   * Get status
   * @return status
   */
  @NotNull @Valid 
  @JsonProperty("status")
  public OrderStatus getStatus() {
    return status;
  }

  public void setStatus(OrderStatus status) {
    this.status = status;
  }

  public Order openedByUserId(String openedByUserId) {
    this.openedByUserId = JsonNullable.of(openedByUserId);
    return this;
  }

  /**
   * `null` for a room-service order opened by a guest, not a staff member - see this schema's own description.
   * @return openedByUserId
   */
  @NotNull 
  @JsonProperty("openedByUserId")
  public JsonNullable<String> getOpenedByUserId() {
    return openedByUserId;
  }

  public void setOpenedByUserId(JsonNullable<String> openedByUserId) {
    this.openedByUserId = openedByUserId;
  }

  public Order openedByEmail(String openedByEmail) {
    this.openedByEmail = openedByEmail;
    return this;
  }

  /**
   * Get openedByEmail
   * @return openedByEmail
   */
  @NotNull 
  @JsonProperty("openedByEmail")
  public String getOpenedByEmail() {
    return openedByEmail;
  }

  public void setOpenedByEmail(String openedByEmail) {
    this.openedByEmail = openedByEmail;
  }

  public Order openedByName(String openedByName) {
    this.openedByName = openedByName;
    return this;
  }

  /**
   * The opener's name (their email when the account has no name) - what screens show.
   * @return openedByName
   */
  
  @JsonProperty("openedByName")
  public String getOpenedByName() {
    return openedByName;
  }

  public void setOpenedByName(String openedByName) {
    this.openedByName = openedByName;
  }

  public Order total(String total) {
    this.total = total;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string, e.g. `\"1250.00\"`.
   * @return total
   */
  @NotNull 
  @JsonProperty("total")
  public String getTotal() {
    return total;
  }

  public void setTotal(String total) {
    this.total = total;
  }

  public Order note(String note) {
    this.note = JsonNullable.of(note);
    return this;
  }

  /**
   * Get note
   * @return note
   */
  @NotNull 
  @JsonProperty("note")
  public JsonNullable<String> getNote() {
    return note;
  }

  public void setNote(JsonNullable<String> note) {
    this.note = note;
  }

  public Order items(List<@Valid OrderItem> items) {
    this.items = items;
    return this;
  }

  public Order addItemsItem(OrderItem itemsItem) {
    if (this.items == null) {
      this.items = new ArrayList<>();
    }
    this.items.add(itemsItem);
    return this;
  }

  /**
   * Get items
   * @return items
   */
  @NotNull @Valid 
  @JsonProperty("items")
  public List<@Valid OrderItem> getItems() {
    return items;
  }

  public void setItems(List<@Valid OrderItem> items) {
    this.items = items;
  }

  public Order createdAt(OffsetDateTime createdAt) {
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

  public Order updatedAt(OffsetDateTime updatedAt) {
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

  public Order paymentMethod(PaymentMethod paymentMethod) {
    this.paymentMethod = JsonNullable.of(paymentMethod);
    return this;
  }

  /**
   * Get paymentMethod
   * @return paymentMethod
   */
  @NotNull @Valid 
  @JsonProperty("paymentMethod")
  public JsonNullable<PaymentMethod> getPaymentMethod() {
    return paymentMethod;
  }

  public void setPaymentMethod(JsonNullable<PaymentMethod> paymentMethod) {
    this.paymentMethod = paymentMethod;
  }

  public Order roomLabel(String roomLabel) {
    this.roomLabel = roomLabel;
    return this;
  }

  /**
   * The physical room this order is for, e.g. `\"204\"`: an order with a booking and no table (room service, a spa bill). The room the guest is in today while the order is open, the one they were in when it was opened once it is closed. Absent for an order at a table, a takeaway, or a guest with no room. Deliberately not in `required` (see `RoomUnitBlock.responsibleFunction`). 
   * @return roomLabel
   */
  
  @JsonProperty("roomLabel")
  public String getRoomLabel() {
    return roomLabel;
  }

  public void setRoomLabel(String roomLabel) {
    this.roomLabel = roomLabel;
  }

  public Order printWarning(String printWarning) {
    this.printWarning = printWarning;
    return this;
  }

  /**
   * Only on the answer to a request that had to print (send, add to a sent order, void, cancel, close): a sentence for the screen when a station has no active printer, so nothing was printed there and no print job exists to notice it by. Absent when every ticket was queued, and on every read. 
   * @return printWarning
   */
  
  @JsonProperty("printWarning")
  public String getPrintWarning() {
    return printWarning;
  }

  public void setPrintWarning(String printWarning) {
    this.printWarning = printWarning;
  }

  public Order guestAccessToken(String guestAccessToken) {
    this.guestAccessToken = JsonNullable.of(guestAccessToken);
    return this;
  }

  /**
   * Generated once, automatically, by `OrderService#create` for every order (24 random bytes, URL-safe Base64, no padding) - not just orders opened on a table, even though only dine-in QR ordering (`PublicOrderingApi`) reads it today; cheap to generate unconditionally and room-service ordering will likely want the same mechanism later. Never regenerated or rotated - an order that leaves `OPEN`/`SENT` (paid or cancelled) simply stops being an accepted token anywhere (see `OrderService#requireGuestAccess`), and a new table sitting is a new `Order` with its own fresh token, not a reused one. `null` only for orders created before this field existed. This is a bearer credential, not guest PII, but the same \"never let it leak into a stray log line\" reasoning applies - marked `x-sensitive` so it renders `[REDACTED]` in this model's generated `toString()`, same mechanism as `guestEmail`/`guestPhone`/`paymentNote` elsewhere in this spec. 
   * @return guestAccessToken
   */
  
  @JsonProperty("guestAccessToken")
  public JsonNullable<String> getGuestAccessToken() {
    return guestAccessToken;
  }

  public void setGuestAccessToken(JsonNullable<String> guestAccessToken) {
    this.guestAccessToken = guestAccessToken;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    Order order = (Order) o;
    return Objects.equals(this.id, order.id) &&
        Objects.equals(this.number, order.number) &&
        Objects.equals(this.closedAt, order.closedAt) &&
        Objects.equals(this.spaAppointmentId, order.spaAppointmentId) &&
        Objects.equals(this.voids, order.voids) &&
        Objects.equals(this.tableId, order.tableId) &&
        Objects.equals(this.bookingId, order.bookingId) &&
        Objects.equals(this.guestName, order.guestName) &&
        Objects.equals(this.status, order.status) &&
        Objects.equals(this.openedByUserId, order.openedByUserId) &&
        Objects.equals(this.openedByEmail, order.openedByEmail) &&
        Objects.equals(this.openedByName, order.openedByName) &&
        Objects.equals(this.total, order.total) &&
        Objects.equals(this.note, order.note) &&
        Objects.equals(this.items, order.items) &&
        Objects.equals(this.createdAt, order.createdAt) &&
        Objects.equals(this.updatedAt, order.updatedAt) &&
        Objects.equals(this.paymentMethod, order.paymentMethod) &&
        Objects.equals(this.roomLabel, order.roomLabel) &&
        Objects.equals(this.printWarning, order.printWarning) &&
        Objects.equals(this.guestAccessToken, order.guestAccessToken);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, number, closedAt, spaAppointmentId, voids, tableId, bookingId, guestName, status, openedByUserId, openedByEmail, openedByName, total, note, items, createdAt, updatedAt, paymentMethod, roomLabel, printWarning, guestAccessToken);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class Order {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    number: ").append(toIndentedString(number)).append("\n");
    sb.append("    closedAt: ").append(toIndentedString(closedAt)).append("\n");
    sb.append("    spaAppointmentId: ").append(toIndentedString(spaAppointmentId)).append("\n");
    sb.append("    voids: ").append(toIndentedString(voids)).append("\n");
    sb.append("    tableId: ").append(toIndentedString(tableId)).append("\n");
    sb.append("    bookingId: ").append(toIndentedString(bookingId)).append("\n");
    sb.append("    guestName: ").append(toIndentedString(guestName)).append("\n");
    sb.append("    status: ").append(toIndentedString(status)).append("\n");
    sb.append("    openedByUserId: ").append(toIndentedString(openedByUserId)).append("\n");
    sb.append("    openedByEmail: ").append(toIndentedString(openedByEmail)).append("\n");
    sb.append("    openedByName: ").append(toIndentedString(openedByName)).append("\n");
    sb.append("    total: ").append(toIndentedString(total)).append("\n");
    sb.append("    note: ").append(toIndentedString(note)).append("\n");
    sb.append("    items: ").append(toIndentedString(items)).append("\n");
    sb.append("    createdAt: ").append(toIndentedString(createdAt)).append("\n");
    sb.append("    updatedAt: ").append(toIndentedString(updatedAt)).append("\n");
    sb.append("    paymentMethod: ").append(toIndentedString(paymentMethod)).append("\n");
    sb.append("    roomLabel: ").append(toIndentedString(roomLabel)).append("\n");
    sb.append("    printWarning: ").append(toIndentedString(printWarning)).append("\n");
    sb.append("    guestAccessToken: ").append("[REDACTED]").append("\n");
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

