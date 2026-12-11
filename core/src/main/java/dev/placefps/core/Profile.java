package dev.placefps.core;

import java.util.UUID;

/** A named settings profile. Built-in profiles can be edited but not deleted. */
public final class Profile {
    public String id;
    public String name;
    public boolean builtIn;
    /** Target FPS for gentle auto-tuning. 0 = auto-tuning off. */
    public int targetFps;
    public boolean autoTune;
    /** True once the player changed this profile; the optimizer then leaves it alone. */
    public boolean edited;
    /** Last smart-optimizer style used for this profile (SmartOptimizer.Style name), or null. */
    public String style;
    public Settings settings = new Settings();

    public Profile() {}

    public Profile(String id, String name, boolean builtIn) {
        this.id = id;
        this.name = name;
        this.builtIn = builtIn;
    }

    public static String newId() {
        return "custom-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public Profile duplicate(String newName) {
        Profile p = new Profile(newId(), newName, false);
        p.targetFps = targetFps;
        p.autoTune = autoTune;
        p.style = style;
        p.settings = settings.copy();
        return p;
    }

    public Profile sanitize() {
        if (id == null || id.isBlank()) id = newId();
        if (name == null || name.isBlank()) name = "Profile";
        if (name.length() > 32) name = name.substring(0, 32);
        if (targetFps < 0) targetFps = 0;
        if (targetFps > 1000) targetFps = 1000;
        if (settings == null) settings = new Settings();
        settings.sanitize();
        return this;
    }
}
