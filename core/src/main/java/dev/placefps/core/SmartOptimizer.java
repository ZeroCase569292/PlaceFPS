package dev.placefps.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Per-profile optimizer. Looks at what Minecraft can see of this PC (graphics card name, CPU threads,
 * memory given to Minecraft, screen refresh rate) plus the FPS you really got while playing, and picks
 * performance settings for one profile in the chosen style. Only performance settings are touched;
 * keybinds, sound, FOV, brightness and packs stay as they are. Everything runs locally.
 *
 * <p>The numbers are rules of thumb, not a benchmark database: the in-game auto-tuner then fine-tunes
 * render distance from real FPS while you play.
 */
public final class SmartOptimizer {
    private SmartOptimizer() {}

    public enum Style {
        COMPETITIVE("Competitive", "Highest FPS, low input lag"),
        BALANCED("Balanced", "Smooth and still good looking"),
        QUALITY("Quality", "Best looks your PC can hold at 60 FPS"),
        RECORDING("Recording", "Steady 60 FPS for videos and streams"),
        BATTERY("Battery saver", "Cool, quiet and long battery life");

        public final String label;
        public final String hint;

        Style(String label, String hint) {
            this.label = label;
            this.hint = hint;
        }

        public static Style parse(String s, Style fallback) {
            if (s != null) for (Style v : values()) if (v.name().equalsIgnoreCase(s)) return v;
            return fallback;
        }

        /** Sensible starting style for a profile (by its built-in id). */
        public static Style guess(Profile p) {
            if (p.style != null) return parse(p.style, BALANCED);
            return switch (p.id == null ? "" : p.id) {
                case "pvp" -> COMPETITIVE;
                case "pretty" -> QUALITY;
                case "recording" -> RECORDING;
                case "battery" -> BATTERY;
                default -> BALANCED;
            };
        }
    }

    /** Real FPS measured during normal play (no menus, no loading, no lag spike). fps 0 = none yet. */
    public static final class Measurement {
        public float fps;
        public int renderDistance;

        public Measurement() {}

        public Measurement(float fps, int renderDistance) {
            this.fps = fps;
            this.renderDistance = renderDistance;
        }

        public boolean valid() { return fps > 1 && renderDistance >= 2; }
    }

    public static final class Result {
        public final Style style;
        public final int score;
        /** Lines like "Render distance: 12 -> 10". Empty when nothing needed changing. */
        public final List<String> changes = new ArrayList<>();
        /** Why these values were picked. */
        public final List<String> why = new ArrayList<>();

        Result(Style style, int score) {
            this.style = style;
            this.score = score;
        }
    }

    // --------------------------------------------------------------------------------- PC score

    private static final Pattern SOFTWARE = Pattern.compile("llvmpipe|softpipe|swiftshader|basic render|virgl|svga3d");
    private static final Pattern HIGH = Pattern.compile(
            "rtx ?(20[78]0|30[6-9]0|40[6-9]0|50[6-9]0)|rx ?(6[7-9][05]0|7[6-9]00|9[0-9]{3})|radeon pro w7|arc ?a7[57]0|arc ?b5[78]0|apple m\\d (pro|max|ultra)");
    private static final Pattern MID = Pattern.compile(
            "rtx ?(20[56]0|30[45]0|40[5]0|a\\d+)|gtx ?(16[56]0|10[78]0|980)|rx ?(5[5-7]00|66[05]0|6[45]00|7600|590|580)|arc ?a[35]\\d0|apple m\\d|quadro");
    private static final Pattern LOW_DEDICATED = Pattern.compile(
            "gt ?\\d{3,4}|gtx ?(9[0-7]0|10[0-6]0|7\\d0|6\\d0)|mx ?\\d{3}|rx ?(5[0-5]0|4\\d0)|r[579] ");

