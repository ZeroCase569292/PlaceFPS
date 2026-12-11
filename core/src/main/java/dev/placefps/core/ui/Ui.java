package dev.placefps.core.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A tiny immediate-mode widget toolkit. Input events are queued by the loader adapter and consumed
 * by widgets during the next render, so one code path works on every Minecraft version.
 */
public final class Ui {
    /** Editing keys, mapped from version-specific key codes by the adapter. */
    public enum Key { BACKSPACE, DELETE, ENTER, ESCAPE, LEFT, RIGHT, HOME, END, PASTE, COPY, SELECT_ALL, TAB, OTHER }

    public Gfx g;
    public Theme t;
    public int mx, my;
    public int width, height;

    private boolean mouseDown;
    private boolean clickPending;
    private int clickX, clickY, clickButton;
    private boolean inputBlocked;
    private double scrollPending;
    private final StringBuilder typed = new StringBuilder();
    private final ArrayDeque<Key> keys = new ArrayDeque<>();

    private String activeId;   // slider being dragged
    private String focusId;    // focused text field
    private String captureId;  // waiting for a key press to bind
    private String captured;   // key id captured for captureId
    private int caret;

    private final Map<String, Float> anim = new HashMap<>();
    private float dt = 0.016f;
    private long lastFrame;
    private String tooltip;

    private final ArrayDeque<int[]> clips = new ArrayDeque<>();
    private final List<int[]> scrollStack = new ArrayList<>();
    private final Map<String, Float> scrollPos = new HashMap<>();
    private final Map<String, Float> scrollTarget = new HashMap<>();

    /** Clipboard access, provided by the adapter. */
    public java.util.function.Supplier<String> clipboardGet = () -> "";
    public java.util.function.Consumer<String> clipboardSet = s -> {};

    // ------------------------------------------------------------------ events (from the adapter)

    public void mouseMoved(double x, double y) {
        mx = (int) x;
        my = (int) y;
    }

    /** @param mouseKeyId key id for this mouse button (e.g. key.mouse.left), used when binding keys */
    public boolean mouseClicked(double x, double y, int button, String mouseKeyId) {
        mx = (int) x;
        my = (int) y;
        if (captureId != null) {
            // Like vanilla Controls: any mouse button binds, Escape unbinds.
            captured = mouseKeyId;
            return true;
        }
        clickPending = true;
        clickX = mx;
        clickY = my;
        clickButton = button;
        mouseDown = true;
        return true;
    }

    public boolean mouseReleased(double x, double y, int button) {
        mouseDown = false;
        activeId = null;
        return true;
    }

    public boolean mouseScrolled(double amount) {
        scrollPending += amount;
        return true;
    }

