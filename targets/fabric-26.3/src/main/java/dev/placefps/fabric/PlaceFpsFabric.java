package dev.placefps.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.placefps.core.Place;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.ui.Hud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;

public final class PlaceFpsFabric implements ClientModInitializer {
    public static KeyMapping openKey;
    public static KeyMapping swapKey;
    private static boolean initialized;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("placefps", "main"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.placefps.open", InputConstants.Type.KEYBOARD,
                InputConstants.getKey("key.keyboard.j").getValue(), category));
        swapKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.placefps.swap", InputConstants.Type.KEYBOARD,
                InputConstants.getKey("key.keyboard.k").getValue(), category));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            PlaceFps mod = ensureInit();
            if (mod != null) mod.onJoin(currentPlace(mc));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            PlaceFps mod = PlaceFps.get();
            if (mod != null) mod.onLeave();
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            PlaceFps mod = ensureInit();
            if (mod == null) return;
            while (openKey.consumeClick()) {
                if (mc.gui.screen() == null) mc.gui.setScreen(new PlaceScreen());
            }
            while (swapKey.consumeClick()) mod.swapHotkey();
            if (mc.level != null) mod.onDimension(mc.level.dimension().identifier().toString());
            mod.onTick();
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("placefps", "hud"), (g, delta) -> {
            PlaceFps mod = PlaceFps.get();
            if (mod == null) return;
            long t0 = System.nanoTime();
            Hud.render(mod, new GfxImpl(g), g.guiWidth(), g.guiHeight(), false);
            mod.addOwnNanos(System.nanoTime() - t0);
        });
    }

    /** Created lazily on the first client tick, once options and the window exist. */
    static PlaceFps ensureInit() {
        if (!initialized) {
            initialized = true;
            try {
                PlaceFps mod = PlaceFps.init(new GamePlatform());
                mod.platform.log("PlaceFPS ready: " + mod.config.profiles.size() + " profiles, hardware tier " + mod.config.optimizer.tier);
                logKeyConflicts();
            } catch (Throwable t) {
                org.slf4j.LoggerFactory.getLogger("PlaceFPS").error("PlaceFPS failed to start", t);
            }
        }
        return PlaceFps.get();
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

    static Place currentPlace(Minecraft mc) {
        String dim = mc.level != null ? mc.level.dimension().identifier().toString() : null;
        IntegratedServer sp = mc.getSingleplayerServer();
        if (sp != null) {
            String name;
            try {
                Path root = sp.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                name = root.getFileName().toString();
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
