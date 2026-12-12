package dev.placefps.core.ui;

import dev.placefps.core.Config;
import dev.placefps.core.KeyConflicts;
import dev.placefps.core.Optimizer;
import dev.placefps.core.Place;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.Platform;
import dev.placefps.core.Profile;
import dev.placefps.core.Settings;
import dev.placefps.core.ShareCodes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The PlaceFPS screen. Version independent: draws through {@link Gfx}, reads input through {@link Ui}. */
public final class MainScreenUi {
    private enum Tab { PROFILES, PLACE, PERFORMANCE, SETTINGS }

    private enum Sub { NONE, EDIT, KEYS, PACKS }

    private enum Modal { NONE, IMPORT, SHARE, NEW_PROFILE, CONFIRM_DELETE, CONFIRM_RESTORE }

    public final Ui ui = new Ui();
    private final PlaceFps mod;
    private Tab tab = Tab.PROFILES;
    private Sub sub = Sub.NONE;
    private Modal modal = Modal.NONE;
    private Profile editing;
    private Profile modalProfile;
    private String modalText = "";
    private String modalError = "";
    private String shareCode = "";
    private boolean closeRequested;
    private boolean editDirty;
    private float open;          // open animation 0..1
    private List<Platform.KeyInfo> keyCache;
    private List<Platform.PackInfo> packCache;
    private String flash = "";
    private long flashUntil;

    private static final String[] PARTICLES = {"ALL", "DECREASED", "MINIMAL"};
    private static final String[] PARTICLE_LABELS = {"All", "Decreased", "Minimal"};
    private static final String[] GRAPHICS = {"FAST", "FANCY", "FABULOUS"};
    private static final String[] GRAPHICS_LABELS = {"Fast", "Fancy", "Fabulous"};
    private static final String[] CLOUDS = {"OFF", "FAST", "FANCY"};
    private static final String[] CLOUD_LABELS = {"Off", "Fast", "Fancy"};
    private static final int[] TARGETS = {0, 30, 60, 90, 120, 144, 165, 240, -1};
    private static final String[] TARGET_LABELS = {"Off", "30 FPS", "60 FPS", "90 FPS", "120 FPS", "144 FPS", "165 FPS", "240 FPS", "Custom"};

    public MainScreenUi(PlaceFps mod) {
        this.mod = mod;
    }

    public boolean closeRequested() { return closeRequested; }

    /** Used by the in-game self-test: shows tab 0..3 (Profiles, This place, Performance, Settings). */
    public void showTab(int i) {
        tab = Tab.values()[Math.floorMod(i, Tab.values().length)];
        sub = Sub.NONE;
        modal = Modal.NONE;
    }

    /** Used by the in-game self-test: opens the profile editor (with the smart optimizer card) for a profile. */
    public void showEditor(Profile p) {
        tab = Tab.PROFILES;
        modal = Modal.NONE;
        openEdit(p);
    }

    /** Escape pressed. Returns true if the UI handled it (the screen should stay open). */
    public boolean onEscape() {
        if (ui.isCapturing() || ui.isTyping()) return false; // Ui consumes it itself via keyPressed
        if (modal != Modal.NONE) {
            modal = Modal.NONE;
            return true;
        }
        if (sub == Sub.KEYS || sub == Sub.PACKS) {
            sub = Sub.EDIT;
            return true;
        }
        if (sub == Sub.EDIT) {
            leaveEdit();
            return true;
        }
        return false;
    }

    /** Called when the screen closes. */
    public void onClose() {
        if (sub != Sub.NONE) leaveEdit();
        mod.save();
    }

    private java.util.Map<String, String> defaultKeys;

    /** Game default key for every action (cached: the list of actions does not change while playing). */
    private java.util.Map<String, String> defaultKeys() {
        if (defaultKeys == null) {
            defaultKeys = new java.util.HashMap<>();
            for (dev.placefps.core.Platform.KeyInfo k : mod.platform.keyMappings()) defaultKeys.put(k.name, k.defaultKey);
        }
        return defaultKeys;
    }

    private Theme theme() { return new Theme(mod.config.lightTheme, mod.config.accent); }

    private void flash(String s) {
        flash = s;
        flashUntil = System.currentTimeMillis() + 2200;
    }

    // ====================================================================== render

    public void render(Gfx g, int w, int h, int mouseX, int mouseY) {
        Theme t = theme();
        ui.begin(g, t, w, h, mouseX, mouseY);
        open = ui.animate("open", 1, 9);
        // Backdrop
        g.gradient(0, 0, w, h, Theme.mul(t.backdrop, open), Theme.mul(t.backdropBottom, open));

        int pw = Math.min(w - 16, 470), ph = Math.min(h - 16, 300);
        int px = (w - pw) / 2, py = (h - ph) / 2 + Math.round((1 - open) * 10);
        Draw.shadow(g, px, py, px + pw, py + ph, 10, open);
        Draw.roundBordered(g, px, py, px + pw, py + ph, 10, Theme.mul(t.panel, Math.max(0.4f, open)), t.panelBorder);

        ui.blockInput(modal != Modal.NONE);
        int side = 104;
        drawSidebar(g, t, px, py, side, ph);
        int cx = px + side + 8, cy = py + 10, cw = pw - side - 18, ch = ph - 20;
        switch (sub) {
            case EDIT -> drawEdit(g, t, cx, cy, cw, ch);
            case KEYS -> drawKeys(g, t, cx, cy, cw, ch);
            case PACKS -> drawPacks(g, t, cx, cy, cw, ch);
            default -> {
                switch (tab) {
                    case PROFILES -> drawProfiles(g, t, cx, cy, cw, ch);
                    case PLACE -> drawPlace(g, t, cx, cy, cw, ch);
                    case PERFORMANCE -> drawPerformance(g, t, cx, cy, cw, ch);
                    case SETTINGS -> drawSettings(g, t, cx, cy, cw, ch);
                }
            }
        }
        ui.blockInput(false);
        if (modal != Modal.NONE) drawModal(g, t, w, h);
        if (System.currentTimeMillis() < flashUntil) {
            int fw = g.textWidth(flash) + 16;
            int fx = px + side + (pw - side - fw) / 2, fy = py + ph - 22;
            Draw.round(g, fx, fy, fx + fw, fy + 16, 8, t.accent);
            Draw.textCentered(g, flash, fx + fw / 2, fy + 4, t.onAccent);
        }
        ui.end();
    }

    private void drawSidebar(Gfx g, Theme t, int px, int py, int side, int ph) {
        Draw.round(g, px + 1, py + 1, px + side, py + ph - 1, 9, t.light ? 0x0A000000 : 0x14000000);
        // Logo mark: gauge icon on an accent tile
        Draw.round(g, px + 10, py + 10, px + 26, py + 26, 4, t.accent);
        Icons.GAUGE.draw(g, px + 14, py + 14, 1, t.onAccent);
        g.text(PlaceFps.NAME, px + 31, py + 14, t.text, false);

        Tab[] tabs = Tab.values();
        String[] names = {"Profiles", "This place", "Performance", "Settings"};
        Icons.Icon[] icons = {Icons.PROFILES, Icons.PIN, Icons.CHART, Icons.GEAR};
        int y = py + 38;
        for (int i = 0; i < tabs.length; i++) {
            boolean selected = tab == tabs[i] && sub == Sub.NONE || tab == tabs[i] && sub != Sub.NONE;
            boolean hot = ui.over(px + 6, y, px + side - 6, y + 20);
            float sv = ui.animate("tab" + i, selected ? 1 : 0, 14);
            float hv = ui.animate("tabh" + i, hot ? 1 : 0, 14);
            if (hv > 0.01f && sv < 0.99f) Draw.round(g, px + 6, y, px + side - 6, y + 20, 5, Theme.mul(t.fieldHover, hv * (1 - sv)));
            if (sv > 0.01f) {
                Draw.round(g, px + 6, y, px + side - 6, y + 20, 5, Theme.mul(t.accentSoft, sv));
                Draw.round(g, px + 6, y + 5, px + 8, y + 15, 1, Theme.mul(t.accent, sv));
            }
            int col = Theme.mix(t.textDim, t.text, Math.max(sv, hv));
            icons[i].draw(g, px + 14, y + 6, 1, selected ? t.accent : col);
            g.text(names[i], px + 28, y + 6, col, false);
            if (ui.clicked(px + 6, y, px + side - 6, y + 20)) {
                if (sub != Sub.NONE) leaveEdit();
                tab = tabs[i];
            }
            y += 23;
        }

        // Active profile + undo at the bottom
        Profile active = mod.activeProfile();
        int by = py + ph - 58;
        g.text("Active", px + 12, by, t.textFaint, false);
        g.text(g.trim(active != null ? active.name : "None", side - 22), px + 12, by + 11, active != null ? t.text : t.textDim, false);
        if (ui.button("undo", px + 8, py + ph - 30, side - 16, 20, "Undo", Icons.UNDO, Ui.Style.NORMAL)) {
            if (mod.undo()) flash("Restored previous settings");
            else flash("Nothing to undo");
        }
        if (!mod.canUndo() && ui.over(px + 8, py + ph - 30, px + side - 8, py + ph - 10)) ui.tooltip("Nothing to undo yet");
    }

