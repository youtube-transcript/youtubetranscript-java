package net.youtubetranscript;

import static net.youtubetranscript.FakeServer.Resp;
import static net.youtubetranscript.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TranscriptsTest {
    private static final String JOB_PENDING = "{\"status\":\"pending\",\"jobId\":\"job-1\"}";
    private static final String JOB_PROCESSING = "{\"status\":\"processing\",\"jobId\":\"job-1\",\"stage\":\"asr\"}";

    @Test
    void getReturnsImmediateSuccessAndParsesResult() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(SUCCESS_JSON));
            TranscriptResult r = client(s).build().transcripts().get("https://youtu.be/jNQXAC9IVRw");
            assertEquals("success", r.status());
            assertEquals("job-1", r.jobId());
            assertEquals("en", r.language());
            assertEquals("json", r.format());
            assertEquals(Boolean.FALSE, r.cached());
            assertEquals(19L, r.lengthSeconds());
            assertEquals("0:19", r.lengthText());
            Transcript t = r.transcript();
            assertEquals("youtube", t.platform());
            assertEquals("jNQXAC9IVRw", t.externalId());
            assertEquals("Me at the zoo", t.title());
            assertEquals("original", t.origin());
            assertEquals(2, t.segments().size());
            assertEquals("All right, so here we are", t.segments().get(0).text());
            assertEquals(1.2, t.segments().get(0).start());
            assertEquals(2.5, t.segments().get(0).duration());
            assertNull(r.text());
            assertNull(r.metadata());
            // unknown fields stay reachable
            assertNotNull(r.getMap("extra"));
            assertEquals(1, s.requests().size());
            Map<String, Object> body = s.requests().get(0).json();
            assertEquals("https://youtu.be/jNQXAC9IVRw", body.get("url"));
            assertEquals(10000L, body.get("waitMs"));
            assertEquals(2, body.size()); // no options set: nothing else is sent
        }
    }

    @Test
    void getSendsAllOptions() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"status\":\"success\",\"format\":\"text\",\"text\":\"[0:01] hi\",\"metadata\":{\"title\":\"T\"}}"));
            TranscriptResult r = client(s).build().transcripts().get(
                    "jNQXAC9IVRw",
                    GetOptions.language("en,auto"),
                    GetOptions.format("text"),
                    GetOptions.includeTimestamp(false),
                    GetOptions.sendMetadata(true),
                    GetOptions.confirmCredits(true));
            assertEquals("[0:01] hi", r.text());
            assertEquals("T", r.metadata().getString("title"));
            Map<String, Object> body = s.requests().get(0).json();
            assertEquals("en,auto", body.get("language"));
            assertEquals("text", body.get("format"));
            assertEquals(Boolean.FALSE, body.get("includeTimestamp"));
            assertEquals(Boolean.TRUE, body.get("sendMetadata"));
            assertEquals(Boolean.TRUE, body.get("confirmCredits"));
        }
    }

    @Test
    void laterOptionsOverrideEarlierAndBuilderWorks() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(SUCCESS_JSON));
            client(s).build().transcripts().get(
                    "x", GetOptions.language("fr"), GetOptions.builder().language("de").format("text").build());
            Map<String, Object> body = s.requests().get(0).json();
            assertEquals("de", body.get("language"));
            assertEquals("text", body.get("format"));
        }
    }

    @Test
    void getPollsA202JobUntilSuccess() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.handler(req -> {
                if (req.method.equals("POST")) {
                    return Resp.json(202, JOB_PENDING);
                }
                long polls = s.requests().stream().filter(r -> r.method.equals("GET")).count();
                return polls < 3 ? Resp.ok(JOB_PROCESSING) : Resp.ok(SUCCESS_JSON);
            });
            TranscriptResult r = client(s).build().transcripts()
                    .get("jNQXAC9IVRw", GetOptions.pollInterval(Duration.ofMillis(20)));
            assertTrue(r.isSuccess());
            List<FakeServer.Req> reqs = s.requests();
            assertEquals(4, reqs.size());
            assertEquals("/v1/transcript/job/job-1", reqs.get(1).path);
            assertEquals("GET", reqs.get(3).method);
            assertEquals("Bearer ytt_test_key", reqs.get(3).header("Authorization"));
        }
    }

    @Test
    void failedJobThrowsWithServerCodeOrDefault() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.handler(req -> req.method.equals("POST")
                    ? Resp.json(202, JOB_PENDING)
                    : Resp.ok("{\"status\":\"failed\",\"jobId\":\"job-1\",\"error\":{\"code\":\"NO_TRANSCRIPT\",\"message\":\"No captions\"}}"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts()
                    .get("x", GetOptions.pollInterval(Duration.ofMillis(10))));
            assertEquals("NO_TRANSCRIPT", e.code());
            assertEquals("No captions", e.getMessage());
            assertEquals("job-1", e.jobId());
            assertEquals("NO_TRANSCRIPT", e.details().get("code"));
        }
        try (FakeServer s = new FakeServer()) {
            s.handler(req -> req.method.equals("POST")
                    ? Resp.json(202, JOB_PENDING)
                    : Resp.ok("{\"status\":\"failed\",\"jobId\":\"job-1\"}"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts()
                    .get("x", GetOptions.pollInterval(Duration.ofMillis(10))));
            assertEquals("TRANSCRIPT_FAILED", e.code());
            assertEquals(0, e.status());
        }
    }

    @Test
    void failedStatusInThe200BodyAlsoThrows() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"status\":\"failed\",\"jobId\":\"j\",\"error\":{\"code\":\"VIDEO_UNAVAILABLE\",\"message\":\"gone\"}}"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts().get("x"));
            assertEquals("VIDEO_UNAVAILABLE", e.code());
        }
    }

    @Test
    void pollingTimeoutThrowsTimeoutWithJobId() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.handler(req -> req.method.equals("POST") ? Resp.json(202, JOB_PENDING) : Resp.ok(JOB_PROCESSING));
            long t0 = System.nanoTime();
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts().get(
                    "x", GetOptions.timeout(Duration.ofMillis(300)), GetOptions.pollInterval(Duration.ofMillis(40))));
            long ms = (System.nanoTime() - t0) / 1_000_000;
            assertEquals("TIMEOUT", e.code());
            assertEquals("job-1", e.jobId());
            assertEquals(0, e.status());
            assertTrue(ms >= 280 && ms < 3000, "took " + ms);
        }
    }

    @Test
    void rateLimitWhilePollingWaitsAndContinues() throws Exception {
        try (FakeServer s = new FakeServer()) {
            java.util.concurrent.atomic.AtomicInteger gets = new java.util.concurrent.atomic.AtomicInteger();
            s.handler(req -> {
                if (req.method.equals("POST")) {
                    return Resp.json(202, JOB_PENDING);
                }
                int n = gets.incrementAndGet();
                if (n <= 2) {
                    return Resp.error(429, "RATE_LIMITED", "slow").header("Retry-After", "0");
                }
                return Resp.ok(SUCCESS_JSON);
            });
            TranscriptResult r = client(s).maxRetries(0).build().transcripts()
                    .get("x", GetOptions.pollInterval(Duration.ofMillis(10)));
            assertTrue(r.isSuccess());
            assertEquals(3, gets.get());
        }
    }

    @Test
    void errorsWhilePollingPropagate() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.handler(req -> req.method.equals("POST")
                    ? Resp.json(202, JOB_PENDING)
                    : Resp.error(404, "JOB_NOT_FOUND", "no such job"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts()
                    .get("x", GetOptions.pollInterval(Duration.ofMillis(10))));
            assertEquals(404, e.status());
            assertEquals("JOB_NOT_FOUND", e.code());
        }
    }

    @Test
    void submitReturnsTheFirstResponseAsIs() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.json(202, JOB_PENDING));
            TranscriptResult r = client(s).build().transcripts().submit("x", GetOptions.waitMs(0));
            assertEquals("pending", r.status());
            assertEquals("job-1", r.jobId());
            assertFalse(r.isSuccess());
            assertEquals(1, s.requests().size());
            Map<String, Object> body = s.requests().get(0).json();
            assertEquals(0L, body.get("waitMs"));
            assertNotNull(s.requests().get(0).header("Idempotency-Key"));
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(SUCCESS_JSON));
            TranscriptResult r = client(s).build().transcripts().submit("x");
            assertTrue(r.isSuccess());
            assertFalse(s.requests().get(0).json().containsKey("waitMs"));
        }
    }

    @Test
    void jobIsReturnedAsIs() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok(JOB_PROCESSING));
            TranscriptResult r = client(s).build().transcripts().job("job-1");
            assertEquals("processing", r.status());
            assertEquals("asr", r.getString("stage"));
            assertEquals("/v1/transcript/job/job-1", s.requests().get(0).path);
        }
    }

    @Test
    void infoEncodesTheUrlQuery() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"externalId\":\"jNQXAC9IVRw\",\"title\":\"Me at the zoo\",\"lengthSeconds\":19,\"availableLanguages\":[\"en\"]}"));
            VideoInfo i = client(s).build().transcripts().info("https://www.youtube.com/watch?v=jNQXAC9IVRw&t=5s");
            assertEquals("Me at the zoo", i.title());
            assertEquals(java.util.Collections.singletonList("en"), i.availableLanguages());
            FakeServer.Req r = s.requests().get(0);
            assertEquals("/v1/transcript/info", r.path);
            assertEquals("url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3DjNQXAC9IVRw%26t%3D5s", r.query);
        }
    }

    @Test
    void listSendsOnlyGivenParamsAndParsesPage() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"transcripts\":[{\"id\":\"1\",\"externalId\":\"abc\",\"title\":\"A b\",\"lang\":\"en\",\"words\":10}],\"total\":7,\"page\":2,\"pageSize\":5,\"langs\":[\"en\",\"fr\"]}"));
            LibraryPage p = client(s).build().transcripts().list(
                    ListOptions.q("a b"), ListOptions.lang("en"), ListOptions.sort("title"), ListOptions.page(2), ListOptions.pageSize(5));
            assertEquals(7L, p.total());
            assertEquals(2L, p.page());
            assertEquals(5L, p.pageSize());
            assertEquals(1, p.transcripts().size());
            assertEquals("A b", p.transcripts().get(0).title());
            assertEquals(10L, p.transcripts().get(0).words());
            assertEquals(2, p.langs().size());
            assertEquals("q=a%20b&lang=en&sort=title&page=2&pageSize=5", s.requests().get(0).query);
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"transcripts\":[],\"total\":0,\"page\":1,\"pageSize\":24,\"langs\":[]}"));
            client(s).build().transcripts().list();
            assertNull(s.requests().get(0).query);
        }
    }

    @Test
    void downloadReturnsTextAndDefaultsToTxt() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(200, "application/x-subrip", "1\n00:00:01,000 --> 00:00:02,000\nhéllo\n".getBytes("UTF-8")));
            String srt = client(s).build().transcripts().download("jNQXAC9IVRw", "srt", "en");
            assertTrue(srt.contains("-->"));
            assertTrue(srt.contains("héllo"));
            FakeServer.Req r = s.requests().get(0);
            assertEquals("/v1/library/transcripts/youtube/jNQXAC9IVRw/download", r.path);
            assertEquals("format=srt&language=en", r.query);
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(200, "text/plain", "plain".getBytes()));
            assertEquals("plain", client(s).build().transcripts().download("jNQXAC9IVRw"));
            assertEquals("format=txt", s.requests().get(0).query);
        }
    }

    @Test
    void deleteReturnsRemoved() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{\"removed\":true}"));
            DeleteResult d = client(s).build().transcripts().delete("jNQXAC9IVRw", "en");
            assertTrue(d.removed());
            FakeServer.Req r = s.requests().get(0);
            assertEquals("DELETE", r.method);
            assertEquals("/v1/library/transcripts/youtube/jNQXAC9IVRw", r.path);
            assertEquals("language=en", r.query);
        }
    }

    @Test
    void invalidVideoErrorCarriesRequestId() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(400, "INVALID_VIDEO", "Not a valid video").header("X-Request-Id", "rid-1"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts().get("xxxxxxxxxxx"));
            assertEquals("INVALID_VIDEO", e.code());
            assertEquals(400, e.status());
            assertEquals("rid-1", e.requestId());
        }
    }
}
