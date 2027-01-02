package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.JobFunction;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.StaffArea;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import java.util.NoSuchElementException;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * Body of &#x60;userCreateSchema&#x60;. &#x60;email&#x60;/&#x60;password&#x60; are optional together - send both to create a login-capable account, or neither to create one that cannot authenticate at all (for staff who exist so the roster/attendance/pay-rate records have someone to point at, but never sign in - a cook or a housekeeper, say). Sending exactly one of the two is a 400 (&#x60;UserService&#x60; validates the pairing manually - see its own comment for why this can&#39;t be expressed as &#x60;required&#x60; in this schema). &#x60;name&#x60; is required either way. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class UserCreateInput {

  private String name;

  private JsonNullable<@Size(max = 200) String> fullName = JsonNullable.<String>undefined();

  private String email;

  private String password;

  private Role role;

  private Boolean overtimeEligible = true;

  private Integer enrollmentNumber;

  private StaffArea staffArea;

  @Valid
  private List<JobFunction> functions = new ArrayList<>();

  public UserCreateInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public UserCreateInput(String name) {
    this.name = com.sunsetbeach.util.NameText.strip(name);
  }

  public UserCreateInput name(String name) {
    this.name = com.sunsetbeach.util.NameText.strip(name);
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull @Size(min = 1, max = 120) 
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = com.sunsetbeach.util.NameText.strip(name);
  }

  public UserCreateInput fullName(String fullName) {
    this.fullName = JsonNullable.of(fullName);
    return this;
  }

  /**
   * See `User`'s own description. Omit (or send blank) to leave unset; set later via `PATCH /users/{id}/full-name`.
   * @return fullName
   */
  @Size(max = 200) 
  @JsonProperty("fullName")
  public JsonNullable<@Size(max = 200) String> getFullName() {
    return fullName;
  }

  public void setFullName(JsonNullable<String> fullName) {
    this.fullName = fullName;
  }

  public UserCreateInput email(String email) {
    this.email = email;
    return this;
  }

  /**
   * Get email
   * @return email
   */
  @jakarta.validation.constraints.Email(message = "Invalid email")
  @JsonProperty("email")
  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public UserCreateInput password(String password) {
    this.password = password;
    return this;
  }

  /**
   * Hashed with bcrypt (cost 10) before storage; never stored or returned in plaintext.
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

  public UserCreateInput role(Role role) {
    this.role = role;
    return this;
  }

  /**
   * Get role
   * @return role
   */
  @Valid 
  @JsonProperty("role")
  public Role getRole() {
    return role;
  }

  public void setRole(Role role) {
    this.role = role;
  }

  public UserCreateInput overtimeEligible(Boolean overtimeEligible) {
    this.overtimeEligible = overtimeEligible;
    return this;
  }

  /**
   * See `User`'s own description. Defaults to `true` - the known exceptions are set individually, at creation or later via `PATCH /users/{id}/overtime-eligibility`.
   * @return overtimeEligible
   */
  
  @JsonProperty("overtimeEligible")
  public Boolean getOvertimeEligible() {
    return overtimeEligible;
  }

  public void setOvertimeEligible(Boolean overtimeEligible) {
    this.overtimeEligible = overtimeEligible;
  }

  public UserCreateInput enrollmentNumber(Integer enrollmentNumber) {
    this.enrollmentNumber = enrollmentNumber;
    return this;
  }

  /**
   * See `User`'s own description. Omit for staff who don't punch a terminal; set later via `PATCH /users/{id}/enrollment-number` once known.
   * @return enrollmentNumber
   */
  
  @JsonProperty("enrollmentNumber")
  public Integer getEnrollmentNumber() {
    return enrollmentNumber;
  }

  public void setEnrollmentNumber(Integer enrollmentNumber) {
    this.enrollmentNumber = enrollmentNumber;
  }

  public UserCreateInput staffArea(StaffArea staffArea) {
    this.staffArea = staffArea;
    return this;
  }

  /**
   * Get staffArea
   * @return staffArea
   */
  @Valid 
  @JsonProperty("staffArea")
  public StaffArea getStaffArea() {
    return staffArea;
  }

  public void setStaffArea(StaffArea staffArea) {
    this.staffArea = staffArea;
  }

  public UserCreateInput functions(List<JobFunction> functions) {
    this.functions = functions;
    return this;
  }

  public UserCreateInput addFunctionsItem(JobFunction functionsItem) {
    if (this.functions == null) {
      this.functions = new ArrayList<>();
    }
    this.functions.add(functionsItem);
    return this;
  }

  /**
   * Job functions to start with; omitted or empty = none. `HR` while somebody active holds it is a 409, as in `PATCH /users/{id}/functions`.
   * @return functions
   */
  @Valid 
  @JsonProperty("functions")
  public List<JobFunction> getFunctions() {
    return functions;
  }

  public void setFunctions(List<JobFunction> functions) {
    this.functions = functions;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    UserCreateInput userCreateInput = (UserCreateInput) o;
    return Objects.equals(this.name, userCreateInput.name) &&
        equalsNullable(this.fullName, userCreateInput.fullName) &&
        Objects.equals(this.email, userCreateInput.email) &&
        Objects.equals(this.password, userCreateInput.password) &&
        Objects.equals(this.role, userCreateInput.role) &&
        Objects.equals(this.overtimeEligible, userCreateInput.overtimeEligible) &&
        Objects.equals(this.enrollmentNumber, userCreateInput.enrollmentNumber) &&
        Objects.equals(this.staffArea, userCreateInput.staffArea) &&
        Objects.equals(this.functions, userCreateInput.functions);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, hashCodeNullable(fullName), email, password, role, overtimeEligible, enrollmentNumber, staffArea, functions);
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
    sb.append("class UserCreateInput {\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    fullName: ").append(toIndentedString(fullName)).append("\n");
    sb.append("    email: ").append(toIndentedString(email)).append("\n");
    sb.append("    password: ").append(toIndentedString(password)).append("\n");
    sb.append("    role: ").append(toIndentedString(role)).append("\n");
    sb.append("    overtimeEligible: ").append(toIndentedString(overtimeEligible)).append("\n");
    sb.append("    enrollmentNumber: ").append(toIndentedString(enrollmentNumber)).append("\n");
    sb.append("    staffArea: ").append(toIndentedString(staffArea)).append("\n");
    sb.append("    functions: ").append(toIndentedString(functions)).append("\n");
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

