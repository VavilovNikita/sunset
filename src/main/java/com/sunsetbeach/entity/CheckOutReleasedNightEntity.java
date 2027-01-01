package com.sunsetbeach.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.hibernate.annotations.UuidGenerator;

/** One night an early check-out took off a stay, as it was before: what undoing the check-out puts back (V183). */
@Entity
@Table(name = "CheckOutReleasedNight")
public class CheckOutReleasedNightEntity {

    @Id
    @UuidGenerator
    private String id;

    private String bookingId;

    private LocalDate date;

    private String roomId;

    private String roomUnitId;

    private boolean hotelRate;

    @Column(precision = 10, scale = 2)
    private BigDecimal price;

    protected CheckOutReleasedNightEntity() {}

    public CheckOutReleasedNightEntity(BookingSegmentEntity part, LocalDate date, BigDecimal price) {
        this.bookingId = part.getBookingId();
        this.date = date;
        this.roomId = part.getRoomId();
        this.roomUnitId = part.getRoomUnitId();
        this.hotelRate = part.isHotelRate();
        this.price = price;
    }

    public String getBookingId() {
        return bookingId;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getRoomUnitId() {
        return roomUnitId;
    }

    public boolean isHotelRate() {
        return hotelRate;
    }

    public BigDecimal getPrice() {
        return price;
    }
}
