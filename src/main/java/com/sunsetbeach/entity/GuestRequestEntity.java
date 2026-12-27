package com.sunsetbeach.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** A guest request carried out with an {@code Idempotency-Key} - see V179 and {@code GuestRequestService}. */
@Entity
@Table(name = "GuestRequest")
public class GuestRequestEntity {

    @Id
    @Column(name = "key")
    private String key;

    private String fingerprint;

    private String bookingId;

    private String orderId;

    // UTC, written by GuestRequestRepository#claim.
    private LocalDateTime createdAt;

    public String getKey() {
        return key;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public String getBookingId() {
        return bookingId;
    }

    public String getOrderId() {
        return orderId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
