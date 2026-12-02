package net.youtubetranscript;

import java.util.Map;

/** Today's free credits: {@code limit, used, remaining, resetsAt}. */
public final class FreeToday extends JsonObject {
    FreeToday(Map<String, Object> raw) {
        super(raw);
    }

    public Long limit() {
        return getLong("limit");
    }

    public Long used() {
        return getLong("used");
    }

    public Long remaining() {
        return getLong("remaining");
    }

    /** ISO-8601 time when the free credits reset. */
    public String resetsAt() {
        return getString("resetsAt");
    }
}
