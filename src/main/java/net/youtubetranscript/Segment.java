package net.youtubetranscript;

import java.util.Map;

/** One caption line: {@code text}, {@code start} and {@code duration} in seconds. */
public final class Segment extends JsonObject {
    Segment(Map<String, Object> raw) {
        super(raw);
    }

    public String text() {
        return getString("text");
    }

    /** Seconds from the start of the video; {@code null} when timestamps were not requested. */
    public Double start() {
        return getDouble("start");
    }

    /** Seconds; {@code null} when timestamps were not requested. */
    public Double duration() {
        return getDouble("duration");
    }
}
