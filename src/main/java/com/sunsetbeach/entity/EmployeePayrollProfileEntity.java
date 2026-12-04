package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.annotations.UuidGenerator;

/**
 * What stays the same from one payslip of an employee to the next (V174): the name as printed, department,
 * position, join date, code name. One row per employee, updated in place. The standard amounts are
 * {@link EmployeePayrollStandardLineEntity}. A new payslip is prefilled from it; a slip already made is never
 * touched by a change here.
 */
@Entity
@Table(name = "EmployeePayrollProfile")
public class EmployeePayrollProfileEntity {

    @Id
    @UuidGenerator
    private String id;

    private String employeeUserId;

    private String displayName;

    private String department;

    private String position;

    private LocalDate joinDate;

    private String codeName;

    private String updatedByUserId;

    @UtcCreationTimestamp
    private LocalDateTime createdAt;

    @UtcUpdateTimestamp
    private LocalDateTime updatedAt;

    public String getId() { return id; }

    public String getEmployeeUserId() { return employeeUserId; }

    public void setEmployeeUserId(String employeeUserId) { this.employeeUserId = employeeUserId; }

    public String getDisplayName() { return displayName; }

    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getDepartment() { return department; }

    public void setDepartment(String department) { this.department = department; }

    public String getPosition() { return position; }

    public void setPosition(String position) { this.position = position; }

    public LocalDate getJoinDate() { return joinDate; }

    public void setJoinDate(LocalDate joinDate) { this.joinDate = joinDate; }

    public String getCodeName() { return codeName; }

    public void setCodeName(String codeName) { this.codeName = codeName; }

    public String getUpdatedByUserId() { return updatedByUserId; }

    public void setUpdatedByUserId(String updatedByUserId) { this.updatedByUserId = updatedByUserId; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /** True when at least one of the text fields is set. */
    public boolean hasText() {
        return displayName != null || department != null || position != null || joinDate != null || codeName != null;
    }
}
