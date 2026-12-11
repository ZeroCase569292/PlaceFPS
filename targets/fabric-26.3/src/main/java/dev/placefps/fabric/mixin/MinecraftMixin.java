package dev.placefps.fabric.mixin;

import dev.placefps.core.PlaceFps;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts real rendered frames for the FPS meter. One cheap call per frame. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "renderFrame", at = @At("HEAD"))
    private void placefps$onFrame(boolean advanceGameTime, CallbackInfo ci) {
        PlaceFps mod = PlaceFps.get();
        if (mod != null) mod.onFrame();
    }
}