    private void header(Gfx g, Theme t, int x, int y, String title, String subtitle) {
        Draw.bigText(g, title, x, y, 1.5f, t.text);
        if (subtitle != null) g.text(subtitle, x, y + 16, t.textDim, false);
    }

    // ====================================================================== profiles tab

    private void drawProfiles(Gfx g, Theme t, int x, int y, int w, int h) {
        header(g, t, x, y, "Profiles", "Click a card to edit. Apply switches now.");
        if (ui.button("import", x + w - 62, y, 62, 18, "Import", Icons.IMPORT, Ui.Style.NORMAL)) {
            modal = Modal.IMPORT;
            modalText = "";
            modalError = "";
            ui.focus("modal-text");
        }
        if (ui.button("savecur", x + w - 160, y, 94, 18, "Save current", Icons.PLUS, Ui.Style.PRIMARY)) {
            modal = Modal.NEW_PROFILE;
            modalText = "My profile";
            modalError = "";
            ui.focus("modal-text");
        }
        int top = y + 30;
        List<Profile> list = mod.config.profiles;
        int gap = 6;
        int cardW = (w - gap) / 2, cardH = 64;
        int rows = (list.size() + 1) / 2;
        int content = rows * (cardH + gap);
        int off = ui.beginScroll("profiles", x, top, x + w, y + h, content);
        for (int i = 0; i < list.size(); i++) {
            Profile p = list.get(i);
            int cx = x + (i % 2) * (cardW + gap);
            int cy = top + (i / 2) * (cardH + gap) - off;
            if (cy > y + h || cy + cardH < top) continue;
            drawCard(g, t, p, cx, cy, cardW, cardH);
        }
        ui.endScroll();
    }

    private void drawCard(Gfx g, Theme t, Profile p, int x, int y, int w, int h) {
        boolean active = p.id.equals(mod.config.activeProfile);
        boolean hot = ui.over(x, y, x + w, y + h);
        float hv = ui.animate("card" + p.id, hot ? 1 : 0, 14);
        int lift = Math.round(hv * 1.5f);
        y -= lift;
        if (hv > 0.01f) Draw.shadow(g, x, y, x + w, y + h, 7, hv);
        int border = active ? t.accent : Theme.mix(t.cardBorder, Theme.withAlpha(t.accent, 0x80), hv);
        Draw.roundBordered(g, x, y, x + w, y + h, 7, Theme.mix(t.card, t.cardHover, hv), border);

        g.text(g.trim(p.name, w - 60), x + 8, y + 7, t.text, false);
        if (active) {
            int bw = g.textWidth("ACTIVE") + 8;
            Draw.round(g, x + w - bw - 6, y + 5, x + w - 6, y + 16, 5, t.accentSoft);
            g.text("ACTIVE", x + w - bw - 2, y + 7, t.accent, false);
        } else if (p.builtIn) {
            g.text("Built-in", x + w - g.textWidth("Built-in") - 8, y + 7, t.textFaint, false);
        }
        Settings s = p.settings;
        String target = p.targetFps > 0 ? "Target " + p.targetFps + " FPS" : "No FPS target";
        g.text(target, x + 8, y + 20, t.textDim, false);
        String rd = "Render " + n(s.renderDistance) + "  Ent " + pct(s.entityDistance);
        g.text(g.trim(rd, w - 16), x + 8, y + 30, t.textDim, false);
        g.text(g.trim(keySummary(p), w - 16), x + 8, y + 40, t.textFaint, false);

        int by = y + h - 17, bx = x + 4;
        if (ui.iconButton("apply" + p.id, bx, by, 14, Icons.PLAY, "Apply now", false)) {
            mod.applyProfile(p, true, "Manual");
            flash("Applied " + p.name);
        }
        if (ui.iconButton("edit" + p.id, bx + 16, by, 14, Icons.EDIT, "Edit", false)) openEdit(p);
        if (ui.iconButton("dup" + p.id, bx + 32, by, 14, Icons.COPY, "Duplicate", false)) {
            Profile d = mod.duplicate(p);
            flash("Created " + d.name);
        }
        if (ui.iconButton("share" + p.id, bx + 48, by, 14, Icons.SHARE, "Share as code", false)) {
            shareCode = ShareCodes.export(p);
            modalProfile = p;
            modal = Modal.SHARE;
        }
        if (!p.builtIn && ui.iconButton("del" + p.id, bx + 64, by, 14, Icons.TRASH, "Delete", true)) {
            modalProfile = p;
            modal = Modal.CONFIRM_DELETE;
        }
        if (ui.clicked(x, y, x + w, y + h)) openEdit(p);
    }

    private String keySummary(Profile p) {
        if (keyCache == null) keyCache = mod.platform.keyMappings();
        int changed = 0;
        for (Platform.KeyInfo k : keyCache) {
            String v = p.settings.keybinds.get(k.name);
            if (v != null && !v.equals(k.defaultKey)) changed++;
        }
        int conflicts = KeyConflicts.find(p.settings.keybinds, defaultKeys()).size();
        String s = changed == 0 ? "Default keybinds" : changed + " key" + (changed == 1 ? "" : "s") + " changed";
        return conflicts > 0 ? s + ", " + conflicts + " conflict" + (conflicts == 1 ? "" : "s") : s;
    }

    private static String n(Integer v) { return v == null ? "-" : String.valueOf(v); }

    private static String pct(Double v) { return v == null ? "-" : Math.round(v * 100) + "%"; }

    // ====================================================================== edit profile

    private void openEdit(Profile p) {
        editing = p;
        editDirty = false;
        sub = Sub.EDIT;
        ui.resetScroll("edit");
        keyCache = mod.platform.keyMappings();
    }

    private void leaveEdit() {
        if (editing != null && editDirty) {
            mod.profileEdited(editing, true);
            flash("Saved " + editing.name);
        }
        sub = Sub.NONE;
        editing = null;
        editDirty = false;
    }

    private void changed() { editDirty = true; }

