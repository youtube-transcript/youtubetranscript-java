package net.youtubetranscript;

import java.util.Collections;
import java.util.Map;

/**
 * The single error type thrown by the SDK.
 *
 * <ul>
 *   <li>{@link #status()}: HTTP status, {@code 0} for local errors.
 *   <li>{@link #code()}: server {@code error.code}; {@code HTTP_<status>} for non-JSON responses;
 *       {@code NETWORK_ERROR}, {@code TIMEOUT}, {@code API_KEY_REQUIRED}, {@code INVALID_REQUEST} for local errors.
 *   <li>{@link #requestId()}: the {@code X-Request-Id} response header, if any.
 *   <li>{@link #retryAfter()}: seconds from {@code Retry-After}, or {@code null}.
 *   <li>{@link #details()}: the server's {@code error} object as-is (e.g. {@code availableLanguages}).
 *   <li>{@link #isRetryable()}: true for 429, 5xx and {@code NETWORK_ERROR}.
 * </ul>
 */
public class YouTubeTranscriptException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;
    private final String requestId;
    private final Double retryAfter;
    private final transient Map<String, Object> details;
    private final String jobId;

    public YouTubeTranscriptException(
            int status,
            String code,
            String message,
            String requestId,
            Double retryAfter,
            Map<String, Object> details,
            String jobId,
            Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
        this.requestId = requestId;
        this.retryAfter = retryAfter;
        this.details = details == null ? Collections.<String, Object>emptyMap() : Collections.unmodifiableMap(details);
        this.jobId = jobId;
    }

    static YouTubeTranscriptException local(String code, String message) {
        return new YouTubeTranscriptException(0, code, message, null, null, null, null, null);
    }

    static YouTubeTranscriptException local(String code, String message, Throwable cause) {
        return new YouTubeTranscriptException(0, code, message, null, null, null, null, cause);
    }

    YouTubeTranscriptException withJobId(String jobId) {
        return new YouTubeTranscriptException(status, code, getMessage(), requestId, retryAfter, details, jobId, getCause());
    }

    /** HTTP status code; {@code 0} for errors raised locally. */
    public int status() {
        return status;
    }

    /** Machine-readable error code. */
    public String code() {
        return code;
    }

    /** Value of the {@code X-Request-Id} response header, or {@code null}. */
    public String requestId() {
        return requestId;
    }

    /** Seconds from the {@code Retry-After} header, or {@code null}. */
    public Double retryAfter() {
        return retryAfter;
    }

    /** The server's {@code error} object as-is; empty for local errors. */
    public Map<String, Object> details() {
        return details;
    }

    /** The transcript job id for {@code TIMEOUT} and failed-job errors, otherwise {@code null}. */
    public String jobId() {
        return jobId;
    }

    /** True for HTTP 429, 5xx and {@code NETWORK_ERROR}. */
    public boolean isRetryable() {
        return status == 429 || status >= 500 || "NETWORK_ERROR".equals(code);
    }

    @Override
    public String toString() {
        return "YouTubeTranscriptException{status=" + status + ", code=" + code + ", message=" + getMessage()
                + (requestId != null ? ", requestId=" + requestId : "") + "}";
    }
}
