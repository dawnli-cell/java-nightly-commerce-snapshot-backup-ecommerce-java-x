package example.snapshot.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class CommerceLedgerTest {
    public static void main(String[] args) {
        LocalDate date = LocalDate.parse("2026-09-04");
        Instant start = Instant.parse("2026-09-04T00:00:00Z");
        CommerceLedger ledger = new CommerceLedger(
            List.of(new CommerceLedger.Checkout("ord-9", "cust-2", new BigDecimal("80.00"), start)),
            List.of(new CommerceLedger.Fulfillment("ord-9", "ship-1", "PACKED", start.plusSeconds(120))),
            List.of(
                new CommerceLedger.Receipt("ord-9", "rcpt-a", new BigDecimal("30.00"), start.plusSeconds(30)),
                new CommerceLedger.Receipt("ord-9", "rcpt-b", new BigDecimal("50.00"), start.plusSeconds(60))
            ),
            List.of(
                new CommerceLedger.OrderUpdate("ord-9", "PAID", start.plusSeconds(20)),
                new CommerceLedger.OrderUpdate("ord-9", "READY_TO_SHIP", start.plusSeconds(90))
            )
        );

        Map<String, Object> snapshot = ledger.snapshot(date);
        @SuppressWarnings("unchecked")
        Map<String, Object> order = (Map<String, Object>) ((List<?>) snapshot.get("orders")).get(0);
        require("80.00".equals(order.get("captured_amount")), "partial receipts must sum to 80.00");
        require("READY_TO_SHIP".equals(order.get("customer_order_status")), "latest update must win");
        require("PACKED".equals(order.get("fulfillment_status")), "fulfillment must remain visible");
        System.out.println("CommerceLedgerTest passed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
