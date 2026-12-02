package net.youtubetranscript;

import static net.youtubetranscript.FakeServer.Resp;
import static net.youtubetranscript.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class RetryTest {
    private static YouTubeTranscript.Builder fast(FakeServer s, RecordingSleeper sl) {
        return client(s).sleeper(sl);
    }

    @Test
    void getRetriesRetryableErrorsThenSucceeds() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(503, "UNAVAILABLE", "x"), Resp.error(429, "RATE_LIMITED", "y"), Resp.ok("{\"credits\":{\"available\":9}}"));
            RecordingSleeper sl = new RecordingSleeper();
            Usage u = fast(s, sl).build().account().usage();
            assertEquals(9L, u.credits().available());
            assertEquals(3, s.requests().size());
            assertEquals(2, sl.sleeps.size());
        }
    }

    @Test
    void getGivesUpAfterMaxRetries() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(500, "INTERNAL", "down"));
            RecordingSleeper sl = new RecordingSleeper();
            YouTubeTranscriptException e = thrown(() -> fast(s, sl).maxRetries(3).build().account().usage());
            assertEquals("INTERNAL", e.code());
            assertEquals(4, s.requests().size()); // 1 + 3 retries
            assertEquals(3, sl.sleeps.size());
        }
    }

    @Test
    void defaultMaxRetriesIsTwo() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(500, "INTERNAL", "down"));
            thrown(() -> fast(s, new RecordingSleeper()).build().account().usage());
            assertEquals(3, s.requests().size());
        }
    }

    @Test
    void maxRetriesZeroSendsOnce() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(500, "INTERNAL", "down"));
            thrown(() -> fast(s, new RecordingSleeper()).maxRetries(0).build().account().usage());
            assertEquals(1, s.requests().size());
        }
    }

    @Test
    void clientErrorsAreNotRetried() throws Exception {
        for (int status : new int[] {400, 401, 402, 404, 409, 422}) {
            try (FakeServer s = new FakeServer()) {
                s.script(Resp.error(status, "NOPE", "x"));
                thrown(() -> fast(s, new RecordingSleeper()).build().account().usage());
                assertEquals(1, s.requests().size(), "status " + status);
            }
        }
    }

    @Test
    void deleteIsRetried() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(502, "BAD_GATEWAY", "x"), Resp.ok("{\"removed\":true}"));
            DeleteResult r = fast(s, new RecordingSleeper()).build().transcripts().delete("jNQXAC9IVRw");
            assertTrue(r.removed());
            assertEquals(2, s.requests().size());
            assertEquals("DELETE", s.requests().get(1).method);
        }
    }

    @Test
    void transcriptPostRetriesWithTheSameIdempotencyKey() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(503, "UNAVAILABLE", "x"), Resp.error(500, "INTERNAL", "y"), Resp.ok(SUCCESS_JSON));
            TranscriptResult r = fast(s, new RecordingSleeper()).build().transcripts().get("jNQXAC9IVRw");
            assertTrue(r.isSuccess());
            List<FakeServer.Req> reqs = s.requests();
            assertEquals(3, reqs.size());
            String key = reqs.get(0).header("Idempotency-Key");
            assertNotNull(key);
            assertEquals(key, reqs.get(1).header("Idempotency-Key"));
            assertEquals(key, reqs.get(2).header("Idempotency-Key"));
            assertEquals(reqs.get(0).body, reqs.get(2).body);
        }
    }

    @Test
    void eachTranscriptCallGetsItsOwnKey() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(SUCCESS_JSON));
            YouTubeTranscript c = fast(s, new RecordingSleeper()).build();
            c.transcripts().get("jNQXAC9IVRw");
            c.transcripts().submit("jNQXAC9IVRw");
            List<FakeServer.Req> reqs = s.requests();
            assertNotEquals(reqs.get(0).header("Idempotency-Key"), reqs.get(1).header("Idempotency-Key"));
        }
    }

    @Test
    void batchCreateIsNeverRetried() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(503, "UNAVAILABLE", "x"), Resp.ok("{\"batch\":{\"id\":\"b1\"}}"));
            YouTubeTranscriptException e = thrown(() -> fast(s, new RecordingSleeper())
                    .build()
                    .batches()
                    .create(Arrays.asList("https://youtu.be/jNQXAC9IVRw")));
            assertEquals(503, e.status());
            assertEquals(1, s.requests().size());
            assertNull(s.requests().get(0).header("Idempotency-Key"));
        }
    }

    @Test
    void batchRetryEndpointIsNeverRetried() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(500, "INTERNAL", "x"), Resp.ok("{}"));
            thrown(() -> fast(s, new RecordingSleeper()).build().batches().retry("b1"));
            assertEquals(1, s.requests().size());
        }
    }

    @Test
    void retryAfterHeaderIsHonoredAndCappedAtSixtySeconds() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(
                    Resp.error(429, "RATE_LIMITED", "x").header("Retry-After", "3"),
                    Resp.error(429, "RATE_LIMITED", "x").header("Retry-After", "600"),
                    Resp.ok("{}"));
            RecordingSleeper sl = new RecordingSleeper();
            fast(s, sl).build().account().usage();
            assertEquals(Arrays.asList(3000L, 60000L), sl.sleeps);
        }
    }

    @Test
    void backoffIsHalfSecondTimesTwoToTheNPlusJitter() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(500, "INTERNAL", "x"));
            RecordingSleeper sl = new RecordingSleeper();
            thrown(() -> fast(s, sl).maxRetries(3).build().account().usage());
            assertEquals(3, sl.sleeps.size());
            long[] base = {500, 1000, 2000};
            for (int i = 0; i < 3; i++) {
                long v = sl.sleeps.get(i);
                assertTrue(v >= base[i] && v <= base[i] + 250, "sleep " + i + " = " + v);
            }
        }
    }

    @Test
    void networkErrorsAreRetried() throws Exception {
        java.net.ServerSocket ss = new java.net.ServerSocket(0);
        int port = ss.getLocalPort();
        ss.close();
        RecordingSleeper sl = new RecordingSleeper();
        YouTubeTranscriptException e = thrown(() -> YouTubeTranscript.builder()
                .apiKey("k")
                .baseUrl("http://127.0.0.1:" + port)
                .maxRetries(2)
                .sleeper(sl)
                .build()
                .account()
                .usage());
        assertEquals("NETWORK_ERROR", e.code());
        assertEquals(2, sl.sleeps.size());
    }
}
