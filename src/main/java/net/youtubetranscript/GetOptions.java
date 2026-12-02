package net.youtubetranscript;

import java.time.Duration;

/**
 * Options for {@code transcripts().get(...)} and {@code submit(...)}. Pass any number of them; later
 * ones override earlier ones:
 *
 * <pre>{@code
 * client.transcripts().get("jNQXAC9IVRw", GetOptions.language("en"), GetOptions.format("text"));
 * }</pre>
 *
 * Or build them all at once with {@link #builder()}. {@code timeout} and {@code pollInterval} apply to
 * {@code get} only; {@code submit} ignores them.
 */
public final class GetOptions {
    final String language;
    final String format;
    final Boolean includeTimestamp;
    final Boolean sendMetadata;
    final Boolean confirmCredits;
    final Integer waitMs;
    final Duration timeout;
    final Duration pollInterval;

    private GetOptions(Builder b) {
        this.language = b.language;
        this.format = b.format;
        this.includeTimestamp = b.includeTimestamp;
        this.sendMetadata = b.sendMetadata;
        this.confirmCredits = b.confirmCredits;
        this.waitMs = b.waitMs;
        this.timeout = b.timeout;
        this.pollInterval = b.pollInterval;
    }

    /** Comma-separated caption language priority list ({@code en}, {@code auto}, {@code asr}, ...). */
    public static GetOptions language(String language) {
        return builder().language(language).build();
    }

    /** {@code json} (default) or {@code text}. */
    public static GetOptions format(String format) {
        return builder().format(format).build();
    }

    public static GetOptions includeTimestamp(boolean includeTimestamp) {
        return builder().includeTimestamp(includeTimestamp).build();
    }

    public static GetOptions sendMetadata(boolean sendMetadata) {
        return builder().sendMetadata(sendMetadata).build();
    }

    /** Accept the cost of a video that costs more than 10 credits. */
    public static GetOptions confirmCredits(boolean confirmCredits) {
        return builder().confirmCredits(confirmCredits).build();
    }

    /** How long the server holds the request for a fast result, 0-10000 ms. */
    public static GetOptions waitMs(int waitMs) {
        return builder().waitMs(waitMs).build();
    }

    /** Total time {@code get} may spend before throwing {@code TIMEOUT}; default 300 s. */
    public static GetOptions timeout(Duration timeout) {
        return builder().timeout(timeout).build();
    }

    /** Gap between job polls in {@code get}; default 2 s. */
    public static GetOptions pollInterval(Duration pollInterval) {
        return builder().pollInterval(pollInterval).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    static GetOptions merge(GetOptions... options) {
        Builder b = new Builder();
        if (options != null) {
            for (GetOptions o : options) {
                if (o == null) {
                    continue;
                }
                if (o.language != null) b.language = o.language;
                if (o.format != null) b.format = o.format;
                if (o.includeTimestamp != null) b.includeTimestamp = o.includeTimestamp;
                if (o.sendMetadata != null) b.sendMetadata = o.sendMetadata;
                if (o.confirmCredits != null) b.confirmCredits = o.confirmCredits;
                if (o.waitMs != null) b.waitMs = o.waitMs;
                if (o.timeout != null) b.timeout = o.timeout;
                if (o.pollInterval != null) b.pollInterval = o.pollInterval;
            }
        }
        return b.build();
    }

    /** Builder; every field is optional. */
    public static final class Builder {
        private String language;
        private String format;
        private Boolean includeTimestamp;
        private Boolean sendMetadata;
        private Boolean confirmCredits;
        private Integer waitMs;
        private Duration timeout;
        private Duration pollInterval;

        public Builder language(String v) {
            this.language = v;
            return this;
        }

        public Builder format(String v) {
            this.format = v;
            return this;
        }

        public Builder includeTimestamp(boolean v) {
            this.includeTimestamp = v;
            return this;
        }

        public Builder sendMetadata(boolean v) {
            this.sendMetadata = v;
            return this;
        }

        public Builder confirmCredits(boolean v) {
            this.confirmCredits = v;
            return this;
        }

        public Builder waitMs(int v) {
            this.waitMs = v;
            return this;
        }

        public Builder timeout(Duration v) {
            this.timeout = v;
            return this;
        }

        public Builder pollInterval(Duration v) {
            this.pollInterval = v;
            return this;
        }

        public GetOptions build() {
            return new GetOptions(this);
        }
    }
}
