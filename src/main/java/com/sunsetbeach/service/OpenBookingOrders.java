package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.model.OpenBookingOrder;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.repository.BookingRepository;
import com.sunsetbeach.repository.OrderRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Orders of a booking (room service, a spa bill) that nobody has closed. An order reaches the folio
 * only when it is closed to the room, and that needs a checked-in guest - so one still open at
 * check-out is in no balance and on no screen that asks for money. Reads only; nothing is blocked.
 */
@Component
public class OpenBookingOrders {

    private static final List<OrderStatus> OPEN = List.of(OrderStatus.OPEN, OrderStatus.SENT);

    private final OrderRepository orderRepository;
    private final BookingRepository bookingRepository;

    public OpenBookingOrders(OrderRepository orderRepository, BookingRepository bookingRepository) {
        this.orderRepository = orderRepository;
        this.bookingRepository = bookingRepository;
    }

    List<OpenBookingOrder> of(BookingEntity booking) {
        return orderRepository.findByBookingIdAndStatusInOrderByNumberAsc(booking.getId(), OPEN).stream()
                .filter(o -> o.getTotal().signum() > 0)
                .map(o -> toDto(o, booking))
                .toList();
    }

    /** Those whose guest is not in the house (any more): they can't be charged to the room now. */
    List<OpenBookingOrder> withoutAGuestInHouse() {
        List<OrderEntity> orders = orderRepository.findByBookingIdIsNotNullAndStatusInOrderByNumberAsc(OPEN).stream()
                .filter(o -> o.getTotal().signum() > 0)
                .toList();
        Map<String, BookingEntity> bookings = bookingRepository
                .findAllById(orders.stream().map(OrderEntity::getBookingId).distinct().toList()).stream()
                .filter(b -> b.getOccupancyStatus() != OccupancyStatus.CHECKED_IN)
                .collect(Collectors.toMap(BookingEntity::getId, Function.identity()));
        return orders.stream()
                .filter(o -> bookings.containsKey(o.getBookingId()))
                .map(o -> toDto(o, bookings.get(o.getBookingId())))
                .toList();
    }

    private static OpenBookingOrder toDto(OrderEntity order, BookingEntity booking) {
        return new OpenBookingOrder(order.getId(), order.getNumber(), PriceFormat.asDecimalString(order.getTotal()), booking.getId(), booking.getGuestName());
    }
}
