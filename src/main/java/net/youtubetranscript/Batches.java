package net.youtubetranscript;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code client.batches()}: create, watch, export and delete batch jobs. */
public final class Batches {
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1800);
    private static final Duration DEFAULT_POLL_INTERVAL = Duration.ofSeconds(3);
    private static final long MAX_RATE_LIMIT_WAIT_MS = 60_000L;

    private final Transport t;

    Batches(Transport t) {
        this.t = t;
    }

    /** Shortcut for {@code create(BatchCreateOptions.builder().items(items).build())}. */
    public Batch create(List<String> items) {
        return create(BatchCreateOptions.builder().items(items).build());
    }

    /**
     * {@code POST /v1/batch}. Exactly one of items / playlist / channel is required, otherwise
     * {@code INVALID_REQUEST} is thrown without sending anything. Never retried automatically
     * (a retry could charge credits twice).
     */
    public Batch create(BatchCreateOptions options) {
        boolean hasItems = options.items != null && !options.items.isEmpty();
        boolean hasPlaylist = options.playlist != null && !options.playlist.isEmpty();
        boolean hasChannel = options.channel != null && !options.channel.isEmpty();
        int given = (hasItems ? 1 : 0) + (hasPlaylist ? 1 : 0) + (hasChannel ? 1 : 0);
        if (given != 1) {
            throw YouTubeTranscriptException.local(
                    "INVALID_REQUEST", "Give exactly one of items, playlist or channel (got " + given + ")");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (hasItems) {
            List<Object> items = new ArrayList<>(options.items.size());
            for (String url : options.items) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("url", url);
                items.add(item);
            }
            body.put("items", items);
        }
        if (hasPlaylist) body.put("playlist", options.playlist);
        if (hasChannel) body.put("channel", options.channel);
        if (options.language != null) body.put("language", options.language);
        if (options.limit != null) body.put("limit", options.limit);
        if (options.name != null) body.put("name", options.name);

        Transport.Response r = t.execute(new Transport.Call("POST", "/v1/batch").body(body));
        Map<String, Object> m = Transport.parseObject(r);
        Map<String, Object> batch = JsonObject.asMap(m.get("batch"));
        if (batch == null) {
            throw new YouTubeTranscriptException(
                    r.status, "INVALID_RESPONSE", "Response has no batch object", null, null, null, null, null);
        }
        return new Batch(batch);
    }

    /** {@code GET /v1/batch/{batchId}}: the batch with its first page of items. */
    public BatchPage get(String batchId) {
        return get(batchId, null, null);
    }

    /** {@code GET /v1/batch/{batchId}}; {@code maxResults} (1-500) and {@code pageToken} are optional. */
    public BatchPage get(String batchId, Integer maxResults, String pageToken) {
        Transport.Response r = t.execute(new Transport.Call("GET", "/v1/batch/" + Transport.encode(batchId))
                .query("maxResults", maxResults)
                .query("pageToken", pageToken)
                .retryable());
        return new BatchPage(Transport.parseObject(r));
    }

    /** Waits up to 30 minutes, polling every 3 seconds. */
    public BatchPage wait(String batchId) {
        return wait(batchId, DEFAULT_TIMEOUT, DEFAULT_POLL_INTERVAL);
    }

    /**
     * Polls {@link #get(String)} until {@code batch.status} is {@code completed} or {@code failed} and
     * returns the last response. Throws {@code TIMEOUT} when {@code timeout} passes first. A 429 while
     * polling waits for {@code Retry-After} and continues.
     */
    public BatchPage wait(String batchId, Duration timeout, Duration pollInterval) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (true) {
            BatchPage page = null;
            long wait = pollInterval.toMillis();
            try {
                page = new BatchPage(Transport.parseObject(t.execute(
                        new Transport.Call("GET", "/v1/batch/" + Transport.encode(batchId)).retryable().noRetryOn429())));
            } catch (YouTubeTranscriptException e) {
                if (e.status() != 429) {
                    throw e;
                }
                if (e.retryAfter() != null) {
                    wait = Math.min(MAX_RATE_LIMIT_WAIT_MS, Math.round(e.retryAfter() * 1000.0));
                }
            }
            if (page != null) {
                Batch b = page.batch();
                if (b != null && b.isFinished()) {
                    return page;
                }
            }
            long remaining = (deadline - System.nanoTime()) / 1_000_000L;
            if (remaining <= 0) {
                throw YouTubeTranscriptException.local(
                        "TIMEOUT", "Batch " + batchId + " did not finish within " + timeout.toMillis() + " ms");
            }
            t.sleep(Math.min(wait, remaining));
        }
    }

    /** Exports a batch as a zip of {@code .txt} files with timestamps. */
    public byte[] export(String batchId) {
        return export(batchId, null, null, null);
    }

    /**
     * {@code GET /v1/batch/{batchId}/export}. Always returns the raw bytes.
     *
     * @param format {@code zip} (default), {@code csv}, {@code txt}, {@code json}, {@code srt} or {@code vtt}
     * @param files zip only: format of each file ({@code txt}, {@code srt}, {@code vtt}, {@code json}, {@code csv})
     * @param timestamps keep timestamps (server default {@code true})
     */
    public byte[] export(String batchId, String format, String files, Boolean timestamps) {
        Transport.Response r = t.execute(new Transport.Call("GET", "/v1/batch/" + Transport.encode(batchId) + "/export")
                .query("format", format)
                .query("files", files)
                .query("timestamps", timestamps)
                .retryable());
        return r.body;
    }

    /** {@code POST /v1/batch/{batchId}/retry}: run the failed videos again. Never retried automatically. */
    public RetryResult retry(String batchId) {
        Transport.Response r = t.execute(new Transport.Call("POST", "/v1/batch/" + Transport.encode(batchId) + "/retry"));
        return new RetryResult(Transport.parseObject(r));
    }

    /** {@code DELETE /v1/library/batches/{batchId}}. */
    public DeleteResult delete(String batchId) {
        Transport.Response r = t.execute(
                new Transport.Call("DELETE", "/v1/library/batches/" + Transport.encode(batchId)).retryable());
        return new DeleteResult(Transport.parseObject(r));
    }

}
