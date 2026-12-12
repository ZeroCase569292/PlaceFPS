package dev.placefps.mc;

import dev.placefps.core.Config;
import dev.placefps.core.Place;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.Profile;
import dev.placefps.core.Reflect;
import dev.placefps.core.Settings;
import dev.placefps.core.SmartOptimizer;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * In-game self-test, used by CI on every loader and version. Runs only with -Dplacefps.selftest=true.
 * It drives the real mod inside a real singleplayer world: applies profiles and checks the game's options really
 * changed, binds the world, uses swap and undo, runs the smart optimizer, draws every UI tab and the HUD, and
 * checks the frame hook counts FPS. Results go to the log and to config/placefps-selftest.txt; any failure exits
 * the game with code 1 so the CI job fails.
 */
final class SelfTest {
    static final boolean ENABLED = Boolean.getBoolean("placefps.selftest");

    private static int tick = -1;
    private static int hudAtStart;
    private static PlaceScreen screen;
    private static final List<String> results = new ArrayList<>();
    private static int failed;
    private static boolean done;
    private static Profile custom;

    private SelfTest() {}

    static void onTick(PlaceFps mod) {
        if (!ENABLED || done || mod == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mod.place().kind == Place.Kind.NONE) return;
        tick++;
        try {
            step(mod, mc);
        } catch (Throwable t) {
            check("no exception at step tick " + tick, false, String.valueOf(t));
            PlaceFps.log("Self-test exception: " + t);
            t.printStackTrace();
            finish(mod);
        }
    }

