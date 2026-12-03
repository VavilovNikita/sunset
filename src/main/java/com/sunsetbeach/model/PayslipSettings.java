package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipTemplateLine;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * The template a new payslip copies. Texts as the hotel prints them (Thai name and address, English address, title). 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipSettings {

  private String title;

  private String companyNameTh;

  private String addressTh;

  private String addressEn;

  @Valid
  private List<@Valid PayslipTemplateLine> incomeLines = new ArrayList<>();

  @Valid
  private List<@Valid PayslipTemplateLine> deductionLines = new ArrayList<>();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private OffsetDateTime updatedAt;

  public PayslipSettings() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipSettings(String title, String companyNameTh, String addressTh, String addressEn, List<@Valid PayslipTemplateLine> incomeLines, List<@Valid PayslipTemplateLine> deductionLines, OffsetDateTime updatedAt) {
    this.title = title;
    this.companyNameTh = companyNameTh;
    this.addressTh = addressTh;
    this.addressEn = addressEn;
    this.incomeLines = incomeLines;
    this.deductionLines = deductionLines;
    this.updatedAt = updatedAt;
  }

  public PayslipSettings title(String title) {
    this.title = title;
    return this;
  }

  /**
   * Get title
   * @return title
   */
  @NotNull 
  @JsonProperty("title")
  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public PayslipSettings companyNameTh(String companyNameTh) {
    this.companyNameTh = companyNameTh;
    return this;
  }

  /**
   * Get companyNameTh
   * @return companyNameTh
   */
  @NotNull 
  @JsonProperty("companyNameTh")
  public String getCompanyNameTh() {
    return companyNameTh;
  }

  public void setCompanyNameTh(String companyNameTh) {
    this.companyNameTh = companyNameTh;
  }

  public PayslipSettings addressTh(String addressTh) {
    this.addressTh = addressTh;
    return this;
  }

  /**
   * Get addressTh
   * @return addressTh
   */
  @NotNull 
  @JsonProperty("addressTh")
  public String getAddressTh() {
    return addressTh;
  }

  public void setAddressTh(String addressTh) {
    this.addressTh = addressTh;
  }

  public PayslipSettings addressEn(String addressEn) {
    this.addressEn = addressEn;
    return this;
  }

  /**
   * Get addressEn
   * @return addressEn
   */
  @NotNull 
  @JsonProperty("addressEn")
  public String getAddressEn() {
    return addressEn;
  }

  public void setAddressEn(String addressEn) {
    this.addressEn = addressEn;
  }

  public PayslipSettings incomeLines(List<@Valid PayslipTemplateLine> incomeLines) {
    this.incomeLines = incomeLines;
    return this;
  }

  public PayslipSettings addIncomeLinesItem(PayslipTemplateLine incomeLinesItem) {
    if (this.incomeLines == null) {
      this.incomeLines = new ArrayList<>();
    }
    this.incomeLines.add(incomeLinesItem);
    return this;
  }

  /**
   * Get incomeLines
   * @return incomeLines
   */
  @NotNull @Valid 
  @JsonProperty("incomeLines")
  public List<@Valid PayslipTemplateLine> getIncomeLines() {
    return incomeLines;
  }

  public void setIncomeLines(List<@Valid PayslipTemplateLine> incomeLines) {
    this.incomeLines = incomeLines;
  }

  public PayslipSettings deductionLines(List<@Valid PayslipTemplateLine> deductionLines) {
    this.deductionLines = deductionLines;
    return this;
  }

  public PayslipSettings addDeductionLinesItem(PayslipTemplateLine deductionLinesItem) {
    if (this.deductionLines == null) {
      this.deductionLines = new ArrayList<>();
    }
    this.deductionLines.add(deductionLinesItem);
    return this;
  }

  /**
   * Get deductionLines
   * @return deductionLines
   */
  @NotNull @Valid 
  @JsonProperty("deductionLines")
  public List<@Valid PayslipTemplateLine> getDeductionLines() {
    return deductionLines;
  }

  public void setDeductionLines(List<@Valid PayslipTemplateLine> deductionLines) {
    this.deductionLines = deductionLines;
  }

  public PayslipSettings updatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
    return this;
  }

  /**
   * Get updatedAt
   * @return updatedAt
   */
  @NotNull @Valid 
  @JsonProperty("updatedAt")
  public OffsetDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(OffsetDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipSettings payslipSettings = (PayslipSettings) o;
    return Objects.equals(this.title, payslipSettings.title) &&
        Objects.equals(this.companyNameTh, payslipSettings.companyNameTh) &&
        Objects.equals(this.addressTh, payslipSettings.addressTh) &&
        Objects.equals(this.addressEn, payslipSettings.addressEn) &&
        Objects.equals(this.incomeLines, payslipSettings.incomeLines) &&
        Objects.equals(this.deductionLines, payslipSettings.deductionLines) &&
        Objects.equals(this.updatedAt, payslipSettings.updatedAt);
  }

  @Override
  public int hashCode() {
    return Objects.hash(title, companyNameTh, addressTh, addressEn, incomeLines, deductionLines, updatedAt);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipSettings {\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    companyNameTh: ").append(toIndentedString(companyNameTh)).append("\n");
    sb.append("    addressTh: ").append(toIndentedString(addressTh)).append("\n");
    sb.append("    addressEn: ").append(toIndentedString(addressEn)).append("\n");
    sb.append("    incomeLines: ").append(toIndentedString(incomeLines)).append("\n");
    sb.append("    deductionLines: ").append(toIndentedString(deductionLines)).append("\n");
    sb.append("    updatedAt: ").append(toIndentedString(updatedAt)).append("\n");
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

