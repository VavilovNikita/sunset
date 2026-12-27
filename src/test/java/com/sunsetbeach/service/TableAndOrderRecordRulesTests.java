package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.entity.SpaAppointmentEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.CloseOrderInput;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.OrderUpdateInput;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.ShiftOpenInput;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.Table;
import com.sunsetbeach.model.TableInput;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import com.sunsetbeach.repository.SpaAppointmentRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.StaffPrincipal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * A table may not take what stands on it off the screens, and a closed order is a record: both used to be accepted, the
 * first leaving a booked treatment on no row of the spa schedule, the second rewriting a paid order's table and note.
 */
@SpringBootTest
@Transactional
class TableAndOrderRecordRulesTests extends AbstractIntegrationTest {

    @Autowired private TableService tableService;
    @Autowired private OrderService orderService;
    @Autowired private ShiftService shiftService;
    @Autowired private BookingService bookingService;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomUnitRepository roomUnitRepository;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpaAppointmentRepository spaAppointmentRepository;
    @Autowired private Clock clock;

    private UserEntity cashier;
    private MenuItemEntity beer;

    @BeforeEach
    void setUp() {
        cashier = new UserEntity();
        cashier.setEmail("record-rules-" + UUID.randomUUID() + "@example.com");
        cashier.setName(cashier.getEmail());
        cashier.setPasswordHash("irrelevant");
        cashier.setRole(Role.CASHIER);
        cashier = userRepository.saveAndFlush(cashier);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new StaffPrincipal(cashier.getId(), cashier.getEmail(), Role.CASHIER), null, List.of()));
        beer = new MenuItemEntity();
        beer.setName("Beer " + UUID.randomUUID());
        beer.setDescription("");
        beer.setCategory("Record rules");
        beer.setPrice(new BigDecimal("120.00"));
        beer.setAvailable(true);
        beer = menuItemRepository.saveAndFlush(beer);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private Table table(Zone zone) {
        return tableService.create(new TableInput(zone, "T " + UUID.randomUUID(), 2));
    }

    private void book(Table table, LocalDate date, SpaAppointmentStatus status) {
        RoomEntity room = new RoomEntity();
        room.setName("Record rules room " + UUID.randomUUID());
        room.setDescription("");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        room = roomRepository.saveAndFlush(room);
        RoomUnitEntity unit = new RoomUnitEntity();
        unit.setRoomId(room.getId());
        unit.setLabel("RR " + UUID.randomUUID());
        unit.setActive(true);
        roomUnitRepository.saveAndFlush(unit);
        LocalDate checkIn = LocalDate.now(clock).plusDays(400);
        SpaAppointmentEntity a = new SpaAppointmentEntity();
        a.setBookingId(bookingService.createStaffBooking(new StaffBookingCreateInput(
                        room.getId(), "Spa guest", checkIn.toString(), checkIn.plusDays(1).toString(), BookingChannel.WALK_IN, 1))
                .getId());
        a.setTableId(table.getId());
        a.setTherapistUserId(cashier.getId());
        a.setCreatedByUserId(cashier.getId());
        a.setDate(date);
        a.setStartTime(LocalTime.of(11, 0));
        a.setDurationMinutes(60);
        a.setStatus(status);
        spaAppointmentRepository.saveAndFlush(a);
    }

    private static TableInput as(Table t, Zone zone, boolean active) {
        return new TableInput(zone, t.getLabel(), t.getCapacity()).isActive(active);
    }

    @Test
    void aSpaTableWithBookedTreatments_isNeitherSwitchedOffNorMovedOutOfTheSpa() {
        Table spa = table(Zone.SPA);
        book(spa, LocalDate.now(clock).plusDays(2), SpaAppointmentStatus.BOOKED);

        assertThatThrownBy(() -> tableService.update(spa.getId(), as(spa, Zone.SPA, false)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("booked treatments");
        assertThatThrownBy(() -> tableService.update(spa.getId(), as(spa, Zone.BAR, true)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("booked treatments");

        // A rename changes nothing about where the treatments are shown.
        assertThat(tableService.update(spa.getId(), new TableInput(Zone.SPA, "Renamed " + UUID.randomUUID(), 1)).getLabel()).startsWith("Renamed");
    }

    @Test
    void treatmentsThatAreOverOrCancelled_doNotHoldTheTable_butKeepItFromBeingDeleted() {
        Table spa = table(Zone.SPA);
        book(spa, LocalDate.now(clock).minusDays(1), SpaAppointmentStatus.COMPLETED);
        book(spa, LocalDate.now(clock).plusDays(2), SpaAppointmentStatus.CANCELLED);

        assertThatThrownBy(() -> tableService.delete(spa.getId()))
                .isInstanceOf(ConflictException.class).hasMessageContaining("treatments on record");
        assertThat(tableService.update(spa.getId(), as(spa, Zone.SPA, false)).getIsActive()).isFalse();
    }

    @Test
    void aTableWithAnOpenOrder_keepsItsZone() {
        Table table = table(Zone.RESTAURANT);
        orderService.create(new OrderCreateInput().tableId(table.getId()).items(List.of(new OrderItemInput(beer.getId(), 1))), cashier.getId());

        assertThatThrownBy(() -> tableService.update(table.getId(), as(table, Zone.SPA, true)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("open order");
        // Another restaurant zone shows on the same boards; the boards also draw an inactive table that has an order.
        assertThat(tableService.update(table.getId(), as(table, Zone.BAR, false)).getZone()).isEqualTo(Zone.BAR);
    }

    @Test
    void aPaidOrACancelledOrder_isNotChanged() {
        Table table = table(Zone.RESTAURANT);
        shiftService.open(cashier.getId(), new ShiftOpenInput());
        Order paid = orderService.create(new OrderCreateInput().tableId(table.getId()).items(List.of(new OrderItemInput(beer.getId(), 1))), cashier.getId());
        orderService.close(paid.getId(), new CloseOrderInput(PaymentMethod.CARD), cashier.getId());
        Order cancelled = orderService.create(new OrderCreateInput().tableId(table.getId()).items(List.of(new OrderItemInput(beer.getId(), 1))), cashier.getId());
        orderService.cancel(cancelled.getId(), null, cashier.getId(), Role.CASHIER);

        for (String id : List.of(paid.getId(), cancelled.getId())) {
            assertThatThrownBy(() -> orderService.update(id, new OrderUpdateInput().note("rewritten"))).isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> orderService.update(id, new OrderUpdateInput().tableId(null))).isInstanceOf(ConflictException.class);
        }
        assertThat(orderService.getById(paid.getId()).getTableId().get()).isEqualTo(table.getId());
    }

    @Test
    void anUnsentLine_isChangedAndRemoved_andTheTotalFollows() {
        Order order = orderService.create(new OrderCreateInput().items(List.of(new OrderItemInput(beer.getId(), 1))), cashier.getId());
        String line = order.getItems().get(0).getId();

        assertThat(orderService.updateItem(order.getId(), line, new OrderItemInput(beer.getId(), 3)).getTotal()).isEqualTo("360.00");

        Order emptied = orderService.deleteItem(order.getId(), line);
        assertThat(emptied.getItems()).isEmpty();
        assertThat(emptied.getTotal()).isEqualTo("0.00");
    }
}
