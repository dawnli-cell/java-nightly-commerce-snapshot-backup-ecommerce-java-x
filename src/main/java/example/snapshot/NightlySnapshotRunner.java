package example.snapshot;

import example.snapshot.client.InfraiStorageClient;
import example.snapshot.config.SnapshotConfiguration;
import example.snapshot.domain.CommerceLedger;
import example.snapshot.service.NightlySnapshotService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class NightlySnapshotRunner {
    public static void main(String[] args) {
        LocalDate businessDate = args.length == 0 ? LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1)
            : LocalDate.parse(args[0]);
        SnapshotConfiguration config = SnapshotConfiguration.fromEnvironment();
        InfraiStorageClient infrai = new InfraiStorageClient(config.baseUri(), config.apiKey());
        boolean verify = Boolean.parseBoolean(System.getenv("SNAPSHOT_VERIFY_CLEANUP"));
        String bucket = verify ? "verify-" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 20) : config.bucket();
        NightlySnapshotService service = new NightlySnapshotService(infrai, bucket);

        CommerceLedger input = sampleLedger(businessDate);
        NightlySnapshotService.SnapshotReceipt receipt = verify
            ? service.verifyTemporary(businessDate, input) : service.run(businessDate, input);
        System.out.printf("snapshot stored: bucket=%s key=%s bytes=%d%n",
            receipt.bucket(), receipt.objectKey(), receipt.bytes());
    }

    private static CommerceLedger sampleLedger(LocalDate date) {
        Instant start = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        return new CommerceLedger(
            List.of(new CommerceLedger.Checkout("ord-1042", "cust-88", new BigDecimal("129.50"), start.plusSeconds(600))),
            List.of(new CommerceLedger.Fulfillment("ord-1042", "ship-7", "SHIPPED", start.plusSeconds(3600))),
            List.of(new CommerceLedger.Receipt("ord-1042", "rcpt-901", new BigDecimal("129.50"), start.plusSeconds(900))),
            List.of(
                new CommerceLedger.OrderUpdate("ord-1042", "PAID", start.plusSeconds(1200)),
                new CommerceLedger.OrderUpdate("ord-1042", "SHIPPED", start.plusSeconds(3600))
            )
        );
    }
}
