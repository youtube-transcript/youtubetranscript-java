# youtubetranscript-net (Java)

Java SDK for the [YouTubeTranscript.net](https://youtubetranscript.net) API: get YouTube transcripts with timestamps, manage your transcript library and run batches.

- Java 11+, no runtime dependencies (`java.net.http.HttpClient` and a built-in JSON reader/writer).
- Automatic retries with `Idempotency-Key` support, job polling, and a single unchecked exception type.

## Install

Maven:

```xml
<dependency>
  <groupId>net.youtubetranscript</groupId>
  <artifactId>youtubetranscript-net</artifactId>
  <version>0.1.1</version>
</dependency>
```

Gradle:

```groovy
implementation 'net.youtubetranscript:youtubetranscript-net:0.1.1'
```

Create an API key at <https://youtubetranscript.net/account/api-keys>. Requests spend the same credits as the website. Creating a key needs a [subscription or a credit pack](https://youtubetranscript.net/pricing).

## Quick start

```java
import net.youtubetranscript.*;

public class Main {
    public static void main(String[] args) {
        // Reads YTT_API_KEY from the environment; or .apiKey("ytt_...")
        YouTubeTranscript client = YouTubeTranscript.builder().build();

        TranscriptResult r = client.transcripts().get("https://www.youtube.com/watch?v=jNQXAC9IVRw");
        for (Segment s : r.transcript().segments()) {
            System.out.printf("[%.1f] %s%n", s.start(), s.text());
        }
    }
}
```

`get` returns when the transcript is ready: if the server answers `202` with a job, the SDK polls it for you.

## Client options

```java
YouTubeTranscript client = YouTubeTranscript.builder()
    .apiKey("ytt_...")                              // default: env YTT_API_KEY
    .baseUrl("https://api.youtubetranscript.net")   // default: env YTT_BASE_URL, then this value
    .timeout(Duration.ofSeconds(60))                // per HTTP request, default 60 s
    .maxRetries(2)                                  // default 2, 0 disables retries
    .httpClient(myHttpClient)                       // optional: your own java.net.http.HttpClient
    .build();
```

Building a client with no key (argument and `YTT_API_KEY` both missing) throws `API_KEY_REQUIRED` and sends nothing. The client is thread-safe; share one instance.

## Methods

The `video` argument accepts a watch link, `youtu.be` link, Shorts link or an 11-character video id; it is sent to the server as-is.

### `client.transcripts()`

| Method | HTTP | Returns |
|---|---|---|
| `get(video, GetOptions...)` | `POST /v1/transcript`, then `GET /v1/transcript/job/{jobId}` while the answer is `202` | `TranscriptResult` (`status == "success"`) |
| `submit(video, GetOptions...)` | `POST /v1/transcript` once | `TranscriptResult`: the result, or a job (`pending` / `processing`, with `jobId()`) |
| `job(jobId)` | `GET /v1/transcript/job/{jobId}` | `TranscriptResult` |
| `info(video)` | `GET /v1/transcript/info` | `VideoInfo` (free) |
| `list(ListOptions...)` | `GET /v1/library/transcripts` | `LibraryPage` |
| `download(videoId, format, language)` | `GET /v1/library/transcripts/youtube/{id}/download` | `String` |
| `delete(videoId, language)` | `DELETE /v1/library/transcripts/youtube/{id}` | `DeleteResult` |

Options are small immutable objects; pass several and later ones win:

```java
TranscriptResult r = client.transcripts().get(
    "jNQXAC9IVRw",
    GetOptions.language("en,auto"),      // priority list: BCP-47 codes, auto, asr, asr-<code>
    GetOptions.format("text"),           // "json" (default) or "text"
    GetOptions.includeTimestamp(true),
    GetOptions.sendMetadata(true),
    GetOptions.confirmCredits(true),     // accept videos that cost more than 10 credits
    GetOptions.timeout(Duration.ofMinutes(10)),     // get() only, default 300 s
    GetOptions.pollInterval(Duration.ofSeconds(2))  // get() only, default 2 s
);
```

`GetOptions.waitMs(0..10000)` sets how long the server holds the request before answering `202` (`get` uses 10000). `GetOptions.builder()` builds the same options in one go. `submit` ignores `timeout` and `pollInterval`.

`TranscriptResult` exposes `status()`, `jobId()`, `language()`, `format()`, `cached()`, `lengthSeconds()`, `lengthText()`, `transcript()` (`platform()`, `externalId()`, `lang()`, `origin()`, `title()`, `channel()`, `durationSec()`, `segments()` with `text()`, `start()`, `duration()`), `text()` (when `format` is `text`) and `metadata()` (when requested, otherwise `null`). Every model extends `JsonObject`: `raw()` returns the decoded JSON, and `getString` / `getLong` / `getMap` / `getList` read fields the SDK does not model. Unknown fields never cause errors.

```java
LibraryPage page = client.transcripts().list(ListOptions.q("zoo"), ListOptions.sort("title"), ListOptions.page(1), ListOptions.pageSize(5));
String srt = client.transcripts().download("jNQXAC9IVRw", "srt", null);   // txt (default), srt, vtt, json, md
client.transcripts().delete("jNQXAC9IVRw", null);
```

### `client.batches()`

| Method | HTTP | Returns |
|---|---|---|
| `create(BatchCreateOptions)` / `create(List<String> items)` | `POST /v1/batch` | `Batch` |
| `get(batchId)` / `get(batchId, maxResults, pageToken)` | `GET /v1/batch/{id}` | `BatchPage` (`batch()`, `items()`, `nextPageToken()`) |
| `wait(batchId)` / `wait(batchId, timeout, pollInterval)` | polls `get` until `completed` or `failed` (defaults 30 min / 3 s) | last `BatchPage` |
| `export(batchId)` / `export(batchId, format, files, timestamps)` | `GET /v1/batch/{id}/export` | `byte[]` (zip by default) |
| `retry(batchId)` | `POST /v1/batch/{id}/retry` | `RetryResult` (`batch()`, `retried()`, `credits()`) |
| `delete(batchId)` | `DELETE /v1/library/batches/{id}` | `DeleteResult` |

```java
Batch b = client.batches().create(Arrays.asList(
    "https://www.youtube.com/watch?v=jNQXAC9IVRw", "https://youtu.be/9bZkp7q19f0"));
BatchPage done = client.batches().wait(b.id());
byte[] zip = client.batches().export(b.id());

// Or a whole playlist / channel; give exactly one of items, playlist, channel:
client.batches().create(BatchCreateOptions.builder().playlist("PLxxxx").limit(50).language("en").build());
```

Giving none or more than one of `items` / `playlist` / `channel` throws `INVALID_REQUEST` locally, before any request.

### `client.account()`

```java
Usage u = client.account().usage();
u.credits().available();            // pack credits + free credits left today
u.credits().freeToday().remaining();
u.batch().getLong("itemsPerJob");
```

## Error handling

Every failure is a `YouTubeTranscriptException` (unchecked):

| Accessor | Meaning |
|---|---|
| `status()` | HTTP status; `0` for errors raised locally |
| `code()` | server `error.code` (e.g. `INVALID_VIDEO`, `INVALID_API_KEY`, `NO_TRANSCRIPT`); `HTTP_<status>` for non-JSON responses; `NETWORK_ERROR`, `TIMEOUT`, `API_KEY_REQUIRED`, `INVALID_REQUEST`, `INVALID_RESPONSE` for local ones |
| `getMessage()` | human-readable message |
| `requestId()` | the `X-Request-Id` response header, quote it when contacting support |
| `retryAfter()` | seconds from `Retry-After`, or `null` |
| `details()` | the server's `error` object as-is (`availableLanguages`, `creditsRequired`, ...) |
| `isRetryable()` | true for 429, 5xx and `NETWORK_ERROR` |
| `jobId()` | set for `TIMEOUT` of a transcript job and for failed jobs |

```java
try {
    client.transcripts().get("https://www.youtube.com/watch?v=xxxxxxxxxxx");
} catch (YouTubeTranscriptException e) {
    System.err.println(e.status() + " " + e.code() + " " + e.getMessage() + " (request " + e.requestId() + ")");
}
```

A transcript job that fails server-side throws with the job's `error.code` (or `TRANSCRIPT_FAILED`). `get` throws `TIMEOUT` (with `jobId()`) when the job is not ready within its `timeout`; the job keeps running and `job(jobId)` can still fetch it.

## Retries

- Automatic retries (default `maxRetries = 2`) apply only to `GET`, `DELETE`, and `POST /v1/transcript`, and only when `isRetryable()` is true (429, 5xx, network errors). A request timeout (`TIMEOUT`) is not retried.
- `POST /v1/transcript` is sent with an `Idempotency-Key` (a fresh UUID per call, reused on every retry), so a retried request never starts or charges a second task.
- `POST /v1/batch` and `POST /v1/batch/{id}/retry` are never retried automatically, because a repeat could charge credits twice.
- Wait time: `Retry-After` when present (at most 60 s), otherwise 0.5 s × 2^n plus 0-250 ms of jitter.
- While polling in `get` and `wait`, a `429` waits for `Retry-After` and continues; it does not fail the call.

## Development

```sh
mvn -q test                      # unit tests against a local fake server, no network
mvn -q package -DskipTests       # builds target/youtubetranscript-net-0.1.1.jar

# End-to-end check against a real API (not part of `mvn test`):
YTT_API_KEY=ytt_... YTT_BASE_URL=http://127.0.0.1:3461 java -cp target/classes examples/E2E.java
```

`examples/E2E.java` runs nine steps (usage, info, get, text format, download, list, batch lifecycle, error mapping, missing key) and prints `ok <step>` for each; it exits non-zero on the first failure and never prints the key.
