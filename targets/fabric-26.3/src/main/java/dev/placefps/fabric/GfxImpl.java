package dev.placefps.fabric;

import dev.placefps.core.ui.Gfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Gfx on top of 26.x GuiGraphicsExtractor. */
final class GfxImpl implements Gfx {
    private final GuiGraphicsExtractor g;
    private final Font font = Minecraft.getInstance().font;

    GfxImpl(GuiGraphicsExtractor g) { this.g = g; }

    @Override public void fill(int x1, int y1, int x2, int y2, int argb) {
        if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
        g.fill(x1, y1, x2, y2, argb);
    }

    @Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { g.fillGradient(x1, y1, x2, y2, top, bottom); }

    @Override public void text(String s, int x, int y, int argb, boolean shadow) {
        if ((argb >>> 24) < 8 || s.isEmpty()) return;
        g.text(font, s, x, y, argb, shadow);
    }

    @Override public int textWidth(String s) { return font.width(s); }

    @Override public int lineHeight() { return font.lineHeight; }

    @Override public void pushScissor(int x1, int y1, int x2, int y2) { g.enableScissor(x1, y1, x2, y2); }

    @Override public void popScissor() { g.disableScissor(); }

    @Override public void pushTransform(float x, float y, float s) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s);
    }

    @Override public void popTransform() { g.pose().popMatrix(); }
}
