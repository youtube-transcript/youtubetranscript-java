package net.youtubetranscript;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** {@code client.transcripts()}: get transcripts, video info and the saved library. */
public final class Transcripts {
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(300);
    private static final Duration DEFAULT_POLL_INTERVAL = Duration.ofSeconds(2);
    private static final int DEFAULT_WAIT_MS = 10_000;
    private static final long MAX_RATE_LIMIT_WAIT_MS = 60_000L;

    private final Transport t;

    Transcripts(Transport t) {
        this.t = t;
    }

    /**
     * Gets a transcript and waits for it. Sends {@code POST /v1/transcript} (with a fresh
     * {@code Idempotency-Key}, reused on retries); when the server answers 202 it polls
     * {@code GET /v1/transcript/job/{jobId}} every {@code pollInterval} until the transcript is ready.
     *
     * @param video a watch / youtu.be / Shorts link or an 11-character video id, passed to the server as-is
     * @return the finished result ({@code status == "success"})
     * @throws YouTubeTranscriptException the server's error; {@code TRANSCRIPT_FAILED} (or the job's
     *     {@code error.code}) when the job fails; {@code TIMEOUT} (with {@code jobId()}) after {@code timeout}
     */
    public TranscriptResult get(String video, GetOptions... options) {
        GetOptions o = GetOptions.merge(options);
        Duration timeout = o.timeout != null ? o.timeout : DEFAULT_TIMEOUT;
        Duration poll = o.pollInterval != null ? o.pollInterval : DEFAULT_POLL_INTERVAL;
        long deadline = System.nanoTime() + timeout.toNanos();

        TranscriptResult cur = post(video, o, o.waitMs != null ? o.waitMs : DEFAULT_WAIT_MS);
        while (true) {
            String status = cur.status();
            if ("success".equals(status)) {
                return cur;
            }
            if ("failed".equals(status)) {
                throw failure(cur);
            }
            String jobId = cur.jobId();
            if (status == null || jobId == null) {
                throw new YouTubeTranscriptException(
                        0, "INVALID_RESPONSE", "Response has no status or jobId: " + cur, null, null, null, null, null);
            }
            long remaining = remainingMillis(deadline);
            if (remaining <= 0) {
                throw timeoutError(jobId, timeout);
            }
            t.sleep(Math.min(poll.toMillis(), remaining));
            try {
                cur = pollJob(jobId);
            } catch (YouTubeTranscriptException e) {
                if (e.status() != 429) {
                    throw e;
                }
                // Rate limited while polling: wait as told, then poll again.
                long wait = e.retryAfter() != null
                        ? Math.min(MAX_RATE_LIMIT_WAIT_MS, Math.round(e.retryAfter() * 1000.0))
                        : poll.toMillis();
                long left = remainingMillis(deadline);
                if (left <= 0) {
                    throw timeoutError(jobId, timeout);
                }
                t.sleep(Math.min(wait, left));
            }
        }
    }

    /**
     * Sends {@code POST /v1/transcript} once (with an {@code Idempotency-Key}) and returns the first
     * response as-is: the result ({@code status == "success"}) or a job ({@code pending} /
     * {@code processing}, with {@code jobId()}). {@code timeout} and {@code pollInterval} are ignored.
     */
    public TranscriptResult submit(String video, GetOptions... options) {
        GetOptions o = GetOptions.merge(options);
        return post(video, o, o.waitMs);
    }

    /** {@code GET /v1/transcript/job/{jobId}}: the job, or the finished result once it succeeded. */
    public TranscriptResult job(String jobId) {
        Transport.Response r = t.execute(
                new Transport.Call("GET", "/v1/transcript/job/" + Transport.encode(jobId)).retryable());
        return new TranscriptResult(Transport.parseObject(r));
    }

    /** {@code GET /v1/transcript/info}: video fields and available caption languages. Free. */
    public VideoInfo info(String video) {
        Transport.Response r = t.execute(new Transport.Call("GET", "/v1/transcript/info").query("url", video).retryable());
        return new VideoInfo(Transport.parseObject(r));
    }

