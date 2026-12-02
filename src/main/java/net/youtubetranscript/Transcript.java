package net.youtubetranscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** The transcript body: language, origin, video fields and the {@link #segments()}. */
public final class Transcript extends JsonObject {
    Transcript(Map<String, Object> raw) {
        super(raw);
    }

    public String id() {
        return getString("id");
    }

    public String platform() {
        return getString("platform");
    }

    public String externalId() {
        return getString("externalId");
    }

    /** Language of the transcript served. */
    public String lang() {
        return getString("lang");
    }

    /** {@code original}, {@code auto} or {@code asr}. */
    public String origin() {
        return getString("origin");
    }

    public String title() {
        return getString("title");
    }

    public String channel() {
        return getString("channel");
    }

    public Long durationSec() {
        return getLong("durationSec");
    }

    public List<Segment> segments() {
        List<Object> list = getList("segments");
        if (list == null) {
            return Collections.emptyList();
        }
        List<Segment> out = new ArrayList<>(list.size());
        for (Object o : list) {
            Map<String, Object> m = asMap(o);
            if (m != null) {
                out.add(new Segment(m));
            }
        }
        return out;
    }
}
