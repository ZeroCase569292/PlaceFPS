package dev.placefps.core.ui;

/** Colours for the dark and light themes, derived from one accent colour. */
public final class Theme {
    public final boolean light;
    public final int accent;
    public final int accentSoft;
    public final int backdrop;
    public final int backdropBottom;
    public final int panel;
    public final int panelBorder;
    public final int card;
    public final int cardHover;
    public final int cardBorder;
    public final int text;
    public final int textDim;
    public final int textFaint;
    public final int field;
    public final int fieldHover;
    public final int danger;
    public final int warn;
    public final int good;
    public final int onAccent;

    public static final int[] ACCENTS = {0xFF4F8CFF, 0xFF8B6CFF, 0xFF20C3A6, 0xFFFF7A45, 0xFFFF4F79, 0xFFE8B92F};

    public Theme(boolean light, int accent) {
        this.light = light;
        this.accent = 0xFF000000 | accent;
        this.accentSoft = withAlpha(accent, light ? 0x30 : 0x38);
        this.onAccent = 0xFFFFFFFF;
        if (light) {
            backdrop = 0xB0E9ECF2;
            backdropBottom = 0xD0DCE1EA;
            panel = 0xE6F7F8FB;
            panelBorder = 0x24000000;
            card = 0xFFFFFFFF;
            cardHover = 0xFFF1F4FA;
            cardBorder = 0x1A000000;
            text = 0xFF161A22;
            textDim = 0xFF4C5566;
            textFaint = 0xFF8A93A3;
            field = 0x12000000;
            fieldHover = 0x1E000000;
            danger = 0xFFD93A4A;
            warn = 0xFFC9861A;
            good = 0xFF1E9E6A;
        } else {
            backdrop = 0x9A06080C;
            backdropBottom = 0xC8030407;
            panel = 0xD9111419;
            panelBorder = 0x26FFFFFF;
            card = 0xE61A1E26;
            cardHover = 0xF0222833;
            cardBorder = 0x1CFFFFFF;
            text = 0xFFF2F4F8;
            textDim = 0xFFA7AFBD;
            textFaint = 0xFF6B7384;
            field = 0x14FFFFFF;
            fieldHover = 0x22FFFFFF;
            danger = 0xFFFF5A6A;
            warn = 0xFFFFB547;
            good = 0xFF3DDC97;
        }
    }

    public static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    public static int mul(int argb, float alphaMul) {
        int a = (argb >>> 24) & 0xFF;
        return withAlpha(argb, Math.round(a * Math.max(0, Math.min(1, alphaMul))));
    }

    /** Linear blend between two ARGB colours. */
    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }
}
