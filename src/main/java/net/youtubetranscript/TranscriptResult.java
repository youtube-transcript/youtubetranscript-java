package net.youtubetranscript;

import java.util.Map;

/**
 * Response of {@code POST /v1/transcript} and {@code GET /v1/transcript/job/{id}}: either a finished
 * transcript ({@code status == "success"}) or a job still running ({@code pending}, {@code processing})
 * or failed ({@code failed}).
 */
public final class TranscriptResult extends JsonObject {
    TranscriptResult(Map<String, Object> raw) {
        super(raw);
    }

    /** {@code success}, {@code pending}, {@code processing} or {@code failed}. */
    public String status() {
        return getString("status");
    }

    public boolean isSuccess() {
        return "success".equals(status());
    }

    public String jobId() {
        return getString("jobId");
    }

    public String language() {
        return getString("language");
    }

    /** {@code json} or {@code text}. */
    public String format() {
        return getString("format");
    }

    public Boolean cached() {
        return getBoolean("cached");
    }

    public Long lengthSeconds() {
        return getLong("lengthSeconds");
    }

    public String lengthText() {
        return getString("lengthText");
    }

    /** The transcript when {@code format} is {@code json}; {@code null} otherwise. */
    public Transcript transcript() {
        Map<String, Object> m = getMap("transcript");
        return m == null ? null : new Transcript(m);
    }

    /** The plain text when {@code format} is {@code text}; {@code null} otherwise. */
    public String text() {
        return getString("text");
    }

    /** Video metadata when {@code sendMetadata} was requested; {@code null} otherwise. */
    public JsonObject metadata() {
        Map<String, Object> m = getMap("metadata");
        return m == null ? null : new JsonObject(m);
    }
}
