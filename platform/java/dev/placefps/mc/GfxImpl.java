package dev.placefps.mc;

import dev.placefps.core.ui.Gfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

/** Gfx on top of Minecraft's GUI drawing class (GuiGraphics, or GuiGraphicsExtractor on 26.x). */
public final class GfxImpl implements Gfx {
    //#if MC >= 26.1
    public final net.minecraft.client.gui.GuiGraphicsExtractor g;
    public GfxImpl(net.minecraft.client.gui.GuiGraphicsExtractor g) { this.g = g; }
    //#else
    //~ public final net.minecraft.client.gui.GuiGraphics g;
    //~ public GfxImpl(net.minecraft.client.gui.GuiGraphics g) { this.g = g; }
    //#endif
    private final Font font = Minecraft.getInstance().font;

    public int width() { return g.guiWidth(); }

    /** Runs drawing code as one batch where the game supports it (1.20-1.21.5 otherwise flushes every fill). */
    public void batch(Runnable r) {
        //#if MC < 1.21.2
        //~ g.drawManaged(r);
        //#else
        r.run();
        //#endif
    }

    public int height() { return g.guiHeight(); }

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) {
        if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
        g.fill(x1, y1, x2, y2, argb);
    }

    @Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { g.fillGradient(x1, y1, x2, y2, top, bottom); }

    @Override public void text(String s, int x, int y, int argb, boolean shadow) {
        if ((argb >>> 24) < 8 || s.isEmpty()) return;
        //#if MC >= 26.1
        g.text(font, s, x, y, argb, shadow);
        //#else
        //~ g.drawString(font, s, x, y, argb, shadow);
        //#endif
    }

    @Override public int textWidth(String s) { return font.width(s); }

    @Override public int lineHeight() { return font.lineHeight; }

    @Override public void pushScissor(int x1, int y1, int x2, int y2) { g.enableScissor(x1, y1, x2, y2); }

    @Override public void popScissor() { g.disableScissor(); }

    @Override public void pushTransform(float x, float y, float s) {
        //#if MC >= 1.21.6
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s);
        //#else
        //~ g.pose().pushPose();
        //~ g.pose().translate(x, y, 0);
        //~ g.pose().scale(s, s, 1);
        //#endif
    }

    @Override public void popTransform() {
        //#if MC >= 1.21.6
        g.pose().popMatrix();
        //#else
        //~ g.pose().popPose();
        //#endif
    }
}
