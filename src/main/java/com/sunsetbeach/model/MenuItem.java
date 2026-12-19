package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.sunsetbeach.model.MenuDepartment;
import java.time.OffsetDateTime;
import java.util.Arrays;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.format.annotation.DateTimeFormat;
import java.util.NoSuchElementException;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * MenuItem
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class MenuItem {

  private String id;

  private String name;

  private String description;

  private String category;

  private MenuDepartment department;

  private String price;

  private Boolean isAvailable;

  private JsonNullable<@Min(1) Integer> durationMinutes = JsonNullable.<Integer>undefined();

  private JsonNullable<String> imagePath = JsonNullable.<String>undefined();

  private JsonNullable<String> imageCredit = JsonNullable.<String>undefined();

  private JsonNullable<String> imageLicense = JsonNullable.<String>undefined();

  private JsonNullable<String> imageSourceUrl = JsonNullable.<String>undefined();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime createdAt;

  public MenuItem() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public MenuItem(String id, String name, String description, String category, MenuDepartment department, String price, Boolean isAvailable, OffsetDateTime createdAt) {
    this.id = id;
    this.name = name;
    this.description = description;
    this.category = category;
    this.department = department;
    this.price = price;
    this.isAvailable = isAvailable;
    this.createdAt = createdAt;
  }

  public MenuItem id(String id) {
    this.id = id;
    return this;
  }

  /**
   * Get id
   * @return id
   */
  @NotNull 
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public MenuItem name(String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull 
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public MenuItem description(String description) {
    this.description = description;
    return this;
  }

  /**
   * Get description
   * @return description
   */
  @NotNull 
  @JsonProperty("description")
  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public MenuItem category(String category) {
    this.category = category;
    return this;
  }

  /**
   * Get category
   * @return category
   */
  @NotNull 
  @JsonProperty("category")
  public String getCategory() {
    return category;
  }

  public void setCategory(String category) {
    this.category = category;
  }

  public MenuItem department(MenuDepartment department) {
    this.department = department;
    return this;
  }

  /**
   * Get department
   * @return department
   */
  @NotNull @Valid 
  @JsonProperty("department")
  public MenuDepartment getDepartment() {
    return department;
  }

  public void setDepartment(MenuDepartment department) {
    this.department = department;
  }

  public MenuItem price(String price) {
    this.price = price;
    return this;
  }

  /**
   * Decimal(10,2) rendered as a string, e.g. `\"250.00\"` — same convention as `Room.basePrice`.
   * @return price
   */
  @NotNull 
  @JsonProperty("price")
  public String getPrice() {
    return price;
  }

  public void setPrice(String price) {
    this.price = price;
  }

  public MenuItem isAvailable(Boolean isAvailable) {
    this.isAvailable = isAvailable;
    return this;
  }

  /**
   * Get isAvailable
   * @return isAvailable
   */
  @NotNull 
  @JsonProperty("isAvailable")
  public Boolean getIsAvailable() {
    return isAvailable;
  }

  public void setIsAvailable(Boolean isAvailable) {
    this.isAvailable = isAvailable;
  }

  public MenuItem durationMinutes(Integer durationMinutes) {
    this.durationMinutes = JsonNullable.of(durationMinutes);
    return this;
  }

  /**
   * Minutes a scheduled treatment takes - null for every ordinary food/drink item. Copied onto `SpaAppointment.durationMinutes` at the moment an appointment is created, not read live afterward - the same \"agreed terms are frozen\" precedent as `BookingSegmentNightlyRate`, so editing this later never reflows an appointment already on the grid. Not listed under `required`: the codegen's `JsonNullable<T>` unwrapping makes a generated `@NotNull` on a `nullable: true` + `required` property reject the very null most rows need - see `RoomUnitPositionInput`'s own comment. 
   * minimum: 1
   * @return durationMinutes
   */
  @Min(1) 
  @JsonProperty("durationMinutes")
  public JsonNullable<@Min(1) Integer> getDurationMinutes() {
    return durationMinutes;
  }

  public void setDurationMinutes(JsonNullable<Integer> durationMinutes) {
    this.durationMinutes = durationMinutes;
  }

  public MenuItem imagePath(String imagePath) {
    this.imagePath = JsonNullable.of(imagePath);
    return this;
  }

  /**
   * Public path of the item's photo (`/uploads/menu/{id}/...`), absent when it has none. Shown to guests, so the file is public. 
   * @return imagePath
   */
  
  @JsonProperty("imagePath")
  public JsonNullable<String> getImagePath() {
    return imagePath;
  }

  public void setImagePath(JsonNullable<String> imagePath) {
    this.imagePath = imagePath;
  }

  public MenuItem imageCredit(String imageCredit) {
    this.imageCredit = JsonNullable.of(imageCredit);
    return this;
  }

  /**
   * Author of a found photo. Absent for the hotel's own photo.
   * @return imageCredit
   */
  
  @JsonProperty("imageCredit")
  public JsonNullable<String> getImageCredit() {
    return imageCredit;
  }

  public void setImageCredit(JsonNullable<String> imageCredit) {
    this.imageCredit = imageCredit;
  }

  public MenuItem imageLicense(String imageLicense) {
    this.imageLicense = JsonNullable.of(imageLicense);
    return this;
  }

  /**
   * Licence of a found photo (\"CC BY 2.0\", \"Unsplash License\"). The guest page shows the credit only where the licence requires attribution.
   * @return imageLicense
   */
  
  @JsonProperty("imageLicense")
  public JsonNullable<String> getImageLicense() {
    return imageLicense;
  }

  public void setImageLicense(JsonNullable<String> imageLicense) {
    this.imageLicense = imageLicense;
  }

  public MenuItem imageSourceUrl(String imageSourceUrl) {
    this.imageSourceUrl = JsonNullable.of(imageSourceUrl);
    return this;
  }

  /**
   * Page the photo was found on.
   * @return imageSourceUrl
   */
  
  @JsonProperty("imageSourceUrl")
  public JsonNullable<String> getImageSourceUrl() {
    return imageSourceUrl;
  }

  public void setImageSourceUrl(JsonNullable<String> imageSourceUrl) {
    this.imageSourceUrl = imageSourceUrl;
  }

  public MenuItem createdAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
    return this;
  }

  /**
   * Get createdAt
   * @return createdAt
   */
  @NotNull @Valid 
  @JsonProperty("createdAt")
  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(OffsetDateTime createdAt) {
    this.createdAt = createdAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    MenuItem menuItem = (MenuItem) o;
    return Objects.equals(this.id, menuItem.id) &&
        Objects.equals(this.name, menuItem.name) &&
        Objects.equals(this.description, menuItem.description) &&
        Objects.equals(this.category, menuItem.category) &&
        Objects.equals(this.department, menuItem.department) &&
        Objects.equals(this.price, menuItem.price) &&
        Objects.equals(this.isAvailable, menuItem.isAvailable) &&
        equalsNullable(this.durationMinutes, menuItem.durationMinutes) &&
        equalsNullable(this.imagePath, menuItem.imagePath) &&
        equalsNullable(this.imageCredit, menuItem.imageCredit) &&
        equalsNullable(this.imageLicense, menuItem.imageLicense) &&
        equalsNullable(this.imageSourceUrl, menuItem.imageSourceUrl) &&
        Objects.equals(this.createdAt, menuItem.createdAt);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, description, category, department, price, isAvailable, hashCodeNullable(durationMinutes), hashCodeNullable(imagePath), hashCodeNullable(imageCredit), hashCodeNullable(imageLicense), hashCodeNullable(imageSourceUrl), createdAt);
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
    sb.append("class MenuItem {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    category: ").append(toIndentedString(category)).append("\n");
    sb.append("    department: ").append(toIndentedString(department)).append("\n");
    sb.append("    price: ").append(toIndentedString(price)).append("\n");
    sb.append("    isAvailable: ").append(toIndentedString(isAvailable)).append("\n");
    sb.append("    durationMinutes: ").append(toIndentedString(durationMinutes)).append("\n");
    sb.append("    imagePath: ").append(toIndentedString(imagePath)).append("\n");
    sb.append("    imageCredit: ").append(toIndentedString(imageCredit)).append("\n");
    sb.append("    imageLicense: ").append(toIndentedString(imageLicense)).append("\n");
    sb.append("    imageSourceUrl: ").append(toIndentedString(imageSourceUrl)).append("\n");
    sb.append("    createdAt: ").append(toIndentedString(createdAt)).append("\n");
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

