package dev.placefps.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** In-memory stand-in for the game, used to test the controller without Minecraft. */
class FakePlatform implements Platform {
    final Path dir;
    Settings game = new Settings();
    int applyCount;
    int packReloads;
    LiveTuning.Values live;
    boolean inWorld = true;
    boolean iris;
    final List<String> logs = new ArrayList<>();

    FakePlatform(Path dir) {
        this.dir = dir;
        game.renderDistance = 12;
        game.entityDistance = 1.0;
        game.particles = "ALL";
        game.graphics = "FANCY";
        game.clouds = "FANCY";
        game.brightness = 0.5;
        game.fov = 70;
        game.sensitivity = 0.5;
        game.guiScale = 0;
        game.maxFps = 120;
        game.vsync = true;
        game.chatScale = 1.0;
        game.volumes = new LinkedHashMap<>();
        game.volumes.put("master", 1.0);
        game.volumes.put("music", 0.5);
        game.keybinds = new LinkedHashMap<>();
        game.keybinds.put("key.jump", "key.keyboard.space");
        game.keybinds.put("key.drop", "key.keyboard.q");
        game.keybinds.put("key.inventory", "key.keyboard.e");
        game.resourcePacks = new ArrayList<>(List.of("vanilla"));
    }

    @Override public Path configDir() { return dir; }
    @Override public String loaderName() { return "test"; }
    @Override public String minecraftVersion() { return "test"; }
    @Override public Settings capture() { return game.copy(); }

    @Override
    public void apply(Settings s) {
        applyCount++;
        Settings n = s.copy();
        if (n.resourcePacks != null && !n.resourcePacks.equals(game.resourcePacks)) packReloads++;
        n.fillFrom(game);
        if (!iris) n.shadersEnabled = null;
        game = n;
    }

    @Override
    public void applyLive(LiveTuning.Values v) {
        live = v.copy();
        game.renderDistance = v.renderDistance;
        game.entityDistance = v.entityDistance;
        game.particles = v.particles;
    }

    @Override
    public List<KeyInfo> keyMappings() {
        List<KeyInfo> l = new ArrayList<>();
        game.keybinds.forEach((k, v) -> l.add(new KeyInfo(k, k, "Test", v, v)));
        return l;
    }

    @Override public String keyDisplayName(String keyId) { return keyId; }
    @Override public List<PackInfo> resourcePacks() { return List.of(new PackInfo("vanilla", "Default", true)); }
    @Override public boolean irisInstalled() { return iris; }

    @Override
    public Optimizer.Hardware hardware() {
        Optimizer.Hardware h = new Optimizer.Hardware();
        h.gpu = "NVIDIA GeForce RTX 3060/PCIe/SSE2";
        h.cpuCores = 12;
        h.maxMemoryMb = 6144;
        h.screenWidth = 1920;
        h.screenHeight = 1080;
        h.refreshRate = 144;
        return h;
    }

    @Override public void toast(String title, String message) {}
    @Override public boolean inWorld() { return inWorld; }

    ServerDetector.Signals signals = new ServerDetector.Signals();

    @Override public ServerDetector.Signals serverSignals() { return signals; }
    @Override public boolean screenOpen() { return false; }
    @Override public void log(String message) { logs.add(message); }
}
