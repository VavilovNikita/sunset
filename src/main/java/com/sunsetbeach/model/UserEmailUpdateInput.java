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
 * Body of &#x60;PATCH /users/{id}/email&#x60;. Trimmed and stored in lower case.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class UserEmailUpdateInput {

  private String email;

  public UserEmailUpdateInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public UserEmailUpdateInput(String email) {
    this.email = com.sunsetbeach.util.NameText.strip(email);
  }

  public UserEmailUpdateInput email(String email) {
    this.email = com.sunsetbeach.util.NameText.strip(email);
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
    this.email = com.sunsetbeach.util.NameText.strip(email);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    UserEmailUpdateInput userEmailUpdateInput = (UserEmailUpdateInput) o;
    return Objects.equals(this.email, userEmailUpdateInput.email);
  }

  @Override
  public int hashCode() {
    return Objects.hash(email);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class UserEmailUpdateInput {\n");
    sb.append("    email: ").append(toIndentedString(email)).append("\n");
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

