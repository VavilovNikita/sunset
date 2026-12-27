package com.sunsetbeach.service;

import java.util.List;
import java.util.Objects;

/** The "what changed" part of an audit entry: one phrase per field that is really different, in words staff use. */
final class AuditChanges {

    private AuditChanges() {
    }

    static void add(List<String> changes, String what, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            changes.add(what + " " + before + " -> " + after);
        }
    }

    static void addActive(List<String> changes, boolean before, boolean after) {
        if (before != after) {
            changes.add(after ? "switched on" : "switched off");
        }
    }

    /** {@code BEACH_BAR} as "beach bar". */
    static String words(Enum<?> value) {
        return value == null ? "none" : value.name().toLowerCase().replace('_', ' ');
    }
}
