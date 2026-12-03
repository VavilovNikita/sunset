package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.UuidGenerator;

/**
 * One line of a payslip (V171): a frozen copy of the template's label and the amount typed for it. {@code side}
 * is INCOME or DEDUCTION. Amounts are never logged or audited.
 */
@Entity
@Table(name = "PayslipLine")
public class PayslipLineEntity {

    @Id
    @UuidGenerator
    private String id;

    private String payslipId;

    private String side;

    private int position;

    private String label;

    private boolean allowsNote;

    private String note;

    private BigDecimal amount = BigDecimal.ZERO.setScale(2);

    public String getId() { return id; }

    public String getPayslipId() { return payslipId; }

    public void setPayslipId(String payslipId) { this.payslipId = payslipId; }

    public String getSide() { return side; }

    public void setSide(String side) { this.side = side; }

    public int getPosition() { return position; }

    public void setPosition(int position) { this.position = position; }

    public String getLabel() { return label; }

    public void setLabel(String label) { this.label = label; }

    public boolean isAllowsNote() { return allowsNote; }

    public void setAllowsNote(boolean allowsNote) { this.allowsNote = allowsNote; }

    public String getNote() { return note; }

    public void setNote(String note) { this.note = note; }

    public BigDecimal getAmount() { return amount; }

    public void setAmount(BigDecimal amount) { this.amount = amount; }
}
