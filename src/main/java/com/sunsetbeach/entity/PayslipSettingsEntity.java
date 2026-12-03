package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** The single row of payslip template texts (V171) - id is always {@link #SINGLETON_ID}, seeded, only updated. */
@Entity
@Table(name = "PayslipSettings")
public class PayslipSettingsEntity {

    public static final int SINGLETON_ID = 1;

    @Id
    private Integer id;

    private String title;

    private String companyNameTh;

    private String addressTh;

    private String addressEn;

    @UtcUpdateTimestamp
    private LocalDateTime updatedAt;

    public Integer getId() { return id; }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getCompanyNameTh() { return companyNameTh; }

    public void setCompanyNameTh(String companyNameTh) { this.companyNameTh = companyNameTh; }

    public String getAddressTh() { return addressTh; }

    public void setAddressTh(String addressTh) { this.addressTh = addressTh; }

    public String getAddressEn() { return addressEn; }

    public void setAddressEn(String addressEn) { this.addressEn = addressEn; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
