package net.youtubetranscript;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** A scripted HTTP server on a random local port; records every request it receives. */
final class FakeServer implements AutoCloseable {
    /** A recorded request. */
    static final class Req {
        final String method;
        final String path;
        final String query;
        final Map<String, String> headers = new LinkedHashMap<>();
        final String body;

        Req(HttpExchange ex, String body) {
            this.method = ex.getRequestMethod();
            this.path = ex.getRequestURI().getRawPath();
            this.query = ex.getRequestURI().getRawQuery();
            for (Map.Entry<String, List<String>> e : ex.getRequestHeaders().entrySet()) {
                headers.put(e.getKey().toLowerCase(), e.getValue().get(0));
            }
            this.body = body;
        }

        String header(String name) {
            return headers.get(name.toLowerCase());
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> json() {
            return (Map<String, Object>) Json.parse(body);
        }
    }

    /** A scripted response. */
    static final class Resp {
        int status = 200;
        byte[] body = new byte[0];
        final Map<String, String> headers = new LinkedHashMap<>();
        long delayMs;

        static Resp json(int status, String json) {
            Resp r = new Resp();
            r.status = status;
            r.body = json.getBytes(StandardCharsets.UTF_8);
            r.headers.put("Content-Type", "application/json");
            return r;
        }

        static Resp ok(String json) {
            return json(200, json);
        }

        static Resp error(int status, String code, String message) {
            return json(status, "{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}");
        }

        static Resp bytes(int status, String contentType, byte[] data) {
            Resp r = new Resp();
            r.status = status;
            r.body = data;
            r.headers.put("Content-Type", contentType);
            return r;
        }

        Resp header(String k, String v) {
            headers.put(k, v);
            return this;
        }

        Resp delay(long ms) {
            this.delayMs = ms;
            return this;
        }
    }

    private final HttpServer server;
    private final List<Req> requests = Collections.synchronizedList(new ArrayList<Req>());
    private volatile Function<Req, Resp> handler = req -> Resp.error(500, "UNSCRIPTED", "no handler");

    FakeServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void handler(Function<Req, Resp> h) {
        this.handler = h;
    }

    /** Answers the n-th request with the n-th response (the last one repeats). */
    void script(Resp... responses) {
        final java.util.concurrent.atomic.AtomicInteger i = new java.util.concurrent.atomic.AtomicInteger();
        this.handler = req -> responses[Math.min(i.getAndIncrement(), responses.length - 1)];
    }

    List<Req> requests() {
        synchronized (requests) {
            return new ArrayList<>(requests);
        }
    }

    private void handle(HttpExchange ex) throws IOException {
        byte[] in = readAll(ex.getRequestBody());
        Req req = new Req(ex, new String(in, StandardCharsets.UTF_8));
        requests.add(req);
        Resp resp = handler.apply(req);
        if (resp.delayMs > 0) {
            try {
                Thread.sleep(resp.delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        Headers h = ex.getResponseHeaders();
        for (Map.Entry<String, String> e : resp.headers.entrySet()) {
            h.add(e.getKey(), e.getValue());
        }
        try {
            if (resp.body.length == 0) {
                ex.sendResponseHeaders(resp.status, -1);
            } else {
                ex.sendResponseHeaders(resp.status, resp.body.length);
                ex.getResponseBody().write(resp.body);
            }
        } catch (IOException ignored) {
            // client gave up (timeout test)
        } finally {
            ex.close();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    @Override
    public void close() {
        server.stop(0);
        ((java.util.concurrent.ExecutorService) server.getExecutor()).shutdownNow();
    }
}
