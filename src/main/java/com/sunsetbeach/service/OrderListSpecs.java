package com.sunsetbeach.service;

import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.PaymentEntity;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderDateBasis;
import com.sunsetbeach.model.OrderStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * The query building of the orders list (status, table, hotel-day range, shift). Pure - {@link
 * OrderService#list} owns the read-only transaction that runs the specification.
 */
final class OrderListSpecs {

    private OrderListSpecs() {
    }

    static LocalDateTime dayStartUtc(LocalDate day, ZoneId zone) {
        return HotelDay.startUtc(day, zone);
    }

    /** Shared by {@link #list}. */
    static Specification<OrderEntity> buildSpecification(
            OrderStatus status, String tableId, LocalDate from, LocalDate to, OrderDateBasis dateBasis, List<String> shiftOrderIds, ZoneId zone) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (tableId != null) {
                predicates.add(cb.equal(root.get("tableId"), tableId));
            }
            if ((from != null || to != null) && dateBasis == OrderDateBasis.CLOSED) {
                // Order.closedAt isn't a column: it's the Payment's time for PAID and the last
                // update (the cancellation itself) for CANCELLED. OPEN/SENT have no close date.
                Subquery<String> paidInRange = query.subquery(String.class);
                Root<PaymentEntity> payment = paidInRange.from(PaymentEntity.class);
                List<Predicate> paymentPredicates = new ArrayList<>();
                paymentPredicates.add(cb.equal(payment.get("orderId"), root.get("id")));
                List<Predicate> cancelledPredicates = new ArrayList<>();
                cancelledPredicates.add(cb.equal(root.get("status"), OrderStatus.CANCELLED));
                if (from != null) {
                    paymentPredicates.add(cb.greaterThanOrEqualTo(payment.get("createdAt"), dayStartUtc(from, zone)));
                    cancelledPredicates.add(cb.greaterThanOrEqualTo(root.get("updatedAt"), dayStartUtc(from, zone)));
                }
                if (to != null) {
                    paymentPredicates.add(cb.lessThan(payment.get("createdAt"), dayStartUtc(to.plusDays(1), zone)));
                    cancelledPredicates.add(cb.lessThan(root.get("updatedAt"), dayStartUtc(to.plusDays(1), zone)));
                }
                paidInRange.select(payment.get("orderId")).where(paymentPredicates.toArray(new Predicate[0]));
                predicates.add(cb.or(
                        cb.and(cb.equal(root.get("status"), OrderStatus.PAID), cb.exists(paidInRange)),
                        cb.and(cancelledPredicates.toArray(new Predicate[0]))));
            } else {
                if (from != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), dayStartUtc(from, zone)));
                }
                if (to != null) {
                    predicates.add(cb.lessThan(root.get("createdAt"), dayStartUtc(to.plusDays(1), zone)));
                }
            }
            if (shiftOrderIds != null) {
                predicates.add(root.get("id").in(shiftOrderIds));
            }
            query.orderBy(cb.desc(root.get("createdAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
