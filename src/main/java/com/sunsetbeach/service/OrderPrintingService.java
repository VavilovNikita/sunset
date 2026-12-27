package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.entity.MenuItemEntity;
import com.sunsetbeach.entity.OrderEntity;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.entity.OrderItemVoidEntity;
import com.sunsetbeach.entity.PaymentEntity;
import com.sunsetbeach.entity.PrintJobEntity;
import com.sunsetbeach.entity.PrinterEntity;
import com.sunsetbeach.mapper.PriceFormat;
import com.sunsetbeach.mapper.PrintJobMapper;
import com.sunsetbeach.mapper.TimestampFormat;
import com.sunsetbeach.model.MenuDepartment;
import com.sunsetbeach.model.PaymentMethod;
import com.sunsetbeach.model.PrintAttemptResult;
import com.sunsetbeach.model.PrintDocumentType;
import com.sunsetbeach.model.PrintLayoutDocument;
import com.sunsetbeach.model.PrinterCodepage;
import com.sunsetbeach.model.PrinterDepartment;
import com.sunsetbeach.model.Zone;
import com.sunsetbeach.repository.MenuItemRepository;
import com.sunsetbeach.repository.TableRepository;
import com.sunsetbeach.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Builds and queues the three Order-triggered print documents (kitchen/bar ticket, pre-bill,
 * guest receipt). Kitchen/bar tickets never carry prices; pre-bill/receipt always do. All three
 * resolve {@code OrderItem.menuItemId} -&gt; name with one batched lookup, same pattern as
 * {@code BookingService.listPosOrders}/{@code ShiftService.exportCsv} - never one query per line
 * item. Every public method here swallows its own failures (mirrors {@link EmailService}):
 * a printer being down must never fail the order operation that triggered the print.
 */
@Service
public class OrderPrintingService {

    private static final Logger log = LoggerFactory.getLogger(OrderPrintingService.class);

    private final PrintService printService;
    private final PrintJobMapper printJobMapper;
    private final MenuItemRepository menuItemRepository;
    private final TableRepository tableRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final VatSettingsService vatSettingsService;
    private final PrintLayoutService printLayoutService;
    private final OrderRooms orderRooms;

    public OrderPrintingService(
            PrintService printService,
            PrintJobMapper printJobMapper,
            MenuItemRepository menuItemRepository,
            TableRepository tableRepository,
            UserRepository userRepository,
            Clock clock,
            VatSettingsService vatSettingsService,
            PrintLayoutService printLayoutService,
            OrderRooms orderRooms) {
        this.orderRooms = orderRooms;
        this.clock = clock;
        this.printLayoutService = printLayoutService;
        this.vatSettingsService = vatSettingsService;
        this.printService = printService;
        this.printJobMapper = printJobMapper;
        this.menuItemRepository = menuItemRepository;
        this.tableRepository = tableRepository;
        this.userRepository = userRepository;
    }

    /**
     * OPEN -&gt; SENT: splits line items by {@link MenuItemEntity#getDepartment()} and prints one
     * ticket per department that (a) has at least one item and (b) has an active printer - an
     * order with only drinks never touches the kitchen printer. A department with no active
     * printer gets no ticket and is returned, so the person who pressed Send is told: there is no
     * job in the print queue to notice it by.
     */
    public Set<PrinterDepartment> printTickets(OrderEntity order, List<OrderItemEntity> items) {
        Set<PrinterDepartment> withoutPrinter = EnumSet.noneOf(PrinterDepartment.class);
        try {
            if (items.isEmpty()) {
                return withoutPrinter;
            }
            Map<String, MenuItemEntity> menuItemsById = resolveMenuItems(items);
            Map<MenuDepartment, List<OrderItemEntity>> byDepartment = items.stream()
                    .collect(Collectors.groupingBy(item -> menuDepartmentOf(item, menuItemsById)));

            for (Map.Entry<MenuDepartment, List<OrderItemEntity>> entry : byDepartment.entrySet()) {
                // A treatment never generates a kitchen/bar ticket - see MenuDepartment's own
                // openapi.yaml description. Billing still happens normally: this only skips
                // printTickets, never printGuestReceipt, which reads straight from the order/
                // items and doesn't route by department at all.
                if (entry.getKey() == MenuDepartment.SPA) {
                    continue;
                }
                PrinterDepartment printerDepartment =
                        entry.getKey() == MenuDepartment.BAR ? PrinterDepartment.BAR : PrinterDepartment.KITCHEN;
                PrintDocumentType documentType =
                        printerDepartment == PrinterDepartment.BAR ? PrintDocumentType.BAR_TICKET : PrintDocumentType.KITCHEN_TICKET;
                printService.findActivePrinter(printerDepartment).ifPresentOrElse(printer -> {
                    byte[] payload = buildTicketPayload(order, entry.getValue(), menuItemsById, printer.getCodepage(), printerDepartment);
                    printService.queue(
                            printer,
                            documentType,
                            (printerDepartment == PrinterDepartment.BAR ? "Bar ticket" : "Kitchen ticket") + " — " + orderLabel(order),
                            payload);
                }, () -> withoutPrinter.add(printerDepartment));
            }
        } catch (Exception e) {
            log.error("printTickets failed for order {}", order.getId(), e);
        }
        return withoutPrinter;
    }

