package com.sunsetbeach.mapper;

import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.OrderItemVoidEntity;
import com.sunsetbeach.entity.PaymentEntity;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderItemVoid;
import com.sunsetbeach.model.OrderStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper {

    private final OrderItemMapper orderItemMapper;

    public OrderMapper(OrderItemMapper orderItemMapper) {
        this.orderItemMapper = orderItemMapper;
    }

    /**
     * Everything an {@link Order} carries besides the order row and its lines. {@code payment} is
     * the order's one {@code Payment} or {@code null} (it decides {@code paymentMethod} and, for a
     * {@code PAID} order, {@code closedAt}); {@code emailOf}/{@code nameOf} resolve who voided a line;
     * {@code roomLabel} is {@code OrderRooms}' answer, null for an order at a table.
     */
    public record Extras(
            String openedByEmail,
            String openedByName,
            PaymentEntity payment,
            List<OrderItemVoidEntity> voids,
            UnaryOperator<String> emailOf,
            UnaryOperator<String> nameOf,
            String spaAppointmentId,
            String roomLabel) {}

    public Order toDto(OrderEntity entity, List<OrderItemEntity> items, Extras extras) {
        PaymentEntity payment = extras.payment();
        return new Order(
                entity.getId(),
                entity.getNumber(),
                closedAt(entity, payment),
                extras.spaAppointmentId(),
                extras.voids().stream().map(v -> toVoidDto(v, extras)).toList(),
                entity.getTableId(),
                entity.getBookingId(),
                entity.getGuestName(),
                entity.getStatus(),
                entity.getOpenedByUserId(),
                extras.openedByEmail(),
                PriceFormat.asDecimalString(entity.getTotal()),
                entity.getNote(),
                items.stream().map(orderItemMapper::toDto).toList(),
                TimestampFormat.toUtc(entity.getCreatedAt()),
                TimestampFormat.toUtc(entity.getUpdatedAt()),
                payment != null ? payment.getMethod() : null,
                entity.getGuestAccessToken())
                .openedByName(extras.openedByName())
                .roomLabel(extras.roomLabel());
    }

    /** See {@code Order.closedAt}: the payment's time for PAID, the cancellation (last update) for CANCELLED. */
    private static OffsetDateTime closedAt(OrderEntity entity, PaymentEntity payment) {
        if (entity.getStatus() == OrderStatus.PAID && payment != null) {
            return TimestampFormat.toUtc(payment.getCreatedAt());
        }
        if (entity.getStatus() == OrderStatus.CANCELLED) {
            return TimestampFormat.toUtc(entity.getUpdatedAt());
        }
        return null;
    }

    private static OrderItemVoid toVoidDto(OrderItemVoidEntity v, Extras extras) {
        return new OrderItemVoid(
                v.getId(),
                v.getMenuItemId(),
                v.getQuantity(),
                PriceFormat.asDecimalString(v.getUnitPrice()),
                v.getNote(),
                v.getSentAt() != null ? TimestampFormat.toUtc(v.getSentAt()) : null,
                v.getReason(),
                v.getVoidedByUserId(),
                extras.emailOf().apply(v.getVoidedByUserId()),
                TimestampFormat.toUtc(v.getVoidedAt()))
                .voidedByName(extras.nameOf().apply(v.getVoidedByUserId()));
    }
}
