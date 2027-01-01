package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.TableEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.Booking;
import com.sunsetbeach.model.BookingChannel;
import com.sunsetbeach.model.JobFunction;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.SpaAppointment;
import com.sunsetbeach.model.SpaAppointmentCreateInput;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.model.SpaAppointmentStatusUpdateInput;
import com.sunsetbeach.model.SpaAppointmentTreatmentCreateInput;
import com.sunsetbeach.model.StaffBookingCreateInput;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.OrderItemRepository;
import com.sunsetbeach.repository.OrderRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.TableRepository;
import com.sunsetbeach.repository.UserRepository;
import com.sunsetbeach.security.JwtService;
import com.sunsetbeach.support.MutableClock;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

/**
 * How one spa appointment ends: completed and no-show wait for the start time, a cancelled or no-show one takes its
 * own unpaid treatments (and nothing else) off the bill, a paid one is left charged and says so, and a wrong mark can
 * be undone the same day. The clock stands at 2034-03-11 and is moved by the tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SpaAppointmentEndStateTests extends AbstractIntegrationTest {

    private static final String DAY = "2034-03-11";

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(DAY + "T09:10");
        }
    }

    @Autowired private MutableClock clock;
    @Autowired private SpaAppointmentService spa;
    @Autowired private BookingService bookingService;
    @Autowired private OrderService orderService;
    @Autowired private RoomRepository roomRepository;
    @Autowired private TableRepository tableRepository;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private JwtService jwtService;
    @Autowired private org.springframework.test.web.servlet.MockMvc mockMvc;

    private Booking booking;
    private TableEntity table;
    private UserEntity therapist;
    private UserEntity cashier;
    private MenuItemEntity massage;
    private MenuItemEntity facial;
    private MenuItemEntity smoothie;

    @BeforeEach
    void setUp() {
        clock.set(DAY + "T09:10");
        RoomEntity room = new RoomEntity();
        room.setName("Spa End Room " + UUID.randomUUID());
        room.setDescription("Used only by SpaAppointmentEndStateTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        com.sunsetbeach.entity.RoomUnitEntity unit = new com.sunsetbeach.entity.RoomUnitEntity();
        unit.setRoomId(roomRepository.saveAndFlush(room).getId());
        unit.setLabel("Spa End Unit " + UUID.randomUUID());
        unit.setActive(true);
        roomUnitRepository.saveAndFlush(unit);
        booking = bookingService.createStaffBooking(
                new StaffBookingCreateInput(room.getId(), "Spa End Guest", DAY, "2034-03-14", BookingChannel.WALK_IN, 1));
        table = new TableEntity();
        table.setZone(Zone.SPA);
        table.setLabel("Spa End Table " + UUID.randomUUID());
        table.setCapacity(2);
        table.setActive(true);
        table = tableRepository.saveAndFlush(table);
        therapist = user(Role.WAITER, JobFunction.THERAPIST.getValue());
        cashier = user(Role.CASHIER);
        massage = item("Massage", MenuDepartment.SPA, 60, "1500.00");
        facial = item("Facial", MenuDepartment.SPA, 30, "2000.00");
        smoothie = item("Smoothie", MenuDepartment.BAR, null, "120.00");
    }

    @Autowired private com.sunsetbeach.repository.RoomUnitRepository roomUnitRepository;

    private UserEntity user(Role role, String... functions) {
        UserEntity user = new UserEntity();
        user.setEmail("spa-end-" + UUID.randomUUID() + "@example.com");
        user.setName(user.getEmail());
        user.setPasswordHash("irrelevant-for-this-test");
        user.setRole(role);
        user.setJobFunctions(functions);
        return userRepository.saveAndFlush(user);
    }

    private MenuItemEntity item(String name, MenuDepartment department, Integer minutes, String price) {
        MenuItemEntity item = new MenuItemEntity();
        item.setName(name + " " + UUID.randomUUID());
        item.setDescription("spa end test item");
        item.setCategory("Test");
        item.setDepartment(department);
        item.setDurationMinutes(minutes);
        item.setPrice(new BigDecimal(price));
        item.setAvailable(true);
        return menuItemRepository.saveAndFlush(item);
    }

    private SpaAppointment book(String time) {
        return spa.create(new SpaAppointmentCreateInput(booking.getId(), table.getId(), therapist.getId(), massage.getId(), DAY, time), cashier.getId())
                .getAppointment();
    }

    private String orderFor(SpaAppointment appointment, OrderItemInput... lines) {
        return orderService.create(
                new OrderCreateInput().bookingId(booking.getId()).spaAppointmentId(appointment.getId()).items(List.of(lines)), cashier.getId()).getId();
    }

    private SpaAppointment mark(SpaAppointment appointment, SpaAppointmentStatus status) {
        return spa.updateStatus(appointment.getId(), new SpaAppointmentStatusUpdateInput(status), cashier.getId());
    }

    @Test
    void completedAndNoShow_waitForTheStartTime_cancellingDoesNot() {
        SpaAppointment first = book("10:00");
        for (SpaAppointmentStatus early : List.of(SpaAppointmentStatus.COMPLETED, SpaAppointmentStatus.NO_SHOW)) {
            assertThatThrownBy(() -> mark(first, early)).isInstanceOf(BadRequestException.class).hasMessageContaining("11 Mar 2034 at 10:00");
        }
        assertThat(mark(book("12:00"), SpaAppointmentStatus.CANCELLED).getStatus()).isEqualTo(SpaAppointmentStatus.CANCELLED);
        clock.set(DAY + "T10:00");
        assertThat(mark(first, SpaAppointmentStatus.COMPLETED).getStatus()).isEqualTo(SpaAppointmentStatus.COMPLETED);
    }

    @Test
    void cancelling_takesOnlyItsOwnTreatmentsOffTheUnpaidOrder() {
        SpaAppointment appointment = book("10:00");
        // Two massages on the bill, one of them not this appointment's; a facial it never booked; a drink.
        String orderId = orderFor(appointment, new OrderItemInput(massage.getId(), 2), new OrderItemInput(facial.getId(), 1), new OrderItemInput(smoothie.getId(), 1));

        SpaAppointment cancelled = mark(appointment, SpaAppointmentStatus.CANCELLED);

        assertThat(cancelled.getPaidOrderNumber()).isNull();
        assertThat(orderItemRepository.findByOrderId(orderId)).extracting(OrderItemEntity::getMenuItemId, OrderItemEntity::getQuantity)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(massage.getId(), 1),
                        org.assertj.core.groups.Tuple.tuple(facial.getId(), 1),
                        org.assertj.core.groups.Tuple.tuple(smoothie.getId(), 1));
        assertThat(orderRepository.findById(orderId).orElseThrow().getTotal()).isEqualByComparingTo("3620.00");
    }

    @Test
    void noShow_cancelsAnOrderThatWasOnlyItsTreatments() {
        SpaAppointment appointment = book("10:00");
        spa.addTreatment(appointment.getId(), new SpaAppointmentTreatmentCreateInput(massage.getId()), cashier.getId());
        String orderId = orderFor(appointment, new OrderItemInput(massage.getId(), 2));
        clock.set(DAY + "T10:20");

        mark(appointment, SpaAppointmentStatus.NO_SHOW);

        assertThat(orderItemRepository.findByOrderId(orderId)).isEmpty();
        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancellingAPaidAppointment_leavesTheChargeAndNamesTheOrder_inTheAnswerAndTheSchedule() {
        SpaAppointment appointment = book("10:00");
        String orderId = orderFor(appointment, new OrderItemInput(massage.getId(), 1));
        OrderEntity order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.PAID);
        orderRepository.saveAndFlush(order);

        assertThat(mark(appointment, SpaAppointmentStatus.CANCELLED).getPaidOrderNumber()).isEqualTo(order.getNumber());

        assertThat(orderItemRepository.findByOrderId(orderId)).hasSize(1);
        assertThat(spa.getSchedule(java.time.LocalDate.parse(DAY)).getAppointments()).singleElement()
                .satisfies(a -> assertThat(a.getPaidOrderNumber()).isEqualTo(order.getNumber()));
    }

    @Test
    void aWrongMark_isUndoneTheSameDayOnly_andNotIntoASlotGivenAway() {
        SpaAppointment appointment = book("10:00");
        clock.set(DAY + "T10:30");
        assertThat(mark(appointment, SpaAppointmentStatus.NO_SHOW).getMayReturnToBooked()).isTrue();
        assertThat(spa.returnToBooked(appointment.getId()).getStatus()).isEqualTo(SpaAppointmentStatus.BOOKED);

        // Just before midnight is still that day, whatever day it is in UTC; just after is not.
        mark(appointment, SpaAppointmentStatus.COMPLETED);
        clock.set(DAY + "T23:59");
        assertThat(spa.returnToBooked(appointment.getId()).getMayReturnToBooked()).isFalse();
        mark(appointment, SpaAppointmentStatus.NO_SHOW);
        clock.set("2034-03-12T00:01");
        assertThatThrownBy(() -> spa.returnToBooked(appointment.getId())).isInstanceOf(ConflictException.class).hasMessageContaining("on the day it was marked");

        clock.set(DAY + "T10:30");
        SpaAppointment other = book("10:30");
        assertThat(other.getStatus()).isEqualTo(SpaAppointmentStatus.BOOKED);
        // Last: a refused overlap aborts the transaction.
        assertThatThrownBy(() -> spa.returnToBooked(appointment.getId())).isInstanceOf(ConflictException.class);
    }

    @Test
    void puttingBackToBooked_isAManagers() throws Exception {
        SpaAppointment appointment = book("10:00");
        clock.set(DAY + "T10:30");
        mark(appointment, SpaAppointmentStatus.COMPLETED);

        for (Role role : List.of(Role.CASHIER, Role.MANAGER)) {
            UserEntity caller = user(role);
            String token = "Bearer " + jwtService.issue(new com.sunsetbeach.security.StaffPrincipal(caller.getId(), caller.getEmail(), role));
            mockMvc.perform(patch("/spa-appointments/" + appointment.getId() + "/status").header("Authorization", token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"BOOKED\"}"))
                    .andExpect(role == Role.MANAGER ? status().isOk() : status().isForbidden());
        }
    }
}
