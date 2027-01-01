package com.sunsetbeach.service;

import com.sunsetbeach.util.MoneyText;
import com.sunsetbeach.entity.OrderItemEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.CloseOrderInput;
import com.sunsetbeach.model.Order;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.model.PaymentMethod;
import java.math.BigDecimal;
import java.util.List;

/**
 * Reading and bounding what an order request carries (cash tendered, a line quantity, a note) and the
 * total of a list of lines. Pure - the {@link OrderService} entry points own the transactions and the
 * row locks around them.
 */
final class OrderInputRules {

    private OrderInputRules() {
    }

    /**
     * {@code CloseOrderInput.amountTendered} - what the guest handed over, as counted in the cash
     * dialog. Only ever checked and recorded, never charged: the payment is {@code Order.total}.
     */
    static BigDecimal parseTendered(CloseOrderInput input, BigDecimal total) {
        String raw = input.getAmountTendered();
        if (raw == null) {
            return null;
        }
        if (input.getMethod() != PaymentMethod.CASH) {
            throw ValidationException.field("amountTendered", "Cash tendered only applies to a cash payment");
        }
        BigDecimal tendered = MoneyText.parse("amountTendered", raw);
        if (tendered.compareTo(total) < 0) {
            throw ValidationException.field("amountTendered", "The cash tendered is less than the order total (" + com.sunsetbeach.mapper.PriceFormat.baht(total) + ")");
        }
        return tendered;
    }

    /** The cashier confirmed a sum; if the order costs something else by now, nobody agreed to the new one. */
    static void requireExpectedTotal(CloseOrderInput input, BigDecimal total) {
        if (input.getExpectedTotal() == null) {
            return;
        }
        BigDecimal expected = MoneyText.parse("expectedTotal", input.getExpectedTotal());
        if (expected.compareTo(total) != 0) {
            throw new ConflictException("The order changed: the total was " + com.sunsetbeach.mapper.PriceFormat.baht(expected) + " and is now "
                    + com.sunsetbeach.mapper.PriceFormat.baht(total) + ". Nothing was charged - check the items and close it again.");
        }
    }

    /** 1 to {@link #OrderService.MAX_LINE_QUANTITY}; the same rule as the spec's {@code OrderItemInput.quantity}, here for a merged line and for callers that skip Bean Validation. */
    static void requireLineQuantity(int quantity) {
        if (quantity < 1 || quantity > OrderService.MAX_LINE_QUANTITY) {
            throw ValidationException.field("quantity", "must be between 1 and " + OrderService.MAX_LINE_QUANTITY + " per line");
        }
    }

    /** The order's total is a column too: refused in words instead of failing at the write. */
    static BigDecimal requireFits(BigDecimal total) {
        if (MoneyText.isTooLarge(total)) {
            throw ValidationException.field("quantity", "The order's total would be too large");
        }
        return total;
    }

    /** Blank and {@code null} are the same "no note" for merge-matching purposes. */
    static String normalizeNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        return note.trim();
    }

    static BigDecimal sumTotal(List<OrderItemEntity> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemEntity item : items) {
            total = total.add(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return total;
    }
}
