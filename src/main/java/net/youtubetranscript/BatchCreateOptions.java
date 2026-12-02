package net.youtubetranscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Input of {@code batches().create(...)}. Give exactly one of {@code items} (video links or ids),
 * {@code playlist} or {@code channel}; anything else is rejected locally with {@code INVALID_REQUEST}.
 */
public final class BatchCreateOptions {
    final List<String> items;
    final String playlist;
    final String channel;
    final String language;
    final Integer limit;
    final String name;

    private BatchCreateOptions(Builder b) {
        this.items = b.items;
        this.playlist = b.playlist;
        this.channel = b.channel;
        this.language = b.language;
        this.limit = b.limit;
        this.name = b.name;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Builder; set exactly one of {@code items}, {@code playlist}, {@code channel}. */
    public static final class Builder {
        private List<String> items;
        private String playlist;
        private String channel;
        private String language;
        private Integer limit;
        private String name;

        /** Video links or 11-character ids (up to 500). */
        public Builder items(List<String> v) {
            this.items = v == null ? null : new ArrayList<>(v);
            return this;
        }

        /** Playlist link or id. */
        public Builder playlist(String v) {
            this.playlist = v;
            return this;
        }

        /** Channel link, {@code @handle} or id. */
        public Builder channel(String v) {
            this.channel = v;
            return this;
        }

        public Builder language(String v) {
            this.language = v;
            return this;
        }

        /** Playlist / channel: at most this many videos (1-500). */
        public Builder limit(int v) {
            this.limit = v;
            return this;
        }

        public Builder name(String v) {
            this.name = v;
            return this;
        }

        public BatchCreateOptions build() {
            return new BatchCreateOptions(this);
        }
    }
}
