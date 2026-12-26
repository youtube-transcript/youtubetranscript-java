package net.youtubetranscript;

import java.util.Map;

/** Credit balances: {@code balance, freeToday, available, hasPurchased}. */
public final class Credits extends JsonObject {
    Credits(Map<String, Object> raw) {
        super(raw);
    }

    /** Credits from your subscription and packs. */
    public Long balance() {
        return getLong("balance");
    }

    /** Pack credits plus free credits left today. */
    public Long available() {
        return getLong("available");
    }

    public Boolean hasPurchased() {
        return getBoolean("hasPurchased");
    }

    public FreeToday freeToday() {
        Map<String, Object> m = getMap("freeToday");
        return m == null ? null : new FreeToday(m);
    }
}
