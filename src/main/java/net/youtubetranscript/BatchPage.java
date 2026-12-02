package net.youtubetranscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Response of {@code GET /v1/batch/{id}}: the batch, one page of items and an optional next page token. */
public final class BatchPage extends JsonObject {
    BatchPage(Map<String, Object> raw) {
        super(raw);
    }

    public Batch batch() {
        Map<String, Object> m = getMap("batch");
        return m == null ? null : new Batch(m);
    }

    public List<BatchItem> items() {
        List<Object> list = getList("items");
        if (list == null) {
            return Collections.emptyList();
        }
        List<BatchItem> out = new ArrayList<>(list.size());
        for (Object o : list) {
            Map<String, Object> m = asMap(o);
            if (m != null) {
                out.add(new BatchItem(m));
            }
        }
        return out;
    }

    /** Token for the next page of items, or {@code null} on the last page. */
    public String nextPageToken() {
        return getString("nextPageToken");
    }
}
