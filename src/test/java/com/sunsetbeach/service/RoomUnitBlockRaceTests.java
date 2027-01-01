package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.entity.RoomUnitEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.RoomUnitBlockInput;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.repository.RoomUnitRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Two people block the same room for overlapping days at the same moment: one block, one 409. */
@SpringBootTest
class RoomUnitBlockRaceTests extends AbstractIntegrationTest {

    @Autowired
    private Clock clock;

    @Autowired
    private RoomUnitService roomUnitService;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private RoomUnitRepository roomUnitRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private String roomId;

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM \"RoomUnitBlock\" WHERE \"roomUnitId\" IN (SELECT id FROM \"RoomUnit\" WHERE \"roomId\" = ?)", roomId);
        jdbc.update("DELETE FROM \"RoomUnit\" WHERE \"roomId\" = ?", roomId);
        jdbc.update("DELETE FROM \"Room\" WHERE id = ?", roomId);
    }

    @Test
    void overlappingBlocksAtOnce_leaveExactlyOne() throws Exception {
        RoomEntity room = new RoomEntity();
        room.setName("Block race " + UUID.randomUUID());
        room.setDescription("d");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        roomId = roomRepository.saveAndFlush(room).getId();
        LocalDate day = LocalDate.now(clock).plusDays(20);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                RoomUnitEntity unit = new RoomUnitEntity();
                unit.setRoomId(roomId);
                unit.setLabel("Race " + UUID.randomUUID());
                unit.setActive(true);
                String unitId = roomUnitRepository.saveAndFlush(unit).getId();

                CyclicBarrier barrier = new CyclicBarrier(2);
                List<Future<Boolean>> results = List.of(
                        pool.submit(() -> block(barrier, unitId, day, day.plusDays(3))), pool.submit(() -> block(barrier, unitId, day.plusDays(2), day.plusDays(5))));

                assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(true, false);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM \"RoomUnitBlock\" WHERE \"roomUnitId\" = ?", Integer.class, unitId)).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean block(CyclicBarrier barrier, String unitId, LocalDate from, LocalDate to) throws Exception {
        barrier.await();
        try {
            roomUnitService.createBlock(unitId, new RoomUnitBlockInput(from.toString(), to.toString(), "pipe"), null);
            return true;
        } catch (ConflictException e) {
            return false;
        }
    }
}
