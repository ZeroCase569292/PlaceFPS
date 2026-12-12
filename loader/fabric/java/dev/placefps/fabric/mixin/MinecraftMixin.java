package dev.placefps.fabric.mixin;

import dev.placefps.mc.ModCommon;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts every rendered frame (menus included) for the FPS meter. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    //#if MC >= 26.1
    @Inject(method = "renderFrame", at = @At("HEAD"))
    //#else
    //~ @Inject(method = "runTick", at = @At("HEAD"))
    //#endif
    private void placefps$frame(boolean advanceGameTime, CallbackInfo ci) {
        ModCommon.onFrame();
    }
}
