package dev.placefps.core;

/**
 * Measures real frame rate from frame timestamps. Allocation-free: one call per rendered frame
 * stores a timestamp in a ring buffer, and graph samples are produced every 250 ms.
 */
public final class FpsMeter {
    private static final int FRAME_CAP = 4096;          // enough for ~1s at 4000 FPS
    private final long[] frames = new long[FRAME_CAP];  // frame end timestamps (ns)
    private final float[] frameMs = new float[FRAME_CAP];
    private int frameHead;
    private int frameCount;
    private long lastFrame;

    public static final int GRAPH_SAMPLES = 120;        // 30 seconds at 4 samples/s
    private final float[] graph = new float[GRAPH_SAMPLES];
    private int graphHead;
    private int graphCount;
    private long lastSample;
    private int framesSinceSample;

    private float current;   // FPS over the last ~1 s
    private float low;       // 1% low over the last ~1 s

    /** Call once per rendered frame. */
    public void onFrame(long nowNs) {
        if (lastFrame != 0) {
            float ms = (nowNs - lastFrame) / 1_000_000f;
            if (ms > 0 && ms < 5_000) {
                frames[frameHead] = nowNs;
                frameMs[frameHead] = ms;
                frameHead = (frameHead + 1) % FRAME_CAP;
                if (frameCount < FRAME_CAP) frameCount++;
            }
        }
        lastFrame = nowNs;
        framesSinceSample++;
        if (lastSample == 0) lastSample = nowNs;
        long sinceSample = nowNs - lastSample;
        if (sinceSample >= 250_000_000L) {
            float fps = framesSinceSample * 1_000_000_000f / sinceSample;
            graph[graphHead] = fps;
            graphHead = (graphHead + 1) % GRAPH_SAMPLES;
            if (graphCount < GRAPH_SAMPLES) graphCount++;
            framesSinceSample = 0;
            lastSample = nowNs;
            recompute(nowNs);
        }
    }

    /** Resets after a long pause (e.g. world load) so old frames do not distort the numbers. */
    public void reset() {
        frameCount = 0;
        graphCount = 0;
        lastFrame = 0;
        lastSample = 0;
        framesSinceSample = 0;
        current = 0;
        low = 0;
    }

    private final float[] scratch = new float[FRAME_CAP];

    private void recompute(long now) {
        int n = 0;
        long cutoff = now - 1_000_000_000L;
        for (int i = 0; i < frameCount; i++) {
            int idx = (frameHead - 1 - i + FRAME_CAP) % FRAME_CAP;
            if (frames[idx] < cutoff) break;
            scratch[n++] = frameMs[idx];
        }
        if (n == 0) {
            current = 0;
            low = 0;
            return;
        }
        double total = 0;
        for (int i = 0; i < n; i++) total += scratch[i];
        current = (float) (n * 1000.0 / Math.max(total, 1));
        // 1% low: average FPS of the slowest 1% of frames (at least one frame).
        java.util.Arrays.sort(scratch, 0, n);
        int worst = Math.max(1, n / 100);
        double slowTotal = 0;
        for (int i = n - worst; i < n; i++) slowTotal += scratch[i];
        low = (float) (worst * 1000.0 / Math.max(slowTotal, 0.001));
    }

    public float current() { return current; }

    public float low() { return low; }

    /** Average FPS over the given number of most recent graph samples (4 per second). */
    public float average(int samples) {
        int n = Math.min(samples, graphCount);
        if (n == 0) return 0;
        double sum = 0;
        for (int i = 0; i < n; i++) sum += graph[(graphHead - 1 - i + GRAPH_SAMPLES) % GRAPH_SAMPLES];
        return (float) (sum / n);
    }

    public int sampleCount() { return graphCount; }

    /** Sample i, where 0 is the oldest visible sample. */
    public float sample(int i) {
        int start = (graphHead - graphCount + GRAPH_SAMPLES) % GRAPH_SAMPLES;
        return graph[(start + i) % GRAPH_SAMPLES];
    }

    public float maxSample() {
        float m = 0;
        for (int i = 0; i < graphCount; i++) m = Math.max(m, graph[i]);
        return m;
    }
}
