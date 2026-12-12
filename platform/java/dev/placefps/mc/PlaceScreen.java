package dev.placefps.mc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.ui.MainScreenUi;
import dev.placefps.core.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The PlaceFPS screen: forwards drawing and input to the shared {@link MainScreenUi}. */
public final class PlaceScreen extends Screen {
    private final MainScreenUi ui;

    public PlaceScreen() {
        super(Component.translatable("placefps.screen.title"));
        this.ui = new MainScreenUi(PlaceFps.get());
        this.ui.ui.clipboardGet = () -> Minecraft.getInstance().keyboardHandler.getClipboard();
        this.ui.ui.clipboardSet = s -> Minecraft.getInstance().keyboardHandler.setClipboard(s);
    }

    MainScreenUi ui() { return ui; }

    //#if MC >= 26.1
    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ui.render(new GfxImpl(g), this.width, this.height, mouseX, mouseY);
    }

    @Override
    public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // The PlaceFPS UI draws its own backdrop.
    }
    //#else
    //~ @Override
    //~ public void render(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
    //~     GfxImpl gfx = new GfxImpl(g);
    //~     gfx.batch(() -> ui.render(gfx, this.width, this.height, mouseX, mouseY));
    //~ }
    //#endif

    //#if MC >= 1.20.2 && MC < 26.1
    //~ @Override
    //~ public void renderBackground(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
    //~     // The PlaceFPS UI draws its own backdrop (and avoids the menu blur).
    //~ }
    //#endif

    //#if MC >= 1.21.9
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
        String id = InputConstants.Type.MOUSE.getOrCreate(e.button()).getName();
        return ui.ui.mouseClicked(e.x(), e.y(), e.button(), id);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) { return ui.ui.mouseReleased(e.x(), e.y(), e.button()); }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        return onKey(InputConstants.getKey(e).getName(), (e.modifiers() & 2) != 0);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) { return ui.ui.charTyped(e.codepointAsString()); }
    //#else
    //~ @Override
    //~ public boolean mouseClicked(double x, double y, int button) {
    //~     String id = InputConstants.Type.MOUSE.getOrCreate(button).getName();
    //~     return ui.ui.mouseClicked(x, y, button, id);
    //~ }
    //~
    //~ @Override
    //~ public boolean mouseReleased(double x, double y, int button) { return ui.ui.mouseReleased(x, y, button); }
    //~
    //~ @Override
    //~ public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
    //~     return onKey(InputConstants.getKey(keyCode, scanCode).getName(), (modifiers & 2) != 0);
    //~ }
    //~
    //~ @Override
    //~ public boolean charTyped(char c, int modifiers) { return ui.ui.charTyped(String.valueOf(c)); }
    //#endif

    //#if MC >= 1.20.2
    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) { return ui.ui.mouseScrolled(v); }
    //#else
    //~ @Override
    //~ public boolean mouseScrolled(double x, double y, double amount) { return ui.ui.mouseScrolled(amount); }
    //#endif

    private boolean onKey(String id, boolean ctrl) {
        Ui.Key edit = editKey(id, ctrl);
        if (ui.ui.keyPressed(id, edit)) return true;
        if (edit == Ui.Key.ESCAPE) {
            if (!ui.onEscape()) onClose();
            return true;
        }
        return false;
    }

    static Ui.Key editKey(String id, boolean ctrl) {
        switch (id) {
            case "key.keyboard.backspace": return Ui.Key.BACKSPACE;
            case "key.keyboard.delete": return Ui.Key.DELETE;
            case "key.keyboard.enter":
            case "key.keyboard.keypad.enter": return Ui.Key.ENTER;
            case "key.keyboard.escape": return Ui.Key.ESCAPE;
            case "key.keyboard.left": return Ui.Key.LEFT;
            case "key.keyboard.right": return Ui.Key.RIGHT;
            case "key.keyboard.home": return Ui.Key.HOME;
            case "key.keyboard.end": return Ui.Key.END;
            case "key.keyboard.tab": return Ui.Key.TAB;
            default:
        }
        if (ctrl && id.equals("key.keyboard.v")) return Ui.Key.PASTE;
        if (ctrl && id.equals("key.keyboard.c")) return Ui.Key.COPY;
        if (ctrl && id.equals("key.keyboard.a")) return Ui.Key.SELECT_ALL;
        return Ui.Key.OTHER;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        ui.onClose();
        super.onClose();
    }

    @Override
    public void tick() {
        if (ui.closeRequested()) onClose();
    }
}
