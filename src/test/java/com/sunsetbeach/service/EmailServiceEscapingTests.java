package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Audit finding H4: guest-typed values must reach an email's HTML as text, never as markup. */
class EmailServiceEscapingTests {

    @Test
    void markupInAGuestTypedValue_isEscaped() {
        assertThat(EmailService.esc("<a href=\"https://evil\">Confirm</a>"))
                .isEqualTo("&lt;a href=&quot;https://evil&quot;&gt;Confirm&lt;/a&gt;");
    }

    @Test
    void aMissingValue_isEmpty_notTheWordNull() {
        assertThat(EmailService.esc(null)).isEmpty();
    }

    @Test
    void theConfirmation_namesTheStayAndItsPrice() {
        com.sunsetbeach.entity.BookingEntity booking = new com.sunsetbeach.entity.BookingEntity();
        booking.setGuestName("Ann <b>");
        booking.setCheckIn(java.time.LocalDate.parse("2034-03-10"));
        booking.setCheckOut(java.time.LocalDate.parse("2034-03-12"));
        booking.setTotalPrice(new java.math.BigDecimal("7000.00"));
        com.sunsetbeach.entity.RoomEntity room = new com.sunsetbeach.entity.RoomEntity();
        room.setName("Sea View");

        assertThat(EmailService.confirmedText(booking, room)).contains("Sea View, 10 Mar 2034 to 12 Mar 2034, ฿7,000 for the stay").doesNotContain("<b>");
    }
}
