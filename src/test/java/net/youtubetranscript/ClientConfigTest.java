package net.youtubetranscript;

import static net.youtubetranscript.TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClientConfigTest {
    @Test
    void missingApiKeyFailsAtConstruction() {
        YouTubeTranscriptException e = thrown(() -> YouTubeTranscript.builder()
                .environment(Collections.<String, String>emptyMap())
                .build());
        assertEquals("API_KEY_REQUIRED", e.code());
        assertEquals(0, e.status());
        assertFalse(e.isRetryable());
    }

    @Test
    void blankApiKeyCountsAsMissing() {
        YouTubeTranscriptException e = thrown(() -> YouTubeTranscript.builder()
                .apiKey("   ")
                .environment(Collections.singletonMap("YTT_API_KEY", ""))
                .build());
        assertEquals("API_KEY_REQUIRED", e.code());
    }

    @Test
    void sendsRequiredHeadersAndNoContentTypeWithoutBody() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp_ok("{\"credits\":{\"available\":3}}"));
            client(s).build().account().usage();
            FakeServer.Req r = s.requests().get(0);
            assertEquals("GET", r.method);
            assertEquals("/v1/usage", r.path);
            assertEquals("Bearer ytt_test_key", r.header("Authorization"));
            assertEquals("youtubetranscript-net-java/0.1.0", r.header("User-Agent"));
            assertEquals("application/json", r.header("Accept"));
            assertNull(r.header("Content-Type"));
            assertNull(r.header("Idempotency-Key"));
        }
    }

    @Test
    void postSendsContentTypeAndIdempotencyKey() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp_ok(SUCCESS_JSON));
            client(s).build().transcripts().get("jNQXAC9IVRw");
            FakeServer.Req r = s.requests().get(0);
            assertEquals("POST", r.method);
            assertEquals("application/json", r.header("Content-Type"));
            assertEquals("Bearer ytt_test_key", r.header("Authorization"));
            String key = r.header("Idempotency-Key");
            assertNotNull(key);
            assertEquals(36, java.util.UUID.fromString(key).toString().length());
        }
    }

    @Test
    void apiKeyAndBaseUrlFallBackToEnvironment() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp_ok("{\"credits\":{\"available\":1}}"));
            Map<String, String> env = new HashMap<>();
            env.put("YTT_API_KEY", "ytt_from_env");
            env.put("YTT_BASE_URL", s.url() + "//");
            YouTubeTranscript.builder().environment(env).build().account().usage();
            assertEquals("Bearer ytt_from_env", s.requests().get(0).header("Authorization"));
            assertEquals("/v1/usage", s.requests().get(0).path);
        }
    }

    @Test
    void explicitSettingsBeatEnvironmentAndTrailingSlashIsStripped() throws Exception {
        try (FakeServer s = new FakeServer()) {
            s.script(Resp_ok("{}"));
            Map<String, String> env = new HashMap<>();
            env.put("YTT_API_KEY", "ytt_env");
            env.put("YTT_BASE_URL", "http://127.0.0.1:1");
            YouTubeTranscript.builder().environment(env).apiKey("ytt_arg").baseUrl(s.url() + "/").build()
                    .account().usage();
            assertEquals("Bearer ytt_arg", s.requests().get(0).header("Authorization"));
        }
    }

    @Test
    void rejectsInvalidBaseUrlAndSettings() {
        assertEquals("INVALID_REQUEST", thrown(() -> YouTubeTranscript.builder().apiKey("k").baseUrl("not a url").build()).code());
        assertEquals("INVALID_REQUEST", thrown(() -> YouTubeTranscript.builder().apiKey("k").baseUrl("ftp://x").build()).code());
        assertEquals("INVALID_REQUEST", thrown(() -> YouTubeTranscript.builder().maxRetries(-1)).code());
        assertEquals("INVALID_REQUEST", thrown(() -> YouTubeTranscript.builder().timeout(java.time.Duration.ZERO)).code());
    }

    private static FakeServer.Resp Resp_ok(String json) {
        return FakeServer.Resp.ok(json);
    }
}
