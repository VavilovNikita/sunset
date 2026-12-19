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
 * MenuItemImageFromUrlInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class MenuItemImageFromUrlInput {

  private String imageUrl;

  private String credit;

  private String license;

  private String sourceUrl;

  public MenuItemImageFromUrlInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public MenuItemImageFromUrlInput(String imageUrl) {
    this.imageUrl = imageUrl;
  }

  public MenuItemImageFromUrlInput imageUrl(String imageUrl) {
    this.imageUrl = imageUrl;
    return this;
  }

  /**
   * `https` link to the image file itself, on a host of `app.menu-images.allowed-hosts`.
   * @return imageUrl
   */
  @NotNull @Size(max = 1000) 
  @JsonProperty("imageUrl")
  public String getImageUrl() {
    return imageUrl;
  }

  public void setImageUrl(String imageUrl) {
    this.imageUrl = imageUrl;
  }

  public MenuItemImageFromUrlInput credit(String credit) {
    this.credit = credit;
    return this;
  }

  /**
   * Get credit
   * @return credit
   */
  @Size(max = 200) 
  @JsonProperty("credit")
  public String getCredit() {
    return credit;
  }

  public void setCredit(String credit) {
    this.credit = credit;
  }

  public MenuItemImageFromUrlInput license(String license) {
    this.license = license;
    return this;
  }

  /**
   * Get license
   * @return license
   */
  @Size(max = 60) 
  @JsonProperty("license")
  public String getLicense() {
    return license;
  }

  public void setLicense(String license) {
    this.license = license;
  }

  public MenuItemImageFromUrlInput sourceUrl(String sourceUrl) {
    this.sourceUrl = sourceUrl;
    return this;
  }

  /**
   * Get sourceUrl
   * @return sourceUrl
   */
  @Size(max = 500) 
  @JsonProperty("sourceUrl")
  public String getSourceUrl() {
    return sourceUrl;
  }

  public void setSourceUrl(String sourceUrl) {
    this.sourceUrl = sourceUrl;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    MenuItemImageFromUrlInput menuItemImageFromUrlInput = (MenuItemImageFromUrlInput) o;
    return Objects.equals(this.imageUrl, menuItemImageFromUrlInput.imageUrl) &&
        Objects.equals(this.credit, menuItemImageFromUrlInput.credit) &&
        Objects.equals(this.license, menuItemImageFromUrlInput.license) &&
        Objects.equals(this.sourceUrl, menuItemImageFromUrlInput.sourceUrl);
  }

  @Override
  public int hashCode() {
    return Objects.hash(imageUrl, credit, license, sourceUrl);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class MenuItemImageFromUrlInput {\n");
    sb.append("    imageUrl: ").append(toIndentedString(imageUrl)).append("\n");
    sb.append("    credit: ").append(toIndentedString(credit)).append("\n");
    sb.append("    license: ").append(toIndentedString(license)).append("\n");
    sb.append("    sourceUrl: ").append(toIndentedString(sourceUrl)).append("\n");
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

