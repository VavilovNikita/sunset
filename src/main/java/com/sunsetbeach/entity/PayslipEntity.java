package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.annotations.UuidGenerator;

/**
 * One employee's payslip for a month (V172), as it is printed. Every text on it is a copy taken when the slip
 * was made, so a later change to the user record or the template never alters it. {@code status} is DRAFT,
 * ISSUED or VOID - an issued slip is never edited or deleted. The amounts are in {@link PayslipLineEntity}.
 */
@Entity
@Table(name = "Payslip")
public class PayslipEntity {

    public static final String DRAFT = "DRAFT";
    public static final String ISSUED = "ISSUED";
    public static final String VOID = "VOID";

    @Id
    @UuidGenerator
    private String id;

    private String employeeUserId;

    /** {@code YYYY-MM}. */
    private String period;

    private String employeeName;

    private String department;

    private String position;

    private LocalDate joinDate;

    private String codeName;

    private String title;

    private String companyNameTh;

    private String addressTh;

    private String addressEn;

    private String status = DRAFT;

    private LocalDateTime issuedAt;

    private String issuedByUserId;

    private LocalDateTime voidedAt;

    private String voidedByUserId;

    private String voidReason;

    private String createdByUserId;

    private String updatedByUserId;

    @UtcCreationTimestamp
    private LocalDateTime createdAt;

    @UtcUpdateTimestamp
    private LocalDateTime updatedAt;

    public String getId() { return id; }

    public String getEmployeeUserId() { return employeeUserId; }

    public void setEmployeeUserId(String employeeUserId) { this.employeeUserId = employeeUserId; }

    public String getPeriod() { return period; }

    public void setPeriod(String period) { this.period = period; }

    public String getEmployeeName() { return employeeName; }

    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public String getDepartment() { return department; }

    public void setDepartment(String department) { this.department = department; }

    public String getPosition() { return position; }

    public void setPosition(String position) { this.position = position; }

    public LocalDate getJoinDate() { return joinDate; }

    public void setJoinDate(LocalDate joinDate) { this.joinDate = joinDate; }

    public String getCodeName() { return codeName; }

    public void setCodeName(String codeName) { this.codeName = codeName; }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public String getCompanyNameTh() { return companyNameTh; }

    public void setCompanyNameTh(String companyNameTh) { this.companyNameTh = companyNameTh; }

    public String getAddressTh() { return addressTh; }

    public void setAddressTh(String addressTh) { this.addressTh = addressTh; }

    public String getAddressEn() { return addressEn; }

    public void setAddressEn(String addressEn) { this.addressEn = addressEn; }

    public String getStatus() { return status; }

    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getIssuedAt() { return issuedAt; }

    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }

    public String getIssuedByUserId() { return issuedByUserId; }

    public void setIssuedByUserId(String issuedByUserId) { this.issuedByUserId = issuedByUserId; }

    public LocalDateTime getVoidedAt() { return voidedAt; }

    public void setVoidedAt(LocalDateTime voidedAt) { this.voidedAt = voidedAt; }

    public String getVoidedByUserId() { return voidedByUserId; }

    public void setVoidedByUserId(String voidedByUserId) { this.voidedByUserId = voidedByUserId; }

    public String getVoidReason() { return voidReason; }

    public void setVoidReason(String voidReason) { this.voidReason = voidReason; }

    public String getCreatedByUserId() { return createdByUserId; }

    public void setCreatedByUserId(String createdByUserId) { this.createdByUserId = createdByUserId; }

    public String getUpdatedByUserId() { return updatedByUserId; }

    public void setUpdatedByUserId(String updatedByUserId) { this.updatedByUserId = updatedByUserId; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