    private void drawEdit(Gfx g, Theme t, int x, int y, int w, int h) {
        Profile p = editing;
        if (p == null) {
            sub = Sub.NONE;
            return;
        }
        if (ui.iconButton("back", x, y + 1, 16, Icons.BACK, "Back", false)) {
            leaveEdit();
            return;
        }
        String name = ui.textField("pname", x + 20, y, w - 120, 18, p.name, "Profile name", 32);
        if (!name.equals(p.name) && !name.isBlank()) {
            p.name = name;
            changed();
        }
        if (ui.button("applynow", x + w - 94, y, 94, 18, "Save and apply", Icons.CHECK, Ui.Style.PRIMARY)) {
            mod.profileEdited(p, false);
            mod.applyProfile(p, true, "Manual");
            editDirty = false;
            flash("Applied " + p.name);
        }
        Settings s = p.settings;
        int top = y + 24;
        int rowH = 20;
        List<Runnable> rows = new ArrayList<>();
        int content = 0;
        // compute content height roughly: sections + rows
        int[] layout = {0};
        int off = ui.beginScroll("edit", x, top, x + w, y + h, editContentHeight(s));
        int ry = top - off;
        int lx = x + 4, ctl = x + w - 150, cw = 140;

        ry = optimizerCard(g, t, "editopt", x, ry + 2, w, p, false) + 6;
        ry = section(g, t, "Performance", x, ry);
        ry = row(g, t, "Target FPS", lx, ry, w, () -> {});
        int ti = targetIndex(p.targetFps);
        int nti = ui.cycle("target", ctl, ry - rowH + 4, cw, 14, TARGET_LABELS, ti);
        if (nti != ti) {
            p.targetFps = TARGETS[nti] == -1 ? Math.max(30, p.targetFps == 0 ? 75 : p.targetFps + 1) : TARGETS[nti];
            if (TARGETS[nti] == -1 && targetIndex(p.targetFps) != TARGETS.length - 1) p.targetFps = 75;
            changed();
        }
        if (targetIndex(p.targetFps) == TARGETS.length - 1) {
            ry = row(g, t, "Custom target", lx, ry, w, () -> {});
            int v = (int) ui.slider("ctarget", ctl, ry - rowH + 4, cw - 34, p.targetFps, 20, 500, 5);
            if (v != p.targetFps) {
                p.targetFps = v;
                changed();
            }
            g.text(v + "", ctl + cw - 28, ry - rowH + 6, t.textDim, false);
        }
        ry = row(g, t, "Auto-tune to target", lx, ry, w, () -> {});
        boolean at = ui.toggle("autotune", ctl, ry - rowH + 5, p.autoTune);
        if (at != p.autoTune) {
            p.autoTune = at;
            changed();
        }
        ry = sliderRow(g, t, "Max FPS", "maxfps", lx, ctl, cw, ry, s.maxFps == null ? 260 : s.maxFps, 10, 260, 10,
                v -> v >= 260 ? "Unlimited" : (int) v + "", v -> s.maxFps = (int) v);
        ry = row(g, t, "VSync", lx, ry, w, () -> {});
        boolean vs = ui.toggle("vsync", ctl, ry - rowH + 5, Boolean.TRUE.equals(s.vsync));
        if (vs != Boolean.TRUE.equals(s.vsync)) {
            s.vsync = vs;
            changed();
        }
        ry = sliderRow(g, t, "Render distance", "rd", lx, ctl, cw, ry, s.renderDistance == null ? 12 : s.renderDistance, 2, 32, 1,
                v -> (int) v + " chunks", v -> s.renderDistance = (int) v);
        ry = sliderRow(g, t, "Entity distance", "ed", lx, ctl, cw, ry, s.entityDistance == null ? 1.0 : s.entityDistance, 0.5, 5.0, 0.25,
                v -> Math.round(v * 100) + "%", v -> s.entityDistance = v);
        ry = cycleRow(g, t, "Particles", "particles", lx, ctl, cw, ry, PARTICLES, PARTICLE_LABELS, s.particles, v -> s.particles = v);
        ry = cycleRow(g, t, "Graphics", "graphics", lx, ctl, cw, ry, GRAPHICS, GRAPHICS_LABELS, s.graphics, v -> s.graphics = v);
        ry = cycleRow(g, t, "Clouds", "clouds", lx, ctl, cw, ry, CLOUDS, CLOUD_LABELS, s.clouds, v -> s.clouds = v);

        ry = section(g, t, "Display and controls", x, ry + 4);
        ry = sliderRow(g, t, "Brightness", "gamma", lx, ctl, cw, ry, s.brightness == null ? 0.5 : s.brightness, 0, 1, 0.01,
                v -> Math.round(v * 100) + "%", v -> s.brightness = v);
        ry = sliderRow(g, t, "FOV", "fov", lx, ctl, cw, ry, s.fov == null ? 70 : s.fov, 30, 110, 1,
                v -> (int) v + "", v -> s.fov = (int) v);
        ry = sliderRow(g, t, "Mouse sensitivity", "sens", lx, ctl, cw, ry, s.sensitivity == null ? 0.5 : s.sensitivity, 0, 1, 0.005,
                v -> Math.round(v * 200) + "%", v -> s.sensitivity = v);
        ry = sliderRow(g, t, "GUI scale", "gui", lx, ctl, cw, ry, s.guiScale == null ? 0 : s.guiScale, 0, 6, 1,
                v -> v < 1 ? "Auto" : (int) v + "", v -> s.guiScale = (int) v);
        ry = sliderRow(g, t, "Chat scale", "chat", lx, ctl, cw, ry, s.chatScale == null ? 1 : s.chatScale, 0, 1, 0.01,
                v -> Math.round(v * 100) + "%", v -> s.chatScale = v);

        ry = section(g, t, "Sound", x, ry + 4);
        for (Map.Entry<String, Double> e : new ArrayList<>(s.volumes.entrySet())) {
            String key = e.getKey();
            ry = sliderRow(g, t, soundLabel(key), "vol" + key, lx, ctl, cw, ry, e.getValue(), 0, 1, 0.01,
                    v -> Math.round(v * 100) + "%", v -> s.volumes.put(key, v));
        }

        ry = section(g, t, "Resource packs", x, ry + 4);
        ry = row(g, t, s.resourcePacks == null ? "Packs are not changed" : s.resourcePacks.size() + " pack" + (s.resourcePacks.size() == 1 ? "" : "s") + " selected", lx, ry, w, () -> {});
        if (ui.button("packs", ctl, ry - rowH + 3, 68, 15, "Choose", null, Ui.Style.NORMAL)) {
            if (s.resourcePacks == null) s.resourcePacks = new ArrayList<>(mod.platform.capture().resourcePacks);
            packCache = mod.platform.resourcePacks();
            sub = Sub.PACKS;
            changed();
        }
        if (ui.button("packsnone", ctl + 72, ry - rowH + 3, 68, 15, s.resourcePacks == null ? "Keep" : "Don't change", null, Ui.Style.GHOST)) {
            s.resourcePacks = null;
            changed();
        }

        ry = section(g, t, "Shaders", x, ry + 4);
        if (mod.platform.irisInstalled()) {
            String[] opts = {"Don't change", "On", "Off"};
            int si = s.shadersEnabled == null ? 0 : s.shadersEnabled ? 1 : 2;
            ry = row(g, t, "Iris shaders", lx, ry, w, () -> {});
            int nsi = ui.cycle("shaders", ctl, ry - rowH + 4, cw, 14, opts, si);
            if (nsi != si) {
                s.shadersEnabled = nsi == 0 ? null : nsi == 1;
                changed();
            }
        } else {
            ry = row(g, t, "Iris is not installed, shaders are left alone", lx, ry, w, () -> {});
        }

        ry = section(g, t, "Keybinds", x, ry + 4);
        ry = row(g, t, keySummary(p), lx, ry, w, () -> {});
        if (ui.button("editkeys", ctl, ry - rowH + 3, cw, 15, "Edit keybinds", Icons.KEYBOARD, Ui.Style.NORMAL)) {
            keyCache = mod.platform.keyMappings();
            sub = Sub.KEYS;
            ui.resetScroll("keys");
        }

        ry = section(g, t, "Tools", x, ry + 4);
        ry = row(g, t, "Copy my current game settings in", lx, ry, w, () -> {});
        if (ui.button("copycur", ctl, ry - rowH + 3, cw, 15, "Copy current settings", Icons.COPY, Ui.Style.NORMAL)) {
            Settings cur = mod.platform.capture();
            if (!mod.platform.irisInstalled()) cur.shadersEnabled = s.shadersEnabled;
            p.settings = cur;
            changed();
            flash("Copied current settings");
        }
        ui.endScroll();
    }

