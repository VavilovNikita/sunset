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
 * RelocationUndoQuote
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class RelocationUndoQuote {

  private String currentTotalPrice;

  private String newTotalPrice;

  private Boolean reopensPaid;

  private String paidWarning;

  public RelocationUndoQuote() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public RelocationUndoQuote(String currentTotalPrice, String newTotalPrice) {
    this.currentTotalPrice = currentTotalPrice;
    this.newTotalPrice = newTotalPrice;
  }

  public RelocationUndoQuote currentTotalPrice(String currentTotalPrice) {
    this.currentTotalPrice = currentTotalPrice;
    return this;
  }

  /**
   * The whole booking's total now, decimal(10,2) as a string.
   * @return currentTotalPrice
   */
  @NotNull 
  @JsonProperty("currentTotalPrice")
  public String getCurrentTotalPrice() {
    return currentTotalPrice;
  }

  public void setCurrentTotalPrice(String currentTotalPrice) {
    this.currentTotalPrice = currentTotalPrice;
  }

  public RelocationUndoQuote newTotalPrice(String newTotalPrice) {
    this.newTotalPrice = newTotalPrice;
    return this;
  }

  /**
   * Its total after the undo, decimal(10,2) as a string.
   * @return newTotalPrice
   */
  @NotNull 
  @JsonProperty("newTotalPrice")
  public String getNewTotalPrice() {
    return newTotalPrice;
  }

  public void setNewTotalPrice(String newTotalPrice) {
    this.newTotalPrice = newTotalPrice;
  }

  public RelocationUndoQuote reopensPaid(Boolean reopensPaid) {
    this.reopensPaid = reopensPaid;
    return this;
  }

  /**
   * As `RepriceQuote.reopensPaid`.
   * @return reopensPaid
   */
  
  @JsonProperty("reopensPaid")
  public Boolean getReopensPaid() {
    return reopensPaid;
  }

  public void setReopensPaid(Boolean reopensPaid) {
    this.reopensPaid = reopensPaid;
  }

  public RelocationUndoQuote paidWarning(String paidWarning) {
    this.paidWarning = paidWarning;
    return this;
  }

  /**
   * As `RepriceQuote.paidWarning`.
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
    RelocationUndoQuote relocationUndoQuote = (RelocationUndoQuote) o;
    return Objects.equals(this.currentTotalPrice, relocationUndoQuote.currentTotalPrice) &&
        Objects.equals(this.newTotalPrice, relocationUndoQuote.newTotalPrice) &&
        Objects.equals(this.reopensPaid, relocationUndoQuote.reopensPaid) &&
        Objects.equals(this.paidWarning, relocationUndoQuote.paidWarning);
  }

  @Override
  public int hashCode() {
    return Objects.hash(currentTotalPrice, newTotalPrice, reopensPaid, paidWarning);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class RelocationUndoQuote {\n");
    sb.append("    currentTotalPrice: ").append(toIndentedString(currentTotalPrice)).append("\n");
    sb.append("    newTotalPrice: ").append(toIndentedString(newTotalPrice)).append("\n");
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

