package dev.placefps.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Central controller shared by every loader and version. Loader adapters forward game events here.
 */
public final class PlaceFps {
    public static final String MOD_ID = "placefps";
    public static final String NAME = "PlaceFPS";

    private static PlaceFps instance;

    public final Platform platform;
    public Config config;
    public final FpsMeter meter = new FpsMeter();
    public final LiveTuning live = new LiveTuning();

    private Place place = Place.NONE;
    private LiveTuning.Values lastLive;
    private long lastLiveSample;
    private long inWorldSince = -1;
    private boolean calibratedThisSession;
    private Optimizer.Hardware hardware;

    /** Toast shown on the HUD after a profile switch. */
    public String toastTitle = "";
    public String toastText = "";
    public long toastStart = -1;

    private PlaceFps(Platform platform) {
        this.platform = platform;
    }

    public static PlaceFps get() { return instance; }

    public static void log(String msg) {
        if (instance != null) instance.platform.log(msg);
    }

    public static PlaceFps init(Platform platform) {
        instance = new PlaceFps(platform);
        instance.load();
        return instance;
    }

    // ---------------------------------------------------------------- files

    public Path configFile() { return platform.configDir().resolve("placefps.json"); }

    public Path backupFile() { return platform.configDir().resolve("placefps-backup.json"); }

    public Path undoFile() { return platform.configDir().resolve("placefps-undo.json"); }

    private void load() {
        config = Config.load(configFile());
        if (config == null) firstRun();
        ensureBuiltIns();
        syncLiveConfig();
    }

    public void save() { config.save(configFile()); }

    /** First run: back up the player's settings before anything is applied, then build default profiles. */
    private void firstRun() {
        config = new Config();
        Settings current = platform.capture();
        if (!Files.exists(backupFile())) Config.saveSettings(backupFile(), current);
        List<String> why = new ArrayList<>();
        Optimizer.Tier tier = Optimizer.classify(hardware(), why);
        config.optimizer.tier = tier.name();
        config.optimizer.report = why;
        config.profiles.addAll(Optimizer.defaults(tier, hardware(), current));
        save();
    }

    private void ensureBuiltIns() {
        boolean missing = false;
        for (String id : Optimizer.BUILT_INS) missing |= config.profile(id) == null;
        if (!missing) return;
        Optimizer.Tier tier = parseTier(config.optimizer.tier);
        for (Profile fresh : Optimizer.defaults(tier, hardware(), platform.capture())) {
            if (config.profile(fresh.id) == null) config.profiles.add(Math.min(config.profiles.size(), indexOfBuiltIn(fresh.id)), fresh);
        }
    }

    private static int indexOfBuiltIn(String id) {
        for (int i = 0; i < Optimizer.BUILT_INS.length; i++) if (Optimizer.BUILT_INS[i].equals(id)) return i;
        return 0;
    }

    static Optimizer.Tier parseTier(String s) {
        try {
            return Optimizer.Tier.valueOf(s);
        } catch (RuntimeException e) {
            return Optimizer.Tier.MID;
        }
    }

    public Optimizer.Hardware hardware() {
        if (hardware == null) hardware = platform.hardware();
        return hardware;
    }

    // ---------------------------------------------------------------- profiles

    public Profile activeProfile() { return config.profile(config.activeProfile); }

    /** Applies a profile now. Saves an undo snapshot first. */
    public void applyProfile(Profile p, boolean showToast, String reason) {
        if (p == null) return;
        Settings before = platform.capture();
        if (!Files.exists(backupFile())) Config.saveSettings(backupFile(), before);
        Config.saveSettings(undoFile(), before);
        Settings target = p.settings.copy().fillFrom(before).sanitize();
        if (!platform.irisInstalled()) target.shadersEnabled = null;
        platform.apply(target);
        config.activeProfile = p.id;
        save();
        lastLive = null;
        syncLiveConfig();
        live.quiet(System.nanoTime(), 5 * LiveTuning.SEC);
        if (showToast && config.showJoinToast) showToast(p.name, reason);
        log("Applied profile " + p.name + (reason.isEmpty() ? "" : " (" + reason + ")"));
    }

