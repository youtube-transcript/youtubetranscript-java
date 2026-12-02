import java.util.Arrays;
import java.util.Collections;
import net.youtubetranscript.BatchPage;
import net.youtubetranscript.GetOptions;
import net.youtubetranscript.LibraryPage;
import net.youtubetranscript.ListOptions;
import net.youtubetranscript.TranscriptResult;
import net.youtubetranscript.Usage;
import net.youtubetranscript.VideoInfo;
import net.youtubetranscript.YouTubeTranscript;
import net.youtubetranscript.YouTubeTranscriptException;

/**
 * End-to-end check against a real API. Run it with:
 *
 * <pre>
 * mvn -q package -DskipTests
 * YTT_API_KEY=ytt_... \
 *   java -cp target/classes examples/E2E.java
 * </pre>
 *
 * Prints one line "ok &lt;step&gt;" per step and exits non-zero on the first failure. The key is never printed.
 */
public final class E2E {
    private static final String ZOO = "jNQXAC9IVRw";
    private static final String ZOO_URL = "https://www.youtube.com/watch?v=" + ZOO;

    private static String step = "start";

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable t) {
            System.out.println("FAIL " + step + ": " + t);
            System.exit(1);
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new AssertionError(what);
        }
    }

    private static void ok(String name) {
        System.out.println("ok " + name);
    }

    private static void run() {
        YouTubeTranscript client = YouTubeTranscript.builder().build();

        step = "1 account.usage";
        Usage usage = client.account().usage();
        check(usage.credits() != null && usage.credits().available() != null, "credits.available is not a number");
        ok("account.usage (credits.available=" + usage.credits().available() + ")");

        step = "2 transcripts.info";
        VideoInfo info = client.transcripts().info(ZOO_URL);
        check(info.title() != null && !info.title().isEmpty(), "title is empty");
        ok("transcripts.info (title=" + info.title() + ")");

        step = "3 transcripts.get";
        TranscriptResult r = client.transcripts().get(ZOO);
        check("success".equals(r.status()), "status is " + r.status());
        check(r.transcript() != null && !r.transcript().segments().isEmpty(), "no segments");
        check(r.transcript().segments().get(0).start() != null, "first segment has no start");
        ok("transcripts.get (segments=" + r.transcript().segments().size() + ", cached=" + r.cached() + ")");

        step = "4 transcripts.get format=text";
        TranscriptResult text = client.transcripts().get("https://youtu.be/" + ZOO, GetOptions.format("text"));
        check(text.text() != null && !text.text().isEmpty(), "text is empty");
        ok("transcripts.get format=text (" + text.text().length() + " chars)");

        step = "5 transcripts.download";
        String srt = client.transcripts().download(ZOO, "srt", null);
        check(srt.contains("-->"), "srt has no -->");
        String vtt = client.transcripts().download(ZOO, "vtt", null);
        check(vtt.startsWith("WEBVTT"), "vtt does not start with WEBVTT");
        ok("transcripts.download srt+vtt");

        step = "6 transcripts.list";
        LibraryPage page = client.transcripts().list(ListOptions.pageSize(5));
        check(page.transcripts() != null, "transcripts is not an array");
        check(page.total() != null && page.total() >= 1, "total < 1");
        ok("transcripts.list (total=" + page.total() + ")");

        step = "7 batches";
        String id = client.batches()
                .create(Arrays.asList(ZOO_URL, "https://youtu.be/9bZkp7q19f0"))
                .id();
        check(id != null, "no batch id");
        BatchPage done = client.batches().wait(id);
        check("completed".equals(done.batch().status()), "batch status is " + done.batch().status());
        byte[] zip = client.batches().export(id);
        check(zip.length > 2 && zip[0] == 'P' && zip[1] == 'K', "export does not start with PK");
        check(client.batches().delete(id).removed(), "batch delete did not report removed");
        ok("batches create/wait/export/delete (items=" + done.items().size() + ", zip=" + zip.length + " bytes)");

        step = "8 errors";
        try {
            client.transcripts().get("https://www.youtube.com/watch?v=xxxxxxxxxxx");
            throw new AssertionError("invalid video did not throw");
        } catch (YouTubeTranscriptException e) {
            check("INVALID_VIDEO".equals(e.code()), "code is " + e.code());
            check(e.status() == 400, "status is " + e.status());
            check(e.requestId() != null && !e.requestId().isEmpty(), "no requestId");
        }
        String badKey = "ytt_" + String.join("", Collections.nCopies(43, "A"));
        try {
            YouTubeTranscript.builder().apiKey(badKey).build().account().usage();
            throw new AssertionError("bad key did not throw");
        } catch (YouTubeTranscriptException e) {
            check("INVALID_API_KEY".equals(e.code()), "code is " + e.code());
            check(e.status() == 401, "status is " + e.status());
        }
        ok("errors INVALID_VIDEO 400 + INVALID_API_KEY 401");

        step = "9 missing key";
        try {
            // An empty environment map stands in for "no YTT_API_KEY" (a JVM cannot unset its own variables).
            YouTubeTranscript.builder().environment(Collections.<String, String>emptyMap()).build();
            throw new AssertionError("construction without key did not throw");
        } catch (YouTubeTranscriptException e) {
            check("API_KEY_REQUIRED".equals(e.code()), "code is " + e.code());
        }
        ok("API_KEY_REQUIRED");

        System.out.println("all 9 steps passed");
    }
}