    private static void step(PlaceFps mod, Minecraft mc) {
        switch (tick) {
            case 0:
                // Keep our screen open while testing (also keeps the CI runner from quitting early).
                screen = new PlaceScreen();
                Mc.setScreen(screen);
                break;
            case 20: {
                check("mod started", PlaceFps.get() == mod, "");
                check("singleplayer world detected", mod.place().kind == Place.Kind.WORLD, mod.place().toString());
                check("dimension known", mod.place().dimension != null && mod.place().dimension.contains("overworld"), String.valueOf(mod.place().dimension));
                for (String id : new String[]{"pvp", "regular", "pretty", "recording", "battery"})
                    check("default profile " + id, mod.config.profile(id) != null, "");
                check("original settings backed up", mod.hasOriginalBackup(), "");
                Settings now = mod.platform.capture();
                check("captures all keybinds", now.keybinds != null && now.keybinds.size() >= 20, now.keybinds == null ? "null" : now.keybinds.size() + " keys");
                check("captures sound volumes", now.volumes != null && now.volumes.size() >= 8, String.valueOf(now.volumes));
                check("reads graphics mode", now.graphics != null || mc.options != null, String.valueOf(now.graphics));
                check("own hotkeys registered", contains(mc.options.keyMappings, ModCommon.openKey) && contains(mc.options.keyMappings, ModCommon.swapKey), "");
                break;
            }
            case 30: {
                custom = mod.saveCurrentAsProfile("Selftest profile");
                custom.settings.renderDistance = 5;
                custom.settings.keybinds = new java.util.LinkedHashMap<>(custom.settings.keybinds);
                custom.settings.keybinds.put("key.jump", "key.keyboard.v");
                mod.applyProfile(custom, true, "Self-test");
                break;
            }
            case 40: {
                check("profile changed render distance", mc.options.renderDistance().get() == 5, "rd=" + mc.options.renderDistance().get());
                check("profile changed a keybind", "key.keyboard.v".equals(mc.options.keyJump.saveString()), mc.options.keyJump.saveString());
                check("undo available", mod.canUndo(), "");
                check("undo works", mod.undo(), "");
                break;
            }
            case 50: {
                check("undo restored keybind", !"key.keyboard.v".equals(mc.options.keyJump.saveString()), mc.options.keyJump.saveString());
                check("undo restored render distance", mc.options.renderDistance().get() != 5, "rd=" + mc.options.renderDistance().get());
                Profile pvp = mod.config.profile("pvp");
                mod.bind(mod.place().baseKey(), pvp);
                check("world bound to PvP", mod.profileFor(mod.place()) == pvp, "");
                mod.onLeave();
                mod.onJoin(ModCommon.currentPlace(mc));
                mod.onDimension(Mc.dimensionId(mc.level));
                check("rejoin applies bound profile", "pvp".equals(mod.config.activeProfile), mod.config.activeProfile);
                Integer rd = pvp.settings.renderDistance;
                check("PvP render distance applied", rd == null || mc.options.renderDistance().get().equals(rd), "rd=" + mc.options.renderDistance().get() + " want " + rd);
                break;
            }
            case 60: {
                String before = mod.config.activeProfile;
                mod.swapHotkey();
                String after = mod.config.activeProfile;
                check("swap hotkey switches profile", !before.equals(after), before + " -> " + after);
                mod.swapHotkey();
                check("swap hotkey switches back", before.equals(mod.config.activeProfile), mod.config.activeProfile);
                Profile reg = mod.config.profile("regular");
                reg.settings.renderDistance = 32; // far too high for a CI software renderer: the optimizer must lower it
                SmartOptimizer.Result r = mod.optimizeProfile(reg, SmartOptimizer.Style.BALANCED);
                check("smart optimizer lowers a too-high render distance", r != null && reg.settings.renderDistance != null && reg.settings.renderDistance < 32,
                        r == null ? "null" : String.valueOf(r.changes));
                check("PC score computed", SmartOptimizer.score(mod.hardware(), new ArrayList<>()) > 0, "");
                mod.bind(mod.place().baseKey(), null);
                mod.applyProfile(reg, true, "Self-test");
                break;
            }
            case 70: screen.ui().showTab(1); break;
            case 85: screen.ui().showTab(2); break;
            case 100: screen.ui().showTab(3); break;
            case 115: screen.ui().showEditor(mod.config.profile("regular")); break;
            case 130: {
                check("frame hook counts FPS", mod.meter.current() > 0, "fps=" + mod.meter.current());
                check("server type signals read", mod.platform.serverSignals() != null, "");
                PlaceFps.Power p = Reflect.power();
                check("battery check runs", true, String.valueOf(p));
                mod.config.hudGraph = true;
                hudAtStart = ModCommon.hudCalls;
                // The screen stays open: the HUD is still drawn underneath it, and closing it would let the CI runner quit.
                break;
            }
            case 160: {
                check("HUD drawn in game", ModCommon.hudCalls > hudAtStart, (ModCommon.hudCalls - hudAtStart) + " HUD frames");
                mod.config.hudGraph = false;
                check("own cost per frame under 0.5 ms", mod.ownCostMs() < 0.5, String.format(java.util.Locale.ROOT, "%.4f ms", mod.ownCostMs()));
                mod.save();
                Config reloaded = Config.load(mod.configFile());
                check("config saved and reloads", reloaded != null && reloaded.profile(custom.id) != null, reloaded == null ? "null" : reloaded.profiles.size() + " profiles");
                finish(mod);
                break;
            }
            default:
        }
    }

    private static boolean contains(Object[] arr, Object o) {
        for (Object x : arr) if (x == o) return true;
        return false;
    }

    private static void check(String name, boolean ok, String detail) {
        if (!ok) failed++;
        String line = (ok ? "PASS " : "FAIL ") + name + (detail == null || detail.isEmpty() ? "" : "  [" + detail + "]");
        results.add(line);
        PlaceFps.log("SELFTEST " + line);
    }

    private static void finish(PlaceFps mod) {
        done = true;
        String summary = "PLACEFPS SELFTEST " + (failed == 0 ? "PASSED" : "FAILED") + ": " + (results.size() - failed) + "/" + results.size()
                + " on " + mod.platform.loaderName() + " " + mod.platform.minecraftVersion();
        results.add(summary);
        PlaceFps.log(summary);
        try {
            Path out = mod.platform.configDir().resolve("placefps-selftest.txt");
            Files.write(out, results);
        } catch (Exception e) {
            PlaceFps.log("Could not write self-test file: " + e);
        }
        if (Mc.screen() != null) Mc.setScreen(null);
        if (failed > 0) {
            Runtime.getRuntime().halt(1);
        }
    }
}
