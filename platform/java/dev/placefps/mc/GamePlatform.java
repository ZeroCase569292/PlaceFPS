package dev.placefps.mc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.placefps.core.LiveTuning;
import dev.placefps.core.Optimizer;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.Platform;
import dev.placefps.core.Reflect;
import dev.placefps.core.ServerDetector;
import dev.placefps.core.Settings;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
//#if MC >= 1.21.2
import net.minecraft.server.level.ParticleStatus;
//#else
//~ import net.minecraft.client.ParticleStatus;
//#endif
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.sounds.SoundSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.function.Predicate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** The PlaceFPS platform layer for every Minecraft version and loader (version differences are marked with //#if). */
public final class GamePlatform implements Platform {
    private static final Logger LOG = LoggerFactory.getLogger("PlaceFPS");

    private final Path configDir;
    private final String loader;
    private final String mcVersion;
    private final Predicate<String> modLoaded;

    public GamePlatform(Path configDir, String loader, String mcVersion, Predicate<String> modLoaded) {
        this.configDir = configDir;
        this.loader = loader;
        this.mcVersion = mcVersion;
        this.modLoaded = modLoaded;
    }

    private static Minecraft mc() { return Minecraft.getInstance(); }

    @Override public Path configDir() { return configDir; }

    @Override public String loaderName() { return loader; }

    @Override public String minecraftVersion() { return mcVersion; }

    static boolean ownKey(KeyMapping k) { return k.getName().startsWith("key.placefps."); }

    @Override
    public Settings capture() {
        Options o = mc().options;
        Settings s = new Settings();
        s.renderDistance = o.renderDistance().get();
        s.entityDistance = o.entityDistanceScaling().get();
        s.particles = o.particles().get().name();
        //#if MC >= 1.21.11
        net.minecraft.client.GraphicsPreset gp = o.graphicsPreset().get();
        s.graphics = gp == net.minecraft.client.GraphicsPreset.CUSTOM ? null : gp.name();
        //#else
        //~ s.graphics = o.graphicsMode().get().name();
        //#endif
        s.clouds = o.cloudStatus().get().name();
        s.brightness = o.gamma().get();
        s.fov = o.fov().get();
        s.sensitivity = o.sensitivity().get();
        s.guiScale = o.guiScale().get();
        s.maxFps = o.framerateLimit().get();
        s.vsync = o.enableVsync().get();
        s.chatScale = o.chatScale().get();
        s.volumes = new LinkedHashMap<>();
        for (SoundSource src : SoundSource.values()) s.volumes.put(src.getName(), o.getSoundSourceOptionInstance(src).get());
        s.keybinds = new LinkedHashMap<>();
        for (KeyMapping k : o.keyMappings) if (!ownKey(k)) s.keybinds.put(k.getName(), k.saveString());
        s.resourcePacks = userPacks(mc().getResourcePackRepository().getSelectedIds());
        s.shadersEnabled = irisInstalled() ? Reflect.irisShadersEnabled() : null;
        return s;
    }

    @Override
    public void apply(Settings s) {
        Minecraft mc = mc();
        Options o = mc.options;
        // Graphics preset first: it can change several other options, which the profile then overrides.
        if (s.graphics != null) {
            //#if MC >= 1.21.11
            net.minecraft.client.GraphicsPreset gp = net.minecraft.client.GraphicsPreset.valueOf(s.graphics);
            if (o.graphicsPreset().get() != gp) o.graphicsPreset().set(gp);
            //#else
            //~ net.minecraft.client.GraphicsStatus gp = net.minecraft.client.GraphicsStatus.valueOf(s.graphics);
            //~ if (o.graphicsMode().get() != gp) o.graphicsMode().set(gp);
            //#endif
        }
        if (s.renderDistance != null) o.renderDistance().set(s.renderDistance);
        if (s.entityDistance != null) o.entityDistanceScaling().set(s.entityDistance);
        if (s.particles != null) o.particles().set(ParticleStatus.valueOf(s.particles));
        if (s.clouds != null) o.cloudStatus().set(CloudStatus.valueOf(s.clouds));
        if (s.brightness != null) o.gamma().set(s.brightness);
        if (s.fov != null) o.fov().set(s.fov);
        if (s.sensitivity != null) o.sensitivity().set(s.sensitivity);
        if (s.guiScale != null && !s.guiScale.equals(o.guiScale().get())) o.guiScale().set(s.guiScale);
        if (s.maxFps != null) o.framerateLimit().set(s.maxFps);
        if (s.vsync != null && s.vsync != o.enableVsync().get()) o.enableVsync().set(s.vsync);
        if (s.chatScale != null) o.chatScale().set(s.chatScale);
        if (s.volumes != null) {
            for (SoundSource src : SoundSource.values()) {
                Double v = s.volumes.get(src.getName());
                if (v != null) o.getSoundSourceOptionInstance(src).set(v);
            }
        }
        if (s.keybinds != null && !s.keybinds.isEmpty()) {
            boolean changed = false;
            for (KeyMapping k : o.keyMappings) {
                if (ownKey(k)) continue;
                String want = s.keybinds.get(k.getName());
                if (want == null || want.equals(k.saveString())) continue;
                try {
                    k.setKey(InputConstants.getKey(want));
                    changed = true;
                } catch (RuntimeException e) {
                    log("Unknown key " + want + " for " + k.getName());
                }
            }
            if (changed) KeyMapping.resetMapping();
        }
        o.save();
        if (s.resourcePacks != null) applyPacks(s.resourcePacks);
        if (s.shadersEnabled != null && irisInstalled()) Reflect.irisSetShaders(s.shadersEnabled);
    }

    /** Selected packs the player chose (packs the game or mods force on are left out), bottom to top. */
    private static List<String> userPacks(java.util.Collection<String> ids) {
        PackRepository repo = Minecraft.getInstance().getResourcePackRepository();
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            Pack p = repo.getPack(id);
            if (p != null && !p.isRequired() && !out.contains(id)) out.add(id);
        }
        return out;
    }

    private void applyPacks(List<String> wanted) {
        Minecraft mc = mc();
        Options o = mc.options;
        PackRepository repo = mc.getResourcePackRepository();
        List<String> wantedUser = new ArrayList<>();
        for (String id : wanted) if (repo.isAvailable(id)) wantedUser.add(id);
        wantedUser = userPacks(wantedUser);
        if (wantedUser.equals(userPacks(repo.getSelectedIds()))) return; // same packs: never reload
        List<String> target = new ArrayList<>();
        for (String id : repo.getSelectedIds()) {
            Pack p = repo.getPack(id);
            if (p != null && p.isRequired()) target.add(id);
        }
        target.addAll(wantedUser);
        repo.setSelected(target);
        o.resourcePacks.clear();
        o.incompatibleResourcePacks.clear();
        for (Pack p : repo.getSelectedPacks()) {
            if (!p.isFixedPosition()) {
                o.resourcePacks.add(p.getId());
                if (!p.getCompatibility().isCompatible()) o.incompatibleResourcePacks.add(p.getId());
            }
        }
        o.save();
        mc.reloadResourcePacks();
        log("Resource packs changed (" + wantedUser + "), reloading");
    }

    @Override
    public void applyLive(LiveTuning.Values v) {
        Options o = mc().options;
        if (o.renderDistance().get() != v.renderDistance) o.renderDistance().set(v.renderDistance);
        if (Math.abs(o.entityDistanceScaling().get() - v.entityDistance) > 1e-6) o.entityDistanceScaling().set(v.entityDistance);
        ParticleStatus p = ParticleStatus.valueOf(v.particles);
        if (o.particles().get() != p) o.particles().set(p);
    }

    @Override
    public List<KeyInfo> keyMappings() {
        KeyMapping[] all = Arrays.copyOf(mc().options.keyMappings, mc().options.keyMappings.length);
        Arrays.sort(all);
        List<KeyInfo> out = new ArrayList<>();
        for (KeyMapping k : all) {
            if (ownKey(k)) continue;
            out.add(new KeyInfo(k.getName(), Component.translatable(k.getName()).getString(),
                    Mc.categoryLabel(k), k.saveString(), k.getDefaultKey().getName()));
        }
        return out;
    }

    @Override
    public String keyDisplayName(String keyId) {
        try {
            return InputConstants.getKey(keyId).getDisplayName().getString();
        } catch (RuntimeException e) {
            return keyId;
        }
    }

    @Override
    public List<PackInfo> resourcePacks() {
        List<PackInfo> out = new ArrayList<>();
        for (Pack p : mc().getResourcePackRepository().getAvailablePacks()) {
            if (p.isFixedPosition() && p.isRequired()) continue;
            out.add(new PackInfo(p.getId(), p.getTitle().getString(), p.isRequired()));
        }
        return out;
    }

    @Override public boolean irisInstalled() { return (modLoaded.test("iris") || modLoaded.test("oculus")) && Reflect.irisPresent(); }

    @Override
    public Optimizer.Hardware hardware() {
        Optimizer.Hardware h = new Optimizer.Hardware();
        h.gpu = Reflect.gpuName();
        h.cpuCores = Runtime.getRuntime().availableProcessors();
        h.maxMemoryMb = Runtime.getRuntime().maxMemory() / (1024 * 1024);
        try {
            Window w = mc().getWindow();
            Object monitor = w.findBestMonitor();
            Object mode = Reflect.call(monitor, "currentMode");
            if (mode == null) mode = Reflect.call(monitor, "getCurrentMode");
            if (mode != null) {
                Object width = Reflect.call(mode, "getWidth"), height = Reflect.call(mode, "getHeight"), hz = Reflect.call(mode, "getRefreshRate");
                if (width instanceof Number) h.screenWidth = ((Number) width).intValue();
                if (height instanceof Number) h.screenHeight = ((Number) height).intValue();
                if (hz instanceof Number) h.refreshRate = Math.round(((Number) hz).floatValue());
            }
        } catch (Throwable t) {
            log("Could not read monitor info: " + t);
        }
        return h;
    }

    @Override public void toast(String title, String message) {}

    @Override
    public ServerDetector.Signals serverSignals() {
        ServerDetector.Signals s = new ServerDetector.Signals();
        Minecraft mc = mc();
        try {
            net.minecraft.client.multiplayer.ServerData sd = mc.getCurrentServer();
            if (sd != null) {
                s.address = sd.ip == null ? "" : sd.ip;
                s.listName = sd.name == null ? "" : sd.name;
                s.motd = sd.motd == null ? "" : sd.motd.getString();
            }
            if (mc.gameMode != null && mc.gameMode.getPlayerMode() != null) s.gameMode = mc.gameMode.getPlayerMode().name().toLowerCase(Locale.ROOT);
            if (mc.level != null) {
                net.minecraft.world.scores.Scoreboard board = mc.level.getScoreboard();
                //#if MC >= 1.20.3
                net.minecraft.world.scores.Objective side = board.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
                //#else
                //~ net.minecraft.world.scores.Objective side = board.getDisplayObjective(1);
                //#endif
                if (side != null) {
                    s.sidebarTitle = side.getDisplayName().getString();
                    int n = 0;
                    //#if MC >= 1.20.3
                    for (net.minecraft.world.scores.PlayerScoreEntry e : board.listPlayerScores(side)) {
                        if (n++ >= 15) break;
                        Component line = e.display() != null ? e.display()
                                : net.minecraft.world.scores.PlayerTeam.formatNameForTeam(board.getPlayersTeam(e.owner()), e.ownerName());
                        s.sidebarLines.add(line.getString());
                    }
                    //#else
                    //~ for (net.minecraft.world.scores.Score e : board.getPlayerScores(side)) {
                    //~     if (n++ >= 15) break;
                    //~     Component line = net.minecraft.world.scores.PlayerTeam.formatNameForTeam(board.getPlayersTeam(e.getOwner()), Component.literal(e.getOwner()));
                    //~     s.sidebarLines.add(line.getString());
                    //~ }
                    //#endif
                }
            }
        } catch (RuntimeException e) {
            log("Could not read server hints: " + e);
        }
        try {
            if (mc.player != null) {
                for (int i = 0; i < 9; i++) {
                    net.minecraft.world.item.ItemStack st = mc.player.getInventory().getItem(i);
                    if (!st.isEmpty()) s.hotbar.add(st.getHoverName().getString());
                }
            }
        } catch (RuntimeException e) {
            log("Could not read hotbar: " + e);
        }
        // Tab list header/footer and boss bars are private fields: found by type, so this works with any field names.
        try {
            Object tab = fieldOfType(mc.gui, net.minecraft.client.gui.components.PlayerTabOverlay.class);
            if (tab != null) {
                StringBuilder t = new StringBuilder();
                for (java.lang.reflect.Field f : tab.getClass().getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !Component.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object c = f.get(tab);
                    if (c != null) t.append(((Component) c).getString()).append(' ');
                }
                s.tabList = t.toString();
            }
            Object boss = fieldOfType(mc.gui, net.minecraft.client.gui.components.BossHealthOverlay.class);
            if (boss != null) {
                for (java.lang.reflect.Field f : boss.getClass().getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !java.util.Map.class.isAssignableFrom(f.getType())) continue;
                    f.setAccessible(true);
                    Object m = f.get(boss);
                    if (m == null) continue;
                    for (Object ev : ((java.util.Map<?, ?>) m).values()) {
                        if (ev instanceof net.minecraft.world.BossEvent) s.bossBars.add(((net.minecraft.world.BossEvent) ev).getName().getString());
                    }
                }
            }
        } catch (Throwable e) {
            if (!warnedTabList) log("Could not read tab list or boss bars: " + e);
            warnedTabList = true;
        }
        if (s.bossBars.isEmpty() && s.tabList.isEmpty()) warnedTabList = true;
        return s;
    }

    private static boolean warnedTabList;

    /** Finds the value of a field of the given type in owner, or one level down (26.x moved HUD parts into a Hud object). */
    private static Object fieldOfType(Object owner, Class<?> type) throws IllegalAccessException {
        Object direct = directFieldOfType(owner, type);
        if (direct != null || owner == null) return direct;
        for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                if (!f.getType().getName().startsWith("net.minecraft.")) continue;
                f.setAccessible(true);
                Object inner = f.get(owner);
                Object found = inner == null ? null : directFieldOfType(inner, type);
                if (found != null) return found;
            }
        }
        if (!warnedTabList) PlaceFps.log("Server hints: " + type.getSimpleName() + " not found, skipping it");
        return null;
    }

    private static Object directFieldOfType(Object owner, Class<?> type) throws IllegalAccessException {
        if (owner == null) return null;
        for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) && type.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return f.get(owner);
                }
            }
        }
        return null;
    }

    @Override public boolean inWorld() { return mc().level != null && mc().player != null; }

    @Override public boolean screenOpen() { return Mc.screen() != null; }

    @Override public void log(String message) { LOG.info(message); }

    static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
}
