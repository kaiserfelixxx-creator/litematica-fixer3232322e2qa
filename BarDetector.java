package com.litematicafixer;

/**
 * Finds the fishing minigame bar in a screenshot and locates the moving marker.
 * Pure Java (no Minecraft classes) so it can be tested on its own.
 * Channel order independent: only the middle (green) byte is treated specially.
 */
public final class BarDetector {

    public interface Pixels {
        int width();
        int height();
        /** Any 0x??RRGGBB / 0x??BBGGRR int; alpha is ignored. */
        int rgb(int x, int y);
    }

    public static final class Result {
        public final int g0, g1, cy;
        /** Marker centre in pixels, or NaN if the marker could not be seen. */
        public final double marker;
        Result(int g0, int g1, int cy, double marker) {
            this.g0 = g0; this.g1 = g1; this.cy = cy; this.marker = marker;
        }
    }

    private boolean locked;
    private int lg0, lg1, lcy;

    public boolean isLocked() { return locked; }
    public void reset() { locked = false; }

    /** @return null when no bar is on screen. */
    public Result scan(Pixels p) {
        if (locked && !stillValid(p)) locked = false;
        if (!locked && !find(p)) return null;
        return measure(p);
    }

    // ---- colour helpers -------------------------------------------------

    private static int c0(int v) { return (v >> 16) & 255; }
    private static int c1(int v) { return (v >> 8) & 255; }
    private static int c2(int v) { return v & 255; }

    private static boolean isGreen(int v) {
        int a = c0(v), g = c1(v), b = c2(v);
        return g >= 190 && a <= 130 && b <= 130 && g - a >= 90 && g - b >= 90;
    }

    /** Bright, saturated bar pixel (red / orange / yellow / green). */
    private static boolean isBar(int v) {
        int a = c0(v), g = c1(v), b = c2(v);
        int max = Math.max(a, Math.max(g, b)), min = Math.min(a, Math.min(g, b));
        return max - min > 100 && max > 200;
    }

    /** Red / orange / yellow: the red channel (either end byte) beats green. */
    private static boolean isWarm(int v) {
        int a = c0(v), g = c1(v), b = c2(v);
        int m = Math.max(a, b);
        return m >= 200 && g <= m - 20 && Math.min(a, b) <= 140;
    }

    // ---- locating the bar ----------------------------------------------

    private boolean stillValid(Pixels p) {
        int gap = Math.max(3, (lg1 - lg0 + 1) / 2);
        int w = p.width();
        int xl = Math.max(0, lg0 - gap), xr = Math.min(w - 1, lg1 + gap);
        if (lcy >= p.height()) return false;
        return isWarm(p.rgb(xl, lcy)) || isWarm(p.rgb(xr, lcy));
    }

    private boolean find(Pixels p) {
        int w = p.width(), h = p.height();
        int maxY = (int) (h * 0.88);            // skip the hotbar area
        for (int y = 0; y < maxY; y += 2) {
            for (int x = 0; x < w; x += 2) {
                if (!isGreen(p.rgb(x, y))) continue;
                int x0 = x, x1 = x;
                while (x0 > 0 && isGreen(p.rgb(x0 - 1, y))) x0--;
                while (x1 < w - 1 && isGreen(p.rgb(x1 + 1, y))) x1++;
                int y0 = y, y1 = y;
                while (y0 > 0 && isGreen(p.rgb(x, y0 - 1))) y0--;
                while (y1 < h - 1 && isGreen(p.rgb(x, y1 + 1))) y1++;
                int gw = x1 - x0 + 1, gh = y1 - y0 + 1;
                if (gw < 4 || gh < 3 || gw > 220 || gh > 120) { x = x1; continue; }
                int cy = (y0 + y1) / 2;
                int gap = Math.max(3, gw / 2);
                boolean l = isWarm(p.rgb(Math.max(0, x0 - gap), cy));
                boolean r = isWarm(p.rgb(Math.min(w - 1, x1 + gap), cy));
                if (!(l || r)) { x = x1; continue; }
                lg0 = x0; lg1 = x1; lcy = cy; locked = true;
                return true;
            }
        }
        return false;
    }

    // ---- locating the marker -------------------------------------------

    private Result measure(Pixels p) {
        int w = p.width();
        int gw = lg1 - lg0 + 1;
        int tol = Math.max(12, gw);

        int lo = lg0, gap = 0;
        for (int x = lg0 - 1; x >= 0 && gap <= tol; x--) {
            if (isBar(p.rgb(x, lcy))) { lo = x; gap = 0; } else gap++;
        }
        int hi = lg1; gap = 0;
        for (int x = lg1 + 1; x < w && gap <= tol; x++) {
            if (isBar(p.rgb(x, lcy))) { hi = x; gap = 0; } else gap++;
        }

        // Non-bar pixels inside the bar = the marker (its outline / white body).
        int bestStart = -1, bestEnd = -1, curStart = -1, curEnd = -1;
        for (int x = lo; x <= hi; x++) {
            if (!isBar(p.rgb(x, lcy))) {
                if (curStart >= 0 && x - curEnd <= 3) curEnd = x;
                else { curStart = x; curEnd = x; }
                if (curEnd - curStart > bestEnd - bestStart) { bestStart = curStart; bestEnd = curEnd; }
            }
        }
        double marker = (bestEnd - bestStart >= 2) ? (bestStart + bestEnd) / 2.0 : Double.NaN;
        return new Result(lg0, lg1, lcy, marker);
    }
}
