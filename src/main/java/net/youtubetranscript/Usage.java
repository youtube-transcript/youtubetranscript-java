package net.youtubetranscript;

import java.util.Map;

/** Response of {@code GET /v1/usage}: {@code credits, batch, limits}. */
public final class Usage extends JsonObject {
    Usage(Map<String, Object> raw) {
        super(raw);
    }

    public Credits credits() {
        Map<String, Object> m = getMap("credits");
        return m == null ? null : new Credits(m);
    }

    /** {@code itemsPerJob}. */
    public JsonObject batch() {
        Map<String, Object> m = getMap("batch");
        return m == null ? null : new JsonObject(m);
    }

    /** {@code taskConcurrency, activeTasks}. */
    public JsonObject limits() {
        Map<String, Object> m = getMap("limits");
        return m == null ? null : new JsonObject(m);
    }
}
