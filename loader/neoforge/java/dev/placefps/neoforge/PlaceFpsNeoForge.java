package dev.placefps.neoforge;

import dev.placefps.mc.GamePlatform;
import dev.placefps.mc.GfxImpl;
import dev.placefps.mc.ModCommon;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge entry point: client only. Everything real lives in the shared dev.placefps.mc and core code. */
//#if MC >= 1.20.5
@Mod(value = "placefps", dist = net.neoforged.api.distmarker.Dist.CLIENT)
//#else
//~ @Mod("placefps")
//#endif
public final class PlaceFpsNeoForge {
    public PlaceFpsNeoForge(IEventBus modBus) {
        //#if MC < 1.20.5
        //~ if (net.neoforged.fml.loading.FMLEnvironment.dist != net.neoforged.api.distmarker.Dist.CLIENT) return;
        //#endif
        ModCommon.setup(() -> new GamePlatform(FMLPaths.CONFIGDIR.get(), "NeoForge", "@MC_VERSION@", id -> ModList.get().isLoaded(id)));
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
            //#if MC >= 1.21.9
            e.registerCategory(dev.placefps.mc.Mc.keyCategory());
            //#endif
            e.register(ModCommon.openKey);
            e.register(ModCommon.swapKey);
        });
        IEventBus bus = NeoForge.EVENT_BUS;
        //#if MC >= 1.20.5
        bus.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> ModCommon.onClientTick());
        bus.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, e -> ModCommon.onFrame());
        //#else
        //~ bus.addListener(net.neoforged.neoforge.event.TickEvent.ClientTickEvent.class, e -> {
        //~     if (e.phase == net.neoforged.neoforge.event.TickEvent.Phase.END) ModCommon.onClientTick();
        //~ });
        //~ bus.addListener(net.neoforged.neoforge.event.TickEvent.RenderTickEvent.class, e -> {
        //~     if (e.phase == net.neoforged.neoforge.event.TickEvent.Phase.START) ModCommon.onFrame();
        //~ });
        //#endif
        bus.addListener(ClientPlayerNetworkEvent.LoggingIn.class, e -> ModCommon.onJoin());
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> ModCommon.onLeave());
        bus.addListener(RenderGuiEvent.Post.class, e -> ModCommon.renderHud(new GfxImpl(e.getGuiGraphics())));
    }
}
