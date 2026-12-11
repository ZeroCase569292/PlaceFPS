package dev.placefps.core.ui;

import dev.placefps.core.PlaceFps;

/** HUD overlay: optional mini FPS graph and the profile-switch toast. Kept deliberately small. */
public final class Hud {
    private Hud() {}

    private static String statsLine = "";
    private static long statsAt;

    public static void render(PlaceFps mod, Gfx g, int w, int h, boolean hudHidden) {
        Theme t = new Theme(mod.config.lightTheme, mod.config.accent);
        if (mod.config.hudGraph && !hudHidden) graph(mod, g, t, w, h);
        toast(mod, g, t, w);
    }

    private static void graph(PlaceFps mod, Gfx g, Theme t, int w, int h) {
        int gw = 132, gh = 44;
        String corner = mod.config.hudCorner;
        int x = corner.endsWith("RIGHT") ? w - gw - 4 : 4;
        int y = corner.startsWith("BOTTOM") ? h - gh - 4 : 4;
        long now = System.nanoTime();
        if (now - statsAt > 250_000_000L) { // rebuild the text 4x per second, not every frame
            statsAt = now;
            statsLine = Math.round(mod.meter.current()) + " fps  avg " + Math.round(mod.meter.average(40))
                    + "  low " + Math.round(mod.meter.low());
        }
        Draw.round(g, x, y, x + gw, y + gh, 5, t.light ? 0xC8FFFFFF : 0xB80C0E12);
        g.text(g.trim(statsLine, gw - 8), x + 4, y + 4, t.text, false);
        Draw.fpsGraph(g, t, mod.meter, x + 1, y + 13, x + gw - 1, y + gh - 1, mod.effectiveTarget(), false);
    }

    private static void toast(PlaceFps mod, Gfx g, Theme t, int w) {
        if (mod.toastStart < 0) return;
        float age = (System.nanoTime() - mod.toastStart) / 1e9f;
        float life = 2.6f;
        if (age > life) {
            mod.toastStart = -1;
            return;
        }
        float in = Math.min(1, age / 0.22f), out = Math.min(1, (life - age) / 0.3f);
        float k = Math.min(in, out);
        float ease = 1 - (1 - k) * (1 - k);
        String title = mod.toastTitle, text = mod.toastText;
        int tw = Math.max(g.textWidth(title) + 22, g.textWidth(text)) + 16;
        tw = Math.min(tw, w - 8);
        int th = text.isEmpty() ? 20 : 30;
        int x = w - tw - 6 + Math.round((1 - ease) * (tw + 10));
        int y = 6;
        Draw.shadow(g, x, y, x + tw, y + th, 7, ease);
        Draw.roundBordered(g, x, y, x + tw, y + th, 7, Theme.mul(t.light ? 0xF2FFFFFF : 0xF0141820, ease), Theme.mul(t.panelBorder, ease));
        Draw.round(g, x + 6, y + 6, x + 16, y + 16, 3, Theme.mul(t.accent, ease));
        Icons.CHECK.draw(g, x + 7, y + 7, 1, Theme.mul(t.onAccent, ease));
        g.text(g.trim(title, tw - 30), x + 21, y + 7, Theme.mul(t.text, ease), false);
        if (!text.isEmpty()) g.text(g.trim(text, tw - 16), x + 8, y + 19, Theme.mul(t.textDim, ease), false);
    }
}
