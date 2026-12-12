package dev.placefps.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The whole PlaceFPS config. Stored as config/placefps.json in the same format on every loader and version.
 */
public final class Config {
    public static final int FORMAT = 1;
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public int format = FORMAT;
    public List<Profile> profiles = new ArrayList<>();
    /** Binding key (see {@link Place}) -> profile id. */
    public Map<String, String> bindings = new LinkedHashMap<>();
    /** Profile used when no binding matches. Empty = don't switch anything. */
    public String fallbackProfile = "";
    /** Profile last applied, so the hotkey and UI know what is active. */
    public String activeProfile = "";
    /** The two profiles the swap hotkey toggles between. */
    public String swapA = "pvp";
    public String swapB = "regular";

    public boolean autoSwitch = true;
    public boolean showJoinToast = true;
    public boolean hudGraph = false;
    public String hudCorner = "TOP_LEFT";
    public boolean lightTheme = false;
    public int accent = 0xFF4F8CFF;

    public LagSaverSettings lagSaver = new LagSaverSettings();
    public OptimizerState optimizer = new OptimizerState();
    public DetectSettings detect = new DetectSettings();
    public BatterySettings battery = new BatterySettings();

    /** Server-type auto-detect: which profile each kind of server gets (only where you did not pick one). */
    public static final class DetectSettings {
        public boolean enabled = true;
        public String pvp = "pvp";
        public String survival = "regular";
        public String creative = "pretty";

        public String profileFor(ServerDetector.Kind k) {
            return switch (k) {
                case PVP -> pvp;
                case SURVIVAL -> survival;
                case CREATIVE -> creative;
                default -> "";
            };
        }
    }

    /** Laptop: switch profile when the charger is unplugged, and back when plugged in. */
    public static final class BatterySettings {
        public boolean enabled = true;
        public String profile = "battery";
        /** Null in configs from before the desktop-PC battery fix: lets that fix run once. */
        public Boolean desktopFix;
    }

    public static final class LagSaverSettings {
        public boolean enabled = true;
        /** 0 = gentle, 1 = normal, 2 = strong. */
        public int strength = 1;
    }

    public static final class OptimizerState {
        public boolean enabled = true;
        public boolean firstRunDone = false;
        /** Human readable lines describing what the optimizer measured and picked. Shown in the UI. */
        public List<String> report = new ArrayList<>();
        public String tier = "";
        /** Last real FPS measured during normal play, and the render distance it was measured at. */
        public float measuredFps;
        public int measuredRenderDistance;
    }

    public Profile profile(String id) {
        if (id == null) return null;
        for (Profile p : profiles) if (p.id.equals(id)) return p;
        return null;
    }

    public Config sanitize() {
        if (profiles == null) profiles = new ArrayList<>();
        profiles.removeIf(p -> p == null);
        profiles.forEach(Profile::sanitize);
        if (bindings == null) bindings = new LinkedHashMap<>();
        bindings.values().removeIf(id -> profile(id) == null);
        if (lagSaver == null) lagSaver = new LagSaverSettings();
        lagSaver.strength = Math.max(0, Math.min(2, lagSaver.strength));
        if (optimizer == null) optimizer = new OptimizerState();
        if (optimizer.report == null) optimizer.report = new ArrayList<>();
        if (detect == null) detect = new DetectSettings();
        if (detect.pvp == null) detect.pvp = "";
        if (detect.survival == null) detect.survival = "";
        if (detect.creative == null) detect.creative = "";
        if (battery == null) battery = new BatterySettings();
        if (battery.profile == null) battery.profile = "";
        if (hudCorner == null) hudCorner = "TOP_LEFT";
        if (fallbackProfile == null) fallbackProfile = "";
        if (activeProfile == null) activeProfile = "";
        accent = 0xFF000000 | (accent & 0xFFFFFF);
        return this;
    }

    public static Config load(Path file) {
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                Config c = GSON.fromJson(r, Config.class);
                if (c != null) return c.sanitize();
            } catch (IOException | JsonParseException e) {
                // Keep the broken file so the user can recover it, then start fresh.
                try {
                    Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                }
            }
        }
        return null;
    }

    public void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            PlaceFps.log("Could not save config: " + e);
        }
    }

    public static Settings loadSettings(Path file) {
        if (!Files.exists(file)) return null;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Settings s = GSON.fromJson(r, Settings.class);
            return s == null ? null : s.sanitize();
        } catch (IOException | JsonParseException e) {
            return null;
        }
    }

    public static void saveSettings(Path file, Settings s) {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(s, w);
            }
        } catch (IOException e) {
            PlaceFps.log("Could not save " + file.getFileName() + ": " + e);
        }
    }
}
