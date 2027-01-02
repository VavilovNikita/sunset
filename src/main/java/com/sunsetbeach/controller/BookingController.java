package com.sunsetbeach.controller;

import com.sunsetbeach.api.BookingsApi;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingCalendarResponse;
import com.sunsetbeach.model.BookingCreateInput;
import com.sunsetbeach.model.CheckOutInput;
import com.sunsetbeach.model.CheckOutPreview;
import com.sunsetbeach.model.BookingFolio;
import com.sunsetbeach.model.BookingGuestLinkInput;
import com.sunsetbeach.model.BookingPage;
import com.sunsetbeach.model.BookingPosOrder;
import com.sunsetbeach.model.BookingRearrangeInput;
import com.sunsetbeach.model.BookingScheduleInput;
import com.sunsetbeach.model.BookingScheduleQuote;
import com.sunsetbeach.model.BookingSortField;
import com.sunsetbeach.model.BookingStatus;
import com.sunsetbeach.model.BookingStatusInput;
import com.sunsetbeach.model.CheckInResult;
import com.sunsetbeach.model.CheckOutResult;
import com.sunsetbeach.model.FolioPayment;
import com.sunsetbeach.model.FolioPaymentCancelInput;
import com.sunsetbeach.model.FolioPaymentInput;
import com.sunsetbeach.model.FolioRefundInput;
import com.sunsetbeach.model.RelocationInput;
import com.sunsetbeach.model.RelocationUndoInput;
import com.sunsetbeach.model.RepriceInput;
import com.sunsetbeach.model.RepriceQuote;
import com.sunsetbeach.model.RoomUnitAssignmentInput;
import com.sunsetbeach.model.SortDirection;
import com.sunsetbeach.model.ReleaseNightsInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.StaffBookingQuoteInput;
import com.sunsetbeach.model.SwapSegmentRoomUnitInput;
import com.sunsetbeach.model.TodayBoard;
import com.sunsetbeach.security.BookingRateLimiter;
import com.sunsetbeach.security.ClientIpResolver;
import com.sunsetbeach.service.BookingCalendarService;
import com.sunsetbeach.service.BookingOccupancyService;
import com.sunsetbeach.service.BookingService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BookingController implements BookingsApi {

    private final BookingService bookingService;
    private final BookingCalendarService bookingCalendarService;
    private final BookingOccupancyService bookingOccupancyService;
    private final BookingRateLimiter bookingRateLimiter;
    private final HttpServletRequest request;

    public BookingController(
            BookingService bookingService,
            BookingCalendarService bookingCalendarService,
            BookingOccupancyService bookingOccupancyService,
            BookingRateLimiter bookingRateLimiter,
            HttpServletRequest request) {
        this.bookingService = bookingService;
        this.bookingCalendarService = bookingCalendarService;
        this.bookingOccupancyService = bookingOccupancyService;
        this.bookingRateLimiter = bookingRateLimiter;
        this.request = request;
    }

    @Override
    public ResponseEntity<List<Booking>> listBookings(String from, String to, BookingStatus status, String guestName, String spaDate) {
        return ResponseEntity.ok(spaDate == null ? bookingService.list(from, to, status, guestName) : bookingService.listForSpa(from, to, status, guestName, spaDate));
    }

    @Override
    public ResponseEntity<Booking> getBooking(String id) {
        Booking booking = bookingService.getById(id);
        bookingOccupancyService.heldNights(id).ifPresent(booking::setHeldNights);
        return ResponseEntity.ok(booking);
    }

    @Override
    public ResponseEntity<Booking> createBooking(BookingCreateInput bookingCreateInput, String idempotencyKey) {
        // This is the one public, unauthenticated write in the whole API - see
        // BookingRateLimiter's javadoc for what this does and doesn't protect against.
        bookingRateLimiter.checkAllowedAndRecord(ClientIpResolver.resolve(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.createBooking(bookingCreateInput, idempotencyKey));
    }

    @Override
    public ResponseEntity<Booking> updateBookingStatus(String id, BookingStatusInput bookingStatusInput) {
        return ResponseEntity.ok(bookingService.updateStatus(id, bookingStatusInput));
    }

    @Override
    public ResponseEntity<Booking> assignBookingRoomUnit(String id, RoomUnitAssignmentInput roomUnitAssignmentInput) {
        return ResponseEntity.ok(bookingService.assignRoomUnit(id, roomUnitAssignmentInput));
    }

    @Override
    public ResponseEntity<Booking> assignBookingSegmentRoomUnit(String id, String segmentId, RoomUnitAssignmentInput roomUnitAssignmentInput) {
        return ResponseEntity.ok(bookingService.assignSegmentRoomUnit(id, segmentId, roomUnitAssignmentInput));
    }

    @Override
    public ResponseEntity<Booking> swapBookingSegmentRoomUnit(String id, String segmentId, SwapSegmentRoomUnitInput swapSegmentRoomUnitInput) {
        return ResponseEntity.ok(bookingService.swapSegmentRoomUnit(id, segmentId, swapSegmentRoomUnitInput));
    }

    @Override
    public ResponseEntity<Booking> assignBookingGuest(String id, BookingGuestLinkInput bookingGuestLinkInput) {
        return ResponseEntity.ok(bookingService.assignGuest(id, bookingGuestLinkInput));
    }

    @Override
    public ResponseEntity<Booking> createStaffBooking(StaffBookingCreateInput staffBookingCreateInput) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.createStaffBooking(staffBookingCreateInput, callerMayBackdate(), callerMayEnterPrice()));
    }

    @Override
    public ResponseEntity<BookingScheduleQuote> quoteStaffBooking(StaffBookingQuoteInput staffBookingQuoteInput) {
        return ResponseEntity.ok(bookingService.quoteStaffBooking(staffBookingQuoteInput));
    }

    @Override
    public ResponseEntity<BookingPage> searchBookings(
            String q, String from, String to, BookingStatus status, BookingSortField sort, SortDirection direction, Integer page, Integer pageSize) {
        return ResponseEntity.ok(bookingService.search(q, from, to, status, sort, direction, page, pageSize));
    }

    @Override
    public ResponseEntity<BookingCalendarResponse> getBookingsCalendar(String from, String to) {
        return ResponseEntity.ok(bookingCalendarService.getCalendar(LocalDate.parse(from), LocalDate.parse(to)));
    }

    @Override
    public ResponseEntity<Booking> updateBookingSchedule(String id, BookingScheduleInput bookingScheduleInput) {
        return ResponseEntity.ok(bookingService.updateSchedule(id, bookingScheduleInput, false, callerMayBackdate()));
    }

    @Override
    public ResponseEntity<Booking> rearrangeAndExtendBooking(String id, BookingRearrangeInput bookingRearrangeInput) {
        return ResponseEntity.ok(bookingService.rearrangeAndExtend(id, bookingRearrangeInput, callerMayBackdate()));
    }

    @Override
    public ResponseEntity<BookingScheduleQuote> quoteBookingSchedule(String id, BookingScheduleInput bookingScheduleInput) {
        return ResponseEntity.ok(bookingService.quoteSchedule(id, bookingScheduleInput, callerMayBackdate()));
    }

    @Override
    public ResponseEntity<Booking> relocateBooking(String id, RelocationInput relocationInput) {
        return ResponseEntity.ok(bookingService.relocate(id, relocationInput, callerMayKeepRate(), callerMayBackdate()));
    }

    @Override
    public ResponseEntity<com.sunsetbeach.model.RelocationQuote> quoteBookingRelocation(String id, RelocationInput relocationInput) {
        return ResponseEntity.ok(bookingService.quoteRelocation(id, relocationInput, callerMayKeepRate(), callerMayBackdate()));
    }

    @Override
    public ResponseEntity<Booking> undoBookingRelocation(String id, RelocationUndoInput relocationUndoInput) {
        return ResponseEntity.ok(bookingService.undoRelocation(id, relocationUndoInput, callerMayBackdate()));
    }

    @Override
    public ResponseEntity<com.sunsetbeach.model.RelocationUndoQuote> quoteBookingRelocationUndo(String id, RelocationUndoInput relocationUndoInput) {
        return ResponseEntity.ok(bookingService.quoteUndoRelocation(id, relocationUndoInput));
    }

    @Override
    public ResponseEntity<Booking> repriceBooking(String id, RepriceInput repriceInput) {
        return ResponseEntity.ok(bookingService.reprice(id, repriceInput));
    }

    @Override
    public ResponseEntity<RepriceQuote> quoteBookingReprice(String id, RepriceInput repriceInput) {
        return ResponseEntity.ok(bookingService.quoteReprice(id, repriceInput));
    }

    @Override
    public ResponseEntity<TodayBoard> getTodayBoard() {
        return ResponseEntity.ok(bookingOccupancyService.getTodayBoard());
    }

    @Override
    public ResponseEntity<Booking> undoBookingCheckIn(String id) {
        return ResponseEntity.ok(bookingOccupancyService.undoCheckIn(id));
    }

    @Override
    public ResponseEntity<Booking> undoBookingCheckOut(String id) {
        return ResponseEntity.ok(bookingOccupancyService.undoCheckOut(id));
    }

    @Override
    public ResponseEntity<Booking> releaseBookingNights(String id, ReleaseNightsInput releaseNightsInput) {
        return ResponseEntity.ok(bookingOccupancyService.releaseNights(id, releaseNightsInput.getChargeUnusedNights()));
    }

    @Override
    public ResponseEntity<Booking> recordBookingStay(String id) {
        return ResponseEntity.ok(bookingOccupancyService.recordStay(id));
    }

    @Override
    public ResponseEntity<CheckInResult> checkInBooking(String id) {
        return ResponseEntity.ok(bookingOccupancyService.checkIn(id));
    }

    @Override
    public ResponseEntity<CheckOutResult> checkOutBooking(String id, CheckOutInput checkOutInput) {
        return ResponseEntity.ok(bookingOccupancyService.checkOut(id, checkOutInput));
    }

    @Override
    public ResponseEntity<CheckOutPreview> previewBookingCheckOut(String id) {
        return ResponseEntity.ok(bookingOccupancyService.previewCheckOut(id));
    }

    @Override
    public ResponseEntity<Booking> markBookingNoShow(String id) {
        return ResponseEntity.ok(bookingOccupancyService.markNoShow(id));
    }

    @Override
    public ResponseEntity<Booking> undoBookingNoShow(String id) {
        return ResponseEntity.ok(bookingOccupancyService.undoNoShow(id));
    }

    @Override
    public ResponseEntity<List<BookingPosOrder>> listBookingPosOrders(String id) {
        return ResponseEntity.ok(bookingService.listPosOrders(id));
    }

    @Override
    public ResponseEntity<BookingFolio> getBookingFolio(String id) {
        return ResponseEntity.ok(bookingService.getFolio(id));
    }

    @Override
    public ResponseEntity<List<FolioPayment>> listFolioPayments(String id) {
        return ResponseEntity.ok(bookingService.listFolioPayments(id));
    }

    @Override
    public ResponseEntity<FolioPayment> recordFolioPayment(String id, FolioPaymentInput folioPaymentInput) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.recordFolioPayment(id, folioPaymentInput));
    }

    @Override
    public ResponseEntity<FolioPayment> cancelFolioPayment(String id, String paymentId, FolioPaymentCancelInput folioPaymentCancelInput) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.cancelFolioPayment(id, paymentId, folioPaymentCancelInput));
    }

    @Override
    public ResponseEntity<FolioPayment> refundFolio(String id, FolioRefundInput folioRefundInput) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.refundFolio(id, folioRefundInput));
    }

    @Override
    public ResponseEntity<String> exportBookings(String from, String to, BookingStatus status) {
        String csv = bookingService.exportCsv(from, to, status);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("bookings.csv").build().toString())
                .body(csv);
    }

    /** Back-entry of a booking that already started is MANAGER+ (explicit roles - never an ordinal). */
    private static boolean callerMayBackdate() {
        return callerIsManagerPlus();
    }

    /** A price typed by staff ({@code agreedTotal}) is MANAGER+ - the one line to change to open it to CASHIER. */
    private static boolean callerMayEnterPrice() {
        return callerIsManagerPlus();
    }

    /** Keeping the original rate when a guest moves to another room type (a free upgrade) is MANAGER+ - the one line to change to open it to CASHIER. */
    private static boolean callerMayKeepRate() {
        return callerIsManagerPlus();
    }

    private static boolean callerIsManagerPlus() {
        Object principal = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return principal instanceof com.sunsetbeach.security.StaffPrincipal staff
                && (staff.role() == com.sunsetbeach.model.Role.MANAGER || staff.role() == com.sunsetbeach.model.Role.ADMIN);
    }
}
