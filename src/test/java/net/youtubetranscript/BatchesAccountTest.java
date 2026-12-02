package net.youtubetranscript;

import static net.youtubetranscript.FakeServer.Resp;
import static net.youtubetranscript.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class BatchesAccountTest {
    private static String batch(String status) {
        return "{\"batch\":{\"id\":\"b1\",\"status\":\"" + status + "\",\"counts\":{\"total\":2,\"success\":2,\"pending\":0,\"failed\":0}}}";
    }

    @Test
    @SuppressWarnings("unchecked")
    void createWithItemsWrapsUrlsAndReturnsBatch() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.json(202, "{\"batch\":{\"id\":\"b1\",\"status\":\"pending\",\"totalCredits\":2,\"counts\":{\"total\":2}}}"));
            Batch b = client(s).build().batches().create(BatchCreateOptions.builder()
                    .items(Arrays.asList("https://www.youtube.com/watch?v=jNQXAC9IVRw", "https://youtu.be/9bZkp7q19f0"))
                    .language("en")
                    .name("Zoo")
                    .build());
            assertEquals("b1", b.id());
            assertEquals("pending", b.status());
            assertEquals(2L, b.totalCredits());
            assertEquals(2L, b.counts().getLong("total"));
            FakeServer.Req r = s.requests().get(0);
            assertEquals("POST", r.method);
            assertEquals("/v1/batch", r.path);
            Map<String, Object> body = r.json();
            List<Object> items = (List<Object>) body.get("items");
            assertEquals(2, items.size());
            assertEquals("https://youtu.be/9bZkp7q19f0", ((Map<String, Object>) items.get(1)).get("url"));
            assertEquals("en", body.get("language"));
            assertEquals("Zoo", body.get("name"));
            assertFalse(body.containsKey("playlist"));
        }
    }

    @Test
    void createWithPlaylistOrChannel() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.json(202, batch("pending")));
            client(s).build().batches().create(BatchCreateOptions.builder().playlist("PL123").limit(5).build());
            client(s).build().batches().create(BatchCreateOptions.builder().channel("@jawed").build());
            Map<String, Object> first = s.requests().get(0).json();
            assertEquals("PL123", first.get("playlist"));
            assertEquals(5L, first.get("limit"));
            assertFalse(first.containsKey("items"));
            assertEquals("@jawed", s.requests().get(1).json().get("channel"));
        }
    }

    @Test
    void createValidatesLocallyWithoutSendingAnything() throws Exception {
        try (FakeServer s = new FakeServer()) {
            Batches b = client(s).build().batches();
            YouTubeTranscriptException none = thrown(() -> b.create(BatchCreateOptions.builder().build()));
            assertEquals("INVALID_REQUEST", none.code());
            assertEquals(0, none.status());
            assertEquals("INVALID_REQUEST", thrown(() -> b.create(BatchCreateOptions.builder().items(Arrays.<String>asList()).build())).code());
            assertEquals("INVALID_REQUEST", thrown(() -> b.create(BatchCreateOptions.builder()
                    .items(Arrays.asList("a")).playlist("p").build())).code());
            assertEquals("INVALID_REQUEST", thrown(() -> b.create(BatchCreateOptions.builder()
                    .playlist("p").channel("c").build())).code());
            assertEquals("INVALID_REQUEST", thrown(() -> b.create(BatchCreateOptions.builder()
                    .items(Arrays.asList("a")).playlist("p").channel("c").build())).code());
            assertEquals(0, s.requests().size());
        }
    }

    @Test
    void getSendsPagingParams() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"batch\":{\"id\":\"b1\",\"status\":\"processing\"},\"items\":[{\"id\":\"i1\",\"externalId\":\"abc\",\"status\":\"success\",\"title\":\"T\"},{\"id\":\"i2\",\"status\":\"failed\",\"error\":\"no captions\"}],\"nextPageToken\":\"tok\"}"));
            BatchPage p = client(s).build().batches().get("b1", 50, "p1");
            assertEquals("tok", p.nextPageToken());
            assertEquals(2, p.items().size());
            assertEquals("T", p.items().get(0).title());
            assertEquals("no captions", p.items().get(1).error());
            assertFalse(p.batch().isFinished());
            assertEquals("/v1/batch/b1", s.requests().get(0).path);
            assertEquals("maxResults=50&pageToken=p1", s.requests().get(0).query);
        }
    }

    @Test
    void waitPollsUntilCompletedAndReturnsLastPage() throws Exception {
        try (FakeServer s = new FakeServer()) {
            AtomicInteger n = new AtomicInteger();
            s.handler(req -> Resp.ok(n.incrementAndGet() < 3 ? batch("processing") : batch("completed")));
            BatchPage p = client(s).build().batches().wait("b1", Duration.ofSeconds(5), Duration.ofMillis(20));
            assertEquals("completed", p.batch().status());
            assertEquals(3, s.requests().size());
        }
    }

    @Test
    void waitStopsOnFailedStatus() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(batch("failed")));
            BatchPage p = client(s).build().batches().wait("b1", Duration.ofSeconds(5), Duration.ofMillis(20));
            assertEquals("failed", p.batch().status());
            assertEquals(1, s.requests().size());
        }
    }

    @Test
    void waitTimesOut() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(batch("processing")));
            YouTubeTranscriptException e = thrown(() ->
                    client(s).build().batches().wait("b1", Duration.ofMillis(200), Duration.ofMillis(30)));
            assertEquals("TIMEOUT", e.code());
        }
    }

    @Test
    void waitSurvivesRateLimits() throws Exception {
        try (FakeServer s = new FakeServer()) {
            AtomicInteger n = new AtomicInteger();
            s.handler(req -> n.incrementAndGet() <= 2
                    ? Resp.error(429, "RATE_LIMITED", "x").header("Retry-After", "0")
                    : Resp.ok(batch("completed")));
            BatchPage p = client(s).maxRetries(0).build().batches().wait("b1", Duration.ofSeconds(5), Duration.ofMillis(10));
            assertEquals("completed", p.batch().status());
            assertEquals(3, n.get());
        }
    }

    @Test
    void waitPropagatesOtherErrors() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(404, "BATCH_NOT_FOUND", "nope"));
            assertEquals("BATCH_NOT_FOUND",
                    thrown(() -> client(s).build().batches().wait("b1", Duration.ofSeconds(1), Duration.ofMillis(10))).code());
        }
    }

    @Test
    void exportReturnsRawBytes() throws Exception {
        byte[] zip = {'P', 'K', 3, 4, (byte) 0xff, (byte) 0x00, (byte) 0x80};
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(200, "application/zip", zip));
            byte[] got = client(s).build().batches().export("b1");
            assertArrayEquals(zip, got);
            assertNull(s.requests().get(0).query);
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(200, "application/zip", zip));
            client(s).build().batches().export("b1", "zip", "srt", false);
            assertEquals("/v1/batch/b1/export", s.requests().get(0).path);
            assertEquals("format=zip&files=srt&timestamps=false", s.requests().get(0).query);
        }
    }

    @Test
    void retryAndDelete() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"batch\":{\"id\":\"b1\",\"status\":\"processing\"},\"retried\":1,\"credits\":2}"), Resp.ok("{\"removed\":true}"));
            RetryResult r = client(s).build().batches().retry("b1");
            assertEquals(1L, r.retried());
            assertEquals(2L, r.credits());
            assertEquals("b1", r.batch().id());
            assertEquals("POST", s.requests().get(0).method);
            assertEquals("/v1/batch/b1/retry", s.requests().get(0).path);
            assertNull(s.requests().get(0).header("Idempotency-Key"));
            assertTrue(client(s).build().batches().delete("b1").removed());
            assertEquals("DELETE", s.requests().get(1).method);
            assertEquals("/v1/library/batches/b1", s.requests().get(1).path);
        }
    }

    @Test
    void pathSegmentsAreEncoded() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(batch("completed")));
            client(s).build().batches().get("a/b c");
            assertEquals("/v1/batch/a%2Fb%20c", s.requests().get(0).path);
        }
    }

    @Test
    void usageParsesCredits() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"credits\":{\"balance\":5,\"freeToday\":{\"limit\":3,\"used\":1,\"remaining\":2,\"resetsAt\":\"2026-12-03T00:00:00.000Z\"},\"available\":7,\"hasPurchased\":true},\"batch\":{\"itemsPerJob\":100},\"limits\":{\"taskConcurrency\":4,\"activeTasks\":0}}"));
            Usage u = client(s).build().account().usage();
            assertEquals(7L, u.credits().available());
            assertEquals(5L, u.credits().balance());
            assertEquals(Boolean.TRUE, u.credits().hasPurchased());
            assertEquals(2L, u.credits().freeToday().remaining());
            assertEquals("2026-12-03T00:00:00.000Z", u.credits().freeToday().resetsAt());
            assertEquals(100L, u.batch().getLong("itemsPerJob"));
            assertEquals(4L, u.limits().getLong("taskConcurrency"));
            assertEquals("GET", s.requests().get(0).method);
            assertEquals("/v1/usage", s.requests().get(0).path);
        }
    }

    @Test
    void invalidApiKeyMapsTo401() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(401, "INVALID_API_KEY", "Invalid API key"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().account().usage());
            assertEquals("INVALID_API_KEY", e.code());
            assertEquals(401, e.status());
        }
    }
}