    /** 0..100. Higher = faster PC. Unknown parts count as average. */
    public static int score(Optimizer.Hardware hw, List<String> why) {
        String gpu = hw.gpu == null ? "" : hw.gpu.toLowerCase(Locale.ROOT);
        int g;
        String gpuClass;
        if (gpu.isEmpty()) { g = 30; gpuClass = "unknown graphics"; }
        else if (SOFTWARE.matcher(gpu).find()) { g = 0; gpuClass = "software rendering (no real graphics card)"; }
        else if (HIGH.matcher(gpu).find()) { g = 55; gpuClass = "high-end graphics"; }
        else if (MID.matcher(gpu).find()) { g = 40; gpuClass = "mid-range graphics"; }
        else if (Optimizer.isIntegrated(gpu)) { g = 14; gpuClass = "integrated graphics"; }
        else if (LOW_DEDICATED.matcher(gpu).find()) { g = 24; gpuClass = "entry-level graphics"; }
        else { g = 34; gpuClass = "dedicated graphics"; }

        int threads = hw.cpuCores;
        int c = threads <= 0 ? 12 : Math.round(Math.min(threads, 16) / 16f * 25f);
        long mem = hw.maxMemoryMb;
        int m = mem <= 0 ? 10 : mem < 2000 ? 0 : mem < 3000 ? 5 : mem < 4000 ? 10 : mem < 6000 ? 15 : 20;
        int score = Math.max(0, Math.min(100, g + c + m));
        why.add("Graphics: " + (hw.gpu == null || hw.gpu.isEmpty() ? "unknown" : hw.gpu) + " (" + gpuClass + ")");
        why.add("CPU threads: " + (threads > 0 ? threads : "unknown") + ", memory for Minecraft: "
                + (mem > 0 ? String.format(Locale.ROOT, "%.1f GB", mem / 1024f) : "unknown"));
        if (hw.refreshRate > 0) why.add("Screen: " + hw.screenWidth + "x" + hw.screenHeight + " at " + hw.refreshRate + " Hz");
        why.add("PC score: " + score + "/100");
        return score;
    }

    // --------------------------------------------------------------------------------- optimizing

