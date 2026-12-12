package dev.placefps.forge;

import dev.placefps.mc.GamePlatform;
import dev.placefps.mc.GfxImpl;
import dev.placefps.mc.ModCommon;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/** Forge entry point: client only. Everything real lives in the shared dev.placefps.mc and core code. */
@Mod("placefps")
public final class PlaceFpsForge {
    //#if MC >= 1.21
    public PlaceFpsForge(FMLJavaModLoadingContext context) {
    //#else
    //~ public PlaceFpsForge() {
    //~     FMLJavaModLoadingContext context = FMLJavaModLoadingContext.get();
    //#endif
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        //#if MC >= 26.1
        ModCommon.setup(() -> new GamePlatform(FMLPaths.CONFIGDIR.get(), "Forge", "@MC_VERSION@", ModList::isLoaded));
        //#else
        //~ ModCommon.setup(() -> new GamePlatform(FMLPaths.CONFIGDIR.get(), "Forge", "@MC_VERSION@", id -> ModList.get().isLoaded(id)));
        //#endif
        //#if MC >= 26.1
        RegisterKeyMappingsEvent.BUS.addListener(e -> { e.register(ModCommon.openKey); e.register(ModCommon.swapKey); });
        TickEvent.ClientTickEvent.Post.BUS.addListener(e -> ModCommon.onClientTick());
        TickEvent.RenderTickEvent.Pre.BUS.addListener(e -> ModCommon.onFrame());
        ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(e -> ModCommon.onJoin());
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(e -> ModCommon.onLeave());
        net.minecraftforge.client.event.AddGuiOverlayLayersEvent.BUS.addListener(e ->
                e.getLayeredDraw().add(dev.placefps.mc.Mc.id("hud"), (g, dt) -> ModCommon.renderHud(new GfxImpl(g))));
        //#elif MC >= 1.21.6
        //~ var group = context.getModBusGroup();
        //~ RegisterKeyMappingsEvent.getBus(group).addListener(e -> { e.register(ModCommon.openKey); e.register(ModCommon.swapKey); });
        //~ TickEvent.ClientTickEvent.Post.BUS.addListener(e -> ModCommon.onClientTick());
        //~ TickEvent.RenderTickEvent.Pre.BUS.addListener(e -> ModCommon.onFrame());
        //~ ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(e -> ModCommon.onJoin());
        //~ ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(e -> ModCommon.onLeave());
        //~ net.minecraftforge.client.event.AddGuiOverlayLayersEvent.getBus(group).addListener(e ->
        //~         e.getLayeredDraw().add(dev.placefps.mc.Mc.id("hud"), (g, dt) -> ModCommon.renderHud(new GfxImpl(g))));
        //#else
        //~ var modBus = context.getModEventBus();
        //~ modBus.addListener((RegisterKeyMappingsEvent e) -> { e.register(ModCommon.openKey); e.register(ModCommon.swapKey); });
        //~ var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        //#if MC >= 1.21
        //~ bus.addListener((TickEvent.ClientTickEvent.Post e) -> ModCommon.onClientTick());
        //~ bus.addListener((TickEvent.RenderTickEvent.Pre e) -> ModCommon.onFrame());
        //#else
        //~ bus.addListener((TickEvent.ClientTickEvent e) -> { if (e.phase == TickEvent.Phase.END) ModCommon.onClientTick(); });
        //~ bus.addListener((TickEvent.RenderTickEvent e) -> { if (e.phase == TickEvent.Phase.START) ModCommon.onFrame(); });
        //#endif
        //~ bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> ModCommon.onJoin());
        //~ bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ModCommon.onLeave());
        //#if MC >= 1.20.5
        //~ modBus.addListener((net.minecraftforge.client.event.AddGuiOverlayLayersEvent e) ->
        //~         e.getLayeredDraw().add(dev.placefps.mc.Mc.id("hud"), (g, dt) -> ModCommon.renderHud(new GfxImpl(g))));
        //#else
        //~ bus.addListener((net.minecraftforge.client.event.RenderGuiEvent.Post e) -> ModCommon.renderHud(new GfxImpl(e.getGuiGraphics())));
        //#endif
        //#endif
    }
}
