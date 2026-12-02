package net.youtubetranscript;

import java.util.Map;

/** Response of the delete calls: {@code {"removed": true}}. */
public final class DeleteResult extends JsonObject {
    DeleteResult(Map<String, Object> raw) {
        super(raw);
    }

    public boolean removed() {
        return Boolean.TRUE.equals(getBoolean("removed"));
    }
}
