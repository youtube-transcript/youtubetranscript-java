package net.youtubetranscript;

import java.util.Map;

/** One video inside a batch. */
public final class BatchItem extends JsonObject {
    BatchItem(Map<String, Object> raw) {
        super(raw);
    }

    public String id() {
        return getString("id");
    }

    public String externalId() {
        return getString("externalId");
    }

    /** {@code pending}, {@code processing}, {@code success} or {@code failed}. */
    public String status() {
        return getString("status");
    }

    public String title() {
        return getString("title");
    }

    public String error() {
        return getString("error");
    }
}
