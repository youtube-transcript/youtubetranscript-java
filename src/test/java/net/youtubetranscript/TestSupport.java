package net.youtubetranscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.fail;

final class TestSupport {
    private TestSupport() {}

    /** A sleeper that records the requested waits and returns immediately. */
    static final class RecordingSleeper implements Sleeper {
        final List<Long> sleeps = Collections.synchronizedList(new ArrayList<Long>());

        @Override
        public void sleep(long millis) {
            sleeps.add(millis);
        }
    }

    static YouTubeTranscript.Builder client(FakeServer server) {
        return YouTubeTranscript.builder().apiKey("ytt_test_key").baseUrl(server.url());
    }

    static YouTubeTranscriptException thrown(Runnable r) {
        try {
            r.run();
        } catch (YouTubeTranscriptException e) {
            return e;
        }
        fail("expected YouTubeTranscriptException");
        return null;
    }

    static <T> YouTubeTranscriptException thrownChecked(Callable<T> c) throws Exception {
        try {
            c.call();
        } catch (YouTubeTranscriptException e) {
            return e;
        }
        fail("expected YouTubeTranscriptException");
        return null;
    }

    static final String SUCCESS_JSON = "{\"status\":\"success\",\"jobId\":\"job-1\",\"language\":\"en\",\"format\":\"json\","
            + "\"cached\":false,\"lengthSeconds\":19,\"lengthText\":\"0:19\","
            + "\"transcript\":{\"platform\":\"youtube\",\"externalId\":\"jNQXAC9IVRw\",\"lang\":\"en\",\"origin\":\"original\","
            + "\"title\":\"Me at the zoo\",\"channel\":\"jawed\",\"durationSec\":19,"
            + "\"segments\":[{\"text\":\"All right, so here we are\",\"start\":1.2,\"duration\":2.5},{\"text\":\"in front of the elephants\",\"start\":3.7,\"duration\":2}]},"
            + "\"extra\":{\"unknown\":[1,2,3]}}";
}
