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
        instance.startPowerWatcher();
        return instance;
    }

    // ---------------------------------------------------------------- laptop battery

    /** Battery state. onAC is true when plugged in (or when there is no battery). */
    public record Power(boolean hasBattery, boolean onAC, int percent) {}

    /** Latest reading from the background watcher (null until known or when it cannot be read). */
    public volatile Power power;
    private boolean lastOnBattery;
    private String beforeBatteryProfile = "";

    private void startPowerWatcher() {
        Thread t = new Thread(() -> {
            boolean first = true, lastRawOnBattery = false;
            while (true) {
                Power p = Reflect.power();
                if (p == null) {
                    log("Battery: cannot read the power state here, so battery switching stays off");
                    return;
                }
                if (first) {
                    log(p.hasBattery() ? "Battery: laptop battery found (" + p.percent() + "%, " + (p.onAC() ? "plugged in" : "on battery") + ")"
                            : "Battery: no battery found (desktop PC), battery switching will never trigger");
                    first = false;
                }
                // "Unplugged" must be seen twice in a row (10 s apart) before it counts, so one odd reading never switches.
                boolean rawOnBattery = p.hasBattery() && !p.onAC();
                power = rawOnBattery && !lastRawOnBattery ? new Power(p.hasBattery(), true, p.percent()) : p;
                lastRawOnBattery = rawOnBattery;
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "PlaceFPS battery watcher");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    public boolean onBatteryNow() {
        Power p = power;
        return config.battery.enabled && p != null && p.hasBattery() && !p.onAC();
    }

    private void checkPower() {
        Power p = power;
        if (p == null) return;
        if (config.battery.desktopFix == null) {
            // Older versions could wrongly think a desktop PC was on battery and leave you on the Battery profile.
            config.battery.desktopFix = true;
            if (p.onAC() && config.activeProfile.equals(config.battery.profile)) {
                Profile back = desiredProfile(new StringBuilder());
                if (back == null || back.id.equals(config.battery.profile)) back = config.profile("regular");
                if (back != null) applyProfile(back, true, p.hasBattery() ? "Plugged in: back to normal" : "No battery on this PC: back to normal");
            }
            save();
        }
        if (!p.hasBattery()) return;
        boolean onBattery = !p.onAC();
        if (onBattery == lastOnBattery) return;
        lastOnBattery = onBattery;
        if (!config.battery.enabled) return;
        if (onBattery) {
            Profile bp = config.profile(config.battery.profile);
            if (bp == null || bp.id.equals(config.activeProfile)) return;
            beforeBatteryProfile = config.activeProfile;
            applyProfile(bp, true, "Unplugged: on battery (" + p.percent() + "%)");
        } else {
            Profile back = desiredProfile(new StringBuilder());
            if (back == null) back = config.profile(beforeBatteryProfile);
            if (back != null && !back.id.equals(config.activeProfile)) applyProfile(back, true, "Plugged in: back to normal");
        }
    }

    // ---------------------------------------------------------------- server-type detect

    /** What the detector currently uses for this server (null = nothing detected yet). */
    public ServerDetector.Guess detected;
    /** The most recent raw guess, shown in the UI. */
    public ServerDetector.Guess lastGuess;
    private ServerDetector.Kind pendingKind = ServerDetector.Kind.UNKNOWN;
    private int pendingCount;
    private long lastDetectSwitch = Long.MIN_VALUE / 2;
    private int ticks;

    private boolean detectApplies() {
        return config.detect.enabled && place.kind == Place.Kind.SERVER && matchingBindingKey(place) == null;
    }

    /** Called every client tick. Cheap: real work every 5 s. */
    public void onTick() {
        ticks++;
        checkPower();
        if (ticks % 60 == 0 && detectApplies() && platform.inWorld()) detectNow(System.nanoTime());
    }

    /** Re-reads the server hints. A new kind must be seen twice in a row and switches at most every 30 s. */
    public void detectNow(long now) {
        ServerDetector.Guess g = ServerDetector.guess(platform.serverSignals());
        lastGuess = g;
        if (g.kind == ServerDetector.Kind.UNKNOWN) {
            pendingCount = 0;
            return;
        }
        if (detected != null && detected.kind == g.kind) {
            detected = g;
            pendingCount = 0;
            return;
        }
        if (g.kind == pendingKind) pendingCount++;
        else {
            pendingKind = g.kind;
            pendingCount = 1;
        }
        // Nothing detected yet and the hints are clear: switch now. Otherwise the new kind must be seen twice.
        boolean clear = detected == null && g.margin >= 8;
        if (!clear && (pendingCount < 2 || now - lastDetectSwitch < 30 * LiveTuning.SEC)) return;
        detected = g;
        lastDetectSwitch = now;
        pendingCount = 0;
        log("Detected server type: " + g);
        if (onBatteryNow() || !config.autoSwitch) return;
        Profile p = config.profile(config.detect.profileFor(g.kind));
        if (p != null && !p.id.equals(config.activeProfile)) applyProfile(p, true, "Detected " + g.kind.label + " server: " + g.reason);
        else if (config.showJoinToast) showToast("Detected " + g.kind.label, g.reason);
    }

    /** The profile that should be active here: battery > your choice for this place > detected type > fallback. */
    public Profile desiredProfile(StringBuilder why) {
        if (onBatteryNow()) {
            Profile b = config.profile(config.battery.profile);
            if (b != null) {
                why.append("On battery");
                return b;
            }
        }
        String key = matchingBindingKey(place);
        if (key != null) {
            String where = place.kind == Place.Kind.SERVER ? "Server " + place.id : place.kind == Place.Kind.WORLD ? "World " + place.id : "";
            why.append("Auto: ").append(where);
            return config.profile(config.bindings.get(key));
        }
        if (detectApplies() && detected != null) {
            Profile d = config.profile(config.detect.profileFor(detected.kind));
            if (d != null) {
                why.append("Detected ").append(detected.kind.label).append(" server: ").append(detected.reason);
                return d;
            }
        }
        if (place.kind != Place.Kind.NONE && !config.fallbackProfile.isEmpty()) {
            why.append("Default profile");
            return config.profile(config.fallbackProfile);
        }
        return null;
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
        long now0 = System.nanoTime();
        // Before/after FPS: only when the FPS right now is a fair "before" (normal play, same place).
        compareName = p.name;
        // (the PlaceFPS screen may be open right now, so use the last normal-play reading from up to a minute ago)
        compareBefore = platform.inWorld() && now0 - lastSteadyAt < 60 * LiveTuning.SEC && lastSteadyPlace.equals(place.baseKey()) ? lastSteadyFps : 0;
        compareSince = now0;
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
        detected = null;
        lastGuess = null;
        pendingCount = 0;
        pendingKind = ServerDetector.Kind.UNKNOWN;
        if (detectApplies()) {
            ServerDetector.Guess g = ServerDetector.guess(platform.serverSignals());
            lastGuess = g;
            if (g.kind != ServerDetector.Kind.UNKNOWN) {
                detected = g;
                pendingKind = g.kind;
                lastDetectSwitch = System.nanoTime();
                log("Detected server type on join: " + g);
            }
        }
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
        compareBefore = 0;
        detected = null;
        lastGuess = null;
        if (config.optimizer.measuredFps > 0) save(); // keep the real-FPS measurement for next time
        place = Place.NONE;
        inWorldSince = -1;
        lastLive = null;
    }

    private void autoSwitch(boolean joined) {
        if (!config.autoSwitch && !onBatteryNow()) return;
        StringBuilder why = new StringBuilder();
        Profile p = desiredProfile(why);
        if (p == null) {
            syncLiveConfig();
            return;
        }
        if (p.id.equals(config.activeProfile) && !joined) return;
        String reason = why.toString();
        if (!joined && reason.startsWith("Auto: ")) reason = "Auto: " + Place.prettyDimension(place.dimension);
        applyProfile(p, true, reason);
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

    // ---------------------------------------------------------------- before/after FPS + own cost

    private String compareName = "";
    private float compareBefore;
    private long compareSince;
    /** Last real before/after result, e.g. "Regular: 26 -> 41 FPS (+58%)". Empty until one was measured. */
    public String lastCompare = "";
    public float lastCompareBefore, lastCompareAfter;
    private double ownNanosAvg;

    /** Average time PlaceFPS itself takes per frame (frame logic + HUD drawing), in milliseconds. */
    public double ownCostMs() { return ownNanosAvg / 1_000_000.0; }

    /** Loader adapters report how long drawing the HUD graph/toast took. */
    public void addOwnNanos(long nanos) { ownNanosAvg += (nanos - ownNanosAvg) * 0.01; }

    private void checkCompare(long now) {
        if (compareBefore <= 0 || now - compareSince < 15 * LiveTuning.SEC || !live.steady(now)) return;
        float after = meter.average(40);
        float before = compareBefore;
        compareBefore = 0;
        if (after <= 0) return;
        int pct = Math.round((after - before) / before * 100);
        lastCompareBefore = before;
        lastCompareAfter = after;
        lastCompare = compareName + ": " + Math.round(before) + " -> " + Math.round(after) + " FPS (" + (pct >= 0 ? "+" : "") + pct + "%)";
        log("Measured after switching to " + lastCompare);
        if (config.showJoinToast) showToast(Math.round(before) + " -> " + Math.round(after) + " FPS", compareName + " (" + (pct >= 0 ? "+" : "") + pct + "%, measured)");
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
        if (now - lastLiveSample < 250_000_000L) {
            addOwnNanos(System.nanoTime() - now);
            return;
        }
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
            lastSteadyFps = config.optimizer.measuredFps;
            lastSteadyAt = now;
            lastSteadyPlace = place.baseKey();
            config.optimizer.measuredRenderDistance = lastLive.renderDistance;
        }
        if (playing) checkCompare(now);
        addOwnNanos(System.nanoTime() - now);
    }

    private long lastMeasure;
    private float lastSteadyFps;
    private long lastSteadyAt = Long.MIN_VALUE / 2;
    private String lastSteadyPlace = "";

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
