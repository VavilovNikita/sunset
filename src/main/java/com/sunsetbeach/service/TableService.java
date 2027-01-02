package com.sunsetbeach.service;

import com.sunsetbeach.entity.TableEntity;
import com.sunsetbeach.error.BadRequestException;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.NotFoundException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.mapper.TableMapper;
import com.sunsetbeach.model.AuditAction;
import com.sunsetbeach.model.AuditEntityType;
import com.sunsetbeach.model.OrderStatus;
import com.sunsetbeach.model.SpaAppointmentStatus;
import com.sunsetbeach.model.Table;
import com.sunsetbeach.model.TableInput;
import com.sunsetbeach.model.TablePositionInput;
import com.sunsetbeach.model.TableShape;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.repository.OrderRepository;
import com.sunsetbeach.repository.SpaAppointmentRepository;
import com.sunsetbeach.repository.TableRepository;
import com.sunsetbeach.util.NameText;
import com.sunsetbeach.util.NaturalOrder;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TableService {

    private static final List<OrderStatus> OPEN_STATUSES = List.of(OrderStatus.OPEN, OrderStatus.SENT);

    private final TransactionLock transactionLock;
    private final TableRepository tableRepository;
    private final OrderRepository orderRepository;
    private final TableMapper tableMapper;
    private final AuditLogService auditLogService;
    private final SpaAppointmentRepository spaAppointmentRepository;
    private final Clock clock;

    public TableService(
            TableRepository tableRepository,
            OrderRepository orderRepository,
            TableMapper tableMapper,
            AuditLogService auditLogService,
            SpaAppointmentRepository spaAppointmentRepository,
            Clock clock,
            TransactionLock transactionLock) {
        this.transactionLock = transactionLock;
        this.spaAppointmentRepository = spaAppointmentRepository;
        this.clock = clock;
        this.tableRepository = tableRepository;
        this.orderRepository = orderRepository;
        this.tableMapper = tableMapper;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<Table> list() {
        return tableRepository.findAll().stream().sorted(Comparator.comparing(TableEntity::getLabel, NaturalOrder.INSTANCE)).map(tableMapper::toDto).toList();
    }

    @Transactional
    public Table create(TableInput input) {
        requireLabelFree(input, null);
        TableEntity entity = new TableEntity();
        tableMapper.applyInput(entity, input);
        TableEntity saved = tableRepository.saveAndFlush(entity);
        auditLogService.record(AuditAction.POS_TABLE_CREATED, AuditEntityType.TABLE, saved.getId(), "Table " + describe(saved) + " created");
        return tableMapper.toDto(saved);
    }

    @Transactional
    public Table update(String id, TableInput input) {
        TableEntity entity = tableRepository.findById(id).orElseThrow(() -> new NotFoundException("Table not found"));
        requireNothingWouldBeLost(entity, input);
        // Asked only about a changed name or zone: two tables that already share one (old data) can still be edited.
        if (entity.getZone() != input.getZone() || !nameKey(entity.getLabel()).equals(nameKey(input.getLabel()))) {
            requireLabelFree(input, id);
        }
        String label = entity.getLabel();
        Zone zone = entity.getZone();
        int capacity = entity.getCapacity();
        TableShape shape = entity.getShape();
        boolean active = entity.isActive();
        tableMapper.applyInput(entity, input);
        TableEntity saved = tableRepository.saveAndFlush(entity);

        List<String> changes = new ArrayList<>();
        AuditChanges.add(changes, "name", label, saved.getLabel());
        AuditChanges.add(changes, "zone", words(zone), words(saved.getZone()));
        AuditChanges.add(changes, "seats", capacity, saved.getCapacity());
        AuditChanges.add(changes, "shape", words(shape), words(saved.getShape()));
        AuditChanges.addActive(changes, active, saved.isActive());
        if (!changes.isEmpty()) {
            auditLogService.record(
                    AuditAction.POS_TABLE_UPDATED, AuditEntityType.TABLE, saved.getId(), "Table " + label + " changed: " + String.join(", ", changes));
        }
        return tableMapper.toDto(saved);
    }

    /** Two "T5" in one zone are one table to everybody: the order goes to the wrong one. Case and spacing don't tell them apart. */
    private void requireLabelFree(TableInput input, String exceptId) {
        String wanted = nameKey(input.getLabel());
        transactionLock.hold("table-label");
        tableRepository.findByZone(input.getZone()).stream()
                .filter(t -> !t.getId().equals(exceptId) && nameKey(t.getLabel()).equals(wanted))
                .findFirst()
                .ifPresent(t -> {
                    throw new ConflictException("There is already a table " + t.getLabel() + " in this zone"
                            + (t.isActive() ? "." : " (switched off). Turn it back on or choose another name."));
                });
    }

    private static String nameKey(String label) {
        return NameText.collapse(label).toLowerCase(Locale.ROOT);
    }

    /**
     * What stands on a table is shown by the table: the spa schedule draws a row per active table of the spa zone, the
     * restaurant boards leave the spa zone out. A table that leaves its zone, or a spa table switched off, therefore
     * took its booked treatments or its open order off every screen - the guest came and nobody was expecting them.
     * Same rule as a room with an upcoming booking ({@link RoomUnitService#update}).
     */
    private void requireNothingWouldBeLost(TableEntity table, TableInput input) {
        boolean leavesZone = (table.getZone() == Zone.SPA) != (input.getZone() == Zone.SPA);
        boolean switchedOff = table.isActive() && Boolean.FALSE.equals(input.getIsActive());
        if (leavesZone && orderRepository.existsByTableIdAndStatusIn(table.getId(), OPEN_STATUSES)) {
            throw new ConflictException("Table " + table.getLabel() + " has an open order. Close it first, then change the zone.");
        }
        if (table.getZone() == Zone.SPA
                && (leavesZone || switchedOff)
                && spaAppointmentRepository.existsByTableIdAndStatusAndDateGreaterThanEqual(
                        table.getId(), SpaAppointmentStatus.BOOKED, LocalDate.now(clock))) {
            throw new ConflictException("Table " + table.getLabel() + " has booked treatments. Move them to another table or cancel them first.");
        }
    }

    /**
     * Batch, same all-or-nothing shape as {@link RoomUnitService#savePositions} - see that
     * method's own javadoc. Independent feature (the spa's own floor plan), same mechanics.
     */
    @Transactional
    public List<Table> savePositions(List<TablePositionInput> inputs) {
        for (TablePositionInput input : inputs) {
            BigDecimal x = input.getPositionX().orElse(null);
            BigDecimal y = input.getPositionY().orElse(null);
            if ((x == null) != (y == null)) {
                throw ValidationException.field("positionY", "positionX and positionY must both be set or both be null");
            }
            if (outOfRange(x)) {
                throw ValidationException.field("positionX", "The horizontal position must be between 0 and 1");
            }
            if (outOfRange(y)) {
                throw ValidationException.field("positionY", "The vertical position must be between 0 and 1");
            }
        }

        List<String> ids = inputs.stream().map(TablePositionInput::getTableId).toList();
        Map<String, TableEntity> entitiesById = tableRepository.findAllById(ids).stream().collect(Collectors.toMap(TableEntity::getId, e -> e));
        for (String id : ids) {
            if (!entitiesById.containsKey(id)) {
                throw new BadRequestException("Unknown table: " + id);
            }
        }

        List<TableEntity> saved = new ArrayList<>();
        for (TablePositionInput input : inputs) {
            TableEntity entity = entitiesById.get(input.getTableId());
            BigDecimal newX = input.getPositionX().orElse(null);
            BigDecimal newY = input.getPositionY().orElse(null);
            boolean changed = !positionEquals(entity.getPositionX(), newX) || !positionEquals(entity.getPositionY(), newY);

            entity.setPositionX(newX);
            entity.setPositionY(newY);
            saved.add(tableRepository.save(entity));

            if (changed) {
                auditLogService.record(
                        AuditAction.POS_TABLE_POSITION_UPDATED,
                        AuditEntityType.TABLE,
                        entity.getId(),
                        newX == null ? "Table " + entity.getLabel() + " removed from the spa floor plan" : "Table " + entity.getLabel() + " placed on the spa floor plan");
            }
        }
        tableRepository.flush();
        return saved.stream().map(tableMapper::toDto).toList();
    }

    private static boolean outOfRange(BigDecimal value) {
        return value != null && (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0);
    }

    /** Scale-insensitive comparison - "0.5" from a request body and "0.5000" round-tripped through numeric(5,4) are the same position. */
    private static boolean positionEquals(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.compareTo(b) == 0;
    }

    @Transactional
    public void delete(String id) {
        TableEntity entity = tableRepository.findById(id).orElseThrow(() -> new NotFoundException("Table not found"));
        if (orderRepository.existsByTableIdAndStatusIn(id, OPEN_STATUSES)) {
            throw new ConflictException("This table has open orders and can't be deleted.");
        }
        // Closed/cancelled orders may still reference this table; that FK is ON DELETE SET NULL. A spa
        // appointment's is not (its table is part of the record), and used to come back as a bare 500.
        if (spaAppointmentRepository.existsByTableId(id)) {
            throw new ConflictException("This table has treatments on record and can't be deleted. Deactivate it instead.");
        }
        String description = describe(entity);
        tableRepository.delete(entity);
        tableRepository.flush();
        auditLogService.record(AuditAction.POS_TABLE_DELETED, AuditEntityType.TABLE, id, "Table " + description + " deleted");
    }

    private static String describe(TableEntity table) {
        return table.getLabel() + " (" + words(table.getZone()) + ", " + table.getCapacity() + " seats)";
    }

    private static String words(Enum<?> value) {
        return AuditChanges.words(value);
    }
}
