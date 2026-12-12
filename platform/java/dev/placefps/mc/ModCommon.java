package dev.placefps.mc;

import dev.placefps.core.Place;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.ui.Hud;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.function.Supplier;

/** Everything the loader entry points share. Loaders only register these hooks with their own event systems. */
public final class ModCommon {
    private ModCommon() {}

    public static KeyMapping openKey;
    public static KeyMapping swapKey;
    private static boolean initialized;
    private static Supplier<GamePlatform> platformFactory;
    private static long lastFrameNanos;
    private static int ticksWithoutFrames;
    static int hudCalls;

    /** Call from the loader's client setup. Hotkeys must then be registered by the loader. */
    public static void setup(Supplier<GamePlatform> factory) {
        platformFactory = factory;
        openKey = Mc.newKey("open", "key.keyboard.j");
        swapKey = Mc.newKey("swap", "key.keyboard.k");
    }

    /** Created lazily on the first client tick, once options and the window exist. */
    public static PlaceFps ensureInit() {
        if (!initialized) {
            initialized = true;
            try {
                PlaceFps mod = PlaceFps.init(platformFactory.get());
                mod.platform.log("PlaceFPS ready on " + mod.platform.loaderName() + " " + mod.platform.minecraftVersion()
                        + ": " + mod.config.profiles.size() + " profiles, hardware tier " + mod.config.optimizer.tier);
                logKeyConflicts();
            } catch (Throwable t) {
                org.slf4j.LoggerFactory.getLogger("PlaceFPS").error("PlaceFPS failed to start", t);
            }
        }
        return PlaceFps.get();
    }

    /** Once per rendered frame (from a mixin or the loader's frame event). */
    public static void onFrame() {
        PlaceFps mod = PlaceFps.get();
        if (mod == null) return;
        lastFrameNanos = System.nanoTime();
        mod.onFrame();
    }

    public static void onClientTick() {
        PlaceFps mod = ensureInit();
        if (mod == null) return;
        Minecraft mc = Minecraft.getInstance();
        while (openKey.consumeClick()) {
            if (Mc.screen() == null) Mc.setScreen(new PlaceScreen());
        }
        while (swapKey.consumeClick()) mod.swapHotkey();
        if (mc.level != null) mod.onDimension(Mc.dimensionId(mc.level));
        mod.onTick();
        SelfTest.onTick(mod);
        if (System.nanoTime() - lastFrameNanos > 5_000_000_000L && ++ticksWithoutFrames == 200) {
            mod.platform.log("Warning: no frames reported for 10 s; FPS features need the frame hook");
        }
    }

    public static void onJoin() {
        PlaceFps mod = ensureInit();
        if (mod != null) mod.onJoin(currentPlace(Minecraft.getInstance()));
    }

    public static void onLeave() {
        PlaceFps mod = PlaceFps.get();
        if (mod != null) mod.onLeave();
    }

    public static void renderHud(GfxImpl g) {
        PlaceFps mod = PlaceFps.get();
        if (mod == null) return;
        hudCalls++;
        long t0 = System.nanoTime();
        g.batch(() -> Hud.render(mod, g, g.width(), g.height(), false));
        mod.addOwnNanos(System.nanoTime() - t0);
    }

    private static void logKeyConflicts() {
        for (KeyMapping own : new KeyMapping[]{openKey, swapKey}) {
            for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
                if (other != own && !other.isUnbound() && other.same(own)) {
                    PlaceFps.log("Key conflict: " + own.getName() + " shares a key with " + other.getName());
                }
            }
        }
        PlaceFps.log("Default hotkeys checked for conflicts");
    }

    public static Place currentPlace(Minecraft mc) {
        String dim = mc.level != null ? Mc.dimensionId(mc.level) : null;
        IntegratedServer sp = mc.getSingleplayerServer();
        if (sp != null) {
            String name;
            try {
                Path root = sp.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                name = root.getFileName().toString();
                if (name.equals(".")) name = root.getParent().getFileName().toString();
            } catch (Throwable t) {
                name = sp.getWorldData().getLevelName();
            }
            return new Place(Place.Kind.WORLD, name, dim);
        }
        if (mc.getCurrentServer() != null) {
            return new Place(Place.Kind.SERVER, Place.normalizeServer(mc.getCurrentServer().ip), dim);
        }
        return new Place(Place.Kind.SERVER, "unknown", dim);
    }
}
