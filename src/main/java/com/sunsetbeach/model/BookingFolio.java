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
 * What a booking has been charged, what has been collected, and what is still owed - computed on the fly by &#x60;BookingService&#x60; (&#x60;computeFolioBreakdown&#x60;), never stored. The one place \&quot;how much does this guest owe\&quot; is answered; &#x60;outstandingBalance&#x60; everywhere else is &#x60;balanceDue&#x60; here.  Charged: &#x60;roomTotal&#x60; (the nights stayed) + &#x60;earlyDepartureFee&#x60; + &#x60;overstayTotal&#x60; (the nights a checked-in guest stayed past check-out, &#x60;overstayNights&#x60; of them, each at the room type&#39;s price for that date, frozen when it accrued) + &#x60;roomChargesGross&#x60; (POS orders charged to the room) &#x3D; &#x60;folioTotal&#x60;. Collected: &#x60;paidTotal&#x60; (every &#x60;FolioPayment&#x60;), applied to the POS charges that were on the folio when the payment was taken, then to the room, then to the overstay (a charge made after the room was paid is owed - it never takes back money that already went to the room), plus &#x60;settledOutside&#x60; - the room amount not covered by folio payments on a booking marked &#x60;PAID&#x60; by hand (prepaid on an OTA, bank transfer: collected, just not through this system). &#x60;balanceDue&#x60; &#x3D; &#x60;folioTotal&#x60; - &#x60;paidTotal&#x60; - &#x60;settledOutside&#x60;, never below zero; &#x60;creditBalance&#x60; is what was collected beyond &#x60;folioTotal&#x60; (a stay shortened after it was paid, the deposit of a cancelled booking): what &#x60;POST .../folio-refunds&#x60; can give back. A &#x60;CANCELLED&#x60; booking owes nothing for the room - &#x60;roomTotal&#x60; and &#x60;earlyDepartureFee&#x60; still show what it was priced at, but neither counts in &#x60;folioTotal&#x60;. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class BookingFolio {

  private String roomTotal;

  private String earlyDepartureFee;

  private String roomChargesGross;

  private String roomChargesTotal;

  private String folioTotal;

  private String paidTotal;

  private String settledOutside;

  private String balanceDue;

  private String amountToMarkPaid;

  private String creditBalance;

  private Integer overstayNights;

  private Boolean overstayIncludesTonight;

  private String overstayTotal;

  private Integer roomChargeCount;

  private String roomCharged;

  private String vatRate;

  private String vatIncluded;

  public BookingFolio() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public BookingFolio(String roomTotal, String earlyDepartureFee, String roomChargesGross, String roomChargesTotal, String folioTotal, String paidTotal, String settledOutside, String balanceDue, String creditBalance, Integer overstayNights, Boolean overstayIncludesTonight, String overstayTotal, Integer roomChargeCount, String roomCharged, String vatRate, String vatIncluded) {
    this.roomTotal = roomTotal;
    this.earlyDepartureFee = earlyDepartureFee;
    this.roomChargesGross = roomChargesGross;
    this.roomChargesTotal = roomChargesTotal;
    this.folioTotal = folioTotal;
    this.paidTotal = paidTotal;
    this.settledOutside = settledOutside;
    this.balanceDue = balanceDue;
    this.creditBalance = creditBalance;
    this.overstayNights = overstayNights;
    this.overstayIncludesTonight = overstayIncludesTonight;
    this.overstayTotal = overstayTotal;
    this.roomChargeCount = roomChargeCount;
    this.roomCharged = roomCharged;
    this.vatRate = vatRate;
    this.vatIncluded = vatIncluded;
  }

  public BookingFolio roomTotal(String roomTotal) {
    this.roomTotal = roomTotal;
    return this;
  }

  /**
   * `Booking.totalPrice` - decimal(10,2) rendered as a string.
   * @return roomTotal
   */
  @NotNull 
  @JsonProperty("roomTotal")
  public String getRoomTotal() {
    return roomTotal;
  }

  public void setRoomTotal(String roomTotal) {
    this.roomTotal = roomTotal;
  }

  public BookingFolio earlyDepartureFee(String earlyDepartureFee) {
    this.earlyDepartureFee = earlyDepartureFee;
    return this;
  }

  /**
   * `Booking.earlyDepartureFee` - decimal(10,2) rendered as a string.
   * @return earlyDepartureFee
   */
  @NotNull 
  @JsonProperty("earlyDepartureFee")
  public String getEarlyDepartureFee() {
    return earlyDepartureFee;
  }

  public void setEarlyDepartureFee(String earlyDepartureFee) {
    this.earlyDepartureFee = earlyDepartureFee;
  }

  public BookingFolio roomChargesGross(String roomChargesGross) {
    this.roomChargesGross = roomChargesGross;
    return this;
  }

  /**
   * Sum of this booking's ROOM_CHARGE `Payment.amount` rows - decimal(10,2) rendered as a string. 
   * @return roomChargesGross
   */
  @NotNull 
  @JsonProperty("roomChargesGross")
  public String getRoomChargesGross() {
    return roomChargesGross;
  }

  public void setRoomChargesGross(String roomChargesGross) {
    this.roomChargesGross = roomChargesGross;
  }

  public BookingFolio roomChargesTotal(String roomChargesTotal) {
    this.roomChargesTotal = roomChargesTotal;
    return this;
  }

  /**
   * The POS room charges still uncollected: `roomChargesGross` minus the folio payments applied to them (see the schema description) - decimal(10,2) rendered as a string. What the \"owes for POS charges\" hints on a `PAID` booking read. 
   * @return roomChargesTotal
   */
  @NotNull 
  @JsonProperty("roomChargesTotal")
  public String getRoomChargesTotal() {
    return roomChargesTotal;
  }

  public void setRoomChargesTotal(String roomChargesTotal) {
    this.roomChargesTotal = roomChargesTotal;
  }

  public BookingFolio folioTotal(String folioTotal) {
    this.folioTotal = folioTotal;
    return this;
  }

  /**
   * Everything charged (see the schema description) - decimal(10,2) rendered as a string.
   * @return folioTotal
   */
  @NotNull 
  @JsonProperty("folioTotal")
  public String getFolioTotal() {
    return folioTotal;
  }

  public void setFolioTotal(String folioTotal) {
    this.folioTotal = folioTotal;
  }

  public BookingFolio paidTotal(String paidTotal) {
    this.paidTotal = paidTotal;
    return this;
  }

  /**
   * Sum of every `FolioPayment` - decimal(10,2) rendered as a string.
   * @return paidTotal
   */
  @NotNull 
  @JsonProperty("paidTotal")
  public String getPaidTotal() {
    return paidTotal;
  }

  public void setPaidTotal(String paidTotal) {
    this.paidTotal = paidTotal;
  }

  public BookingFolio settledOutside(String settledOutside) {
    this.settledOutside = settledOutside;
    return this;
  }

  /**
   * See the schema description - decimal(10,2) rendered as a string.
   * @return settledOutside
   */
  @NotNull 
  @JsonProperty("settledOutside")
  public String getSettledOutside() {
    return settledOutside;
  }

  public void setSettledOutside(String settledOutside) {
    this.settledOutside = settledOutside;
  }

  public BookingFolio balanceDue(String balanceDue) {
    this.balanceDue = balanceDue;
    return this;
  }

  /**
   * What is still to collect - decimal(10,2) rendered as a string.
   * @return balanceDue
   */
  @NotNull 
  @JsonProperty("balanceDue")
  public String getBalanceDue() {
    return balanceDue;
  }

  public void setBalanceDue(String balanceDue) {
    this.balanceDue = balanceDue;
  }

  public BookingFolio amountToMarkPaid(String amountToMarkPaid) {
    this.amountToMarkPaid = amountToMarkPaid;
    return this;
  }

  /**
   * The payment a change into `PAID` must carry (`BookingStatusInput.payment`): the balance as if the booking were not yet paid - the room plus POS room charges, minus what folio payments already cover. Equals `balanceDue` for a `NEW`/`CONFIRMED` booking; for a booking that is already `PAID` it is what `balanceDue` would be if it were not. A `CANCELLED` booking can't be marked `PAID` at all (it is never reinstated). Decimal(10,2) rendered as a string. 
   * @return amountToMarkPaid
   */
  
  @JsonProperty("amountToMarkPaid")
  public String getAmountToMarkPaid() {
    return amountToMarkPaid;
  }

  public void setAmountToMarkPaid(String amountToMarkPaid) {
    this.amountToMarkPaid = amountToMarkPaid;
  }

  public BookingFolio creditBalance(String creditBalance) {
    this.creditBalance = creditBalance;
    return this;
  }

  /**
   * Collected beyond what was charged - decimal(10,2) rendered as a string.
   * @return creditBalance
   */
  @NotNull 
  @JsonProperty("creditBalance")
  public String getCreditBalance() {
    return creditBalance;
  }

  public void setCreditBalance(String creditBalance) {
    this.creditBalance = creditBalance;
  }

  public BookingFolio overstayNights(Integer overstayNights) {
    this.overstayNights = overstayNights;
    return this;
  }

  /**
   * Nights charged as overstay (a `CHECKED_IN` guest past `checkOut`; tonight counts while they are still in the house). 0 for everyone else, and always 0 for a cancelled or no-show booking. Nights the stay was later extended over, or tonight when the guest checks out, are no longer charged. 
   * minimum: 0
   * @return overstayNights
   */
  @NotNull @Min(0) 
  @JsonProperty("overstayNights")
  public Integer getOverstayNights() {
    return overstayNights;
  }

  public void setOverstayNights(Integer overstayNights) {
    this.overstayNights = overstayNights;
  }

  public BookingFolio overstayIncludesTonight(Boolean overstayIncludesTonight) {
    this.overstayIncludesTonight = overstayIncludesTonight;
    return this;
  }

  /**
   * True when tonight's night is among `overstayNights` (so \"49 nights\" is \"48 past the due date + tonight\"). False once the guest has left, or before tonight's night has accrued.
   * @return overstayIncludesTonight
   */
  @NotNull 
  @JsonProperty("overstayIncludesTonight")
  public Boolean getOverstayIncludesTonight() {
    return overstayIncludesTonight;
  }

  public void setOverstayIncludesTonight(Boolean overstayIncludesTonight) {
    this.overstayIncludesTonight = overstayIncludesTonight;
  }

  public BookingFolio overstayTotal(String overstayTotal) {
    this.overstayTotal = overstayTotal;
    return this;
  }

  /**
   * The price of those nights - decimal(10,2) rendered as a string. Part of `folioTotal` and `balanceDue`.
   * @return overstayTotal
   */
  @NotNull 
  @JsonProperty("overstayTotal")
  public String getOverstayTotal() {
    return overstayTotal;
  }

  public void setOverstayTotal(String overstayTotal) {
    this.overstayTotal = overstayTotal;
  }

  public BookingFolio roomChargeCount(Integer roomChargeCount) {
    this.roomChargeCount = roomChargeCount;
    return this;
  }

  /**
   * Number of ROOM_CHARGE payments this stay has ever generated (a raw historical count, not \"how many are still unsettled\") - same count as `GET /bookings/{id}/pos-orders` would return entries. 
   * @return roomChargeCount
   */
  @NotNull 
  @JsonProperty("roomChargeCount")
  public Integer getRoomChargeCount() {
    return roomChargeCount;
  }

  public void setRoomChargeCount(Integer roomChargeCount) {
    this.roomChargeCount = roomChargeCount;
  }

  public BookingFolio roomCharged(String roomCharged) {
    this.roomCharged = roomCharged;
    return this;
  }

  /**
   * The room as it counts in `folioTotal`: `roomTotal` + `earlyDepartureFee`, or `0.00` when the room is not owed (a cancelled booking, a no-show, a past stay nobody arrived for) - decimal(10,2) rendered as a string. What the printed bill reads to say \"not charged\". 
   * @return roomCharged
   */
  @NotNull 
  @JsonProperty("roomCharged")
  public String getRoomCharged() {
    return roomCharged;
  }

  public void setRoomCharged(String roomCharged) {
    this.roomCharged = roomCharged;
  }

  public BookingFolio vatRate(String vatRate) {
    this.vatRate = vatRate;
    return this;
  }

  /**
   * The VAT rate in percent (`GET /settings/vat`, e.g. \"7.00\") `vatIncluded` was computed with - the stored rate at the moment of the request.
   * @return vatRate
   */
  @NotNull 
  @JsonProperty("vatRate")
  public String getVatRate() {
    return vatRate;
  }

  public void setVatRate(String vatRate) {
    this.vatRate = vatRate;
  }

  public BookingFolio vatIncluded(String vatIncluded) {
    this.vatIncluded = vatIncluded;
    return this;
  }

  /**
   * The VAT already inside `folioTotal` (`folioTotal × vatRate / (100 + vatRate)`, half-up to two decimals). Every price is VAT-inclusive: this is a breakdown for the guest's printed bill, never an addition. 
   * @return vatIncluded
   */
  @NotNull 
  @JsonProperty("vatIncluded")
  public String getVatIncluded() {
    return vatIncluded;
  }

  public void setVatIncluded(String vatIncluded) {
    this.vatIncluded = vatIncluded;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    BookingFolio bookingFolio = (BookingFolio) o;
    return Objects.equals(this.roomTotal, bookingFolio.roomTotal) &&
        Objects.equals(this.earlyDepartureFee, bookingFolio.earlyDepartureFee) &&
        Objects.equals(this.roomChargesGross, bookingFolio.roomChargesGross) &&
        Objects.equals(this.roomChargesTotal, bookingFolio.roomChargesTotal) &&
        Objects.equals(this.folioTotal, bookingFolio.folioTotal) &&
        Objects.equals(this.paidTotal, bookingFolio.paidTotal) &&
        Objects.equals(this.settledOutside, bookingFolio.settledOutside) &&
        Objects.equals(this.balanceDue, bookingFolio.balanceDue) &&
        Objects.equals(this.amountToMarkPaid, bookingFolio.amountToMarkPaid) &&
        Objects.equals(this.creditBalance, bookingFolio.creditBalance) &&
        Objects.equals(this.overstayNights, bookingFolio.overstayNights) &&
        Objects.equals(this.overstayIncludesTonight, bookingFolio.overstayIncludesTonight) &&
        Objects.equals(this.overstayTotal, bookingFolio.overstayTotal) &&
        Objects.equals(this.roomChargeCount, bookingFolio.roomChargeCount) &&
        Objects.equals(this.roomCharged, bookingFolio.roomCharged) &&
        Objects.equals(this.vatRate, bookingFolio.vatRate) &&
        Objects.equals(this.vatIncluded, bookingFolio.vatIncluded);
  }

  @Override
  public int hashCode() {
    return Objects.hash(roomTotal, earlyDepartureFee, roomChargesGross, roomChargesTotal, folioTotal, paidTotal, settledOutside, balanceDue, amountToMarkPaid, creditBalance, overstayNights, overstayIncludesTonight, overstayTotal, roomChargeCount, roomCharged, vatRate, vatIncluded);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class BookingFolio {\n");
    sb.append("    roomTotal: ").append(toIndentedString(roomTotal)).append("\n");
    sb.append("    earlyDepartureFee: ").append(toIndentedString(earlyDepartureFee)).append("\n");
    sb.append("    roomChargesGross: ").append(toIndentedString(roomChargesGross)).append("\n");
    sb.append("    roomChargesTotal: ").append(toIndentedString(roomChargesTotal)).append("\n");
    sb.append("    folioTotal: ").append(toIndentedString(folioTotal)).append("\n");
    sb.append("    paidTotal: ").append(toIndentedString(paidTotal)).append("\n");
    sb.append("    settledOutside: ").append(toIndentedString(settledOutside)).append("\n");
    sb.append("    balanceDue: ").append(toIndentedString(balanceDue)).append("\n");
    sb.append("    amountToMarkPaid: ").append(toIndentedString(amountToMarkPaid)).append("\n");
    sb.append("    creditBalance: ").append(toIndentedString(creditBalance)).append("\n");
    sb.append("    overstayNights: ").append(toIndentedString(overstayNights)).append("\n");
    sb.append("    overstayIncludesTonight: ").append(toIndentedString(overstayIncludesTonight)).append("\n");
    sb.append("    overstayTotal: ").append(toIndentedString(overstayTotal)).append("\n");
    sb.append("    roomChargeCount: ").append(toIndentedString(roomChargeCount)).append("\n");
    sb.append("    roomCharged: ").append(toIndentedString(roomCharged)).append("\n");
    sb.append("    vatRate: ").append(toIndentedString(vatRate)).append("\n");
    sb.append("    vatIncluded: ").append(toIndentedString(vatIncluded)).append("\n");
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

