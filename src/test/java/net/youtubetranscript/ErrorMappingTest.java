package net.youtubetranscript;

import static net.youtubetranscript.FakeServer.Resp;
import static net.youtubetranscript.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.net.ServerSocket;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ErrorMappingTest {
    @Test
    void mapsJsonErrorBody() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.json(
                            400,
                            "{\"error\":{\"code\":\"NO_TRANSCRIPT\",\"message\":\"No captions\",\"availableLanguages\":[\"en\",\"fr\"],\"creditsRequired\":4}}")
                    .header("X-Request-Id", "req-123"));
            YouTubeTranscriptException e = thrown(() -> client(s).build().transcripts().get("abcdefghijk"));
            assertEquals(400, e.status());
            assertEquals("NO_TRANSCRIPT", e.code());
            assertEquals("No captions", e.getMessage());
            assertEquals("req-123", e.requestId());
            assertNull(e.retryAfter());
            assertFalse(e.isRetryable());
            assertEquals(java.util.Arrays.asList("en", "fr"), e.details().get("availableLanguages"));
            assertEquals(4L, e.details().get("creditsRequired"));
            assertEquals("NO_TRANSCRIPT", e.details().get("code"));
        }
    }

    @Test
    void mapsStatusCodesAndRetryability() throws Exception {
        int[] statuses = {400, 401, 402, 404, 409, 422, 429, 500, 502, 503};
        for (int status : statuses) {
            try (FakeServer s = new FakeServer()) {
                s.script(Resp.error(status, "SOME_CODE", "boom"));
                YouTubeTranscriptException e =
                        thrown(() -> client(s).maxRetries(0).build().account().usage());
                assertEquals(status, e.status());
                assertEquals("SOME_CODE", e.code());
                assertEquals(status == 429 || status >= 500, e.isRetryable(), "status " + status);
            }
        }
    }

    @Test
    void parsesRetryAfterSecondsAndDate() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(429, "RATE_LIMITED", "slow down").header("Retry-After", "7"));
            YouTubeTranscriptException e = thrown(() -> client(s).maxRetries(0).build().account().usage());
            assertEquals(7.0, e.retryAfter());
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.error(429, "RATE_LIMITED", "slow down").header("Retry-After", "1.5"));
            YouTubeTranscriptException e = thrown(() -> client(s).maxRetries(0).build().account().usage());
            assertEquals(1.5, e.retryAfter());
        }
        assertNull(Transport.parseRetryAfter("soon"));
        assertNull(Transport.parseRetryAfter(null));
        Double fromDate = Transport.parseRetryAfter("Wed, 21 Oct 2015 07:28:00 GMT");
        assertEquals(0.0, fromDate);
    }

    @Test
    void nonJsonResponseUsesHttpStatusCode() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(502, "text/html", "<html>Bad Gateway</html>".getBytes()).header("X-Request-Id", "r9"));
            YouTubeTranscriptException e = thrown(() -> client(s).maxRetries(0).build().account().usage());
            assertEquals("HTTP_502", e.code());
            assertEquals(502, e.status());
            assertTrue(e.getMessage().contains("Bad Gateway"));
            assertEquals("r9", e.requestId());
            assertTrue(e.isRetryable());
            assertTrue(e.details().isEmpty());
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.json(418, "{\"unexpected\":true}"));
            YouTubeTranscriptException e = thrown(() -> client(s).maxRetries(0).build().account().usage());
            assertEquals("HTTP_418", e.code());
        }
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(503, "text/plain", new byte[0]));
            YouTubeTranscriptException e = thrown(() -> client(s).maxRetries(0).build().account().usage());
            assertEquals("HTTP_503", e.code());
            assertEquals("HTTP 503", e.getMessage());
        }
    }

    @Test
    void invalidJsonOn2xxIsInvalidResponse() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.bytes(200, "application/json", "not json".getBytes()));
            YouTubeTranscriptException e = thrown(() -> client(s).build().account().usage());
            assertEquals("INVALID_RESPONSE", e.code());
            assertEquals(200, e.status());
        }
    }

    @Test
    void connectionRefusedIsNetworkError() throws Exception {
        int port;
        try (ServerSocket ss = new ServerSocket(0)) {
            port = ss.getLocalPort();
        }
        YouTubeTranscriptException e = thrown(() -> YouTubeTranscript.builder()
                .apiKey("k")
                .baseUrl("http://127.0.0.1:" + port)
                .maxRetries(0)
                .build()
                .account()
                .usage());
        assertEquals("NETWORK_ERROR", e.code());
        assertEquals(0, e.status());
        assertTrue(e.isRetryable());
        assertNotNull(e.getCause());
    }

    @Test
    void slowServerIsTimeout() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp.ok("{}").delay(1500));
            YouTubeTranscriptException e = thrown(() -> client(s)
                    .timeout(Duration.ofMillis(200))
                    .maxRetries(2)
                    .build()
                    .account()
                    .usage());
            assertEquals("TIMEOUT", e.code());
            assertEquals(0, e.status());
            assertFalse(e.isRetryable());
            // TIMEOUT is not retryable: exactly one request went out.
            assertEquals(1, s.requests().size());
        }
    }
}
