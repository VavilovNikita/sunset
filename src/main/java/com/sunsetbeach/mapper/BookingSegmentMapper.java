package com.sunsetbeach.mapper;

import com.sunsetbeach.entity.BookingSegmentEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.model.BookingSegment;
import com.sunsetbeach.model.Room;
import org.springframework.stereotype.Component;

@Component
public class BookingSegmentMapper {

    private final RoomUnitMapper roomUnitMapper;

    public BookingSegmentMapper(RoomUnitMapper roomUnitMapper) {
        this.roomUnitMapper = roomUnitMapper;
    }

    /** checkIn/checkOut render as plain date-only strings, same convention as {@link BookingMapper#toDto}. */
    public BookingSegment toDto(BookingSegmentEntity entity, Room room, RoomUnitEntity roomUnit) {
        return new BookingSegment(
                entity.getId(),
                entity.getRoomId(),
                room,
                entity.getRoomUnitId(),
                roomUnit != null ? roomUnitMapper.toDto(roomUnit) : null,
                entity.getCheckIn().toString(),
                entity.getCheckOut().toString(),
                PriceFormat.asDecimalString(entity.getTotalPrice()));
    }
}
