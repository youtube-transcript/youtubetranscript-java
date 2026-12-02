package net.youtubetranscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** One page of {@code GET /v1/library/transcripts}: {@code transcripts, total, page, pageSize, langs}. */
public final class LibraryPage extends JsonObject {
    LibraryPage(Map<String, Object> raw) {
        super(raw);
    }

    public List<LibraryItem> transcripts() {
        List<Object> list = getList("transcripts");
        if (list == null) {
            return Collections.emptyList();
        }
        List<LibraryItem> out = new ArrayList<>(list.size());
        for (Object o : list) {
            Map<String, Object> m = asMap(o);
            if (m != null) {
                out.add(new LibraryItem(m));
            }
        }
        return out;
    }

    public Long total() {
        return getLong("total");
    }

    public Long page() {
        return getLong("page");
    }

    public Long pageSize() {
        return getLong("pageSize");
    }

    public List<String> langs() {
        return getStringList("langs");
    }
}
