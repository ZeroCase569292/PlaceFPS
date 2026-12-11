package dev.placefps.core.ui;

import dev.placefps.core.FpsMeter;

/** Shape helpers built only from axis-aligned fills, so they are cheap and work on every version. */
public final class Draw {
    private Draw() {}

    /** Filled rounded rectangle with a soft one-pixel anti-aliased edge on the corners. */
    public static void round(Gfx g, int x1, int y1, int x2, int y2, int r, int color) {
        int w = x2 - x1, h = y2 - y1;
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        g.fill(x1, y1 + r, x2, y2 - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            double inset = r - Math.sqrt(Math.max(0, (double) r * r - dy * dy));
            int full = (int) Math.ceil(inset);
            float frac = (float) (full - inset);
            g.fill(x1 + full, y1 + i, x2 - full, y1 + i + 1, color);
            g.fill(x1 + full, y2 - i - 1, x2 - full, y2 - i, color);
            if (full > 0 && frac > 0.05f) {
                int edge = Theme.mul(color, frac);
                g.fill(x1 + full - 1, y1 + i, x1 + full, y1 + i + 1, edge);
                g.fill(x2 - full, y1 + i, x2 - full + 1, y1 + i + 1, edge);
                g.fill(x1 + full - 1, y2 - i - 1, x1 + full, y2 - i, edge);
                g.fill(x2 - full, y2 - i - 1, x2 - full + 1, y2 - i, edge);
            }
        }
    }

    /** Rounded rectangle with a 1 px border. */
    public static void roundBordered(Gfx g, int x1, int y1, int x2, int y2, int r, int fill, int border) {
        round(g, x1, y1, x2, y2, r, border);
        round(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, r - 1), fill);
    }

    /** Soft drop shadow under a card. */
    public static void shadow(Gfx g, int x1, int y1, int x2, int y2, int r, float strength) {
        for (int i = 3; i >= 1; i--) {
            int a = Math.round(18 * strength / i);
            round(g, x1 - i + 1, y1 - i + 2, x2 + i - 1, y2 + i + 1, r + i, a << 24);
        }
    }

    public static void text(Gfx g, String s, int x, int y, int color) {
        g.text(s, x, y, color, false);
    }

    public static void textCentered(Gfx g, String s, int cx, int y, int color) {
        g.text(s, cx - g.textWidth(s) / 2, y, color, false);
    }

    /** Text drawn at a larger scale for titles. */
    public static void bigText(Gfx g, String s, int x, int y, float scale, int color) {
        g.pushTransform(x, y, scale);
        g.text(s, 0, 0, color, false);
        g.popTransform();
    }

    public static int bigWidth(Gfx g, String s, float scale) {
        return Math.round(g.textWidth(s) * scale);
    }

    /**
     * FPS line graph with a soft area fill and a dashed target line.
     * Draws at most one column per pixel, so cost is bounded by width.
     */
    public static void fpsGraph(Gfx g, Theme t, FpsMeter m, int x1, int y1, int x2, int y2, int target, boolean background) {
        int w = x2 - x1, h = y2 - y1;
        if (w < 8 || h < 8) return;
        if (background) roundBordered(g, x1, y1, x2, y2, 5, t.field, t.cardBorder);
        int n = m.sampleCount();
        float max = Math.max(60, Math.max(m.maxSample(), target) * 1.15f);
        int gx1 = x1 + 3, gx2 = x2 - 3, gy1 = y1 + 3, gy2 = y2 - 3;
        int gh = gy2 - gy1;
        // grid lines at quarters
        for (int i = 1; i < 4; i++) {
            int yy = gy1 + gh * i / 4;
            g.fill(gx1, yy, gx2, yy + 1, Theme.withAlpha(t.text, 0x0C));
        }
        if (target > 0) {
            int ty = gy2 - Math.round(gh * Math.min(1f, target / max));
            for (int xx = gx1; xx < gx2; xx += 6) g.fill(xx, ty, Math.min(xx + 3, gx2), ty + 1, Theme.withAlpha(t.warn, 0xC0));
        }
        if (n < 2) return;
        int cols = gx2 - gx1;
        int prevY = -1;
        int line = t.accent;
        int area = Theme.withAlpha(t.accent, 0x2A);
        for (int c = 0; c < cols; c++) {
            // map column to sample index (newest at the right edge)
            float pos = (float) c / Math.max(1, cols - 1) * (FpsMeter.GRAPH_SAMPLES - 1) - (FpsMeter.GRAPH_SAMPLES - n);
            if (pos < 0) continue;
            int i0 = (int) pos;
            float f = pos - i0;
            float v = m.sample(Math.min(i0, n - 1)) * (1 - f) + m.sample(Math.min(i0 + 1, n - 1)) * f;
            int yy = gy2 - Math.round(gh * Math.min(1f, v / max));
            int xx = gx1 + c;
            g.fill(xx, yy, xx + 1, gy2, area);
            if (prevY < 0) prevY = yy;
            int top = Math.min(prevY, yy), bot = Math.max(prevY, yy) + 1;
            g.fill(xx, top, xx + 1, bot + (bot - top < 2 ? 1 : 0), line);
            prevY = yy;
        }
    }
}