    /**
     * {@code POST /orders/{id}/items/{itemId}/void} - tells the station that already has the line
     * on paper to stop making it. Same department routing and best-effort contract as
     * {@link #printTickets}; a SPA line never had a ticket, so it gets no void ticket either.
     * Returns the department that has no active printer and so was not told, if any.
     */
    public Optional<PrinterDepartment> printVoidTicket(OrderEntity order, OrderItemVoidEntity voided, MenuItemEntity menuItem) {
        try {
            MenuDepartment department = menuItem != null ? menuItem.getDepartment() : MenuDepartment.KITCHEN;
            if (department == MenuDepartment.SPA) {
                return Optional.empty();
            }
            PrinterDepartment printerDepartment = department == MenuDepartment.BAR ? PrinterDepartment.BAR : PrinterDepartment.KITCHEN;
            PrintDocumentType documentType =
                    printerDepartment == PrinterDepartment.BAR ? PrintDocumentType.BAR_TICKET : PrintDocumentType.KITCHEN_TICKET;
            Optional<PrinterEntity> active = printService.findActivePrinter(printerDepartment);
            active.ifPresent(printer -> {
                PrintRenderer.Rendered rendered = PrintRenderer.voided(
                        printLayoutService.style(layoutOf(printerDepartment)),
                        new PrintRenderer.VoidContent(
                                new PrintRenderer.OrderHead(
                                        describeLocation(order),
                                        orderLabel(order),
                                        "Time: " + TimestampFormat.readableHotel(TimestampFormat.nowUtc(clock), clock)),
                                voided.getQuantity() + "x " + (menuItem != null ? menuItem.getName() : "Unknown item"),
                                voided.getNote(),
                                voided.getReason()));
                printService.queue(
                        printer,
                        documentType,
                        (printerDepartment == PrinterDepartment.BAR ? "Bar void" : "Kitchen void") + " — " + orderLabel(order),
                        PrintRenderer.toEscPos(rendered, printer.getCodepage()));
            });
            return active.isEmpty() ? Optional.of(printerDepartment) : Optional.empty();
        } catch (Exception e) {
            log.error("printVoidTicket failed for order {}", order.getId(), e);
            return Optional.empty();
        }
    }

    /** {@code POST /orders/{id}/print-prebill} - no-op result (not an exception) when there's no active CASHIER printer. */
    public PrintAttemptResult printPrebill(OrderEntity order, List<OrderItemEntity> items) {
        try {
            PrinterEntity printer = printService.findActivePrinter(PrinterDepartment.CASHIER).orElse(null);
            if (printer == null) {
                return new PrintAttemptResult(false);
            }
            Map<String, MenuItemEntity> menuItemsById = resolveMenuItems(items);
            byte[] payload = buildPriceListPayload(
                    PrintRenderer.ReceiptKind.PREBILL, order, items, menuItemsById, printer.getCodepage(), null, null);
            PrintJobEntity job = printService.queueAndAttempt(
                    printer, PrintDocumentType.PREBILL, "Pre-bill — " + orderLabel(order), payload);
            return new PrintAttemptResult(true).job(printJobMapper.toDto(job));
        } catch (Exception e) {
            log.error("printPrebill failed for order {}", order.getId(), e);
            return new PrintAttemptResult(false);
        }
    }

    /** {@code POST /orders/{id}/close} - fire-and-forget, same as {@link #printTickets}. */
    public void printGuestReceipt(OrderEntity order, List<OrderItemEntity> items, PaymentEntity payment, BookingEntity booking) {
        try {
            printService.findActivePrinter(PrinterDepartment.CASHIER).ifPresent(printer -> {
                Map<String, MenuItemEntity> menuItemsById = resolveMenuItems(items);
                byte[] payload = buildPriceListPayload(
                        PrintRenderer.ReceiptKind.RECEIPT, order, items, menuItemsById, printer.getCodepage(), payment, booking);
                String summary = "Guest receipt — " + orderLabel(order) + " (" + describePayment(payment, booking) + ")";
                printService.queue(printer, PrintDocumentType.GUEST_RECEIPT, summary, payload);
            });
        } catch (Exception e) {
            log.error("printGuestReceipt failed for order {}", order.getId(), e);
        }
    }

