package net.youtubetranscript;

import java.util.Map;

/** One saved transcript in the library. */
public final class LibraryItem extends JsonObject {
    LibraryItem(Map<String, Object> raw) {
        super(raw);
    }

    public String id() {
        return getString("id");
    }

    public String externalId() {
        return getString("externalId");
    }

    public String lang() {
        return getString("lang");
    }

    public String title() {
        return getString("title");
    }

    public String channel() {
        return getString("channel");
    }

    public Long words() {
        return getLong("words");
    }

    public Long durationSec() {
        return getLong("durationSec");
    }
}
