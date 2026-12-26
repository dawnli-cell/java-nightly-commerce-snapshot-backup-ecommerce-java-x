package example.snapshot.config;

import java.net.URI;

public record SnapshotConfiguration(URI baseUri, String apiKey, String bucket) {
    public static SnapshotConfiguration fromEnvironment() {
        String apiKey = required("INFRAI_API_KEY");
        String bucket = System.getenv().getOrDefault("SNAPSHOT_BUCKET", "commerce-nightly-snapshots");
        return new SnapshotConfiguration(URI.create("https://api.infrai.cc"), apiKey, bucket);
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set");
        }
        return value;
    }
}
