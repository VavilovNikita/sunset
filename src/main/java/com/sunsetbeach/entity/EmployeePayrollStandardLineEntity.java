package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.UuidGenerator;

/**
 * One standard amount of an employee's payroll profile (V174): the amount a template line (side + label) starts at
 * on every new payslip. Matched by side and label, never by template-line id. Amounts are never logged or audited.
 */
@Entity
@Table(name = "EmployeePayrollStandardLine")
public class EmployeePayrollStandardLineEntity {

    @Id
    @UuidGenerator
    private String id;

    private String profileId;

    private String side;

    private String label;

    private BigDecimal amount;

    public String getId() { return id; }

    public String getProfileId() { return profileId; }

    public void setProfileId(String profileId) { this.profileId = profileId; }

    public String getSide() { return side; }

    public void setSide(String side) { this.side = side; }

    public String getLabel() { return label; }

    public void setLabel(String label) { this.label = label; }

    public BigDecimal getAmount() { return amount; }

    public void setAmount(BigDecimal amount) { this.amount = amount; }
}
