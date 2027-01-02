package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * MenuCategoryOrderInput
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class MenuCategoryOrderInput {

  @Valid
  private List<String> categories = new ArrayList<>();

  public MenuCategoryOrderInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public MenuCategoryOrderInput(List<String> categories) {
    this.categories = categories;
  }

  public MenuCategoryOrderInput categories(List<String> categories) {
    this.categories = categories;
    return this;
  }

  public MenuCategoryOrderInput addCategoriesItem(String categoriesItem) {
    if (this.categories == null) {
      this.categories = new ArrayList<>();
    }
    this.categories.add(categoriesItem);
    return this;
  }

  /**
   * Category names as they are on the items, first to last. Each once; one no item has is a 400.
   * @return categories
   */
  @NotNull @Size(min = 1, max = 200) 
  @JsonProperty("categories")
  public List<String> getCategories() {
    return categories;
  }

  public void setCategories(List<String> categories) {
    this.categories = categories;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    MenuCategoryOrderInput menuCategoryOrderInput = (MenuCategoryOrderInput) o;
    return Objects.equals(this.categories, menuCategoryOrderInput.categories);
  }

  @Override
  public int hashCode() {
    return Objects.hash(categories);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class MenuCategoryOrderInput {\n");
    sb.append("    categories: ").append(toIndentedString(categories)).append("\n");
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

