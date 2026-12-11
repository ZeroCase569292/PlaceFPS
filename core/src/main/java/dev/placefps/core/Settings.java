package dev.placefps.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A full snapshot of the game settings a profile controls.
 * Every field is nullable: null means "leave this setting alone".
 * This class has no Minecraft dependency so it is shared by every loader and version.
 */
public final class Settings {
    public Integer renderDistance;      // chunks, 2..32
    public Double entityDistance;       // entity distance scaling, 0.5..5.0
    public String particles;            // ALL, DECREASED, MINIMAL
    public String graphics;             // FAST, FANCY, FABULOUS (version adapters map this)
    public String clouds;               // OFF, FAST, FANCY
    public Double brightness;           // gamma 0..1
    public Integer fov;                 // 30..110
    public Double sensitivity;          // 0..1
    public Integer guiScale;            // 0 = auto
    public Integer maxFps;              // 10..260 (260 = unlimited)
    public Boolean vsync;
    public Double chatScale;            // 0..1
    public Map<String, Double> volumes = new LinkedHashMap<>();   // sound source name -> 0..1
    public Map<String, String> keybinds = new LinkedHashMap<>();  // mapping name -> key name (+ optional ":MODIFIER")
    public List<String> resourcePacks;  // ordered pack ids, null = leave alone
    public Boolean shadersEnabled;      // only used when Iris is installed

    public Settings copy() {
        Settings s = new Settings();
        s.renderDistance = renderDistance;
        s.entityDistance = entityDistance;
        s.particles = particles;
        s.graphics = graphics;
        s.clouds = clouds;
        s.brightness = brightness;
        s.fov = fov;
        s.sensitivity = sensitivity;
        s.guiScale = guiScale;
        s.maxFps = maxFps;
        s.vsync = vsync;
        s.chatScale = chatScale;
        s.volumes = new LinkedHashMap<>(volumes == null ? Map.of() : volumes);
        s.keybinds = new LinkedHashMap<>(keybinds == null ? Map.of() : keybinds);
        s.resourcePacks = resourcePacks == null ? null : new ArrayList<>(resourcePacks);
        s.shadersEnabled = shadersEnabled;
        return s;
    }

    /** Fills every null field of this object from {@code base}. Used to complete partial profiles. */
    public Settings fillFrom(Settings base) {
        if (base == null) return this;
        if (renderDistance == null) renderDistance = base.renderDistance;
        if (entityDistance == null) entityDistance = base.entityDistance;
        if (particles == null) particles = base.particles;
        if (graphics == null) graphics = base.graphics;
        if (clouds == null) clouds = base.clouds;
        if (brightness == null) brightness = base.brightness;
        if (fov == null) fov = base.fov;
        if (sensitivity == null) sensitivity = base.sensitivity;
        if (guiScale == null) guiScale = base.guiScale;
        if (maxFps == null) maxFps = base.maxFps;
        if (vsync == null) vsync = base.vsync;
        if (chatScale == null) chatScale = base.chatScale;
        if (volumes == null) volumes = new LinkedHashMap<>();
        if (base.volumes != null) base.volumes.forEach(volumes::putIfAbsent);
        if (keybinds == null) keybinds = new LinkedHashMap<>();
        if (base.keybinds != null) base.keybinds.forEach(keybinds::putIfAbsent);
        if (resourcePacks == null && base.resourcePacks != null) resourcePacks = new ArrayList<>(base.resourcePacks);
        if (shadersEnabled == null) shadersEnabled = base.shadersEnabled;
        return this;
    }

    /** Clamps values into safe ranges so a hand-edited or imported config can never break the game. */
    public Settings sanitize() {
        if (renderDistance != null) renderDistance = clamp(renderDistance, 2, 32);
        if (entityDistance != null) entityDistance = clamp(entityDistance, 0.5, 5.0);
        if (particles != null && !oneOf(particles, "ALL", "DECREASED", "MINIMAL")) particles = null;
        if (graphics != null && !oneOf(graphics, "FAST", "FANCY", "FABULOUS")) graphics = null;
        if (clouds != null && !oneOf(clouds, "OFF", "FAST", "FANCY")) clouds = null;
        if (brightness != null) brightness = clamp(brightness, 0.0, 1.0);
        if (fov != null) fov = clamp(fov, 30, 110);
        if (sensitivity != null) sensitivity = clamp(sensitivity, 0.0, 1.0);
        if (guiScale != null) guiScale = clamp(guiScale, 0, 8);
        if (maxFps != null) maxFps = clamp(maxFps, 10, 260);
        if (chatScale != null) chatScale = clamp(chatScale, 0.0, 1.0);
        if (volumes != null) volumes.replaceAll((k, v) -> v == null ? 1.0 : clamp(v, 0.0, 1.0));
        return this;
    }

    private static boolean oneOf(String v, String... options) {
        for (String o : options) if (o.equals(v)) return true;
        return false;
    }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Settings s)) return false;
        return Objects.equals(renderDistance, s.renderDistance) && Objects.equals(entityDistance, s.entityDistance)
                && Objects.equals(particles, s.particles) && Objects.equals(graphics, s.graphics)
                && Objects.equals(clouds, s.clouds) && Objects.equals(brightness, s.brightness)
                && Objects.equals(fov, s.fov) && Objects.equals(sensitivity, s.sensitivity)
                && Objects.equals(guiScale, s.guiScale) && Objects.equals(maxFps, s.maxFps)
                && Objects.equals(vsync, s.vsync) && Objects.equals(chatScale, s.chatScale)
                && Objects.equals(volumes, s.volumes) && Objects.equals(keybinds, s.keybinds)
                && Objects.equals(resourcePacks, s.resourcePacks) && Objects.equals(shadersEnabled, s.shadersEnabled);
    }

    @Override
    public int hashCode() { return Objects.hash(renderDistance, entityDistance, particles, maxFps, keybinds); }
}
