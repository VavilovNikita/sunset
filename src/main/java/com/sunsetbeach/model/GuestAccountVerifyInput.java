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
 * Body of &#x60;POST /guest-auth/verify&#x60;.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class GuestAccountVerifyInput {

  private String token;

  private String password;

  public GuestAccountVerifyInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public GuestAccountVerifyInput(String token) {
    this.token = token;
  }

  public GuestAccountVerifyInput token(String token) {
    this.token = token;
    return this;
  }

  /**
   * Get token
   * @return token
   */
  @NotNull 
  @JsonProperty("token")
  public String getToken() {
    return token;
  }

  public void setToken(String token) {
    this.token = token;
  }

  public GuestAccountVerifyInput password(String password) {
    this.password = password;
    return this;
  }

  /**
   * The password of the account from now on, chosen by whoever opened the emailed link. It replaces the one typed at registration, because anybody can register somebody else's address: only the link proves who owns the mailbox. The site always sends it. Omitted keeps the registration password. 
   * @return password
   */
  @Size(min = 8, max = 200) 
  @JsonProperty("password")
  public String getPassword() {
    return password;
  }

  public void setPassword(String password) {
    this.password = password;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    GuestAccountVerifyInput guestAccountVerifyInput = (GuestAccountVerifyInput) o;
    return Objects.equals(this.token, guestAccountVerifyInput.token) &&
        Objects.equals(this.password, guestAccountVerifyInput.password);
  }

  @Override
  public int hashCode() {
    return Objects.hash(token, password);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class GuestAccountVerifyInput {\n");
    sb.append("    token: ").append(toIndentedString(token)).append("\n");
    sb.append("    password: ").append("[REDACTED]").append("\n");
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

