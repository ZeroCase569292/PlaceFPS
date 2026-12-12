package dev.placefps.fabric;

import dev.placefps.mc.GamePlatform;
import dev.placefps.mc.GfxImpl;
import dev.placefps.mc.ModCommon;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

public final class PlaceFpsFabric implements ClientModInitializer {
    /** Kept for the in-game tests. */
    public static KeyMapping openKey;
    public static KeyMapping swapKey;

    @Override
    public void onInitializeClient() {
        ModCommon.setup(() -> new GamePlatform(FabricLoader.getInstance().getConfigDir(), "Fabric", "@MC_VERSION@",
                id -> FabricLoader.getInstance().isModLoaded(id)));
        //#if MC >= 26.1
        openKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(ModCommon.openKey);
        swapKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(ModCommon.swapKey);
        //#else
        //~ openKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(ModCommon.openKey);
        //~ swapKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(ModCommon.swapKey);
        //#endif

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> ModCommon.onJoin());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ModCommon.onLeave());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> ModCommon.onClientTick());
        //#if MC >= 1.21.6
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(dev.placefps.mc.Mc.id("hud"),
                (g, delta) -> ModCommon.renderHud(new GfxImpl(g)));
        //#else
        //~ net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> ModCommon.renderHud(new GfxImpl(g)));
        //#endif
    }
}