    private int editContentHeight(Settings s) {
        int rows = 12 + 5 + s.volumes.size() + 1 + 1 + 1 + 1 + (editing != null && targetIndex(editing.targetFps) == TARGETS.length - 1 ? 1 : 0);
        return rows * 20 + 7 * 22 + 12 + (editing != null ? optimizerCardHeight(editing) + 8 : 0);
    }

    private static int targetIndex(int target) {
        for (int i = 0; i < TARGETS.length; i++) if (TARGETS[i] == target) return i;
        return TARGETS.length - 1;
    }

    private int section(Gfx g, Theme t, String title, int x, int y) {
        g.text(title.toUpperCase(Locale.ROOT), x + 4, y + 8, t.accent, false);
        g.fill(x + 8 + g.textWidth(title.toUpperCase(Locale.ROOT)), y + 12, x + 300, y + 13, Theme.withAlpha(t.text, 0x14));
        return y + 22;
    }

    private int row(Gfx g, Theme t, String label, int x, int y, int w, Runnable r) {
        g.text(g.trim(label, w - 160), x, y + 5, t.textDim, false);
        return y + 20;
    }

    private interface Fmt { String f(double v); }

    private interface Set { void s(double v); }

    private interface SetS { void s(String v); }

    private int sliderRow(Gfx g, Theme t, String label, String id, int lx, int ctl, int cw, int y, double value,
                          double min, double max, double step, Fmt fmt, Set set) {
        g.text(label, lx, y + 5, t.textDim, false);
        double nv = ui.slider(id, ctl, y + 4, cw - 46, value, min, max, step);
        String shown = fmt.f(nv);
        g.text(shown, ctl + cw - g.textWidth(shown), y + 6, t.text, false);
        if (Math.abs(nv - value) > 1e-9) {
            set.s(nv);
            changed();
        }
        return y + 20;
    }

    private int cycleRow(Gfx g, Theme t, String label, String id, int lx, int ctl, int cw, int y, String[] values, String[] labels,
                         String current, SetS set) {
        g.text(label, lx, y + 5, t.textDim, false);
        int idx = 0;
        for (int i = 0; i < values.length; i++) if (values[i].equals(current)) idx = i;
        int ni = ui.cycle(id, ctl, y + 3, cw, 14, labels, idx);
        if (ni != idx) {
            set.s(values[ni]);
            changed();
        }
        return y + 20;
    }

    private static String soundLabel(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        return switch (k) {
            case "master" -> "Master volume";
            case "music" -> "Music";
            case "record" -> "Jukebox / note blocks";
            case "weather" -> "Weather";
            case "block" -> "Blocks";
            case "hostile" -> "Hostile creatures";
            case "neutral" -> "Friendly creatures";
            case "player" -> "Players";
            case "ambient" -> "Ambient";
            case "voice" -> "Voice";
            case "ui" -> "Interface";
            default -> Character.toUpperCase(k.charAt(0)) + k.substring(1);
        };
    }

    // ====================================================================== keybinds

    private void drawKeys(Gfx g, Theme t, int x, int y, int w, int h) {
        Profile p = editing;
        if (p == null) {
            sub = Sub.NONE;
            return;
        }
        if (ui.iconButton("kback", x, y + 1, 16, Icons.BACK, "Back", false)) {
            sub = Sub.EDIT;
            return;
        }
        g.text("Keybinds: " + g.trim(p.name, w - 200), x + 20, y + 5, t.text, false);
        if (ui.button("kcopy", x + w - 166, y, 92, 18, "Copy Controls", Icons.COPY, Ui.Style.NORMAL)) {
            p.settings.keybinds = new LinkedHashMap<>(mod.platform.capture().keybinds);
            changed();
            flash("Copied keys from Controls");
        }
        if (ui.button("kreset", x + w - 70, y, 70, 18, "Defaults", Icons.UNDO, Ui.Style.GHOST)) {
            for (Platform.KeyInfo k : keyCache) p.settings.keybinds.put(k.name, k.defaultKey);
            changed();
            flash("Reset to defaults");
        }
        List<List<String>> conflicts = KeyConflicts.find(p.settings.keybinds, defaultKeys());
        int top = y + 24;
        if (!conflicts.isEmpty()) {
            Draw.round(g, x, top, x + w, top + 16, 5, Theme.withAlpha(t.warn, 0x2A));
            Icons.WARN.draw(g, x + 5, top + 4, 1, t.warn);
            g.text(conflicts.size() + " key conflict" + (conflicts.size() == 1 ? "" : "s") + ": shown in red below", x + 18, top + 4, t.warn, false);
            top += 20;
        }
        int rowH = 18;
        String lastCat = null;
        int rowsCount = keyCache.size();
        int cats = 0;
        for (Platform.KeyInfo k : keyCache) if (!k.category.equals(lastCat)) {
            cats++;
            lastCat = k.category;
        }
        lastCat = null;
        int off = ui.beginScroll("keys", x, top, x + w, y + h, rowsCount * rowH + cats * 16);
        int ry = top - off;
        for (Platform.KeyInfo k : keyCache) {
            if (!k.category.equals(lastCat)) {
                lastCat = k.category;
                if (ry > top - 20 && ry < y + h) g.text(k.category, x + 4, ry + 5, t.accent, false);
                ry += 16;
            }
            if (ry > top - rowH && ry < y + h) {
                String bound = p.settings.keybinds.getOrDefault(k.name, k.boundKey);
                boolean conflict = !KeyConflicts.using(p.settings.keybinds, bound, k.name, defaultKeys()).isEmpty();
                g.text(g.trim(k.label, w - 140), x + 8, ry + 5, t.textDim, false);
                String id = "key:" + k.name;
                String cap = ui.takeCaptured(id);
                if (cap != null) {
                    p.settings.keybinds.put(k.name, cap);
                    bound = cap;
                    changed();
                }
                boolean capturing = ui.capturing(id);
                String label = capturing ? "> Press a key <" : mod.platform.keyDisplayName(bound);
                int bx = x + w - 124, bw = 100;
                boolean hot = ui.over(bx, ry + 1, bx + bw, ry + 16);
                float hv = ui.animate(id + "#h", hot || capturing ? 1 : 0, 14);
                int bg = capturing ? t.accentSoft : Theme.mix(t.field, t.fieldHover, hv);
                Draw.round(g, bx, ry + 1, bx + bw, ry + 16, 4, bg);
                if (conflict && !capturing) Draw.round(g, bx, ry + 14, bx + bw, ry + 16, 1, t.danger);
                Draw.textCentered(g, g.trim(label, bw - 8), bx + bw / 2, ry + 5, conflict && !capturing ? t.danger : capturing ? t.accent : t.text);
                if (conflict && hot) ui.tooltip("Also used by: " + String.join(", ", labelsFor(KeyConflicts.using(p.settings.keybinds, bound, k.name, defaultKeys()))));
                if (ui.clicked(bx, ry + 1, bx + bw, ry + 16)) ui.startCapture(id);
                if (ui.iconButton("kr" + k.name, x + w - 20, ry + 1, 15, Icons.UNDO, "Reset to default", false)) {
                    p.settings.keybinds.put(k.name, k.defaultKey);
                    changed();
                }
            }
            ry += rowH;
        }
        ui.endScroll();
    }

    private List<String> labelsFor(List<String> names) {
        List<String> out = new ArrayList<>();
        for (String n : names) {
            String label = n;
            for (Platform.KeyInfo k : keyCache) if (k.name.equals(n)) label = k.label;
            out.add(label);
        }
        return out;
    }

