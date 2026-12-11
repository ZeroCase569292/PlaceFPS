package dev.placefps.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Picks sensible defaults for the built-in profiles from what Minecraft can see locally:
 * GPU name, CPU cores, memory given to Minecraft, screen size and refresh rate, plus measured FPS.
 * Nothing here is ever sent anywhere; the result is only written to the local config.
 */
public final class Optimizer {
    public enum Tier { LOW, MID, HIGH }

    /** Hardware visible to the game. Any field may be unknown (empty string or 0). */
    public static final class Hardware {
        public String gpu = "";
        public int cpuCores;
        public long maxMemoryMb;
        public int screenWidth;
        public int screenHeight;
        public int refreshRate;
    }

    private static final Pattern INTEGRATED = Pattern.compile(
            "(intel\\(r\\) (uhd|hd|iris)|intel (uhd|hd|iris)|iris xe|radeon\\(tm\\) graphics|radeon graphics|"
                    + "vega \\d+ graphics|apple m\\d|apple gpu|mali|adreno|llvmpipe|softpipe|swiftshader|"
                    + "microsoft basic render|virgl|svga3d|parallels)");

    public static boolean isIntegrated(String gpu) {
        String g = gpu == null ? "" : gpu.toLowerCase(Locale.ROOT);
        if (g.contains("arc")) return false;
        return INTEGRATED.matcher(g).find();
    }

    public static Tier classify(Hardware hw, List<String> why) {
        boolean integrated = isIntegrated(hw.gpu);
        boolean softwareGpu = hw.gpu.toLowerCase(Locale.ROOT).matches(".*(llvmpipe|softpipe|swiftshader|basic render).*");
        Tier tier;
        if (softwareGpu || integrated || hw.cpuCores > 0 && hw.cpuCores <= 4 || hw.maxMemoryMb > 0 && hw.maxMemoryMb < 3000) {
            tier = Tier.LOW;
        } else if (hw.cpuCores >= 8 && hw.maxMemoryMb >= 5500) {
            tier = Tier.HIGH;
        } else {
            tier = Tier.MID;
        }
        why.add("GPU: " + (hw.gpu.isEmpty() ? "unknown" : hw.gpu) + (integrated ? " (integrated)" : ""));
        why.add("CPU threads: " + (hw.cpuCores > 0 ? hw.cpuCores : "unknown"));
        why.add("Memory for Minecraft: " + (hw.maxMemoryMb > 0 ? hw.maxMemoryMb + " MB" : "unknown"));
        if (hw.screenWidth > 0) why.add("Screen: " + hw.screenWidth + "x" + hw.screenHeight + " at " + hw.refreshRate + " Hz");
        why.add("Starting tier: " + tier.name().toLowerCase(Locale.ROOT));
        return tier;
    }

    /**
     * Adjusts the tier from real FPS measured during the first stable stretch of play.
     * @param avgFps average FPS while playing
     * @param renderDistance render distance it was measured at
     */
    public static Tier calibrate(Tier tier, float avgFps, int renderDistance, List<String> why) {
        Tier result = tier;
        if (avgFps < 50 && renderDistance >= 8 && tier != Tier.LOW) result = Tier.values()[tier.ordinal() - 1];
        else if (avgFps > 180 && renderDistance >= 12 && tier != Tier.HIGH) result = Tier.values()[tier.ordinal() + 1];
        why.add(String.format(Locale.ROOT, "Measured %.0f FPS at render distance %d -> tier %s",
                avgFps, renderDistance, result.name().toLowerCase(Locale.ROOT)));
        return result;
    }

    private static int pick(Tier t, int low, int mid, int high) {
        return t == Tier.LOW ? low : t == Tier.MID ? mid : high;
    }

    /** Built-in profile ids, in display order. */
    public static final String[] BUILT_INS = {"pvp", "regular", "pretty", "recording", "battery"};

    /**
     * Creates or refreshes the built-in profiles. Fields the optimizer does not care about
     * (keybinds, volumes, FOV ...) are copied from the player's current settings.
     */
    public static List<Profile> defaults(Tier t, Hardware hw, Settings current) {
        int refresh = hw.refreshRate > 0 ? hw.refreshRate : 60;
        List<Profile> list = new ArrayList<>();

        Profile pvp = new Profile("pvp", "PvP", true);
        pvp.targetFps = pick(t, 90, 144, 240);
        pvp.autoTune = true;
        Settings s = pvp.settings;
        s.renderDistance = pick(t, 6, 8, 10);
        s.entityDistance = 1.0;
        s.particles = "DECREASED";
        s.graphics = "FAST";
        s.clouds = "OFF";
        s.maxFps = 260;
        s.vsync = false;
        list.add(pvp);

        Profile regular = new Profile("regular", "Regular", true);
        regular.targetFps = Math.min(refresh, pick(t, 60, 90, 120));
        regular.autoTune = true;
        s = regular.settings;
        s.renderDistance = pick(t, 8, 12, 16);
        s.entityDistance = 1.0;
        s.particles = t == Tier.LOW ? "DECREASED" : "ALL";
        s.graphics = t == Tier.LOW ? "FAST" : "FANCY";
        s.clouds = t == Tier.LOW ? "OFF" : "FAST";
        list.add(regular);

        Profile pretty = new Profile("pretty", "Pretty", true);
        pretty.targetFps = 60;
        pretty.autoTune = true;
        s = pretty.settings;
        s.renderDistance = pick(t, 10, 16, 24);
        s.entityDistance = t == Tier.HIGH ? 2.0 : 1.5;
        s.particles = "ALL";
        s.graphics = t == Tier.LOW ? "FANCY" : "FABULOUS";
        s.clouds = "FANCY";
        s.shadersEnabled = Boolean.TRUE; // only used when Iris is installed
        list.add(pretty);

        Profile rec = new Profile("recording", "Recording", true);
        rec.targetFps = 60;
        rec.autoTune = true;
        s = rec.settings;
        s.renderDistance = pick(t, 8, 12, 16);
        s.entityDistance = 1.0;
        s.particles = "ALL";
        s.graphics = t == Tier.LOW ? "FAST" : "FANCY";
        s.clouds = t == Tier.LOW ? "OFF" : "FANCY";
        s.maxFps = 60;
        s.vsync = false;
        list.add(rec);

        Profile bat = new Profile("battery", "Laptop / Battery", true);
        bat.targetFps = 45;
        bat.autoTune = true;
        s = bat.settings;
        s.renderDistance = pick(t, 6, 8, 8);
        s.entityDistance = 0.75;
        s.particles = "DECREASED";
        s.graphics = "FAST";
        s.clouds = "OFF";
        s.maxFps = 60;
        s.vsync = true;
        s.shadersEnabled = Boolean.FALSE;
        list.add(bat);

        for (Profile p : list) {
            p.settings.fillFrom(current);
            p.sanitize();
        }
        return list;
    }

    /** Copies only the optimizer-owned fields from a freshly computed default into an existing profile. */
    public static void refreshTunedFields(Profile target, Profile fresh) {
        target.targetFps = fresh.targetFps;
        target.settings.renderDistance = fresh.settings.renderDistance;
        target.settings.entityDistance = fresh.settings.entityDistance;
        target.settings.particles = fresh.settings.particles;
        target.settings.graphics = fresh.settings.graphics;
        target.settings.clouds = fresh.settings.clouds;
    }
}
