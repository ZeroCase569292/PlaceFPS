package dev.placefps.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.ui.MainScreenUi;
import dev.placefps.core.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The PlaceFPS screen for 26.x: forwards everything to the shared {@link MainScreenUi}. */
public final class PlaceScreen extends Screen {
    private final MainScreenUi ui;

    public PlaceScreen() {
        super(Component.translatable("placefps.screen.title"));
        this.ui = new MainScreenUi(PlaceFps.get());
        this.ui.ui.clipboardGet = () -> Minecraft.getInstance().keyboardHandler.getClipboard();
        this.ui.ui.clipboardSet = s -> Minecraft.getInstance().keyboardHandler.setClipboard(s);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ui.render(new GfxImpl(g), this.width, this.height, mouseX, mouseY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // The PlaceFPS UI draws its own backdrop.
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        String id = InputConstants.Type.MOUSE.getOrCreate(e.button()).getName();
        return ui.ui.mouseClicked(e.x(), e.y(), e.button(), id);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) { return ui.ui.mouseReleased(e.x(), e.y(), e.button()); }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) { return ui.ui.mouseScrolled(v); }

    @Override
    public boolean keyPressed(KeyEvent e) {
        String id = InputConstants.getKey(e).getName();
        Ui.Key edit = editKey(id, (e.modifiers() & InputConstants.MOD_CONTROL) != 0);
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
    public boolean charTyped(CharacterEvent e) { return ui.ui.charTyped(e.codepointAsString()); }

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
