package dev.placefps.core.ui;

/**
 * The only drawing primitives the PlaceFPS UI needs. Each Minecraft version implements this
 * on top of its own GUI drawing class (GuiGraphics, GuiGraphicsExtractor, ...).
 */
public interface Gfx {
    void fill(int x1, int y1, int x2, int y2, int argb);

    void gradient(int x1, int y1, int x2, int y2, int topArgb, int bottomArgb);

    void text(String s, int x, int y, int argb, boolean shadow);

    int textWidth(String s);

    int lineHeight();

    void pushScissor(int x1, int y1, int x2, int y2);

    void popScissor();

    /** Translates to (x, y) and scales by s. Must be paired with {@link #popTransform()}. */
    void pushTransform(float x, float y, float s);

    void popTransform();

    default String trim(String s, int width) {
        if (textWidth(s) <= width) return s;
        String dots = "...";
        int w = width - textWidth(dots);
        int end = s.length();
        while (end > 0 && textWidth(s.substring(0, end)) > w) end--;
        return s.substring(0, end) + dots;
    }
}