    public boolean canUndo() { return Files.exists(undoFile()); }

    /** Restores the settings from just before the last profile was applied. */
    public boolean undo() {
        Settings s = Config.loadSettings(undoFile());
        if (s == null) return false;
        if (!platform.irisInstalled()) s.shadersEnabled = null;
        platform.apply(s);
        config.activeProfile = "";
        save();
        try {
            Files.deleteIfExists(undoFile());
        } catch (Exception ignored) {
        }
        lastLive = null;
        syncLiveConfig();
        showToast("Undone", "Settings restored");
        return true;
    }

    public boolean hasOriginalBackup() { return Files.exists(backupFile()); }

    /** Restores the settings captured before PlaceFPS changed anything for the first time. */
    public boolean restoreOriginal() {
        Settings s = Config.loadSettings(backupFile());
        if (s == null) return false;
        Config.saveSettings(undoFile(), platform.capture());
        if (!platform.irisInstalled()) s.shadersEnabled = null;
        platform.apply(s);
        config.activeProfile = "";
        save();
        lastLive = null;
        syncLiveConfig();
        showToast("Original settings", "Restored from backup");
        return true;
    }

    /** Creates a new custom profile from the current game settings. */
    public Profile saveCurrentAsProfile(String name) {
        Profile p = new Profile(Profile.newId(), uniqueName(name), false);
        p.settings = platform.capture();
        if (!platform.irisInstalled()) p.settings.shadersEnabled = null;
        Profile active = activeProfile();
        p.targetFps = active != null ? active.targetFps : 60;
        p.autoTune = active != null && active.autoTune;
        p.edited = true;
        config.profiles.add(p.sanitize());
        save();
        return p;
    }

    public Profile duplicate(Profile src) {
        Profile p = src.duplicate(uniqueName(src.name + " copy"));
        p.edited = true;
        config.profiles.add(p.sanitize());
        save();
        return p;
    }

    public boolean delete(Profile p) {
        if (p == null || p.builtIn) return false;
        config.profiles.remove(p);
        config.bindings.values().removeIf(id -> id.equals(p.id));
        if (p.id.equals(config.activeProfile)) config.activeProfile = "";
        if (p.id.equals(config.swapA)) config.swapA = "pvp";
        if (p.id.equals(config.swapB)) config.swapB = "regular";
        if (p.id.equals(config.fallbackProfile)) config.fallbackProfile = "";
        save();
        return true;
    }

    public String uniqueName(String base) {
        String name = base.length() > 28 ? base.substring(0, 28) : base;
        String candidate = name;
        int n = 2;
        while (nameTaken(candidate)) candidate = name + " " + n++;
        return candidate;
    }

