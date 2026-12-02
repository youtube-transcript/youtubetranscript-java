package net.youtubetranscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * A decoded JSON object with typed accessors. Every response model extends it, so fields the SDK
 * does not model explicitly are still reachable through {@link #raw()} and the {@code get*} helpers.
 */
public class JsonObject {
    private final Map<String, Object> raw;

    protected JsonObject(Map<String, Object> raw) {
        this.raw = raw == null ? Collections.<String, Object>emptyMap() : Collections.unmodifiableMap(raw);
    }

    /** The original decoded JSON (objects as {@code Map}, arrays as {@code List}, integers as {@code Long}). */
    public Map<String, Object> raw() {
        return raw;
    }

    public boolean has(String key) {
        return raw.get(key) != null;
    }

    public String getString(String key) {
        Object v = raw.get(key);
        return v instanceof String ? (String) v : null;
    }

    public Long getLong(String key) {
        Object v = raw.get(key);
        return v instanceof Number ? Long.valueOf(((Number) v).longValue()) : null;
    }

    public Double getDouble(String key) {
        Object v = raw.get(key);
        return v instanceof Number ? Double.valueOf(((Number) v).doubleValue()) : null;
    }

    public Boolean getBoolean(String key) {
        Object v = raw.get(key);
        return v instanceof Boolean ? (Boolean) v : null;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getMap(String key) {
        Object v = raw.get(key);
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    public List<Object> getList(String key) {
        Object v = raw.get(key);
        return v instanceof List ? (List<Object>) v : null;
    }

    List<String> getStringList(String key) {
        List<Object> list = getList(key);
        if (list == null) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof String) {
                out.add((String) o);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    /** The JSON text of this object. */
    @Override
    public String toString() {
        return Json.stringify(raw);
    }
}
