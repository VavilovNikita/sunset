package com.sunsetbeach.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

/** One line of the payslip template (V171): what a new slip's line of this side and position is called. */
@Entity
@Table(name = "PayslipTemplateLine")
public class PayslipTemplateLineEntity {

    @Id
    @UuidGenerator
    private String id;

    private String side;

    private int position;

    private String label;

    private boolean allowsNote;

    public String getId() { return id; }

    public String getSide() { return side; }

    public void setSide(String side) { this.side = side; }

    public int getPosition() { return position; }

    public void setPosition(int position) { this.position = position; }

    public String getLabel() { return label; }

    public void setLabel(String label) { this.label = label; }

    public boolean isAllowsNote() { return allowsNote; }

    public void setAllowsNote(boolean allowsNote) { this.allowsNote = allowsNote; }
}
