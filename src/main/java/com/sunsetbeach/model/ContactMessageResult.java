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
 * Response of &#x60;POST /public/contact&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class ContactMessageResult {

  private Boolean sent;

  public ContactMessageResult() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ContactMessageResult(Boolean sent) {
    this.sent = sent;
  }

  public ContactMessageResult sent(Boolean sent) {
    this.sent = sent;
    return this;
  }

  /**
   * Always true - a message that could not be sent is a 503.
   * @return sent
   */
  @NotNull 
  @JsonProperty("sent")
  public Boolean getSent() {
    return sent;
  }

  public void setSent(Boolean sent) {
    this.sent = sent;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ContactMessageResult contactMessageResult = (ContactMessageResult) o;
    return Objects.equals(this.sent, contactMessageResult.sent);
  }

  @Override
  public int hashCode() {
    return Objects.hash(sent);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ContactMessageResult {\n");
    sb.append("    sent: ").append(toIndentedString(sent)).append("\n");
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

