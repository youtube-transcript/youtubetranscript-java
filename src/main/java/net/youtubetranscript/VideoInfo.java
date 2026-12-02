package net.youtubetranscript;

import java.util.List;
import java.util.Map;

/** Response of {@code GET /v1/transcript/info}: video fields and available caption languages. */
public final class VideoInfo extends JsonObject {
    VideoInfo(Map<String, Object> raw) {
        super(raw);
    }

    public String externalId() {
        return getString("externalId");
    }

    public String title() {
        return getString("title");
    }

    public String channel() {
        return getString("channel");
    }

    public String channelId() {
        return getString("channelId");
    }

    public Long lengthSeconds() {
        return getLong("lengthSeconds");
    }

    public String lengthText() {
        return getString("lengthText");
    }

    public String description() {
        return getString("description");
    }

    public List<String> availableLanguages() {
        return getStringList("availableLanguages");
    }
}
