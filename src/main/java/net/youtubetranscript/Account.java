package net.youtubetranscript;

/** {@code client.account()}: credits and limits. */
public final class Account {
    private final Transport t;

    Account(Transport t) {
        this.t = t;
    }

    /** {@code GET /v1/usage}: credit balances, today's free credits, batch size and concurrency limits. */
    public Usage usage() {
        Transport.Response r = t.execute(new Transport.Call("GET", "/v1/usage").retryable());
        return new Usage(Transport.parseObject(r));
    }
}
