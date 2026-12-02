package net.youtubetranscript;

/** Sleep hook so tests can run without real waiting. */
interface Sleeper {
    void sleep(long millis) throws InterruptedException;
}
