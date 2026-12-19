package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.mapper.DateText;

/**
 * The sentences a room move writes into a booking's history and its response. Pure wording -
 * {@link BookingService} owns the transaction in which the move and its history entry are written.
 */
final class RoomMoveNotes {

    private RoomMoveNotes() {
    }

    /** For the history, where a change of room took nights already slept with it (a guest due out or past check-out). */
    static String earlierNightsNote(BookingWriter.SegmentRoomUnitResult result) {
        return result.earlierNightsFollow() ? takenAlongNote(result.segment(), result.unit()) : "";
    }

    static String takenAlongNote(BookingSegmentEntity part, RoomUnitEntity unit) {
        return "; the earlier nights (" + DateText.date(part.getCheckIn()) + " to " + DateText.date(part.getCheckOut())
                + ") " + (unit != null ? "are now recorded in room " + unit.getLabel() : "now have no room recorded");
    }

    static String markedDirtyNote(RoomUnitEntity markedDirty) {
        return markedDirty != null ? "; " + markedDirty.getLabel() + " marked dirty" : "";
    }
}