    /**
     * {@code POST /orders/{id}/print-receipt} - the same receipt as {@link #printGuestReceipt},
     * titled as a copy, attempted before responding like the pre-bill (someone is waiting for it).
     */
    public PrintAttemptResult reprintGuestReceipt(OrderEntity order, List<OrderItemEntity> items, PaymentEntity payment, BookingEntity booking) {
        try {
            PrinterEntity printer = printService.findActivePrinter(PrinterDepartment.CASHIER).orElse(null);
            if (printer == null) {
                return new PrintAttemptResult(false);
            }
            byte[] payload = buildPriceListPayload(
                    PrintRenderer.ReceiptKind.RECEIPT_COPY, order, items, resolveMenuItems(items), printer.getCodepage(), payment, booking);
            String summary = "Guest receipt copy — " + orderLabel(order) + " (" + describePayment(payment, booking) + ")";
            PrintJobEntity job = printService.queueAndAttempt(printer, PrintDocumentType.GUEST_RECEIPT, summary, payload);
            return new PrintAttemptResult(true).job(printJobMapper.toDto(job));
        } catch (Exception e) {
            log.error("reprintGuestReceipt failed for order {}", order.getId(), e);
            return new PrintAttemptResult(false);
        }
    }

    /**
     * The payment-method suffix on a guest receipt's summary - the only thing distinguishing a
     * card receipt from a room-charge one in the print-job queue without opening the preview.
     * No amount here (same "no money in a one-line summary" rule as the kitchen/bar ticket and
     * pre-bill summaries), just method - and, for ROOM_CHARGE, whose room it landed on.
     */
    private static String describePayment(PaymentEntity payment, BookingEntity booking) {
        if (payment.getMethod() == PaymentMethod.ROOM_CHARGE && booking != null) {
            return paymentMethodLabel(payment.getMethod()) + " — " + booking.getGuestName();
        }
        return paymentMethodLabel(payment.getMethod());
    }

    /** What staff read in the print queue and on paper - never the enum value. */
    private static String paymentMethodLabel(PaymentMethod method) {
        return switch (method) {
            case CASH -> "Cash";
            case CARD -> "Card";
            case ROOM_CHARGE -> "Room charge";
            case OTHER -> "Other";
        };
    }

    private Map<String, MenuItemEntity> resolveMenuItems(List<OrderItemEntity> items) {
        List<String> ids = items.stream().map(OrderItemEntity::getMenuItemId).distinct().toList();
        return menuItemRepository.findAllById(ids).stream().collect(Collectors.toMap(MenuItemEntity::getId, m -> m));
    }

    private static MenuDepartment menuDepartmentOf(OrderItemEntity item, Map<String, MenuItemEntity> menuItemsById) {
        MenuItemEntity menuItem = menuItemsById.get(item.getMenuItemId());
        return menuItem != null ? menuItem.getDepartment() : MenuDepartment.KITCHEN;
    }

    private byte[] buildTicketPayload(
            OrderEntity order,
            List<OrderItemEntity> items,
            Map<String, MenuItemEntity> menuItemsById,
            PrinterCodepage codepage,
            PrinterDepartment department) {
        List<PrintRenderer.TicketItem> ticketItems = new ArrayList<>();
        for (OrderItemEntity item : items) {
            MenuItemEntity menuItem = menuItemsById.get(item.getMenuItemId());
            String name = menuItem != null ? menuItem.getName() : "Unknown item";
            ticketItems.add(new PrintRenderer.TicketItem(item.getQuantity() + "x " + name, item.getNote()));
        }
        PrintRenderer.Rendered rendered = PrintRenderer.ticket(
                printLayoutService.style(layoutOf(department)),
                new PrintRenderer.TicketContent(
                        new PrintRenderer.OrderHead(
                                describeLocation(order),
                                orderLabel(order),
                                "Time: " + TimestampFormat.readableHotel(TimestampFormat.nowUtc(clock), clock)),
                        "Waiter: " + resolveWaiterLabel(order.getOpenedByUserId()),
                        ticketItems,
                        null));
        return PrintRenderer.toEscPos(rendered, codepage);
    }

    private static PrintLayoutDocument layoutOf(PrinterDepartment department) {
        return department == PrinterDepartment.BAR ? PrintLayoutDocument.BAR_TICKET : PrintLayoutDocument.KITCHEN_TICKET;
    }

