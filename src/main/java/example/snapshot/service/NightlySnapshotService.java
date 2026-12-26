package example.snapshot.service;

import example.snapshot.client.InfraiStorageClient;
import example.snapshot.client.InfraiStorageClient.InfraiException;
import example.snapshot.domain.CommerceLedger;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Map;

public final class NightlySnapshotService {
    private final InfraiStorageClient infrai;
    private final String bucket;

    public NightlySnapshotService(InfraiStorageClient infrai, String bucket) {
        this.infrai = infrai;
        this.bucket = bucket;
    }

    public SnapshotReceipt run(LocalDate businessDate, CommerceLedger ledger) {
        ensureBucket();
        return store(businessDate, ledger);
    }

    /** Uses only a newly created bucket; never cleans up an existing bucket. */
    public SnapshotReceipt verifyTemporary(LocalDate businessDate, CommerceLedger ledger) {
        infrai.storage.bucket.create(bucket);
        String objectKey = "commerce/" + businessDate + "/snapshot.json";
        try {
            return store(businessDate, ledger);
        } finally {
            try {
                infrai.storage.object.delete(bucket, objectKey);
            } catch (InfraiException e) {
                if (e.statusCode() != 404) throw e;
            }
            // Listing after object deletion must succeed before deleting the bucket.
            Map<String, Object> remaining = infrai.storage.object.list(bucket);
            if (containsObject(remaining, objectKey)) {
                throw new IllegalStateException("Snapshot object still exists after deletion");
            }
            infrai.storage.bucket.delete(bucket);
            try {
                infrai.storage.object.list(bucket);
                throw new IllegalStateException("Bucket still exists after deletion");
            } catch (InfraiException e) {
                if (e.statusCode() != 404) throw e;
            }
            System.out.println("cleanup verified: bucket=" + bucket + " key=" + objectKey);
        }
    }

    private static boolean containsObject(Object value, String key) {
        if (value instanceof Map<?, ?> map) {
            return map.values().stream().anyMatch(item -> containsObject(item, key));
        }
        if (value instanceof Iterable<?> items) {
            for (Object item : items) if (containsObject(item, key)) return true;
        }
        return key.equals(value);
    }

    private SnapshotReceipt store(LocalDate businessDate, CommerceLedger ledger) {
        String objectKey = "commerce/" + businessDate + "/snapshot.json";
        String payload = SnapshotJson.write(ledger.snapshot(businessDate));
        String idempotencyKey = "commerce-snapshot-" + businessDate;
        Map<String, Object> stored = infrai.storage.object.put(
            bucket,
            objectKey,
            Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8)),
            "application/json",
            idempotencyKey
        );
        return new SnapshotReceipt(bucket, objectKey, payload.getBytes(StandardCharsets.UTF_8).length, stored);
    }

    private void ensureBucket() {
        try {
            infrai.storage.bucket.create(bucket);
        } catch (InfraiException e) {
            if (e.statusCode() != 409) throw e;
        }
    }

    public record SnapshotReceipt(String bucket, String objectKey, int bytes, Map<String, Object> storageData) {}

    private static final class SnapshotJson {
        private static String write(Object value) {
            if (value == null) return "null";
            if (value instanceof String text) return "\"" + escape(text) + "\"";
            if (value instanceof Number || value instanceof Boolean) return value.toString();
            if (value instanceof Map<?, ?> map) {
                return map.entrySet().stream()
                    .map(entry -> write(entry.getKey().toString()) + ":" + write(entry.getValue()))
                    .collect(java.util.stream.Collectors.joining(",", "{", "}"));
            }
            if (value instanceof Iterable<?> items) {
                java.util.List<String> encoded = new java.util.ArrayList<>();
                items.forEach(item -> encoded.add(write(item)));
                return String.join(",", encoded).transform(content -> "[" + content + "]");
            }
            throw new IllegalArgumentException("Unsupported snapshot value");
        }

        private static String escape(String text) {
            return text.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
        }
    }
}
