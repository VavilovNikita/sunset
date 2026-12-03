package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.PayslipTemplateLine;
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
 * Body of &#x60;PUT /settings/payslip&#x60;. Replaces everything.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class PayslipSettingsInput {

  private String title;

  private String companyNameTh;

  private String addressTh;

  private String addressEn;

  @Valid
  private List<@Valid PayslipTemplateLine> incomeLines = new ArrayList<>();

  @Valid
  private List<@Valid PayslipTemplateLine> deductionLines = new ArrayList<>();

  public PayslipSettingsInput() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public PayslipSettingsInput(String title, String companyNameTh, String addressTh, String addressEn, List<@Valid PayslipTemplateLine> incomeLines, List<@Valid PayslipTemplateLine> deductionLines) {
    this.title = com.sunsetbeach.util.NameText.strip(title);
    this.companyNameTh = com.sunsetbeach.util.NameText.strip(companyNameTh);
    this.addressTh = com.sunsetbeach.util.NameText.strip(addressTh);
    this.addressEn = com.sunsetbeach.util.NameText.strip(addressEn);
    this.incomeLines = incomeLines;
    this.deductionLines = deductionLines;
  }

  public PayslipSettingsInput title(String title) {
    this.title = com.sunsetbeach.util.NameText.strip(title);
    return this;
  }

  /**
   * Get title
   * @return title
   */
  @NotNull @Size(min = 1, max = 120) 
  @JsonProperty("title")
  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = com.sunsetbeach.util.NameText.strip(title);
  }

  public PayslipSettingsInput companyNameTh(String companyNameTh) {
    this.companyNameTh = com.sunsetbeach.util.NameText.strip(companyNameTh);
    return this;
  }

  /**
   * Get companyNameTh
   * @return companyNameTh
   */
  @NotNull @Size(min = 1, max = 160) 
  @JsonProperty("companyNameTh")
  public String getCompanyNameTh() {
    return companyNameTh;
  }

  public void setCompanyNameTh(String companyNameTh) {
    this.companyNameTh = com.sunsetbeach.util.NameText.strip(companyNameTh);
  }

  public PayslipSettingsInput addressTh(String addressTh) {
    this.addressTh = com.sunsetbeach.util.NameText.strip(addressTh);
    return this;
  }

  /**
   * Get addressTh
   * @return addressTh
   */
  @NotNull @Size(min = 1, max = 300) 
  @JsonProperty("addressTh")
  public String getAddressTh() {
    return addressTh;
  }

  public void setAddressTh(String addressTh) {
    this.addressTh = com.sunsetbeach.util.NameText.strip(addressTh);
  }

  public PayslipSettingsInput addressEn(String addressEn) {
    this.addressEn = com.sunsetbeach.util.NameText.strip(addressEn);
    return this;
  }

  /**
   * Get addressEn
   * @return addressEn
   */
  @NotNull @Size(min = 1, max = 300) 
  @JsonProperty("addressEn")
  public String getAddressEn() {
    return addressEn;
  }

  public void setAddressEn(String addressEn) {
    this.addressEn = com.sunsetbeach.util.NameText.strip(addressEn);
  }

  public PayslipSettingsInput incomeLines(List<@Valid PayslipTemplateLine> incomeLines) {
    this.incomeLines = incomeLines;
    return this;
  }

  public PayslipSettingsInput addIncomeLinesItem(PayslipTemplateLine incomeLinesItem) {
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
  @NotNull @Valid @Size(min = 1, max = 20) 
  @JsonProperty("incomeLines")
  public List<@Valid PayslipTemplateLine> getIncomeLines() {
    return incomeLines;
  }

  public void setIncomeLines(List<@Valid PayslipTemplateLine> incomeLines) {
    this.incomeLines = incomeLines;
  }

  public PayslipSettingsInput deductionLines(List<@Valid PayslipTemplateLine> deductionLines) {
    this.deductionLines = deductionLines;
    return this;
  }

  public PayslipSettingsInput addDeductionLinesItem(PayslipTemplateLine deductionLinesItem) {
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
  @NotNull @Valid @Size(min = 1, max = 20) 
  @JsonProperty("deductionLines")
  public List<@Valid PayslipTemplateLine> getDeductionLines() {
    return deductionLines;
  }

  public void setDeductionLines(List<@Valid PayslipTemplateLine> deductionLines) {
    this.deductionLines = deductionLines;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PayslipSettingsInput payslipSettingsInput = (PayslipSettingsInput) o;
    return Objects.equals(this.title, payslipSettingsInput.title) &&
        Objects.equals(this.companyNameTh, payslipSettingsInput.companyNameTh) &&
        Objects.equals(this.addressTh, payslipSettingsInput.addressTh) &&
        Objects.equals(this.addressEn, payslipSettingsInput.addressEn) &&
        Objects.equals(this.incomeLines, payslipSettingsInput.incomeLines) &&
        Objects.equals(this.deductionLines, payslipSettingsInput.deductionLines);
  }

  @Override
  public int hashCode() {
    return Objects.hash(title, companyNameTh, addressTh, addressEn, incomeLines, deductionLines);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class PayslipSettingsInput {\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    companyNameTh: ").append(toIndentedString(companyNameTh)).append("\n");
    sb.append("    addressTh: ").append(toIndentedString(addressTh)).append("\n");
    sb.append("    addressEn: ").append(toIndentedString(addressEn)).append("\n");
    sb.append("    incomeLines: ").append(toIndentedString(incomeLines)).append("\n");
    sb.append("    deductionLines: ").append(toIndentedString(deductionLines)).append("\n");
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