    // ====================================================================== packs

    private void drawPacks(Gfx g, Theme t, int x, int y, int w, int h) {
        Profile p = editing;
        if (p == null || p.settings.resourcePacks == null) {
            sub = Sub.EDIT;
            return;
        }
        if (ui.iconButton("pback", x, y + 1, 16, Icons.BACK, "Back", false)) {
            sub = Sub.EDIT;
            return;
        }
        g.text("Resource packs: " + g.trim(p.name, w - 150), x + 20, y + 5, t.text, false);
        g.text("Packs only reload when the list actually changes.", x, y + 20, t.textFaint, false);
        List<String> sel = p.settings.resourcePacks;
        int top = y + 34, rowH = 20;
        int off = ui.beginScroll("packs", x, top, x + w, y + h, packCache.size() * rowH);
        int ry = top - off;
        for (Platform.PackInfo pack : packCache) {
            boolean on = sel.contains(pack.id) || pack.required;
            int order = sel.indexOf(pack.id);
            Draw.round(g, x, ry + 1, x + w, ry + rowH - 1, 5, on ? t.accentSoft : t.field);
            g.text(g.trim(pack.title, w - 70), x + 8, ry + 6, on ? t.text : t.textDim, false);
            if (order >= 0) g.text("#" + (order + 1), x + w - 56, ry + 6, t.textFaint, false);
            if (pack.required) {
                g.text("Required", x + w - 56, ry + 6, t.textFaint, false);
            } else {
                boolean nv = ui.toggle("pk" + pack.id, x + w - 28, ry + 4, on);
                if (nv != on) {
                    if (nv) sel.add(pack.id);
                    else sel.remove(pack.id);
                    changed();
                }
            }
            ry += rowH;
        }
        ui.endScroll();
    }

    // ====================================================================== place tab

    private void drawPlace(Gfx g, Theme t, int x, int y, int w, int h) {
        header(g, t, x, y, "This place", "Pick which profile switches on by itself here.");
        Place pl = mod.place();
        int top = y + 32;
        Draw.roundBordered(g, x, top, x + w, top + 32, 7, t.card, t.cardBorder);
        Icons.PIN.draw(g, x + 8, top + 12, 1, t.accent);
        String where = pl.kind == Place.Kind.NONE ? "Not in a world" : (pl.kind == Place.Kind.SERVER ? "Server: " : "World: ") + pl.id;
        g.text(g.trim(where, w - 30), x + 22, top + 7, t.text, false);
        String dim = pl.dimension == null ? "Join a world or server to bind profiles" : "Dimension: " + Place.prettyDimension(pl.dimension);
        g.text(g.trim(dim, w - 30), x + 22, top + 18, t.textDim, false);

        List<Profile> profiles = mod.config.profiles;
        String[] options = new String[profiles.size() + 1];
        options[0] = "No profile";
        for (int i = 0; i < profiles.size(); i++) options[i + 1] = profiles.get(i).name;

        int off = ui.beginScroll("place", x, top + 38, x + w, y + h, 4 * 26 + 30 + (mod.config.bindings.size() + 1) * 18 + 20 + 40);
        int ry = top + 38 - off;
        if (pl.kind != Place.Kind.NONE) {
            ry = bindRow(g, t, x, ry, w, pl.kind == Place.Kind.SERVER ? "This server" : "This world", pl.baseKey(), options, profiles);
            if (pl.dimensionKey() != null) {
                ry = bindRow(g, t, x, ry, w, "Here, only in " + Place.prettyDimension(pl.dimension), pl.dimensionKey(), options, profiles);
                ry = bindRow(g, t, x, ry, w, Place.prettyDimension(pl.dimension) + " everywhere", pl.anyDimensionKey(), options, profiles);
            }
            String match = mod.matchingBindingKey(pl);
            g.text(match == null ? "No binding matches here yet." : "Using: " + describeKey(match), x + 4, ry + 4, t.textFaint, false);
            ry += 18;
            if (pl.kind == Place.Kind.SERVER) {
                Draw.roundBordered(g, x, ry, x + w, ry + 34, 6, t.card, t.cardBorder);
                Icons.GAUGE.draw(g, x + 8, ry + 7, 1, t.accent);
                dev.placefps.core.ServerDetector.Guess d = mod.detected != null ? mod.detected : mod.lastGuess;
                String type = !mod.config.detect.enabled ? "Server type detect is off (Settings)"
                        : d == null || d.kind == dev.placefps.core.ServerDetector.Kind.UNKNOWN ? "Server type: not sure yet"
                        : "Server type: " + d.kind.label;
                g.text(g.trim(type, w - 30), x + 22, ry + 7, t.text, false);
                String sub = match != null ? "Your pick above wins over detection here."
                        : d == null ? "Checks the scoreboard every few seconds." : "Hint: " + d.reason;
                g.text(g.trim(sub, w - 30), x + 22, ry + 19, t.textDim, false);
                ry += 40;
            }
        }
        // Fallback
        g.text("When nothing matches", x + 4, ry + 5, t.textDim, false);
        int fi = 0;
        for (int i = 0; i < profiles.size(); i++) if (profiles.get(i).id.equals(mod.config.fallbackProfile)) fi = i + 1;
        int nfi = ui.cycle("fallback", x + w - 150, ry + 2, 150, 15, options, fi);
        if (nfi != fi) {
            mod.config.fallbackProfile = nfi == 0 ? "" : profiles.get(nfi - 1).id;
            mod.save();
        }
        ry += 26;
        g.text("ALL BINDINGS", x + 4, ry, t.accent, false);
        ry += 14;
        if (mod.config.bindings.isEmpty()) {
            g.text("None yet.", x + 4, ry + 3, t.textFaint, false);
        }
        for (Map.Entry<String, String> e : new ArrayList<>(mod.config.bindings.entrySet())) {
            Profile bp = mod.config.profile(e.getValue());
            g.text(g.trim(describeKey(e.getKey()), w - 140), x + 8, ry + 4, t.textDim, false);
            g.text(g.trim(bp == null ? "?" : bp.name, 100), x + w - 124, ry + 4, t.text, false);
            if (ui.iconButton("unbind" + e.getKey(), x + w - 18, ry, 15, Icons.CLOSE, "Remove", true)) {
                mod.bind(e.getKey(), null);
            }
            ry += 18;
        }
        ui.endScroll();
    }

    private int bindRow(Gfx g, Theme t, int x, int y, int w, String label, String key, String[] options, List<Profile> profiles) {
        Draw.round(g, x, y, x + w, y + 22, 6, t.field);
        g.text(g.trim(label, w - 260), x + 8, y + 7, t.text, false);
        String bound = mod.config.bindings.get(key);
        int idx = 0;
        for (int i = 0; i < profiles.size(); i++) if (profiles.get(i).id.equals(bound)) idx = i + 1;
        int ni = ui.cycle("bind" + key, x + w - 236, y + 4, 120, 14, options, idx);
        if (ni != idx) mod.bind(key, ni == 0 ? null : profiles.get(ni - 1));
        Profile active = mod.activeProfile();
        String btn = active == null ? "Use active profile" : "Use " + active.name + " here";
        if (ui.button("use" + key, x + w - 112, y + 3, 108, 16, btn, Icons.LINK, Ui.Style.PRIMARY)) {
            if (active != null) {
                mod.bind(key, active);
                flash(active.name + " will switch on here");
            } else {
                flash("Apply a profile first");
            }
        }
        return y + 26;
    }

    private static String describeKey(String key) {
        StringBuilder sb = new StringBuilder();
        for (String part : key.split("\\|")) {
            if (sb.length() > 0) sb.append(" / ");
            if (part.startsWith("server:")) sb.append("Server ").append(part.substring(7));
            else if (part.startsWith("world:")) sb.append("World ").append(part.substring(6));
            else if (part.startsWith("dim:")) sb.append(Place.prettyDimension(part.substring(4)));
            else sb.append(part);
        }
        if (key.startsWith("dim:")) sb.append(" (everywhere)");
        return sb.toString();
    }

