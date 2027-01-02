package com.sunsetbeach.service;
import com.sunsetbeach.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.PriceRangeInput;
import com.sunsetbeach.model.PricingDay;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.RoomInput;
import com.sunsetbeach.model.Weekday;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.security.StaffPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * DB-backed (real dev Postgres), NOT {@code @Transactional} - see {@link BookingAuditLogTests}'s
 * javadoc for why (AuditLogService.record commits independently of this test's transaction).
 */
@SpringBootTest
class RoomPricingAuditLogTests extends AbstractIntegrationTest {

    @Autowired
    private RoomService roomService;

    @Autowired
    private PricingService pricingService;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private final List<String> createdRoomIds = new java.util.ArrayList<>();

    @BeforeEach
    void setUpSecurityContext() {
        StaffPrincipal principal = new StaffPrincipal("manager-actor", "audit-pricing-test@example.com", Role.MANAGER);
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_MANAGER"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (String roomId : createdRoomIds) {
            auditLogRepository.deleteAll(entriesFor(roomId));
            roomRepository.deleteById(roomId);
        }
    }

    private List<AuditLogEntity> entriesFor(String roomId) {
        return auditLogRepository.findAll().stream()
                .filter(e -> e.getEntityType() == AuditEntityType.ROOM && roomId.equals(e.getEntityId()))
                .toList();
    }

    private RoomEntity createRoom(BigDecimal basePrice) {
        RoomEntity room = new RoomEntity();
        room.setName("Audit Pricing Test Room " + UUID.randomUUID());
        room.setDescription("Room used only by RoomPricingAuditLogTests");
        room.setCapacity(2);
        room.setBasePrice(basePrice);
        RoomEntity saved = roomRepository.saveAndFlush(room);
        createdRoomIds.add(saved.getId());
        return saved;
    }

    private static RoomInput roomInputFrom(RoomEntity room, BigDecimal newBasePrice) {
        return new RoomInput(room.getName(), room.getDescription(), room.getCapacity(), newBasePrice);
    }

    /** Weekend prices: only the nights that begin on the chosen days, and the history says which. */
    @Test
    void setPricing_onChosenWeekdays_leavesTheOtherNightsAlone() {
        RoomEntity room = createRoom(new BigDecimal("1000.00"));
        // 1 March 2027 is a Monday.
        PriceRangeInput weekends = new PriceRangeInput("2027-03-01", "2027-03-14").price(new BigDecimal("1500"))
                .weekdays(List.of(Weekday.FRIDAY, Weekday.SATURDAY));

        assertThat(pricingService.setPricing(room.getId(), weekends)).isEqualTo(4);

        List<String> changed = pricingService.getPricing(room.getId(), "2027-03").getDays().stream()
                .filter(PricingDay::getIsOverride).map(PricingDay::getDate).toList();
        assertThat(changed).containsExactly("2027-03-05", "2027-03-06", "2027-03-12", "2027-03-13");
        assertThat(entriesFor(room.getId())).singleElement().extracting(AuditLogEntity::getSummary).asString().contains("Fri, Sat only");
        assertThatThrownBy(() -> pricingService.setPricing(
                        room.getId(), new PriceRangeInput("2027-03-01", "2027-03-02").price(new BigDecimal("1500")).weekdays(List.of(Weekday.SUNDAY))))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void useBasePrice_takesTheSpecialPricesOff_onTheChosenNightsOnly() {
        RoomEntity room = createRoom(new BigDecimal("1000.00"));
        pricingService.setPricing(room.getId(), new PriceRangeInput("2027-03-01", "2027-03-07").price(new BigDecimal("1500")));

        int changed = pricingService.setPricing(
                room.getId(), new PriceRangeInput("2027-03-05", "2027-03-20").useBasePrice(true).weekdays(List.of(Weekday.FRIDAY, Weekday.SATURDAY)));

        assertThat(changed).isEqualTo(2); // the later Fridays had no price of their own
        assertThat(pricingService.getPricing(room.getId(), "2027-03").getDays().stream().filter(PricingDay::getIsOverride).map(PricingDay::getDate))
                .containsExactly("2027-03-01", "2027-03-02", "2027-03-03", "2027-03-04", "2027-03-07");
        assertThat(entriesFor(room.getId())).extracting(AuditLogEntity::getSummary).anyMatch(s -> s.startsWith("Price set back to the base price"));
        for (PriceRangeInput wrong : List.of(
                new PriceRangeInput("2027-03-01", "2027-03-02"),
                new PriceRangeInput("2027-03-01", "2027-03-02").price(new BigDecimal("900")).useBasePrice(true))) {
            assertThatThrownBy(() -> pricingService.setPricing(room.getId(), wrong)).isInstanceOf(ValidationException.class);
        }
    }

    @Test
    void updateRoom_basePriceChanged_writesRoomPriceChangedEntry() {
        RoomEntity room = createRoom(new BigDecimal("1000.00"));

        roomService.update(room.getId(), roomInputFrom(room, new BigDecimal("1200.00")));

        List<AuditLogEntity> entries = entriesFor(room.getId());
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getAction()).isEqualTo(AuditAction.ROOM_PRICE_CHANGED);
        assertThat(entries.get(0).getSummary()).contains("฿1,000").contains("฿1,200");
    }

    @Test
    void updateRoom_basePriceUnchanged_writesNoEntry() {
        RoomEntity room = createRoom(new BigDecimal("1000.00"));

        // Same price, only the description changes - must not be reported as a price change.
        RoomInput input = new RoomInput(room.getName(), "Updated description", room.getCapacity(), new BigDecimal("1000.00"));
        roomService.update(room.getId(), input);

        assertThat(entriesFor(room.getId())).isEmpty();
    }

    @Test
    void setPricing_writesRateOverrideChangedEntry() {
        RoomEntity room = createRoom(new BigDecimal("1000.00"));
        LocalDate from = LocalDate.now().plusDays(30);
        LocalDate to = LocalDate.now().plusDays(32);

        pricingService.setPricing(room.getId(), new PriceRangeInput(from.toString(), to.toString()).price(new BigDecimal("1500")));

        List<AuditLogEntity> entries = auditLogRepository.findAll().stream()
                .filter(e -> e.getAction() == AuditAction.RATE_OVERRIDE_CHANGED && room.getId().equals(e.getEntityId()))
                .toList();
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getEntityType()).isEqualTo(AuditEntityType.ROOM);
        assertThat(entries.get(0).getSummary()).contains("฿1,500").contains(com.sunsetbeach.mapper.DateText.date(from))
                .contains(com.sunsetbeach.mapper.DateText.date(to));
    }
}
