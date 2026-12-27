package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.FolioPaymentMethod;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Body of &#x60;POST /bookings/{id}/folio-refunds&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class FolioRefundInput {

  private FolioPaymentMethod method;

  private String amount;

  private String reason;

  private String expectedCredit;

  public FolioRefundInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public FolioRefundInput(FolioPaymentMethod method, String amount, String reason, String expectedCredit) {
    this.method = method;
    this.amount = amount;
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
    this.expectedCredit = expectedCredit;
  }

  public FolioRefundInput method(FolioPaymentMethod method) {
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

  public FolioRefundInput amount(String amount) {
    this.amount = amount;
    return this;
  }

  /**
   * Decimal(10,2) as a string, greater than zero and at most `BookingFolio.creditBalance`.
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

  public FolioRefundInput reason(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
    return this;
  }

  /**
   * Get reason
   * @return reason
   */
  @NotNull @Size(min = 1, max = 300) 
  @JsonProperty("reason")
  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = com.sunsetbeach.util.NameText.strip(reason);
  }

  public FolioRefundInput expectedCredit(String expectedCredit) {
    this.expectedCredit = expectedCredit;
    return this;
  }

  /**
   * The `BookingFolio.creditBalance` that was on screen. When the credit is something else by now nothing is refunded and the answer is a 409 - so a refund whose answer was lost, sent again, can't pay the guest twice. 
   * @return expectedCredit
   */
  @NotNull 
  @JsonProperty("expectedCredit")
  public String getExpectedCredit() {
    return expectedCredit;
  }

  public void setExpectedCredit(String expectedCredit) {
    this.expectedCredit = expectedCredit;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    FolioRefundInput folioRefundInput = (FolioRefundInput) o;
    return Objects.equals(this.method, folioRefundInput.method) &&
        Objects.equals(this.amount, folioRefundInput.amount) &&
        Objects.equals(this.reason, folioRefundInput.reason) &&
        Objects.equals(this.expectedCredit, folioRefundInput.expectedCredit);
  }

  @Override
  public int hashCode() {
    return Objects.hash(method, amount, reason, expectedCredit);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class FolioRefundInput {\n");
    sb.append("    method: ").append(toIndentedString(method)).append("\n");
    sb.append("    amount: ").append(toIndentedString(amount)).append("\n");
    sb.append("    reason: ").append("[REDACTED]").append("\n");
    sb.append("    expectedCredit: ").append(toIndentedString(expectedCredit)).append("\n");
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

