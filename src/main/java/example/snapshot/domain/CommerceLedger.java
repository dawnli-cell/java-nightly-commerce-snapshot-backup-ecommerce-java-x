package example.snapshot.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CommerceLedger(
    List<Checkout> checkouts,
    List<Fulfillment> fulfillments,
    List<Receipt> receipts,
    List<OrderUpdate> orderUpdates
) {
    public record Checkout(String orderId, String customerId, BigDecimal authorizedAmount, Instant checkedOutAt) {}
    public record Fulfillment(String orderId, String shipmentId, String status, Instant updatedAt) {}
    public record Receipt(String orderId, String receiptId, BigDecimal capturedAmount, Instant issuedAt) {}
    public record OrderUpdate(String orderId, String status, Instant occurredAt) {}

    public Map<String, Object> snapshot(LocalDate businessDate) {
        Map<String, OrderUpdate> latestUpdates = new LinkedHashMap<>();
        orderUpdates.stream()
            .filter(update -> !update.occurredAt().isBefore(businessDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant()))
            .sorted(Comparator.comparing(OrderUpdate::occurredAt))
            .forEach(update -> latestUpdates.put(update.orderId(), update));

        List<Map<String, Object>> orders = checkouts.stream()
            .sorted(Comparator.comparing(Checkout::orderId))
            .map(checkout -> {
                BigDecimal captured = receipts.stream()
                    .filter(receipt -> receipt.orderId().equals(checkout.orderId()))
                    .map(Receipt::capturedAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
                String fulfillmentStatus = fulfillments.stream()
                    .filter(item -> item.orderId().equals(checkout.orderId()))
                    .max(Comparator.comparing(Fulfillment::updatedAt))
                    .map(Fulfillment::status)
                    .orElse("PENDING");
                OrderUpdate latest = latestUpdates.get(checkout.orderId());
                Map<String, Object> order = new LinkedHashMap<>();
                order.put("order_id", checkout.orderId());
                order.put("customer_id", checkout.customerId());
                order.put("authorized_amount", checkout.authorizedAmount().toPlainString());
                order.put("captured_amount", captured.toPlainString());
                order.put("fulfillment_status", fulfillmentStatus);
                order.put("customer_order_status", latest == null ? "CHECKED_OUT" : latest.status());
                return order;
            })
            .toList();

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("business_date", businessDate.toString());
        snapshot.put("order_count", orders.size());
        snapshot.put("orders", orders);
        return snapshot;
    }
}