    /** {@code GET /v1/library/transcripts}: your saved transcripts. */
    public LibraryPage list(ListOptions... options) {
        ListOptions o = ListOptions.merge(options);
        Transport.Response r = t.execute(new Transport.Call("GET", "/v1/library/transcripts")
                .query("q", o.q)
                .query("lang", o.lang)
                .query("sort", o.sort)
                .query("page", o.page)
                .query("pageSize", o.pageSize)
                .retryable());
        return new LibraryPage(Transport.parseObject(r));
    }

    /** Downloads a saved transcript as {@code txt}. */
    public String download(String videoId) {
        return download(videoId, "txt", null);
    }

    /**
     * {@code GET /v1/library/transcripts/youtube/{videoId}/download}: a saved transcript as text.
     *
     * @param format {@code txt} (default when {@code null}), {@code srt}, {@code vtt}, {@code json} or {@code md}
     * @param language optional language of the saved transcript
     */
    public String download(String videoId, String format, String language) {
        Transport.Response r = t.execute(new Transport.Call(
                        "GET", "/v1/library/transcripts/youtube/" + Transport.encode(videoId) + "/download")
                .query("format", format == null ? "txt" : format)
                .query("language", language)
                .retryable());
        return r.text();
    }

    /** Removes a saved transcript from the library. */
    public DeleteResult delete(String videoId) {
        return delete(videoId, null);
    }

    /** {@code DELETE /v1/library/transcripts/youtube/{videoId}}; {@code language} is optional. */
    public DeleteResult delete(String videoId, String language) {
        Transport.Response r = t.execute(
                new Transport.Call("DELETE", "/v1/library/transcripts/youtube/" + Transport.encode(videoId))
                        .query("language", language)
                        .retryable());
        return new DeleteResult(Transport.parseObject(r));
    }

    // ------------------------------------------------------------ internals

    private TranscriptResult post(String video, GetOptions o, Integer waitMs) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("url", video);
        if (waitMs != null) body.put("waitMs", waitMs);
        if (o.language != null) body.put("language", o.language);
        if (o.format != null) body.put("format", o.format);
        if (o.includeTimestamp != null) body.put("includeTimestamp", o.includeTimestamp);
        if (o.sendMetadata != null) body.put("sendMetadata", o.sendMetadata);
        if (o.confirmCredits != null) body.put("confirmCredits", o.confirmCredits);
        // One key per call: automatic retries reuse it, so a retried request never charges twice.
        Transport.Response r = t.execute(new Transport.Call("POST", "/v1/transcript")
                .body(body)
                .idempotencyKey(UUID.randomUUID().toString())
                .retryable());
        return new TranscriptResult(Transport.parseObject(r));
    }

    private TranscriptResult pollJob(String jobId) {
        Transport.Response r = t.execute(
                new Transport.Call("GET", "/v1/transcript/job/" + Transport.encode(jobId)).retryable().noRetryOn429());
        return new TranscriptResult(Transport.parseObject(r));
    }

    private static long remainingMillis(long deadlineNanos) {
        return (deadlineNanos - System.nanoTime()) / 1_000_000L;
    }

    private static YouTubeTranscriptException timeoutError(String jobId, Duration timeout) {
        return YouTubeTranscriptException.local(
                        "TIMEOUT", "Transcript " + jobId + " was not ready after " + timeout.toMillis() + " ms")
                .withJobId(jobId);
    }

    private static YouTubeTranscriptException failure(TranscriptResult failed) {
        Map<String, Object> err = JsonObject.asMap(failed.raw().get("error"));
        String code = err != null && err.get("code") instanceof String && !((String) err.get("code")).isEmpty()
                ? (String) err.get("code")
                : "TRANSCRIPT_FAILED";
        String message = err != null && err.get("message") instanceof String
                ? (String) err.get("message")
                : "The transcript job failed";
        return new YouTubeTranscriptException(0, code, message, null, null, err, failed.jobId(), null);
    }
}
