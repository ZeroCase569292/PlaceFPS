package dev.placefps.mc;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/** Small helpers whose Minecraft API differs between versions. Every version-specific call lives here or next to it. */
public final class Mc {
    private Mc() {}

    public static Minecraft mc() { return Minecraft.getInstance(); }

    public static Screen screen() {
        //#if MC >= 26.2
        return mc().gui.screen();
        //#else
        //~ return mc().screen;
        //#endif
    }

    public static void setScreen(Screen s) {
        //#if MC >= 26.2
        mc().gui.setScreen(s);
        //#else
        //~ mc().setScreen(s);
        //#endif
    }

    public static String dimensionId(Level level) {
        //#if MC >= 1.21.11
        return level.dimension().identifier().toString();
        //#else
        //~ return level.dimension().location().toString();
        //#endif
    }

    //#if MC >= 1.21.11
    public static net.minecraft.resources.Identifier id(String path) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath("placefps", path);
    }
    //#elif MC >= 1.21
    //~ public static net.minecraft.resources.ResourceLocation id(String path) {
    //~     return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("placefps", path);
    //~ }
    //#else
    //~ public static net.minecraft.resources.ResourceLocation id(String path) {
    //~     return new net.minecraft.resources.ResourceLocation("placefps", path);
    //~ }
    //#endif

    //#if MC >= 1.21.9
    private static KeyMapping.Category category;
    //#endif

    //#if MC >= 1.21.9
    /** The "PlaceFPS" Controls category. NeoForge registers it through its key event instead of the vanilla list. */
    public static KeyMapping.Category keyCategory() {
        if (category == null) {
            //#if NEOFORGE
            //~ category = new KeyMapping.Category(id("main"));
            //#else
            category = KeyMapping.Category.register(id("main"));
            //#endif
        }
        return category;
    }
    //#endif

    /** A PlaceFPS hotkey in the "PlaceFPS" Controls category, e.g. newKey("open", "key.keyboard.j"). */
    public static KeyMapping newKey(String name, String defaultKey) {
        int code = InputConstants.getKey(defaultKey).getValue();
        //#if MC >= 1.21.9
        return new KeyMapping("key.placefps." + name, code, keyCategory());
        //#else
        //~ return new KeyMapping("key.placefps." + name, code, "key.categories.placefps");
        //#endif
    }

    public static String categoryLabel(KeyMapping k) {
        //#if MC >= 1.21.9
        return k.getCategory().label().getString();
        //#else
        //~ return Component.translatable(k.getCategory()).getString();
        //#endif
    }

    public static String translate(String key) { return Component.translatable(key).getString(); }
}
