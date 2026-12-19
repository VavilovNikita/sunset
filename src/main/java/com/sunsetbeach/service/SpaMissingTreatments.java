package com.sunsetbeach.service;

import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.SpaAppointmentTreatmentEntity;
import com.sunsetbeach.model.SpaAppointment;
import com.sunsetbeach.model.SpaAppointmentStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which of an appointment's treatments the orders linked to it do not carry yet: the one definition,
 * fed per appointment, so the batched day grid and the single-appointment reads cannot disagree.
 * Pure - {@link SpaAppointmentService} loads the orders and owns the transaction.
 */
final class SpaMissingTreatments {

    private SpaMissingTreatments() {
    }

    /**
     * The completeness warning: which treatment names this appointment holds that the linked
     * order doesn't (yet) carry enough of - a multiset comparison, not a per-line trace, so
     * adding no new column to OrderItem. Only meaningful once {@code status} is
     * {@code COMPLETED} - every other status returns no warning regardless of {@code orderId},
     * see {@code SpaAppointment.missingTreatmentNames}'s own openapi.yaml description.
     * {@code orderBills} is already false (by both callers, see {@code toDto}/{@code getSchedule})
     * whenever the linked order doesn't exist or is CANCELLED - a cancelled order bills nothing,
     * so it counts here as carrying none of this appointment's treatments, same as no order at
     * all.
     */
    static List<String> computeMissingTreatmentNames(
            SpaAppointmentStatus status,
            List<SpaAppointmentTreatmentEntity> treatmentRows,
            Map<String, MenuItemEntity> menuItemsById,
            boolean orderBills,
            List<OrderItemEntity> orderItems) {
        if (status != SpaAppointmentStatus.COMPLETED) {
            return List.of();
        }

        Map<String, Integer> billedQuantityByMenuItemId = new HashMap<>();
        if (orderBills) {
            for (OrderItemEntity item : orderItems) {
                billedQuantityByMenuItemId.merge(item.getMenuItemId(), item.getQuantity(), Integer::sum);
            }
        }

        Map<String, Long> bookedCountByMenuItemId =
                treatmentRows.stream().collect(Collectors.groupingBy(SpaAppointmentTreatmentEntity::getTreatmentMenuItemId, Collectors.counting()));

        List<String> missing = new ArrayList<>();
        Set<String> reported = new HashSet<>();
        for (SpaAppointmentTreatmentEntity row : treatmentRows) {
            String menuItemId = row.getTreatmentMenuItemId();
            if (!reported.add(menuItemId)) {
                continue;
            }
            int billed = billedQuantityByMenuItemId.getOrDefault(menuItemId, 0);
            long booked = bookedCountByMenuItemId.get(menuItemId);
            if (billed < booked) {
                missing.add(menuItemsById.get(menuItemId).getName());
            }
        }
        return missing;
    }
}
