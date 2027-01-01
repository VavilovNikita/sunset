package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.TableEntity;
import com.sunsetbeach.entity.UserEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.TableRepository;
import com.sunsetbeach.repository.UserRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Two waiters take one free table: with {@code onlyIfTableFree} exactly one order is opened and the other waiter is told
 * which one. Not {@code @Transactional} - the race needs real commits.
 */
@SpringBootTest
class TableFirstOrderRaceTests extends AbstractIntegrationTest {

    @Autowired private OrderService orderService;
    @Autowired private TableRepository tableRepository;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private UserEntity waiter;
    private MenuItemEntity dish;
    private final List<String> tables = new ArrayList<>();

    @BeforeEach
    void setUp() {
        UserEntity user = new UserEntity();
        user.setEmail("waiter-" + UUID.randomUUID() + "@example.com");
        user.setName("Race Waiter");
        user.setPasswordHash("irrelevant-for-this-test");
        user.setRole(Role.WAITER);
        waiter = userRepository.saveAndFlush(user);
        MenuItemEntity item = new MenuItemEntity();
        item.setName("Race dish " + UUID.randomUUID());
        item.setDescription("");
        item.setCategory("Test");
        item.setDepartment(MenuDepartment.KITCHEN);
        item.setPrice(new BigDecimal("100.00"));
        item.setAvailable(true);
        dish = menuItemRepository.saveAndFlush(item);
    }

    @AfterEach
    void cleanUp() {
        for (String id : tables) {
            jdbc.update("DELETE FROM \"OrderItem\" WHERE \"orderId\" IN (SELECT id FROM \"Order\" WHERE \"tableId\" = ?)", id);
            jdbc.update("DELETE FROM \"Order\" WHERE \"tableId\" = ?", id);
            jdbc.update("DELETE FROM \"PosTable\" WHERE id = ?", id);
        }
        menuItemRepository.deleteById(dish.getId());
        userRepository.deleteById(waiter.getId());
    }

    private TableEntity freeTable() {
        TableEntity table = new TableEntity();
        table.setZone(Zone.RESTAURANT);
        table.setLabel("Race " + UUID.randomUUID().toString().substring(0, 8));
        table.setCapacity(2);
        TableEntity saved = tableRepository.saveAndFlush(table);
        tables.add(saved.getId());
        return saved;
    }

    private OrderCreateInput onTable(String tableId) {
        return new OrderCreateInput().tableId(tableId).items(List.of(new OrderItemInput(dish.getId(), 1)));
    }

    @Test
    void twoWaitersAtOnce_openOneOrder() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 8; round++) {
                TableEntity table = freeTable();
                CyclicBarrier start = new CyclicBarrier(2);
                List<Future<Object>> both = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    both.add(pool.submit(() -> {
                        start.await();
                        try {
                            return orderService.create(onTable(table.getId()).onlyIfTableFree(true), waiter.getId());
                        } catch (ConflictException e) {
                            return e;
                        }
                    }));
                }
                List<Object> results = List.of(both.get(0).get(), both.get(1).get());

                assertThat(results).filteredOn(r -> r instanceof Order).hasSize(1);
                Order opened = (Order) results.stream().filter(r -> r instanceof Order).findFirst().orElseThrow();
                assertThat(results).filteredOn(r -> r instanceof ConflictException).singleElement()
                        .satisfies(e -> assertThat(((ConflictException) e).getMessage())
                                .isEqualTo("Table " + table.getLabel() + " already has order #" + opened.getNumber() + ". Nothing was added."));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aSeparateBill_isOpenedWithoutTheFlag() {
        TableEntity table = freeTable();
        Order first = orderService.create(onTable(table.getId()).guestName("Anna"), waiter.getId());

        assertThatThrownBy(() -> orderService.create(onTable(table.getId()).onlyIfTableFree(true), waiter.getId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("#" + first.getNumber() + " (Anna)");
        assertThat(orderService.create(onTable(table.getId()), waiter.getId()).getNumber()).isNotEqualTo(first.getNumber());
    }
}