    public boolean charTyped(String s) {
        if (focusId == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 32 && c != 127) typed.append(c);
        }
        return true;
    }

    /**
     * @param keyId the key's id (e.g. key.keyboard.r) for binding
     * @param editKey the editing meaning of this key
     * @return true if the UI used the key (so Escape should not close the screen)
     */
    public boolean keyPressed(String keyId, Key editKey) {
        if (captureId != null) {
            captured = editKey == Key.ESCAPE ? "key.keyboard.unknown" : keyId;
            return true;
        }
        if (focusId != null) {
            if (editKey == Key.ESCAPE || editKey == Key.ENTER || editKey == Key.TAB) {
                keys.add(editKey);
                return true;
            }
            keys.add(editKey);
            return true;
        }
        return false;
    }

    public boolean isCapturing() { return captureId != null; }

    public boolean isTyping() { return focusId != null; }

    // ------------------------------------------------------------------ frame

    public void begin(Gfx g, Theme t, int width, int height, int mouseX, int mouseY) {
        this.g = g;
        this.t = t;
        this.width = width;
        this.height = height;
        this.mx = mouseX;
        this.my = mouseY;
        long now = System.nanoTime();
        dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        tooltip = null;
        clips.clear();
    }

    public void end() {
        if (tooltip != null) drawTooltip(tooltip);
        if (clickPending && focusId != null) focusId = null; // clicked elsewhere: unfocus text field
        clickPending = false;
        scrollPending = 0;
        typed.setLength(0);
        keys.clear();
    }

    public float dt() { return dt; }

    /** While blocked (a modal is open), widgets drawn are inert. */
    public void blockInput(boolean blocked) { inputBlocked = blocked; }

    // ------------------------------------------------------------------ hit testing

    public boolean over(int x1, int y1, int x2, int y2) {
        if (inputBlocked) return false;
        if (mx < x1 || mx >= x2 || my < y1 || my >= y2) return false;
        int[] c = clips.peek();
        return c == null || mx >= c[0] && mx < c[2] && my >= c[1] && my < c[3];
    }

    /** True once if a click landed in the rectangle this frame. Consumes the click. */
    public boolean clicked(int x1, int y1, int x2, int y2) {
        if (!clickPending || inputBlocked) return false;
        if (clickX < x1 || clickX >= x2 || clickY < y1 || clickY >= y2) return false;
        int[] c = clips.peek();
        if (c != null && (clickX < c[0] || clickX >= c[2] || clickY < c[1] || clickY >= c[3])) return false;
        clickPending = false;
        return true;
    }

    public int lastClickButton() { return clickButton; }

    /** Swallows any pending click (used by modal backgrounds). */
    public void consumeClick() { clickPending = false; }

    public boolean hasClick() { return clickPending && !inputBlocked; }

    /** Smoothly animated value towards target (0..1), keyed by id. */
    public float animate(String id, float target, float speed) {
        float v = anim.getOrDefault(id, target);
        float k = 1f - (float) Math.exp(-speed * dt);
        v += (target - v) * k;
        if (Math.abs(target - v) < 0.002f) v = target;
        anim.put(id, v);
        return v;
    }

    public void tooltip(String s) { tooltip = s; }

    // ------------------------------------------------------------------ clipping + scrolling

    public void pushClip(int x1, int y1, int x2, int y2) {
        int[] c = clips.peek();
        if (c != null) {
            x1 = Math.max(x1, c[0]);
            y1 = Math.max(y1, c[1]);
            x2 = Math.min(x2, c[2]);
            y2 = Math.min(y2, c[3]);
        }
        clips.push(new int[]{x1, y1, Math.max(x1, x2), Math.max(y1, y2)});
        g.pushScissor(x1, y1, Math.max(x1, x2), Math.max(y1, y2));
    }

    public void popClip() {
        clips.pop();
        g.popScissor();
    }

    /** Starts a scrolling region. Returns the current scroll offset in pixels (subtract from content y). */
    public int beginScroll(String id, int x1, int y1, int x2, int y2, int contentHeight) {
        int max = Math.max(0, contentHeight - (y2 - y1));
        float target = scrollTarget.getOrDefault(id, 0f);
        if (scrollPending != 0 && over(x1, y1, x2, y2)) {
            target -= (float) scrollPending * 24;
            scrollPending = 0;
        }
        target = Math.max(0, Math.min(max, target));
        scrollTarget.put(id, target);
        float pos = scrollPos.getOrDefault(id, 0f);
        pos += (target - pos) * (1f - (float) Math.exp(-18 * dt));
        if (Math.abs(target - pos) < 0.3f) pos = target;
        scrollPos.put(id, pos);
        pushClip(x1, y1, x2, y2);
        scrollStack.add(new int[]{x1, y1, x2, y2, contentHeight, Math.round(pos)});
        return Math.round(pos);
    }

    public void endScroll() {
        int[] s = scrollStack.remove(scrollStack.size() - 1);
        popClip();
        int viewH = s[3] - s[1];
        if (s[4] > viewH) {
            int barH = Math.max(16, viewH * viewH / s[4]);
            int barY = s[1] + (viewH - barH) * s[5] / Math.max(1, s[4] - viewH);
            Draw.round(g, s[2] - 3, barY, s[2] - 1, barY + barH, 1, Theme.withAlpha(t.text, 0x40));
        }
    }

    public void resetScroll(String id) {
        scrollPos.remove(id);
        scrollTarget.remove(id);
    }

    // ------------------------------------------------------------------ widgets

    public enum Style { PRIMARY, NORMAL, GHOST, DANGER }

    public boolean button(String id, int x, int y, int w, int h, String label, Icons.Icon icon, Style style) {
        boolean hot = over(x, y, x + w, y + h);
        float hv = animate(id + "#h", hot ? 1 : 0, 14);
        boolean pressed = hot && mouseDown;
        float pv = animate(id + "#p", pressed ? 1 : 0, 30);
        int bg, fg;
        switch (style) {
            case PRIMARY -> {
                bg = Theme.mix(t.accent, Theme.mix(t.accent, 0xFFFFFFFF, 0.25f), hv);
                fg = t.onAccent;
            }
            case DANGER -> {
                bg = Theme.mix(Theme.withAlpha(t.danger, 0x26), Theme.withAlpha(t.danger, 0x44), hv);
                fg = t.danger;
            }
            case GHOST -> {
                bg = Theme.mix(0x00000000, t.field, hv);
                fg = Theme.mix(t.textDim, t.text, hv);
            }
            default -> {
                bg = Theme.mix(t.field, t.fieldHover, hv);
                fg = t.text;
            }
        }
        int inset = Math.round(pv);
        Draw.round(g, x + inset, y + inset, x + w - inset, y + h - inset, 5, bg);
        int contentW = (icon != null ? 9 : 0) + (label != null && !label.isEmpty() ? g.textWidth(label) + (icon != null ? 5 : 0) : 0);
        int cx = x + (w - contentW) / 2;
        int cy = y + (h - 9) / 2;
        if (icon != null) {
            icon.draw(g, cx, cy + 1, 1, fg);
            cx += 14;
        }
        if (label != null && !label.isEmpty()) g.text(g.trim(label, w - 8), cx, cy + 1, fg, false);
        return clicked(x, y, x + w, y + h);
    }

    public boolean iconButton(String id, int x, int y, int size, Icons.Icon icon, String tip, boolean danger) {
        boolean hot = over(x, y, x + size, y + size);
        float hv = animate(id + "#h", hot ? 1 : 0, 14);
        if (hv > 0.01f) Draw.round(g, x, y, x + size, y + size, 4, Theme.mul(danger ? Theme.withAlpha(t.danger, 0x40) : t.fieldHover, hv));
        int color = danger ? Theme.mix(t.textDim, t.danger, hv) : Theme.mix(t.textDim, t.text, hv);
        icon.draw(g, x + (size - 9) / 2, y + (size - 9) / 2 + 1, 1, color);
        if (hot && tip != null) tooltip(tip);
        return clicked(x, y, x + size, y + size);
    }

    public boolean toggle(String id, int x, int y, boolean value) {
        int w = 22, h = 12;
        boolean hot = over(x, y, x + w, y + h);
        float on = animate(id + "#t", value ? 1 : 0, 16);
        float hv = animate(id + "#h", hot ? 1 : 0, 14);
        int track = Theme.mix(Theme.mix(t.field, t.fieldHover, hv), t.accent, on);
        Draw.round(g, x, y, x + w, y + h, 6, track);
        int knobX = x + 2 + Math.round(on * (w - 12));
        Draw.round(g, knobX, y + 2, knobX + 8, y + 10, 4, 0xFFFFFFFF);
        if (clicked(x - 2, y - 2, x + w + 2, y + h + 2)) return !value;
        return value;
    }

    /** Horizontal slider. Returns the (possibly changed) value, snapped to step. */
    public double slider(String id, int x, int y, int w, double value, double min, double max, double step) {
        int h = 12;
        boolean hot = over(x, y - 2, x + w, y + h + 2);
        if (clicked(x, y - 2, x + w, y + h + 2)) activeId = id;
        boolean dragging = id.equals(activeId);
        if (dragging && mouseDown) {
            double f = Math.max(0, Math.min(1, (mx - x - 4) / (double) Math.max(1, w - 8)));
            value = min + f * (max - min);
            if (step > 0) value = Math.round(value / step) * step;
            value = Math.max(min, Math.min(max, value));
        }
        float f = (float) ((value - min) / Math.max(1e-9, max - min));
        float shown = animate(id + "#v", f, dragging ? 60 : 18);
        float hv = animate(id + "#h", hot || dragging ? 1 : 0, 14);
        int cy = y + h / 2;
        Draw.round(g, x, cy - 2, x + w, cy + 2, 2, Theme.mix(t.field, t.fieldHover, hv));
        int fx = x + 4 + Math.round(shown * (w - 8));
        Draw.round(g, x, cy - 2, fx, cy + 2, 2, t.accent);
        int k = 4 + Math.round(hv);
        Draw.round(g, fx - k, cy - k, fx + k, cy + k, k, 0xFFFFFFFF);
        return value;
    }

    public boolean isDragging(String id) { return id.equals(activeId); }

    /** A pill that cycles through options. Left click = next, right click = previous. */
    public int cycle(String id, int x, int y, int w, int h, String[] options, int index) {
        boolean hot = over(x, y, x + w, y + h);
        float hv = animate(id + "#h", hot ? 1 : 0, 14);
        Draw.round(g, x, y, x + w, y + h, 5, Theme.mix(t.field, t.fieldHover, hv));
        String label = index >= 0 && index < options.length ? options[index] : "-";
        Draw.textCentered(g, g.trim(label, w - 22), x + w / 2, y + (h - 8) / 2, t.text);
        int ay = y + h / 2 - 2;
        g.fill(x + 5, ay + 2, x + 6, ay + 3, t.textFaint);
        g.fill(x + 6, ay + 1, x + 7, ay + 4, t.textFaint);
        g.fill(x + 7, ay, x + 8, ay + 5, t.textFaint);
        g.fill(x + w - 8, ay, x + w - 7, ay + 5, t.textFaint);
        g.fill(x + w - 7, ay + 1, x + w - 6, ay + 4, t.textFaint);
        g.fill(x + w - 6, ay + 2, x + w - 5, ay + 3, t.textFaint);
        if (clicked(x, y, x + w, y + h)) {
            int n = options.length;
            if (n == 0) return index;
            boolean back = clickButton == 1 || mx < x + w / 3;
            return ((index + (back ? -1 : 1)) % n + n) % n;
        }
        return index;
    }

    /** Single-line text field. Returns the edited text. */
    public String textField(String id, int x, int y, int w, int h, String value, String placeholder, int maxLen) {
        boolean focused = id.equals(focusId);
        boolean hot = over(x, y, x + w, y + h);
        if (clicked(x, y, x + w, y + h)) {
            focusId = id;
            focused = true;
            caret = value.length();
        }
        float fv = animate(id + "#f", focused ? 1 : 0, 16);
        float hv = animate(id + "#h", hot ? 1 : 0, 14);
        Draw.round(g, x, y, x + w, y + h, 5, Theme.mix(Theme.mix(t.field, t.fieldHover, hv), t.accent, fv * 0.9f));
        Draw.round(g, x + 1, y + 1, x + w - 1, y + h - 1, 4, Theme.mix(t.light ? 0xFFFFFFFF : 0xFF14171D, t.light ? 0xFFFFFFFF : 0xFF101318, fv));
        if (focused) {
            StringBuilder sb = new StringBuilder(value);
            caret = Math.max(0, Math.min(caret, sb.length()));
            if (typed.length() > 0) {
                String ins = typed.toString();
                if (sb.length() + ins.length() > maxLen) ins = ins.substring(0, Math.max(0, maxLen - sb.length()));
                sb.insert(caret, ins);
                caret += ins.length();
                typed.setLength(0);
            }
            while (!keys.isEmpty()) {
                Key k = keys.poll();
                switch (k) {
                    case BACKSPACE -> {
                        if (caret > 0) {
                            sb.deleteCharAt(caret - 1);
                            caret--;
                        }
                    }
                    case DELETE -> {
                        if (caret < sb.length()) sb.deleteCharAt(caret);
                    }
                    case LEFT -> caret = Math.max(0, caret - 1);
                    case RIGHT -> caret = Math.min(sb.length(), caret + 1);
                    case HOME -> caret = 0;
                    case END -> caret = sb.length();
                    case PASTE -> {
                        String clip = clipboardGet.get();
                        if (clip != null) {
                            clip = clip.replace("\r", "").replace("\n", "");
                            if (sb.length() + clip.length() > maxLen) clip = clip.substring(0, Math.max(0, maxLen - sb.length()));
                            sb.insert(caret, clip);
                            caret += clip.length();
                        }
                    }
                    case COPY -> clipboardSet.accept(sb.toString());
                    case SELECT_ALL -> caret = sb.length();
                    case ENTER, ESCAPE, TAB -> focusId = null;
                    default -> {
                    }
                }
            }
            value = sb.toString();
        }
        int tx = x + 6, ty = y + (h - 8) / 2;
        pushClip(x + 3, y, x + w - 3, y + h);
        int scrollX = 0;
        if (focused) {
            int caretPx = g.textWidth(value.substring(0, Math.min(caret, value.length())));
            scrollX = Math.max(0, caretPx - (w - 14));
        }
        if (value.isEmpty() && !focused) g.text(placeholder, tx, ty, t.textFaint, false);
        else g.text(value, tx - scrollX, ty, t.text, false);
        if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cx = tx - scrollX + g.textWidth(value.substring(0, Math.min(caret, value.length())));
            g.fill(cx, ty - 1, cx + 1, ty + 9, t.accent);
        }
        popClip();
        return value;
    }

    public void focus(String id) {
        focusId = id;
        caret = Integer.MAX_VALUE;
    }

    // ---- key capture

    public void startCapture(String id) {
        captureId = id;
        captured = null;
    }

    public boolean capturing(String id) { return id.equals(captureId); }

    /** Returns the captured key id once ("cancel" if cancelled), else null. */
    public String takeCaptured(String id) {
        if (!id.equals(captureId) || captured == null) return null;
        String c = captured;
        captureId = null;
        captured = null;
        return c;
    }

    // ---- tooltip

    private void drawTooltip(String s) {
        int w = g.textWidth(s) + 10;
        int x = Math.min(mx + 8, width - w - 4);
        int y = Math.max(4, my - 16);
        Draw.roundBordered(g, x, y, x + w, y + 14, 4, t.light ? 0xF0FFFFFF : 0xF00C0E12, t.panelBorder);
        g.text(s, x + 5, y + 3, t.text, false);
    }
}
