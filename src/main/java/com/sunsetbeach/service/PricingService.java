package com.sunsetbeach.service;

import com.sunsetbeach.util.MoneyText;
import com.sunsetbeach.entity.RatePlanEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.DateText;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.PriceRangeInput;
import com.sunsetbeach.model.PricingDay;
import com.sunsetbeach.model.PricingResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sunsetbeach.repository.RatePlanRepository;
import com.sunsetbeach.repository.RoomRepository;

@Service
public class PricingService {

    private final RoomRepository roomRepository;
    private final RatePlanRepository ratePlanRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public PricingService(RoomRepository roomRepository, RatePlanRepository ratePlanRepository, AuditLogService auditLogService, Clock clock) {
        this.roomRepository = roomRepository;
        this.ratePlanRepository = ratePlanRepository;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PricingResponse getPricing(String roomId, String monthParam) {
        RoomEntity room = roomRepository.findById(roomId).orElseThrow(() -> new NotFoundException("Room not found"));

        YearMonth month = DateRangeUtil.parseMonthOrCurrent(monthParam, clock);
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();

        Map<LocalDate, BigDecimal> overrides = new HashMap<>();
        for (RatePlanEntity plan : ratePlanRepository.findByRoomIdAndDateBetween(roomId, monthStart, monthEnd)) {
            overrides.put(plan.getDate(), plan.getPrice());
        }

        List<PricingDay> days = DateRangeUtil.eachDateInRange(monthStart, monthEnd).stream()
                .map(date -> {
                    BigDecimal override = overrides.get(date);
                    BigDecimal price = override != null ? override : room.getBasePrice();
                    return new PricingDay(date.toString(), PriceFormat.asRealNumber(price), override != null);
                })
                .toList();

        return new PricingResponse(PriceFormat.asRealNumber(room.getBasePrice()), days);
    }

    @Transactional
    public int setPricing(String roomId, PriceRangeInput input) {
        RoomEntity room = roomRepository.findById(roomId).orElseThrow(() -> new NotFoundException("Room not found"));

        LocalDate from = LocalDate.parse(input.getFrom());
        LocalDate to = LocalDate.parse(input.getTo());
        if (from.isAfter(to)) {
            throw ValidationException.field("to", "The last night can't be before the first.");
        }

        List<LocalDate> dates = DateRangeUtil.eachDateInRange(from, to);
        if (dates.size() > DateRangeUtil.MAX_RANGE_DAYS) {
            throw new BadRequestException("Range too large (max " + DateRangeUtil.MAX_RANGE_DAYS + " days)");
        }
        Set<DayOfWeek> weekdays = weekdays(input);
        if (weekdays != null) {
            dates = dates.stream().filter(d -> weekdays.contains(d.getDayOfWeek())).toList();
            if (dates.isEmpty()) {
                throw ValidationException.field("weekdays", "None of the chosen days of the week is between these dates.");
            }
        }

        boolean toBase = Boolean.TRUE.equals(input.getUseBasePrice());
        if (toBase == (input.getPrice() != null)) {
            throw ValidationException.field("price", "Enter a price, or choose the base price.");
        }
        String nights = " for " + room.getName() + " from " + DateText.date(from) + " to " + DateText.date(to) + " (";
        String onlyDays = (weekdays != null ? ", " + weekdayNames(weekdays) + " only" : "") + ")";
        if (toBase) {
            List<RatePlanEntity> set = ratePlanRepository.findByRoomIdAndDateIn(room.getId(), dates);
            if (!set.isEmpty()) {
                ratePlanRepository.deleteAll(set);
                auditLogService.record(
                        AuditAction.RATE_OVERRIDE_CHANGED, AuditEntityType.ROOM, room.getId(),
                        "Price set back to the base price" + nights + set.size() + " night(s)" + onlyDays);
            }
            return set.size();
        }

        BigDecimal price = MoneyText.roomPrice("price", input.getPrice());
        for (LocalDate date : dates) {
            RatePlanEntity plan = ratePlanRepository.findByRoomIdAndDate(room.getId(), date)
                    .orElseGet(() -> {
                        RatePlanEntity created = new RatePlanEntity();
                        created.setRoomId(room.getId());
                        created.setDate(date);
                        return created;
                    });
            plan.setPrice(price);
            ratePlanRepository.save(plan);
        }

        auditLogService.record(
                AuditAction.RATE_OVERRIDE_CHANGED,
                AuditEntityType.ROOM,
                room.getId(),
                "Price override set to " + PriceFormat.baht(input.getPrice()) + nights + dates.size() + " day(s)" + onlyDays);

        return dates.size();
    }

    /** Null = every day of the range. */
    private static Set<DayOfWeek> weekdays(PriceRangeInput input) {
        if (input.getWeekdays() == null || input.getWeekdays().isEmpty()) {
            return null;
        }
        Set<DayOfWeek> chosen = EnumSet.noneOf(DayOfWeek.class);
        input.getWeekdays().forEach(w -> chosen.add(DayOfWeek.valueOf(w.getValue())));
        return chosen.size() == DayOfWeek.values().length ? null : chosen;
    }

    private static String weekdayNames(Set<DayOfWeek> days) {
        return days.stream().map(d -> d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)).collect(Collectors.joining(", "));
    }
}
