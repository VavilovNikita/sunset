package com.sunsetbeach.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "OrderItem")
public class OrderItemEntity {

    @Id
    @UuidGenerator
    private String id;

    private String orderId;

    private String menuItemId;

    private int quantity;

    @Column(precision = 10, scale = 2)
    private BigDecimal unitPrice;

    private String note;

    @UtcCreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime sentAt;

    /** Filled by the database (V187): what tells lines written in the same millisecond apart. Only read in {@code ORDER BY}. */
    @Column(insertable = false, updatable = false)
    private Long lineNo;

    public String getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getMenuItemId() {
        return menuItemId;
    }

    public void setMenuItemId(String menuItemId) {
        this.menuItemId = menuItemId;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
    }
}
