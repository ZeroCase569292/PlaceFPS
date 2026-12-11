package dev.placefps.core;

import java.nio.file.Path;
import java.util.List;

/**
 * Everything that depends on the loader or Minecraft version. Each jar ships one implementation.
 * All methods are called on the client (render) thread.
 */
public interface Platform {
    /** One key mapping as the player sees it in Controls. */
    final class KeyInfo {
        public final String name;       // translation key, e.g. key.jump (stable id used in profiles)
        public final String label;      // translated name shown to the player
        public final String category;   // translated category
        public final String boundKey;   // current key name, e.g. key.keyboard.space (+ ":MODIFIER" on Forge/NeoForge)
        public final String defaultKey;

        public KeyInfo(String name, String label, String category, String boundKey, String defaultKey) {
            this.name = name;
            this.label = label;
            this.category = category;
            this.boundKey = boundKey;
            this.defaultKey = defaultKey;
        }
    }

    final class PackInfo {
        public final String id;
        public final String title;
        public final boolean required;

        public PackInfo(String id, String title, boolean required) {
            this.id = id;
            this.title = title;
            this.required = required;
        }
    }

    Path configDir();

    String loaderName();

    String minecraftVersion();

    /** Reads every setting PlaceFPS manages from the live game. */
    Settings capture();

    /**
     * Applies non-null fields. Resource packs are only reloaded when the selected list actually differs.
     * Saves options.txt afterwards.
     */
    void apply(Settings settings);

    /** Applies only render distance, entity distance and particles, without saving options.txt. */
    void applyLive(LiveTuning.Values values);

    List<KeyInfo> keyMappings();

    /** Human readable name for a key id like key.keyboard.r. */
    String keyDisplayName(String keyId);

    List<PackInfo> resourcePacks();

    boolean irisInstalled();

    Optimizer.Hardware hardware();

    /** Shows a small "Profile: X" notification. */
    void toast(String title, String message);

    boolean inWorld();

    /** What the client can see about the current server (address, MOTD, sidebar scoreboard, game mode). */
    ServerDetector.Signals serverSignals();

    boolean screenOpen();

    void log(String message);
}
