package com.litematicafixer;

import java.util.ArrayDeque;

/**
 * Decides the exact moment to reel in: as soon as the marker (plus the distance it
 * will travel during our input latency) is inside the green zone.
 */
public final class ReelTrigger {

    private static final class Sample {
        final long t; final double x;
        Sample(long t, double x) { this.t = t; this.x = x; }
    }

    private final ArrayDeque<Sample> history = new ArrayDeque<>();
    private double prevPredicted = Double.NaN;

    public void reset() { history.clear(); prevPredicted = Double.NaN; }

    /** @param leadSeconds how far ahead to predict (screenshot + network latency). */
    public boolean update(BarDetector.Result r, long nowNanos, double leadSeconds) {
        if (r == null || Double.isNaN(r.marker)) return false;

        history.addLast(new Sample(nowNanos, r.marker));
        while (history.size() > 1 && nowNanos - history.peekFirst().t > 200_000_000L) history.removeFirst();

        double v = 0;                                   // pixels per second
        Sample first = history.peekFirst();
        if (first != null && nowNanos - first.t >= 30_000_000L) {
            v = (r.marker - first.x) / ((nowNanos - first.t) / 1e9);
            if (Math.abs(v) > 4000) v = 0;              // glitch guard
        }

        double p = r.marker + v * leadSeconds;
        boolean inside = p >= r.g0 && p <= r.g1;
        boolean skipped = !Double.isNaN(prevPredicted)
                && ((prevPredicted < r.g0 && p > r.g1) || (prevPredicted > r.g1 && p < r.g0));
        prevPredicted = p;
        return inside || skipped;
    }
}