    /**
     * Shared by pre-bill and guest receipt - both are "items with prices + total", differing
     * only in the trailing block: nothing (pre-bill) vs. payment method / room-charge note
     * (receipt, when {@code payment} is non-null). What is on it and how it looks is the
     * admin's {@code PrintLayout}; the layout itself is {@link PrintRenderer}'s.
     */
    private byte[] buildPriceListPayload(
            PrintRenderer.ReceiptKind kind,
            OrderEntity order,
            List<OrderItemEntity> items,
            Map<String, MenuItemEntity> menuItemsById,
            PrinterCodepage codepage,
            PaymentEntity payment,
            BookingEntity booking) {
        List<PrintRenderer.Row> rows = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemEntity item : items) {
            MenuItemEntity menuItem = menuItemsById.get(item.getMenuItemId());
            String name = menuItem != null ? menuItem.getName() : "Unknown item";
            BigDecimal lineTotal = item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            total = total.add(lineTotal);
            rows.add(new PrintRenderer.Row(item.getQuantity() + "x " + name, PriceFormat.asDecimalString(lineTotal)));
        }
        // Every price here already includes VAT, so this is a breakdown of the total, not an
        // addition to it - the same figure the ledger and Z410 take out of the same gross.
        BigDecimal vatRate = vatSettingsService.currentRate();

        List<String> paymentLines = null;
        if (payment != null) {
            if (payment.getMethod() == PaymentMethod.ROOM_CHARGE && booking != null) {
                paymentLines = List.of(
                        "Charged to room: " + orderRooms.labelAt(booking, payment.getCreatedAt()).orElseGet(() -> booking.getRoom().getName()),
                        "Guest: " + booking.getGuestName(),
                        "Booking #" + shortId(booking.getId()));
            } else {
                paymentLines = List.of("Payment: " + paymentMethodLabel(payment.getMethod()));
            }
        }
        PrintRenderer.ReceiptContent content = new PrintRenderer.ReceiptContent(
                new PrintRenderer.OrderHead(
                        describeLocation(order),
                        orderLabel(order) + " (ref " + shortId(order.getId()) + ")",
                        "Time: " + TimestampFormat.readableHotel(TimestampFormat.nowUtc(clock), clock)),
                rows,
                PriceFormat.asDecimalString(total),
                "incl. VAT " + vatRate.stripTrailingZeros().toPlainString() + "%",
                PriceFormat.asDecimalString(RevenueClassification.vatInside(total, vatRate)),
                paymentLines,
                null);
        PrintLayoutDocument layout = kind == PrintRenderer.ReceiptKind.PREBILL ? PrintLayoutDocument.PREBILL : PrintLayoutDocument.RECEIPT;
        PrintRenderer.Rendered rendered =
                PrintRenderer.receipt(printLayoutService.style(layout), kind, content, printLayoutService.logoPng());
        return PrintRenderer.toEscPos(rendered, codepage);
    }

    /** Also the {@code locationLabel} on a guest's {@code GuestOrderView} - same identifier a printed ticket shows staff. */
    public String describeLocation(OrderEntity order) {
        if (order.getTableId() != null) {
            return tableRepository
                    .findById(order.getTableId())
                    .map(t -> zoneLabel(t.getZone()) + " – " + t.getLabel())
                    .orElseGet(() -> orderLabel(order));
        }
        if (order.getGuestName() != null && !order.getGuestName().isBlank()) {
            return "Takeaway – " + order.getGuestName();
        }
        return orderRooms.labelOf(order).map(room -> "Room " + room).orElseGet(() -> orderLabel(order));
    }

    /**
     * {@code null} now means specifically "a guest placed this room-service order, not a staff
     * member" (see {@code Order.openedByUserId}'s own openapi.yaml description) - the kitchen
     * printing a ticket with no waiter to ask about it is exactly the case worth calling out by
     * name, so this prints "Room service" rather than the old placeholder dash.
     */
    private String resolveWaiterLabel(String userId) {
        if (userId == null) {
            return "Room service";
        }
        return userRepository.findById(userId).map(u -> u.getEmail()).orElse(userId);
    }

    private static String zoneLabel(Zone zone) {
        return switch (zone) {
            case RESTAURANT -> "Restaurant";
            case BAR -> "Bar";
            case SPA -> "Spa";
            case POOL -> "Pool";
            case ROOM_SERVICE -> "Room service";
        };
    }

    /** {@code Order.number} - the receipt number staff and guests see; falls back to the id prefix only for an unsaved order. */
    private static String orderLabel(OrderEntity order) {
        return order.getNumber() != null ? "Order #" + order.getNumber() : "Order #" + shortId(order.getId());
    }

    private static String shortId(String id) {
        return (id.length() > 8 ? id.substring(0, 8) : id).toUpperCase();
    }
}
