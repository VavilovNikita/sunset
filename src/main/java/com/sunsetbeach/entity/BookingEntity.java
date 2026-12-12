package com.sunsetbeach.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.BookingPurpose;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.OccupancyStatus;

@Entity
@Table(name = "Booking")
public class BookingEntity {

    @Id
    @UuidGenerator
    private String id;

    private String roomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "roomId", insertable = false, updatable = false)
    private RoomEntity room;

    private String roomUnitId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "roomUnitId", insertable = false, updatable = false)
    private RoomUnitEntity roomUnit;

    private String guestName;

    private String guestEmail;

    private String guestPhone;

    private String guestId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guestId", insertable = false, updatable = false)
    private GuestEntity guest;

    private LocalDate checkIn;

    private LocalDate checkOut;

    @Column(precision = 10, scale = 2)
    private BigDecimal totalPrice;

    // Nights released by an early checkout that staff chose to charge anyway - see V132.
    @Column(precision = 10, scale = 2)
    private BigDecimal earlyDepartureFee = BigDecimal.ZERO;

    // The price was typed by staff at creation (agreedTotal) - see V175.
    @Column(nullable = false)
    private boolean priceSetManually = false;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private BookingStatus status;

    // Never serialized to the API - see BookingSource's javadoc.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private BookingSource source = BookingSource.PUBLIC;

    // How the booking reached the hotel (marketing channel) - exposed via the API and unrelated to
    // `source` above: changing this never moves a booking into or out of the expiry sweep.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private BookingChannel channel;

    // Why the room is occupied (paying stay / comp / house use) - independent of channel above.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private BookingPurpose purpose = BookingPurpose.STANDARD;

    // Party size. Both create paths set adults explicitly; the 1 here only matches V117's backfill
    // for code (mostly tests) that builds an entity by hand.
    private int adults = 1;

    private int children;

    private String paymentNote;

    // Set once BookingExpiryService has warned staff this booking is about to auto-cancel -
    // prevents the reminder sweep from re-sending the same nudge on every 15-minute pass.
    private boolean expiryReminderSent = false;

    // Physical occupancy - deliberately separate from `status` (commercial only) - see
    // V23__booking_occupancy.sql and BookingOccupancyService's class javadoc. One value per
    // booking, not per segment: a relocation mid-stay never touches this.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private OccupancyStatus occupancyStatus = OccupancyStatus.EXPECTED;

    private LocalDateTime checkedInAt;

    private LocalDateTime checkedOutAt;

    // SiteMinder import only (source = SITEMINDER) - see V123__siteminder_import.sql.
    private String externalReference;

    private String externalChannel;

    // The room type the channel sold (V165): the booking's own room follows a relocation, this never does.
    private String externalRoomId;

    // UTC, like @UtcCreationTimestamp - SiteMinder's own last-changed time, for skipping stale imports.
    private LocalDateTime externalModifiedAt;

    // Set on a move into CANCELLED, cleared on a move out - see V131__booking_cancellation_reason.sql.
    private String cancellationReason;

    // Breakfast per night for the booking tracker (V161): both null = none. The rate is one of BreakfastRate's values.
    private Integer breakfastGuests;

    private Integer breakfastRate;

    // Staff notes for the stay (V163), up to 1000 characters, null = none. Never shown to the guest.
    private String notes;

    // SiteMinder's own "booked on" instant, UTC wall-clock (V161); null for every other booking and for old imports.
    private LocalDateTime bookedAt;

    @UtcCreationTimestamp
    private LocalDateTime createdAt;

    @UtcUpdateTimestamp
    private LocalDateTime updatedAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRoomId() {
        return roomId;
    }

    public void setRoomId(String roomId) {
        this.roomId = roomId;
    }

    public RoomEntity getRoom() {
        return room;
    }

    public String getRoomUnitId() {
        return roomUnitId;
    }

    public void setRoomUnitId(String roomUnitId) {
        this.roomUnitId = roomUnitId;
    }

    public RoomUnitEntity getRoomUnit() {
        return roomUnit;
    }

    public String getGuestName() {
        return guestName;
    }

    public void setGuestName(String guestName) {
        this.guestName = guestName;
    }

    public String getGuestEmail() {
        return guestEmail;
    }

    public void setGuestEmail(String guestEmail) {
        this.guestEmail = guestEmail;
    }

    public String getGuestPhone() {
        return guestPhone;
    }

    public void setGuestPhone(String guestPhone) {
        this.guestPhone = guestPhone;
    }

    public String getGuestId() {
        return guestId;
    }

    public void setGuestId(String guestId) {
        this.guestId = guestId;
    }

    public GuestEntity getGuest() {
        return guest;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public void setCheckIn(LocalDate checkIn) {
        this.checkIn = checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    public void setCheckOut(LocalDate checkOut) {
        this.checkOut = checkOut;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(BigDecimal totalPrice) {
        this.totalPrice = totalPrice;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public String getPaymentNote() {
        return paymentNote;
    }

    public void setPaymentNote(String paymentNote) {
        this.paymentNote = paymentNote;
    }

    public BookingSource getSource() {
        return source;
    }

    public void setSource(BookingSource source) {
        this.source = source;
    }

    public BookingChannel getChannel() {
        return channel;
    }

    public void setChannel(BookingChannel channel) {
        this.channel = channel;
    }

    public BookingPurpose getPurpose() {
        return purpose;
    }

    public void setPurpose(BookingPurpose purpose) {
        this.purpose = purpose;
    }

    public int getAdults() {
        return adults;
    }

    public void setAdults(int adults) {
        this.adults = adults;
    }

    public int getChildren() {
        return children;
    }

    public void setChildren(int children) {
        this.children = children;
    }

    public boolean isExpiryReminderSent() {
        return expiryReminderSent;
    }

    public void setExpiryReminderSent(boolean expiryReminderSent) {
        this.expiryReminderSent = expiryReminderSent;
    }

    public OccupancyStatus getOccupancyStatus() {
        return occupancyStatus;
    }

    public void setOccupancyStatus(OccupancyStatus occupancyStatus) {
        this.occupancyStatus = occupancyStatus;
    }

    public LocalDateTime getCheckedInAt() {
        return checkedInAt;
    }

    public void setCheckedInAt(LocalDateTime checkedInAt) {
        this.checkedInAt = checkedInAt;
    }

    public LocalDateTime getCheckedOutAt() {
        return checkedOutAt;
    }

    public void setCheckedOutAt(LocalDateTime checkedOutAt) {
        this.checkedOutAt = checkedOutAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Integer getBreakfastGuests() {
        return breakfastGuests;
    }

    public void setBreakfastGuests(Integer breakfastGuests) {
        this.breakfastGuests = breakfastGuests;
    }

    public Integer getBreakfastRate() {
        return breakfastRate;
    }

    public void setBreakfastRate(Integer breakfastRate) {
        this.breakfastRate = breakfastRate;
    }

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }

    public void setBookedAt(LocalDateTime bookedAt) {
        this.bookedAt = bookedAt;
    }

    public String getExternalRoomId() {
        return externalRoomId;
    }

    public void setExternalRoomId(String externalRoomId) {
        this.externalRoomId = externalRoomId;
    }

    public String getExternalReference() {
        return externalReference;
    }

    public void setExternalReference(String externalReference) {
        this.externalReference = externalReference;
    }

    public String getExternalChannel() {
        return externalChannel;
    }

    public void setExternalChannel(String externalChannel) {
        this.externalChannel = externalChannel;
    }

    public boolean isPriceSetManually() {
        return priceSetManually;
    }

    public void setPriceSetManually(boolean priceSetManually) {
        this.priceSetManually = priceSetManually;
    }

    public BigDecimal getEarlyDepartureFee() {
        return earlyDepartureFee;
    }

    public void setEarlyDepartureFee(BigDecimal earlyDepartureFee) {
        this.earlyDepartureFee = earlyDepartureFee;
    }

    /** What the guest owes for the room itself: the nights stayed plus any early-departure fee. */
    public BigDecimal roomAmount() {
        return totalPrice.add(earlyDepartureFee);
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public LocalDateTime getExternalModifiedAt() {
        return externalModifiedAt;
    }

    public void setExternalModifiedAt(LocalDateTime externalModifiedAt) {
        this.externalModifiedAt = externalModifiedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
