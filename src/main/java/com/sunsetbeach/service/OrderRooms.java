package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.BookingSegmentRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The physical room an order is for: one with a booking and no table (room service, a spa bill). Where the guest is, is
 * {@link OverstayRule#unitOn}'s answer - today for an order still open (that is where it is carried to), the day it was
 * opened for a closed one. Never the booking's own room: that is the last segment's.
 */
@Component
public class OrderRooms {

    private final BookingRepository bookingRepository;
    private final BookingSegmentRepository segmentRepository;
    private final RoomUnitRepository roomUnitRepository;
    private final Clock clock;

    public OrderRooms(
            BookingRepository bookingRepository, BookingSegmentRepository segmentRepository, RoomUnitRepository roomUnitRepository, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.segmentRepository = segmentRepository;
        this.roomUnitRepository = roomUnitRepository;
        this.clock = clock;
    }

    Optional<String> labelOf(OrderEntity order) {
        return Optional.ofNullable(labelsByOrderId(List.of(order)).get(order.getId()));
    }

    /** Room labels by order id; an order at a table, without a booking or without a room is not in the map. */
    Map<String, String> labelsByOrderId(Collection<OrderEntity> orders) {
        List<OrderEntity> forRooms = orders.stream().filter(o -> o.getTableId() == null && o.getBookingId() != null).toList();
        if (forRooms.isEmpty()) {
            return Map.of();
        }
        List<String> bookingIds = forRooms.stream().map(OrderEntity::getBookingId).distinct().toList();
        Map<String, BookingEntity> bookings = IdBatches.load(bookingIds, bookingRepository::findAllById).stream()
                .collect(Collectors.toMap(BookingEntity::getId, Function.identity()));
        Map<String, List<BookingSegmentEntity>> segments = IdBatches.load(bookingIds, segmentRepository::findByBookingIdIn).stream()
                .collect(Collectors.groupingBy(BookingSegmentEntity::getBookingId));
        Map<String, String> unitByOrderId = new HashMap<>();
        for (OrderEntity order : forRooms) {
            BookingEntity booking = bookings.get(order.getBookingId());
            boolean closed = order.getStatus() == OrderStatus.PAID || order.getStatus() == OrderStatus.CANCELLED;
            String unitId = booking == null
                    ? null
                    : unitOn(booking, segments.getOrDefault(booking.getId(), List.of()), closed ? hotelDay(order.getCreatedAt()) : LocalDate.now(clock));
            if (unitId != null) {
                unitByOrderId.put(order.getId(), unitId);
            }
        }
        Map<String, String> labels = roomUnitRepository.findAllById(unitByOrderId.values().stream().distinct().toList()).stream()
                .collect(Collectors.toMap(RoomUnitEntity::getId, RoomUnitEntity::getLabel));
        Map<String, String> result = new HashMap<>();
        unitByOrderId.forEach((orderId, unitId) -> Optional.ofNullable(labels.get(unitId)).ifPresent(label -> result.put(orderId, label)));
        return result;
    }

    /** The room the guest of {@code booking} was in at {@code atUtc} (a payment's time). */
    Optional<String> labelAt(BookingEntity booking, LocalDateTime atUtc) {
        String unitId = unitOn(booking, segmentRepository.findByBookingIdOrderByCheckInAsc(booking.getId()), hotelDay(atUtc));
        return Optional.ofNullable(unitId).flatMap(roomUnitRepository::findById).map(RoomUnitEntity::getLabel);
    }

    private String unitOn(BookingEntity booking, List<BookingSegmentEntity> segments, LocalDate day) {
        return OverstayRule.unitOn(booking, segments, day, clock);
    }

    private LocalDate hotelDay(LocalDateTime utc) {
        return utc == null ? LocalDate.now(clock) : utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(clock.getZone()).toLocalDate();
    }
}
