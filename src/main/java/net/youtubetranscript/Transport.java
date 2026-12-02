package net.youtubetranscript;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** HTTP layer: headers, error mapping and the retry loop. */
final class Transport {
    private static final long MAX_RETRY_AFTER_MS = 60_000L;

    /** A successful (2xx) response. */
    static final class Response {
        final int status;
        final byte[] body;

        Response(int status, byte[] body) {
            this.status = status;
            this.body = body;
        }

        String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    /** What to send and how aggressively to retry it. */
    static final class Call {
        final String method;
        final String path;
        final Map<String, String> query = new LinkedHashMap<>();
        String jsonBody;
        String idempotencyKey;
        /** Retry on retryable errors (GET, DELETE, POST /v1/transcript with Idempotency-Key). */
        boolean retry;
        /** Retry 429 too; polling loops turn this off and handle 429 themselves. */
        boolean retryOn429 = true;

        Call(String method, String path) {
            this.method = method;
            this.path = path;
        }

        Call query(String key, Object value) {
            if (value != null) {
                query.put(key, String.valueOf(value));
            }
            return this;
        }

        Call body(Object json) {
            this.jsonBody = Json.stringify(json);
            return this;
        }

        Call retryable() {
            this.retry = true;
            return this;
        }

        Call noRetryOn429() {
            this.retryOn429 = false;
            return this;
        }

        Call idempotencyKey(String key) {
            this.idempotencyKey = key;
            return this;
        }
    }

    private final String apiKey;
    private final String baseUrl;
    private final Duration timeout;
    private final int maxRetries;
    private final HttpClient http;
    private final Sleeper sleeper;

    Transport(String apiKey, String baseUrl, Duration timeout, int maxRetries, HttpClient http, Sleeper sleeper) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.timeout = timeout;
        this.maxRetries = maxRetries;
        this.http = http;
        this.sleeper = sleeper;
    }

    void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw YouTubeTranscriptException.local("INTERRUPTED", "Interrupted while waiting", e);
        }
    }

    static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    Response execute(Call call) {
        for (int attempt = 0; ; attempt++) {
            try {
                return attemptOnce(call);
            } catch (YouTubeTranscriptException e) {
                boolean again = call.retry
                        && e.isRetryable()
                        && attempt < maxRetries
                        && (call.retryOn429 || e.status() != 429);
                if (!again) {
                    throw e;
                }
                sleep(retryDelayMillis(e, attempt));
            }
        }
    }

    /** Wait time before the next try: {@code Retry-After} (capped at 60 s) or 0.5 s * 2^n + 0-250 ms jitter. */
    static long retryDelayMillis(YouTubeTranscriptException e, int attempt) {
        if (e.retryAfter() != null) {
            return Math.min(MAX_RETRY_AFTER_MS, Math.max(0L, Math.round(e.retryAfter() * 1000.0)));
        }
        long base = 500L << Math.min(attempt, 20);
        return Math.min(MAX_RETRY_AFTER_MS, base) + ThreadLocalRandom.current().nextLong(0, 251);
    }

    private Response attemptOnce(Call call) {
        StringBuilder url = new StringBuilder(baseUrl).append(call.path);
        char sep = '?';
        for (Map.Entry<String, String> e : call.query.entrySet()) {
            url.append(sep).append(encode(e.getKey())).append('=').append(encode(e.getValue()));
            sep = '&';
        }
        HttpRequest.Builder rb;
        try {
            rb = HttpRequest.newBuilder(URI.create(url.toString()));
        } catch (IllegalArgumentException e) {
            throw YouTubeTranscriptException.local("INVALID_REQUEST", "Invalid request URL: " + e.getMessage(), e);
        }
        rb.timeout(timeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("User-Agent", YouTubeTranscript.USER_AGENT)
                .header("Accept", "application/json");
        if (call.idempotencyKey != null) {
            rb.header("Idempotency-Key", call.idempotencyKey);
        }
        if (call.jsonBody != null) {
            rb.header("Content-Type", "application/json");
            rb.method(call.method, HttpRequest.BodyPublishers.ofString(call.jsonBody, StandardCharsets.UTF_8));
        } else {
            rb.method(call.method, HttpRequest.BodyPublishers.noBody());
        }

        HttpResponse<byte[]> res;
        try {
            res = http.send(rb.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (HttpTimeoutException e) {
            throw YouTubeTranscriptException.local("TIMEOUT", "Request timed out after " + timeout.toMillis() + " ms", e);
        } catch (IOException e) {
            throw new YouTubeTranscriptException(
                    0, "NETWORK_ERROR", "Network error: " + e, null, null, null, null, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw YouTubeTranscriptException.local("INTERRUPTED", "Interrupted while waiting for the response", e);
        }

        int status = res.statusCode();
        if (status >= 200 && status < 300) {
            return new Response(status, res.body());
        }
        throw toError(res);
    }

    @SuppressWarnings("unchecked")
    private static YouTubeTranscriptException toError(HttpResponse<byte[]> res) {
        int status = res.statusCode();
        String text = new String(res.body(), StandardCharsets.UTF_8);
        String requestId = res.headers().firstValue("X-Request-Id").orElse(null);
        Double retryAfter = parseRetryAfter(res.headers().firstValue("Retry-After").orElse(null));

        String code = "HTTP_" + status;
        String message = null;
        Map<String, Object> details = null;
        try {
            Object parsed = Json.parse(text);
            Map<String, Object> top = JsonObject.asMap(parsed);
            Object err = top == null ? null : top.get("error");
            if (err instanceof Map) {
                details = (Map<String, Object>) err;
                if (details.get("code") instanceof String && !((String) details.get("code")).isEmpty()) {
                    code = (String) details.get("code");
                }
                if (details.get("message") instanceof String) {
                    message = (String) details.get("message");
                }
            } else if (err instanceof String) {
                message = (String) err;
            }
        } catch (Json.ParseException ignored) {
            // not JSON: keep HTTP_<status>
        }
        if (message == null || message.isEmpty()) {
            String snippet = text.trim();
            if (snippet.length() > 200) {
                snippet = snippet.substring(0, 200);
            }
            message = snippet.isEmpty() ? "HTTP " + status : "HTTP " + status + ": " + snippet;
        }
        return new YouTubeTranscriptException(status, code, message, requestId, retryAfter, details, null, null);
    }

    static Double parseRetryAfter(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        if (v.isEmpty()) {
            return null;
        }
        try {
            double d = Double.parseDouble(v);
            return d < 0 || Double.isNaN(d) || Double.isInfinite(d) ? null : Double.valueOf(d);
        } catch (NumberFormatException ignored) {
            // maybe an HTTP date
        }
        try {
            ZonedDateTime when = ZonedDateTime.parse(v, DateTimeFormatter.RFC_1123_DATE_TIME);
            double seconds = (when.toInstant().toEpochMilli() - System.currentTimeMillis()) / 1000.0;
            return Math.max(0.0, seconds);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Decodes a 2xx JSON object body. */
    static Map<String, Object> parseObject(Response r) {
        try {
            Map<String, Object> m = JsonObject.asMap(Json.parse(r.text()));
            if (m == null) {
                throw new YouTubeTranscriptException(
                        r.status, "INVALID_RESPONSE", "Expected a JSON object in the response", null, null, null, null, null);
            }
            return m;
        } catch (Json.ParseException e) {
            throw new YouTubeTranscriptException(
                    r.status, "INVALID_RESPONSE", "Response is not valid JSON: " + e.getMessage(), null, null, null, null, e);
        }
    }
}