    private boolean nameTaken(String name) {
        for (Profile p : config.profiles) if (p.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    public Profile importProfile(String code) {
        Profile p = ShareCodes.importCode(code);
        p.name = uniqueName(p.name);
        p.edited = true;
        config.profiles.add(p);
        save();
        return p;
    }

    /** Called after the player edits a profile in the UI. Re-applies it if it is active. */
    public void profileEdited(Profile p, boolean reapply) {
        p.edited = true;
        p.sanitize();
        save();
        if (reapply && p.id.equals(config.activeProfile)) applyProfile(p, false, "");
        else syncLiveConfig();
    }

    // ---------------------------------------------------------------- places

    public Place place() { return place; }

    /** Which binding key currently decides the profile, or null. */
    public String matchingBindingKey(Place pl) {
        String[] keys = {pl.dimensionKey(), pl.baseKey(), pl.anyDimensionKey()};
        for (String k : keys) if (k != null && !k.isEmpty() && config.bindings.containsKey(k)) return k;
        return null;
    }

    public Profile profileFor(Place pl) {
        String key = matchingBindingKey(pl);
        if (key != null) return config.profile(config.bindings.get(key));
        if (pl.kind != Place.Kind.NONE && !config.fallbackProfile.isEmpty()) return config.profile(config.fallbackProfile);
        return null;
    }

    public void bind(String key, Profile p) {
        if (key == null || key.isEmpty()) return;
        if (p == null) config.bindings.remove(key);
        else config.bindings.put(key, p.id);
        save();
    }

    /** Called when the player has joined a server or opened a singleplayer world. */
    public void onJoin(Place newPlace) {
        place = newPlace;
        meter.reset();
        inWorldSince = System.nanoTime();
        live.quiet(inWorldSince, 10 * LiveTuning.SEC);
        lastLive = null;
        autoSwitch(true);
    }

    /** Called when the dimension changes (including the first time it is known after joining). */
    public void onDimension(String dimension) {
        if (place.kind == Place.Kind.NONE) return;
        if (dimension != null && dimension.equals(place.dimension)) return;
        boolean first = place.dimension == null;
        place = place.withDimension(dimension);
        live.quiet(System.nanoTime(), 8 * LiveTuning.SEC);
        autoSwitch(first);
    }

    public void onLeave() {
        if (config.optimizer.measuredFps > 0) save(); // keep the real-FPS measurement for next time
        place = Place.NONE;
        inWorldSince = -1;
        lastLive = null;
    }

    private void autoSwitch(boolean joined) {
        if (!config.autoSwitch) return;
        Profile p = profileFor(place);
        if (p == null) {
            syncLiveConfig();
            return;
        }
        if (p.id.equals(config.activeProfile) && !joined) return;
        String where = place.kind == Place.Kind.SERVER ? "Server " + place.id : place.kind == Place.Kind.WORLD ? "World " + place.id : "";
        applyProfile(p, true, joined ? "Auto: " + where : "Auto: " + Place.prettyDimension(place.dimension));
    }

    /** Hotkey: toggles between the two swap profiles. */
    public void swapHotkey() {
        Profile a = config.profile(config.swapA);
        Profile b = config.profile(config.swapB);
        if (a == null || b == null) return;
        Profile next = a.id.equals(config.activeProfile) ? b : a;
        applyProfile(next, true, "Hotkey");
    }

    // ---------------------------------------------------------------- frames + tuning

    public void syncLiveConfig() {
        Profile p = activeProfile();
        Settings now = platform.capture();
        LiveTuning.Values base;
        if (p != null) {
            Settings s = p.settings.copy().fillFrom(now);
            base = new LiveTuning.Values(s.renderDistance, s.entityDistance, s.particles);
        } else {
            base = new LiveTuning.Values(now.renderDistance, now.entityDistance, now.particles);
        }
        boolean tune = p != null && p.autoTune && p.targetFps > 0;
        live.configure(base, p != null ? p.targetFps : 0, tune, config.lagSaver.enabled, config.lagSaver.strength);
    }

    public int effectiveTarget() {
        Profile p = activeProfile();
        if (p == null || p.targetFps <= 0) return 0;
        int t = p.targetFps;
        Settings s = p.settings;
        if (s.maxFps != null && s.maxFps < 260) t = Math.min(t, s.maxFps);
        if (Boolean.TRUE.equals(s.vsync) && hardware().refreshRate > 0) t = Math.min(t, hardware().refreshRate);
        return t;
    }

    /** Test-only: extra milliseconds of delay per frame, to simulate real lag in automated in-game tests. */
    private static volatile int testFrameDelayMs;

    /** Only works when the system property placefps.selftest=true is set (never in normal play). */
    public static void setTestFrameDelay(int ms) {
        testFrameDelayMs = Boolean.getBoolean("placefps.selftest") ? Math.max(0, Math.min(500, ms)) : 0;
    }

    /** Called once per rendered frame. Must stay cheap. */
    public void onFrame() {
        if (testFrameDelayMs > 0) {
            try {
                Thread.sleep(testFrameDelayMs);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        long now = System.nanoTime();
        meter.onFrame(now);
        if (now - lastLiveSample < 250_000_000L) return;
        lastLiveSample = now;
        boolean playing = platform.inWorld() && !platform.screenOpen();
        live.sample(now, meter.current(), meter.average(20), meter.average(40), effectiveTarget(), playing);
        LiveTuning.Values v = live.effective();
        if (playing && (lastLive == null || !v.same(lastLive))) {
            if (lastLive != null) { // first sample only records the starting point
                platform.log("Live change: render " + lastLive.renderDistance + "->" + v.renderDistance
                        + ", entity " + lastLive.entityDistance + "->" + v.entityDistance
                        + ", particles " + lastLive.particles + "->" + v.particles + " (" + live.status() + ")");
                platform.applyLive(v);
            }
            lastLive = v.copy();
        }
        maybeCalibrate(now, playing);
        if (playing && lastLive != null && now - lastMeasure >= 5 * LiveTuning.SEC && live.steady(now)) {
            lastMeasure = now;
            config.optimizer.measuredFps = meter.average(40);
            config.optimizer.measuredRenderDistance = lastLive.renderDistance;
        }
    }

    private long lastMeasure;

    /** Real FPS measured while playing normally (kept between sessions). */
    public SmartOptimizer.Measurement measurement() {
        return new SmartOptimizer.Measurement(config.optimizer.measuredFps, config.optimizer.measuredRenderDistance);
    }

    /** Re-picks this profile's performance settings for this PC. Does not apply the profile. */
    public SmartOptimizer.Result optimizeProfile(Profile p, SmartOptimizer.Style style) {
        SmartOptimizer.Result r = SmartOptimizer.optimize(p, style, hardware(), measurement(), platform.irisInstalled());
        p.edited = true; // the player asked for this: the automatic first-run optimizer leaves it alone now
        save();
        platform.log("Optimized " + p.name + " (" + style.label + ", PC score " + r.score + "): " + String.join("; ", r.changes));
        return r;
    }

    /** New profile from the current settings, with its performance part optimized for this PC. */
    public Profile createOptimizedProfile(String name, SmartOptimizer.Style style) {
        Profile p = saveCurrentAsProfile(name);
        optimizeProfile(p, style);
        return p;
    }

    private void maybeCalibrate(long now, boolean playing) {
        if (calibratedThisSession || !config.optimizer.enabled || config.optimizer.firstRunDone) return;
        if (!playing || inWorldSince < 0 || now - inWorldSince < 45 * LiveTuning.SEC) return;
        if (live.saverActive() || meter.sampleCount() < 60) return;
        calibratedThisSession = true;
        Settings s = platform.capture();
        List<String> why = new ArrayList<>(config.optimizer.report);
        Optimizer.Tier tier = Optimizer.calibrate(parseTier(config.optimizer.tier), meter.average(60), s.renderDistance, why);
        config.optimizer.tier = tier.name();
        config.optimizer.report = why;
        config.optimizer.firstRunDone = true;
        refreshDefaults(tier);
        save();
    }

    /** Re-picks optimizer values for built-in profiles the player has not edited. */
    public void refreshDefaults(Optimizer.Tier tier) {
        List<Profile> fresh = Optimizer.defaults(tier, hardware(), platform.capture());
        for (Profile f : fresh) {
            Profile existing = config.profile(f.id);
            if (existing != null && !existing.edited) Optimizer.refreshTunedFields(existing, f);
        }
        syncLiveConfig();
    }

    /** Runs the optimizer again from scratch (button in the UI). */
    public void rerunOptimizer() {
        List<String> why = new ArrayList<>();
        Optimizer.Tier tier = Optimizer.classify(hardware(), why);
        config.optimizer.tier = tier.name();
        config.optimizer.report = why;
        config.optimizer.firstRunDone = false;
        calibratedThisSession = false;
        refreshDefaults(tier);
        save();
    }

    public void showToast(String title, String text) {
        toastTitle = title;
        toastText = text == null ? "" : text;
        toastStart = System.nanoTime();
    }
}
