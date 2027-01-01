package com.sunsetbeach.service;

import com.sunsetbeach.model.StaffArea;
import java.util.Map;

/** A department as staff read it: the headings of the roster export, which the re-import recognises, and sentences. */
public final class StaffAreas {

    /** The heading of people with no department. */
    public static final String NONE = "No area set";

    private static final Map<StaffArea, String> LABELS = Map.of(
            StaffArea.ADMIN, "Admin",
            StaffArea.FRONT_OFFICE, "Front office",
            StaffArea.MAINTENANCE, "Maintenance",
            StaffArea.HOUSEKEEPING, "Housekeeping",
            StaffArea.RESTAURANT, "Restaurant",
            StaffArea.KITCHEN, "Kitchen");

    private StaffAreas() {
    }

    public static String label(StaffArea area) {
        return area == null ? NONE : LABELS.get(area);
    }
}
