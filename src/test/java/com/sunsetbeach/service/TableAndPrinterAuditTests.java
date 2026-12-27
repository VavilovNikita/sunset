package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sunsetbeach.AbstractIntegrationTest;
import com.sunsetbeach.entity.AuditLogEntity;
import com.sunsetbeach.entity.RoomEntity;
import com.sunsetbeach.model.PrinterDepartment;
import com.sunsetbeach.model.PrinterInput;
import com.sunsetbeach.model.Role;
import com.sunsetbeach.model.TableInput;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.repository.AuditLogRepository;
import com.sunsetbeach.repository.RoomRepository;
import com.sunsetbeach.security.StaffPrincipal;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Deleting a room type and changing tables and printers are in the history; a save that changes nothing is not. */
@SpringBootTest
@Transactional
class TableAndPrinterAuditTests extends AbstractIntegrationTest {

    // One per test: audit rows are committed on their own and outlive the test's rollback.
    private final String actor = "table-printer-audit-" + UUID.randomUUID();

    @Autowired private TableService tables;
    @Autowired private PrinterService printers;
    @Autowired private RoomService rooms;
    @Autowired private RoomRepository roomRepository;
    @Autowired private AuditLogRepository auditLog;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void signIn() {
        StaffPrincipal admin = new StaffPrincipal(actor, "audit@example.com", Role.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admin, null, List.of()));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        TransactionTemplate own = new TransactionTemplate(transactionManager);
        own.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        own.executeWithoutResult(tx -> auditLog.deleteAll(entries()));
    }

    private List<AuditLogEntity> entries() {
        return auditLog.findAll().stream().filter(e -> actor.equals(e.getActorUserId())).toList();
    }

    private List<String> summaries() {
        return entries().stream().map(AuditLogEntity::getSummary).toList();
    }

    @Test
    void tables() {
        String id = tables.create(new TableInput(Zone.RESTAURANT, "T-90", 4)).getId();
        tables.update(id, new TableInput(Zone.RESTAURANT, "T-90", 4));
        tables.update(id, new TableInput(Zone.RESTAURANT, "T-91", 6).isActive(false));
        tables.delete(id);

        assertThat(summaries()).containsExactlyInAnyOrder(
                "Table T-90 (restaurant, 4 seats) created",
                "Table T-90 changed: name T-90 -> T-91, seats 4 -> 6, switched off",
                "Table T-91 (restaurant, 6 seats) deleted");
    }

    @Test
    void printers() {
        PrinterInput input = new PrinterInput("Hot kitchen", PrinterDepartment.KITCHEN, "127.0.0.1").isActive(false);
        String id = printers.create(input).getId();
        printers.update(id, input);
        printers.update(id, new PrinterInput("Hot kitchen", PrinterDepartment.BAR, "127.0.0.2").isActive(false));
        printers.delete(id);

        assertThat(summaries()).containsExactlyInAnyOrder(
                "Printer Hot kitchen (kitchen, 127.0.0.1:9100) created",
                "Printer Hot kitchen changed: department kitchen -> bar, address 127.0.0.1:9100 -> 127.0.0.2:9100",
                "Printer Hot kitchen (bar, 127.0.0.2:9100) deleted");
    }

    @Test
    void deletingARoomType() {
        RoomEntity room = new RoomEntity();
        room.setName("Audit Villa");
        room.setDescription("Room used only by TableAndPrinterAuditTests");
        room.setCapacity(2);
        room.setBasePrice(new BigDecimal("1000.00"));
        rooms.delete(roomRepository.saveAndFlush(room).getId());

        assertThat(summaries()).containsExactly("Room type Audit Villa deleted");
    }
}
