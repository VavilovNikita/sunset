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
 * Body of &#x60;POST /public/contact&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class ContactMessageInput {

  private String name;

  private String email;

  private String message;

  public ContactMessageInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ContactMessageInput(String name, String email, String message) {
    this.name = com.sunsetbeach.util.NameText.strip(name);
    this.email = email;
    this.message = com.sunsetbeach.util.NameText.strip(message);
  }

  public ContactMessageInput name(String name) {
    this.name = com.sunsetbeach.util.NameText.strip(name);
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull @Size(min = 1, max = 100) 
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = com.sunsetbeach.util.NameText.strip(name);
  }

  public ContactMessageInput email(String email) {
    this.email = email;
    return this;
  }

  /**
   * Get email
   * @return email
   */
  @NotNull @Size(max = 200) @jakarta.validation.constraints.Email 
  @JsonProperty("email")
  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public ContactMessageInput message(String message) {
    this.message = com.sunsetbeach.util.NameText.strip(message);
    return this;
  }

  /**
   * Get message
   * @return message
   */
  @NotNull @Size(min = 1, max = 4000) 
  @JsonProperty("message")
  public String getMessage() {
    return message;
  }

  public void setMessage(String message) {
    this.message = com.sunsetbeach.util.NameText.strip(message);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ContactMessageInput contactMessageInput = (ContactMessageInput) o;
    return Objects.equals(this.name, contactMessageInput.name) &&
        Objects.equals(this.email, contactMessageInput.email) &&
        Objects.equals(this.message, contactMessageInput.message);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, email, message);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ContactMessageInput {\n");
    sb.append("    name: ").append("[REDACTED]").append("\n");
    sb.append("    email: ").append("[REDACTED]").append("\n");
    sb.append("    message: ").append("[REDACTED]").append("\n");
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

