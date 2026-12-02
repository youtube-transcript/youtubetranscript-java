package net.youtubetranscript;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * Client for the YouTubeTranscript.net API.
 *
 * <pre>{@code
 * YouTubeTranscript client = YouTubeTranscript.builder().apiKey("ytt_...").build();
 * TranscriptResult r = client.transcripts().get("https://youtu.be/jNQXAC9IVRw");
 * }</pre>
 *
 * Instances are thread-safe and meant to be shared.
 */
public final class YouTubeTranscript {
    public static final String VERSION = "0.1.1";
    public static final String DEFAULT_BASE_URL = "https://api.youtubetranscript.net";
    static final String USER_AGENT = "youtubetranscript-net-java/" + VERSION;

    private final Transcripts transcripts;
    private final Batches batches;
    private final Account account;

    private YouTubeTranscript(Transport transport) {
        this.transcripts = new Transcripts(transport);
        this.batches = new Batches(transport);
        this.account = new Account(transport);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Transcripts, video info and the saved library. */
    public Transcripts transcripts() {
        return transcripts;
    }

    /** Batch jobs. */
    public Batches batches() {
        return batches;
    }

    /** Credits and limits. */
    public Account account() {
        return account;
    }

    /** Client configuration; every setting is optional. */
    public static final class Builder {
        private String apiKey;
        private String baseUrl;
        private Duration timeout = Duration.ofSeconds(60);
        private int maxRetries = 2;
        private HttpClient httpClient;
        private Map<String, String> environment;
        private Sleeper sleeper = Thread::sleep;

        private Builder() {}

        /** API key; defaults to the {@code YTT_API_KEY} environment variable. */
        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        /**
         * API base URL; defaults to {@code YTT_BASE_URL}, then {@code https://api.youtubetranscript.net}. Trailing
         * slashes are removed.
         */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** Timeout of a single HTTP request; default 60 s. */
        public Builder timeout(Duration timeout) {
            if (timeout == null || timeout.isZero() || timeout.isNegative()) {
                throw YouTubeTranscriptException.local("INVALID_REQUEST", "timeout must be positive");
            }
            this.timeout = timeout;
            return this;
        }

        /** Automatic retries for retryable errors (429, 5xx, network); default 2, 0 turns retries off. */
        public Builder maxRetries(int maxRetries) {
            if (maxRetries < 0) {
                throw YouTubeTranscriptException.local("INVALID_REQUEST", "maxRetries must not be negative");
            }
            this.maxRetries = maxRetries;
            return this;
        }

        /** Use your own {@link HttpClient} (proxy, executor, TLS settings). */
        public Builder httpClient(HttpClient httpClient) {
            this.httpClient = httpClient;
            return this;
        }

        /** Look up {@code YTT_API_KEY} / {@code YTT_BASE_URL} in this map instead of the process environment. */
        public Builder environment(Map<String, String> environment) {
            this.environment = environment;
            return this;
        }

        Builder sleeper(Sleeper sleeper) {
            this.sleeper = sleeper;
            return this;
        }

        private String env(String name) {
            String v = environment != null ? environment.get(name) : System.getenv(name);
            return v == null || v.trim().isEmpty() ? null : v.trim();
        }

        /** @throws YouTubeTranscriptException {@code API_KEY_REQUIRED} when no key is configured. */
        public YouTubeTranscript build() {
            String key = apiKey != null && !apiKey.trim().isEmpty() ? apiKey.trim() : env("YTT_API_KEY");
            if (key == null) {
                throw YouTubeTranscriptException.local(
                        "API_KEY_REQUIRED", "No API key: pass apiKey(...) or set the YTT_API_KEY environment variable");
            }
            String url = baseUrl != null && !baseUrl.trim().isEmpty() ? baseUrl.trim() : env("YTT_BASE_URL");
            if (url == null) {
                url = DEFAULT_BASE_URL;
            }
            while (url.endsWith("/")) {
                url = url.substring(0, url.length() - 1);
            }
            try {
                URI u = URI.create(url);
                String scheme = u.getScheme();
                if (u.getHost() == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                    throw new IllegalArgumentException("not an http(s) URL");
                }
            } catch (IllegalArgumentException e) {
                throw YouTubeTranscriptException.local("INVALID_REQUEST", "Invalid baseUrl: " + url, e);
            }
            HttpClient http = httpClient != null
                    ? httpClient
                    : HttpClient.newBuilder()
                            .connectTimeout(timeout)
                            .followRedirects(HttpClient.Redirect.NORMAL)
                            .build();
            return new YouTubeTranscript(new Transport(key, url, timeout, maxRetries, http, sleeper));
        }

    }
}
