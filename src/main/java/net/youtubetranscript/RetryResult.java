package net.youtubetranscript;

import java.util.Map;

/** Response of {@code POST /v1/batch/{id}/retry}: {@code batch, retried, credits}. */
public final class RetryResult extends JsonObject {
    RetryResult(Map<String, Object> raw) {
        super(raw);
    }

    public Batch batch() {
        Map<String, Object> m = getMap("batch");
        return m == null ? null : new Batch(m);
    }

    /** Number of failed videos started again. */
    public Long retried() {
        return getLong("retried");
    }

    public Long credits() {
        return getLong("credits");
    }
}
