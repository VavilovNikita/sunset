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
 * Body of &#x60;POST /guests/{id}/merge&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class GuestMergeInput {

  private String duplicateGuestId;

  public GuestMergeInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public GuestMergeInput(String duplicateGuestId) {
    this.duplicateGuestId = duplicateGuestId;
  }

  public GuestMergeInput duplicateGuestId(String duplicateGuestId) {
    this.duplicateGuestId = duplicateGuestId;
    return this;
  }

  /**
   * The card that goes into the other one and is deleted.
   * @return duplicateGuestId
   */
  @NotNull @Size(min = 1) 
  @JsonProperty("duplicateGuestId")
  public String getDuplicateGuestId() {
    return duplicateGuestId;
  }

  public void setDuplicateGuestId(String duplicateGuestId) {
    this.duplicateGuestId = duplicateGuestId;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    GuestMergeInput guestMergeInput = (GuestMergeInput) o;
    return Objects.equals(this.duplicateGuestId, guestMergeInput.duplicateGuestId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(duplicateGuestId);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class GuestMergeInput {\n");
    sb.append("    duplicateGuestId: ").append(toIndentedString(duplicateGuestId)).append("\n");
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

