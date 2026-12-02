package net.youtubetranscript;

/**
 * Options for {@code transcripts().list(...)}. Pass any number; later ones override earlier ones.
 *
 * <pre>{@code
 * client.transcripts().list(ListOptions.q("history"), ListOptions.pageSize(5));
 * }</pre>
 */
public final class ListOptions {
    final String q;
    final String lang;
    final String sort;
    final Integer page;
    final Integer pageSize;

    private ListOptions(Builder b) {
        this.q = b.q;
        this.lang = b.lang;
        this.sort = b.sort;
        this.page = b.page;
        this.pageSize = b.pageSize;
    }

    /** Search titles and channels. */
    public static ListOptions q(String q) {
        return builder().q(q).build();
    }

    public static ListOptions lang(String lang) {
        return builder().lang(lang).build();
    }

    /** {@code recent} (default), {@code oldest} or {@code title}. */
    public static ListOptions sort(String sort) {
        return builder().sort(sort).build();
    }

    /** 1-based page number. */
    public static ListOptions page(int page) {
        return builder().page(page).build();
    }

    /** 1-100, default 24. */
    public static ListOptions pageSize(int pageSize) {
        return builder().pageSize(pageSize).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    static ListOptions merge(ListOptions... options) {
        Builder b = new Builder();
        if (options != null) {
            for (ListOptions o : options) {
                if (o == null) {
                    continue;
                }
                if (o.q != null) b.q = o.q;
                if (o.lang != null) b.lang = o.lang;
                if (o.sort != null) b.sort = o.sort;
                if (o.page != null) b.page = o.page;
                if (o.pageSize != null) b.pageSize = o.pageSize;
            }
        }
        return b.build();
    }

    /** Builder; every field is optional. */
    public static final class Builder {
        private String q;
        private String lang;
        private String sort;
        private Integer page;
        private Integer pageSize;

        public Builder q(String v) {
            this.q = v;
            return this;
        }

        public Builder lang(String v) {
            this.lang = v;
            return this;
        }

        public Builder sort(String v) {
            this.sort = v;
            return this;
        }

        public Builder page(int v) {
            this.page = v;
            return this;
        }

        public Builder pageSize(int v) {
            this.pageSize = v;
            return this;
        }

        public ListOptions build() {
            return new ListOptions(this);
        }
    }
}
