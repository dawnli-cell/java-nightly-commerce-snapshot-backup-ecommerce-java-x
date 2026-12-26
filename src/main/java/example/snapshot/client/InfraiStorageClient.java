package example.snapshot.client;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

public final class InfraiStorageClient {
    private static final int MAX_ATTEMPTS = 4;
    private final URI baseUri;
    private final String apiKey;
    private final HttpClient http;
    public final Storage storage = new Storage();

    public InfraiStorageClient(URI baseUri, String apiKey) {
        this.baseUri = baseUri;
        this.apiKey = apiKey;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public final class Storage {
        public final Bucket bucket = new Bucket();
        public final ObjectApi object = new ObjectApi();
    }

    public final class Bucket {
        public Map<String, Object> delete(String name) {
            return call("DELETE", "/v1/storage/bucket/delete/" + segment(name), null);
        }

        public Map<String, Object> create(String name) {
            return call("POST", "/v1/storage/bucket/create", Map.of("name", name));
        }
    }

    public final class ObjectApi {
        public Map<String, Object> list(String bucket) {
            return call("GET", "/v1/storage/object/list/" + segment(bucket), null);
        }

        public Map<String, Object> delete(String bucket, String key) {
            return call("DELETE", "/v1/storage/object/delete/" + segment(bucket) + "/" + segment(key), null);
        }

        public Map<String, Object> put(String bucket, String key, String dataBase64,
                                      String contentType, String idempotencyKey) {
            return call("PUT", "/v1/storage/object/put/" + segment(bucket) + "/" + segment(key), Map.of(
                "data_base64", dataBase64,
                "content_type", contentType,
                "idempotency_key", idempotencyKey
            ));
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(String method, String path, Map<String, Object> body) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(baseUri.resolve(path))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(Json.stringify(body)))
                .build();
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                throw new InfraiTransportException("Infrai request could not be completed", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InfraiTransportException("Infrai request was interrupted", e);
            }

            Map<String, Object> envelope;
            try {
                envelope = Json.parseObject(response.body());
            } catch (RuntimeException e) {
                throw new InfraiTransportException("Infrai returned an unreadable response", e);
            }

            if (response.statusCode() == 429 && attempt + 1 < MAX_ATTEMPTS) {
                pause(retryDelayMillis(response, attempt));
                continue;
            }
            if (!Boolean.TRUE.equals(envelope.get("ok"))) {
                Map<String, Object> error = envelope.get("error") instanceof Map<?, ?> raw
                    ? (Map<String, Object>) raw : Map.of();
                throw new InfraiException(
                    String.valueOf(error.getOrDefault("code", "REQUEST_REJECTED")),
                    String.valueOf(error.getOrDefault("message", "Request rejected")),
                    response.statusCode()
                );
            }
            if (response.statusCode() >= 500) {
                throw new InfraiTransportException("Infrai transport status " + response.statusCode());
            }
            return envelope.get("data") instanceof Map<?, ?> raw ? (Map<String, Object>) raw : Map.of();
        }
        throw new InfraiTransportException("Infrai request retry budget exhausted");
    }

    private static long retryDelayMillis(HttpResponse<?> response, int attempt) {
        return response.headers().firstValue("Retry-After")
            .flatMap(value -> {
                try { return java.util.Optional.of(Long.parseLong(value) * 1000L); }
                catch (NumberFormatException ignored) { return java.util.Optional.empty(); }
            })
            .orElse(250L * (1L << attempt));
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InfraiTransportException("Retry wait was interrupted", e);
        }
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static final class InfraiException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String code;
        private final int statusCode;

        public InfraiException(String code, String message, int statusCode) {
            super(message);
            this.code = code;
            this.statusCode = statusCode;
        }

        public String code() { return code; }
        public int statusCode() { return statusCode; }
    }

    public static final class InfraiTransportException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public InfraiTransportException(String message) { super(message); }
        public InfraiTransportException(String message, Throwable cause) { super(message, cause); }
    }
}