    // ====================================================================== performance tab

    private String perfOptProfile = "";

    private void drawPerformance(Gfx g, Theme t, int x, int y, int w, int h) {
        header(g, t, x, y, "Performance", mod.live.status());
        Config c = mod.config;
        int top = y + 32;
        int gh = Math.min(84, h / 3);
        int target = mod.effectiveTarget();
        Draw.fpsGraph(g, t, mod.meter, x, top, x + w, top + gh, target, true);
        // stats strip
        int sy = top + gh + 4;
        stat(g, t, x, sy, "Now", Math.round(mod.meter.current()));
        stat(g, t, x + w / 4, sy, "Average", Math.round(mod.meter.average(40)));
        stat(g, t, x + w / 2, sy, "1% low", Math.round(mod.meter.low()));
        statText(g, t, x + 3 * w / 4, sy, "Target", target > 0 ? target + "" : "Off");

        Profile optP = c.profile(perfOptProfile);
        if (optP == null) optP = mod.activeProfile() != null ? mod.activeProfile() : c.profiles.get(0);
        perfOptProfile = optP.id;
        int off = ui.beginScroll("perf", x, sy + 26, x + w, y + h, 6 * 22 + 30 + c.optimizer.report.size() * 11 + 40 + optimizerCardHeight(optP) + 26);
        int ry = sy + 26 - off;
        int ctl = x + w - 150;
        // which profile to optimize
        g.text("Optimize profile", x + 4, ry + 5, t.textDim, false);
        String[] names = new String[c.profiles.size()];
        int pi = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = c.profiles.get(i).name;
            if (c.profiles.get(i).id.equals(optP.id)) pi = i;
        }
        int npi = ui.cycle("perf-optprof", ctl, ry + 3, 150, 14, names, pi);
        if (npi != pi) perfOptProfile = c.profiles.get(npi).id;
        ry += 20;
        ry = optimizerCard(g, t, "perfopt", x, ry, w, optP, true) + 8;
        g.text("Lag-spike saver", x + 4, ry + 5, t.textDim, false);
        boolean ls = ui.toggle("lagsaver", ctl, ry + 4, c.lagSaver.enabled);
        String[] strengths = {"Gentle", "Normal", "Strong"};
        int st = ui.cycle("lagstr", ctl + 30, ry + 3, 120, 14, strengths, c.lagSaver.strength);
        if (ls != c.lagSaver.enabled || st != c.lagSaver.strength) {
            c.lagSaver.enabled = ls;
            c.lagSaver.strength = st;
            mod.save();
            mod.syncLiveConfig();
        }
        ry += 22;
        g.text("FPS graph on HUD", x + 4, ry + 5, t.textDim, false);
        boolean hud = ui.toggle("hudgraph", ctl, ry + 4, c.hudGraph);
        String[] corners = {"Top left", "Top right", "Bottom left", "Bottom right"};
        String[] cornerIds = {"TOP_LEFT", "TOP_RIGHT", "BOTTOM_LEFT", "BOTTOM_RIGHT"};
        int ci = 0;
        for (int i = 0; i < cornerIds.length; i++) if (cornerIds[i].equals(c.hudCorner)) ci = i;
        int nci = ui.cycle("hudcorner", ctl + 30, ry + 3, 120, 14, corners, ci);
        if (hud != c.hudGraph || nci != ci) {
            c.hudGraph = hud;
            c.hudCorner = cornerIds[nci];
            mod.save();
        }
        ry += 24;
        g.text("PlaceFPS itself uses " + String.format(Locale.ROOT, "%.3f", mod.ownCostMs()) + " ms per frame", x + 4, ry + 2, t.textFaint, false);
        ry += 12;
        g.text(mod.lastCompare.isEmpty() ? "Switch profiles while playing to see a measured before/after FPS."
                : "Last measured switch: " + mod.lastCompare, x + 4, ry + 2, mod.lastCompare.isEmpty() ? t.textFaint : t.good, false);
        ry += 18;
        g.text("FIRST-RUN DEFAULTS", x + 4, ry, t.accent, false);
        ry += 12;
        g.text("Nothing about your PC ever leaves your computer.", x + 4, ry + 2, t.textFaint, false);
        ry += 14;
        g.text("Auto-pick built-in profile values", x + 4, ry + 5, t.textDim, false);
        boolean oe = ui.toggle("optim", ctl, ry + 4, c.optimizer.enabled);
        if (oe != c.optimizer.enabled) {
            c.optimizer.enabled = oe;
            mod.save();
        }
        if (ui.button("rerun", ctl + 30, ry + 2, 120, 16, "Run again", Icons.UNDO, Ui.Style.NORMAL)) {
            mod.rerunOptimizer();
            flash("Optimizer updated untouched profiles");
        }
        ry += 22;
        for (String line : c.optimizer.report) {
            g.text(g.trim(line, w - 12), x + 8, ry, t.textDim, false);
            ry += 11;
        }
        g.text("Profiles you edited are never changed by the optimizer.", x + 8, ry + 4, t.textFaint, false);
        ui.endScroll();
    }

    // ---------------------------------------------------------------- smart optimizer card

    private final java.util.Map<String, dev.placefps.core.SmartOptimizer.Style> optStyles = new java.util.HashMap<>();
    private dev.placefps.core.SmartOptimizer.Result optResult;
    private String optResultFor;
    private Profile optBefore;
    private String pcLine;
    private int pcScore = -1;

    private dev.placefps.core.SmartOptimizer.Style optStyle(Profile p) {
        return optStyles.computeIfAbsent(p.id, k -> dev.placefps.core.SmartOptimizer.Style.guess(p));
    }

    private int optimizerCardHeight(Profile p) {
        int h = 74;
        if (optResult != null && p.id.equals(optResultFor)) h += 6 + Math.max(1, Math.min(8, optResult.changes.size())) * 10;
        return h;
    }

    /**
     * The "Smart optimizer" card: shows what was detected about this PC and the real FPS measured,
     * lets the player pick a style, and rewrites the profile's performance settings.
     * @param apply apply the profile right after optimizing (Performance tab); the editor only edits
     */
    private int optimizerCard(Gfx g, Theme t, String id, int x, int y, int w, Profile p, boolean apply) {
        if (pcScore < 0) {
            List<String> why = new ArrayList<>();
            pcScore = dev.placefps.core.SmartOptimizer.score(mod.hardware(), why);
            dev.placefps.core.Optimizer.Hardware hw = mod.hardware();
            pcLine = (hw.gpu == null || hw.gpu.isEmpty() ? "Unknown graphics" : hw.gpu)
                    + "  |  " + (hw.cpuCores > 0 ? hw.cpuCores + " threads" : "CPU ?")
                    + "  |  " + (hw.maxMemoryMb > 0 ? String.format(Locale.ROOT, "%.1f GB", hw.maxMemoryMb / 1024f) : "? GB") + " for MC"
                    + (hw.refreshRate > 0 ? "  |  " + hw.refreshRate + " Hz" : "");
        }
        int h = optimizerCardHeight(p);
        Draw.roundBordered(g, x, y, x + w, y + h, 6, t.card, t.cardBorder);
        Icons.GAUGE.draw(g, x + 8, y + 7, 1, t.accent);
        g.text("Smart optimizer", x + 21, y + 8, t.text, false);
        String sc = "PC score " + pcScore + "/100";
        g.text(sc, x + w - 8 - g.textWidth(sc), y + 8, pcScore >= 60 ? t.good : pcScore >= 30 ? t.accent : t.warn, false);
        g.text(g.trim(pcLine, w - 16), x + 8, y + 21, t.textDim, false);
        dev.placefps.core.SmartOptimizer.Measurement m = mod.measurement();
        String ml = m.valid()
                ? String.format(Locale.ROOT, "Real FPS measured while playing: %.0f at %d chunks", m.fps, m.renderDistance)
                : "Play for a minute so it can also use your real FPS";
        g.text(g.trim(ml, w - 16), x + 8, y + 32, t.textFaint, false);

        dev.placefps.core.SmartOptimizer.Style[] styles = dev.placefps.core.SmartOptimizer.Style.values();
        String[] labels = new String[styles.length];
        for (int i = 0; i < styles.length; i++) labels[i] = styles[i].label;
        dev.placefps.core.SmartOptimizer.Style cur = optStyle(p);
        int bw = apply ? 118 : 86;
        int si = ui.cycle(id + "-style", x + 8, y + 46, w - bw - 24, 16, labels, cur.ordinal());
        if (si != cur.ordinal()) optStyles.put(p.id, styles[si]);
        if (ui.over(x + 8, y + 46, x + w - bw - 16, y + 62)) ui.tooltip(styles[si].hint);
        if (ui.button(id + "-go", x + w - bw - 8, y + 45, bw, 18, apply ? "Optimize + apply" : "Optimize", Icons.GAUGE, Ui.Style.PRIMARY)) {
            optBefore = p.duplicate(p.name);
            optBefore.id = p.id;
            optBefore.edited = p.edited;
            optResult = mod.optimizeProfile(p, styles[si]);
            optResultFor = p.id;
            if (apply) {
                mod.applyProfile(p, true, "Optimized");
                flash("Optimized and applied " + p.name);
            } else {
                changed();
                flash(optResult.changes.isEmpty() ? "Already optimal" : "Optimized: press Save and apply to use it");
            }
        }
        g.text(g.trim(styles[si].hint, w - 16), x + 8, y + 64, t.textFaint, false);
        if (optResult != null && p.id.equals(optResultFor)) {
            int ly = y + 78;
            if (optResult.changes.isEmpty()) {
                g.text("Nothing to change, this profile already fits your PC.", x + 8, ly, t.good, false);
            } else {
                for (int i = 0; i < Math.min(8, optResult.changes.size()); i++) {
                    g.text(g.trim(optResult.changes.get(i), w - 80), x + 8, ly + i * 10, t.text, false);
                }
                if (ui.button(id + "-revert", x + w - 66, ly - 2, 58, 15, "Revert", Icons.UNDO, Ui.Style.GHOST) && optBefore != null) {
                    p.targetFps = optBefore.targetFps;
                    p.autoTune = optBefore.autoTune;
                    p.style = optBefore.style;
                    p.settings = optBefore.settings.copy();
                    optResult = null;
                    mod.save();
                    if (apply) mod.applyProfile(p, true, "Reverted");
                    flash("Reverted");
                }
            }
        }
        return y + h;
    }

    private void stat(Gfx g, Theme t, int x, int y, String label, int value) {
        statText(g, t, x, y, label, String.valueOf(value));
    }

    private void statText(Gfx g, Theme t, int x, int y, String label, String value) {
        g.text(label, x + 4, y, t.textFaint, false);
        Draw.bigText(g, value, x + 4, y + 10, 1.25f, t.text);
    }

    // ====================================================================== settings tab

    private void drawSettings(Gfx g, Theme t, int x, int y, int w, int h) {
        header(g, t, x, y, "Settings", "Saved to config/placefps.json");
        Config c = mod.config;
        int ctl = x + w - 150;
        int off = ui.beginScroll("settings", x, y + 32, x + w, y + h, 12 * 22 + 40 + 9 * 22 + 40);
        int ry = y + 32 - off;
        g.text("Auto-switch when I join", x + 4, ry + 5, t.textDim, false);
        boolean as = ui.toggle("autosw", ctl, ry + 4, c.autoSwitch);
        if (as != c.autoSwitch) {
            c.autoSwitch = as;
            mod.save();
        }
        ry += 22;
        g.text("Show profile name on switch", x + 4, ry + 5, t.textDim, false);
        boolean jt = ui.toggle("jointoast", ctl, ry + 4, c.showJoinToast);
        if (jt != c.showJoinToast) {
            c.showJoinToast = jt;
            mod.save();
        }
        ry += 22;
        g.text("Theme", x + 4, ry + 5, t.textDim, false);
        int th = ui.cycle("theme", ctl, ry + 3, 150, 14, new String[]{"Dark", "Light"}, c.lightTheme ? 1 : 0);
        if ((th == 1) != c.lightTheme) {
            c.lightTheme = th == 1;
            mod.save();
        }
        ry += 22;
        g.text("Accent colour", x + 4, ry + 5, t.textDim, false);
        for (int i = 0; i < Theme.ACCENTS.length; i++) {
            int sx = ctl + i * 25, sy = ry + 2;
            boolean sel = (c.accent & 0xFFFFFF) == (Theme.ACCENTS[i] & 0xFFFFFF);
            boolean hot = ui.over(sx, sy, sx + 18, sy + 16);
            if (sel || hot) Draw.round(g, sx - 2, sy - 2, sx + 20, sy + 18, 6, sel ? t.text : t.fieldHover);
            Draw.round(g, sx, sy, sx + 18, sy + 16, 5, Theme.ACCENTS[i]);
            if (ui.clicked(sx, sy, sx + 18, sy + 16)) {
                c.accent = Theme.ACCENTS[i];
                mod.save();
            }
        }
        ry += 28;
        ry = detectAndBatterySettings(g, t, x, ry, w, ctl);
        g.text("SWAP HOTKEY", x + 4, ry, t.accent, false);
        ry += 12;
        g.text("The swap key toggles between these two. Change the key in Controls.", x + 4, ry + 2, t.textFaint, false);
        ry += 14;
        List<Profile> profiles = c.profiles;
        String[] names = new String[profiles.size()];
        int ai = 0, bi = 0;
        for (int i = 0; i < profiles.size(); i++) {
            names[i] = profiles.get(i).name;
            if (profiles.get(i).id.equals(c.swapA)) ai = i;
            if (profiles.get(i).id.equals(c.swapB)) bi = i;
        }
        g.text("Profile A", x + 4, ry + 5, t.textDim, false);
        int nai = ui.cycle("swapa", ctl, ry + 3, 150, 14, names, ai);
        ry += 22;
        g.text("Profile B", x + 4, ry + 5, t.textDim, false);
        int nbi = ui.cycle("swapb", ctl, ry + 3, 150, 14, names, bi);
        if (nai != ai || nbi != bi) {
            c.swapA = profiles.get(nai).id;
            c.swapB = profiles.get(nbi).id;
            mod.save();
        }
        ry += 28;
        g.text("BACKUP", x + 4, ry, t.accent, false);
        ry += 14;
        g.text(mod.hasOriginalBackup() ? "Your settings from before PlaceFPS are backed up." : "No backup yet (made before the first change).",
                x + 4, ry + 5, t.textDim, false);
        ry += 20;
        if (ui.button("restore", x + 4, ry, 190, 18, "Restore original settings", Icons.UNDO, Ui.Style.DANGER)) {
            modal = Modal.CONFIRM_RESTORE;
        }
        ui.endScroll();
    }

    private int profileCycle(String id, int x, int y, String current, java.util.function.Consumer<String> set) {
        List<Profile> profiles = mod.config.profiles;
        String[] names = new String[profiles.size() + 1];
        names[0] = "Don't switch";
        int idx = 0;
        for (int i = 0; i < profiles.size(); i++) {
            names[i + 1] = profiles.get(i).name;
            if (profiles.get(i).id.equals(current)) idx = i + 1;
        }
        int n = ui.cycle(id, x, y, 150, 14, names, idx);
        if (n != idx) {
            set.accept(n == 0 ? "" : profiles.get(n - 1).id);
            mod.save();
        }
        return n;
    }

    private int detectAndBatterySettings(Gfx g, Theme t, int x, int ry, int w, int ctl) {
        Config c = mod.config;
        g.text("AUTO-DETECT SERVER TYPE", x + 4, ry, t.accent, false);
        ry += 12;
        g.text("Reads the server name, MOTD and scoreboard. Your own pick for a server wins.", x + 4, ry + 2, t.textFaint, false);
        ry += 14;
        g.text("Detect server type", x + 4, ry + 5, t.textDim, false);
        boolean de = ui.toggle("detect", ctl, ry + 4, c.detect.enabled);
        if (de != c.detect.enabled) {
            c.detect.enabled = de;
            mod.save();
        }
        ry += 22;
        g.text("PvP servers use", x + 4, ry + 5, t.textDim, false);
        profileCycle("det-pvp", ctl, ry + 3, c.detect.pvp, v -> c.detect.pvp = v);
        ry += 22;
        g.text("Survival servers use", x + 4, ry + 5, t.textDim, false);
        profileCycle("det-surv", ctl, ry + 3, c.detect.survival, v -> c.detect.survival = v);
        ry += 22;
        g.text("Creative / build servers use", x + 4, ry + 5, t.textDim, false);
        profileCycle("det-crea", ctl, ry + 3, c.detect.creative, v -> c.detect.creative = v);
        ry += 28;
        g.text("LAPTOP BATTERY", x + 4, ry, t.accent, false);
        ry += 12;
        dev.placefps.core.PlaceFps.Power pw = mod.power;
        String bs = pw == null ? "Battery status not available on this system"
                : !pw.hasBattery() ? "No battery found (desktop, or full and plugged in)"
                : "Battery " + pw.percent() + "%, " + (pw.onAC() ? "plugged in" : "on battery");
        g.text(bs, x + 4, ry + 2, t.textFaint, false);
        ry += 14;
        g.text("Switch when unplugged", x + 4, ry + 5, t.textDim, false);
        boolean be = ui.toggle("battery", ctl, ry + 4, c.battery.enabled);
        if (be != c.battery.enabled) {
            c.battery.enabled = be;
            mod.save();
        }
        ry += 22;
        g.text("On battery use", x + 4, ry + 5, t.textDim, false);
        profileCycle("bat-prof", ctl, ry + 3, c.battery.profile, v -> c.battery.profile = v);
        return ry + 28;
    }

    // ====================================================================== modals

    private int newStart = 2; // default: optimize for my PC, Balanced

    private void drawModal(Gfx g, Theme t, int w, int h) {
        float a = ui.animate("modal", 1, 14);
        g.fill(0, 0, w, h, Theme.mul(0x88000000, a));
        int mw = Math.min(w - 20, 280), mh = modal == Modal.NEW_PROFILE ? 134 : 110;
        int x = (w - mw) / 2, y = (h - mh) / 2 + Math.round((1 - a) * 8);
        Draw.shadow(g, x, y, x + mw, y + mh, 9, a);
        Draw.roundBordered(g, x, y, x + mw, y + mh, 9, t.light ? 0xFFFFFFFF : 0xFF161A21, t.panelBorder);
        switch (modal) {
            case IMPORT -> {
                Draw.bigText(g, "Import profile", x + 12, y + 10, 1.25f, t.text);
                g.text("Paste a PFPS1 code (Ctrl+V).", x + 12, y + 26, t.textDim, false);
                modalText = ui.textField("modal-text", x + 12, y + 40, mw - 24, 18, modalText, "PFPS1....", 100000);
                if (!modalError.isEmpty()) g.text(g.trim(modalError, mw - 24), x + 12, y + 62, t.danger, false);
                if (ui.button("m-ok", x + mw - 88, y + mh - 28, 76, 18, "Import", Icons.IMPORT, Ui.Style.PRIMARY)) {
                    try {
                        Profile p = mod.importProfile(modalText);
                        modal = Modal.NONE;
                        flash("Imported " + p.name);
                    } catch (IllegalArgumentException e) {
                        modalError = e.getMessage();
                    }
                }
            }
            case SHARE -> {
                Draw.bigText(g, "Share " + g.trim(modalProfile.name, 120), x + 12, y + 10, 1.25f, t.text);
                g.text("Anyone with PlaceFPS can import this code.", x + 12, y + 26, t.textDim, false);
                Draw.round(g, x + 12, y + 40, x + mw - 12, y + 58, 5, t.field);
                g.text(g.trim(shareCode, mw - 36), x + 18, y + 45, t.text, false);
                g.text(shareCode.length() + " characters", x + 12, y + 62, t.textFaint, false);
                if (ui.button("m-copy", x + mw - 118, y + mh - 28, 106, 18, "Copy code", Icons.COPY, Ui.Style.PRIMARY)) {
                    ui.clipboardSet.accept(shareCode);
                    modal = Modal.NONE;
                    flash("Code copied to clipboard");
                }
            }
            case NEW_PROFILE -> {
                Draw.bigText(g, "New profile", x + 12, y + 10, 1.25f, t.text);
                g.text("Starts from all your current settings and keybinds.", x + 12, y + 26, t.textDim, false);
                modalText = ui.textField("modal-text", x + 12, y + 40, mw - 24, 18, modalText, "Profile name", 32);
                dev.placefps.core.SmartOptimizer.Style[] styles = dev.placefps.core.SmartOptimizer.Style.values();
                String[] starts = new String[styles.length + 1];
                starts[0] = "Keep my settings as they are";
                for (int i = 0; i < styles.length; i++) starts[i + 1] = "Optimize for my PC: " + styles[i].label;
                g.text("Performance", x + 12, y + 68, t.textDim, false);
                newStart = ui.cycle("m-start", x + 80, y + 65, mw - 92, 16, starts, newStart);
                if (ui.button("m-ok", x + mw - 88, y + mh - 28, 76, 18, "Create", Icons.PLUS, Ui.Style.PRIMARY) && !modalText.isBlank()) {
                    Profile p = newStart == 0 ? mod.saveCurrentAsProfile(modalText.trim())
                            : mod.createOptimizedProfile(modalText.trim(), styles[newStart - 1]);
                    modal = Modal.NONE;
                    flash("Created " + p.name);
                }
            }
            case CONFIRM_DELETE -> {
                Draw.bigText(g, "Delete profile?", x + 12, y + 10, 1.25f, t.text);
                g.text(g.trim("\"" + modalProfile.name + "\" and its bindings will be removed.", mw - 24), x + 12, y + 30, t.textDim, false);
                if (ui.button("m-del", x + mw - 88, y + mh - 28, 76, 18, "Delete", Icons.TRASH, Ui.Style.DANGER)) {
                    mod.delete(modalProfile);
                    modal = Modal.NONE;
                    flash("Deleted");
                }
            }
            case CONFIRM_RESTORE -> {
                Draw.bigText(g, "Restore original?", x + 12, y + 10, 1.25f, t.text);
                g.text("Puts back the settings you had before PlaceFPS.", x + 12, y + 30, t.textDim, false);
                g.text("You can still Undo this afterwards.", x + 12, y + 42, t.textFaint, false);
                if (ui.button("m-restore", x + mw - 98, y + mh - 28, 86, 18, "Restore", Icons.UNDO, Ui.Style.DANGER)) {
                    modal = Modal.NONE;
                    flash(mod.restoreOriginal() ? "Original settings restored" : "No backup found");
                }
            }
            default -> {
            }
        }
        if (ui.button("m-cancel", x + 12, y + mh - 28, 70, 18, modal == Modal.SHARE ? "Close" : "Cancel", null, Ui.Style.GHOST)) {
            modal = Modal.NONE;
        }
        if (ui.hasClick() && !ui.over(x, y, x + mw, y + mh)) {
            ui.consumeClick();
        }
    }
}