    /**
     * Rewrites the performance settings of {@code p} for this PC in the given style.
     * @param m real FPS measured while playing, or null / invalid if none yet
     * @param irisInstalled shaders are only set when Iris is installed
     */
    public static Result optimize(Profile p, Style style, Optimizer.Hardware hw, Measurement m, boolean irisInstalled) {
        List<String> why = new ArrayList<>();
        int score = score(hw, why);
        Result r = new Result(style, score);
        r.why.addAll(why);
        boolean software = hw.gpu != null && SOFTWARE.matcher(hw.gpu.toLowerCase(Locale.ROOT)).find();
        int refresh = hw.refreshRate >= 30 ? hw.refreshRate : 60;

        // ---- target FPS
        int target = switch (style) {
            case COMPETITIVE -> score >= 60 ? 240 : score >= 40 ? 144 : 90;
            case BALANCED -> Math.max(60, Math.min(refresh, score >= 60 ? 144 : score >= 40 ? 120 : 60));
            case QUALITY, RECORDING -> 60;
            case BATTERY -> 40;
        };

        // ---- render distance: from the PC score, then corrected by real measured FPS
        double styleMul = switch (style) {
            case COMPETITIVE -> 0.7;
            case BALANCED, RECORDING -> 1.0;
            case QUALITY -> 1.4;
            case BATTERY -> 0.55;
        };
        double fromSpecs = (4 + score * 0.2) * styleMul;
        double rd = fromSpecs;
        if (m != null && m.valid()) {
            // Rendered chunks grow with the square of render distance, so FPS roughly falls with it too.
            double fromFps = m.renderDistance * Math.sqrt(m.fps / target);
            rd = 0.35 * fromSpecs + 0.65 * fromFps;
            r.why.add(String.format(Locale.ROOT, "You really got %.0f FPS at %d chunks, so about %d chunks should hold %d FPS",
                    m.fps, m.renderDistance, Math.round(fromFps), target));
        } else {
            r.why.add("No real FPS measured yet (play for a minute), so this is from specs only");
        }
        int maxByMemory = hw.maxMemoryMb <= 0 ? 32 : hw.maxMemoryMb < 2500 ? 8 : hw.maxMemoryMb < 4000 ? 12 : hw.maxMemoryMb < 6000 ? 20 : 32;
        int minRd = style == Style.QUALITY ? 6 : style == Style.COMPETITIVE || style == Style.BATTERY ? 3 : 4;
        int renderDistance = (int) Math.round(Math.max(minRd, Math.min(maxByMemory, rd)));
        renderDistance = Math.max(2, Math.min(32, renderDistance));
        if (renderDistance == maxByMemory && rd > maxByMemory) r.why.add("Render distance capped at " + maxByMemory + " by the memory Minecraft has");

        // ---- looks
        String graphics = switch (style) {
            case COMPETITIVE, BATTERY -> "FAST";
            case BALANCED, RECORDING -> score >= 30 ? "FANCY" : "FAST";
            case QUALITY -> software ? "FAST" : score >= 45 ? "FABULOUS" : "FANCY";
        };
        String clouds = switch (style) {
            case COMPETITIVE, BATTERY -> "OFF";
            case BALANCED -> score >= 30 ? "FAST" : "OFF";
            case RECORDING -> score >= 30 ? "FANCY" : "FAST";
            case QUALITY -> score >= 25 ? "FANCY" : "FAST";
        };
        String particles = switch (style) {
            case COMPETITIVE -> "DECREASED";
            case BATTERY -> "DECREASED";
            case BALANCED -> score >= 25 ? "ALL" : "DECREASED";
            case QUALITY, RECORDING -> "ALL";
        };
        double entity = switch (style) {
            case COMPETITIVE, BALANCED, RECORDING -> 1.0;
            case QUALITY -> score >= 50 ? 2.0 : 1.5;
            case BATTERY -> 0.75;
        };

        Settings s = p.settings;
        int oldTarget = p.targetFps;
        change(r, "Target FPS", oldTarget == 0 ? "off" : String.valueOf(oldTarget), String.valueOf(target));
        p.targetFps = target;
        if (!p.autoTune) r.changes.add("Auto-tune: off -> on");
        p.autoTune = true;
        change(r, "Render distance", s.renderDistance, renderDistance);
        s.renderDistance = renderDistance;
        change(r, "Entity distance", pct(s.entityDistance), pct(entity));
        s.entityDistance = entity;
        change(r, "Graphics", nice(s.graphics), nice(graphics));
        s.graphics = graphics;
        change(r, "Clouds", nice(s.clouds), nice(clouds));
        s.clouds = clouds;
        change(r, "Particles", nice(s.particles), nice(particles));
        s.particles = particles;

        switch (style) {
            case COMPETITIVE -> { setFps(r, s, 260, false); }
            case RECORDING -> { setFps(r, s, 60, false); }
            case BATTERY -> { setFps(r, s, 60, true); }
            default -> {
                // Balanced / Quality: unlimited unless VSync is on; VSync is the player's choice.
                if (s.maxFps != null && s.maxFps < target) {
                    change(r, "Max FPS", s.maxFps, 260);
                    s.maxFps = 260;
                }
            }
        }
        if (irisInstalled) {
            Boolean shaders = switch (style) {
                case QUALITY -> score >= 45 ? Boolean.TRUE : s.shadersEnabled;
                case COMPETITIVE, BATTERY -> Boolean.FALSE;
                default -> s.shadersEnabled;
            };
            if (!Objects.equals(shaders, s.shadersEnabled)) change(r, "Shaders", onOff(s.shadersEnabled), onOff(shaders));
            s.shadersEnabled = shaders;
        }
        p.style = style.name();
        p.sanitize();
        r.why.add(style.label + ": " + style.hint.toLowerCase(Locale.ROOT));
        return r;
    }

    private static void setFps(Result r, Settings s, int maxFps, boolean vsync) {
        change(r, "Max FPS", s.maxFps == null ? null : s.maxFps >= 260 ? "Unlimited" : String.valueOf(s.maxFps), maxFps >= 260 ? "Unlimited" : String.valueOf(maxFps));
        s.maxFps = maxFps;
        change(r, "VSync", onOff(s.vsync), onOff(vsync));
        s.vsync = vsync;
    }

    private static void change(Result r, String what, Object before, Object after) {
        if (!Objects.equals(String.valueOf(before), String.valueOf(after))) {
            r.changes.add(what + ": " + (before == null ? "-" : before) + " -> " + after);
        }
    }

    private static String pct(Double v) { return v == null ? null : Math.round(v * 100) + "%"; }

    private static String onOff(Boolean b) { return b == null ? "unchanged" : b ? "on" : "off"; }

    private static String nice(String v) {
        if (v == null) return null;
        return v.charAt(0) + v.substring(1).toLowerCase(Locale.ROOT);
    }
}
