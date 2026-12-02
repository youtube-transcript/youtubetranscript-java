package net.youtubetranscript;

import java.util.Map;

/** A batch job: {@code id, status, name, counts, totalCredits...}. */
public final class Batch extends JsonObject {
    Batch(Map<String, Object> raw) {
        super(raw);
    }

    public String id() {
        return getString("id");
    }

    /** {@code pending}, {@code processing}, {@code completed} or {@code failed}. */
    public String status() {
        return getString("status");
    }

    public String name() {
        return getString("name");
    }

    public Long totalCredits() {
        return getLong("totalCredits");
    }

    /** {@code total, pending, success, failed}. */
    public JsonObject counts() {
        Map<String, Object> m = getMap("counts");
        return m == null ? null : new JsonObject(m);
    }

    /** True once the batch reached {@code completed} or {@code failed}. */
    public boolean isFinished() {
        String s = status();
        return "completed".equals(s) || "failed".equals(s);
    }
}
