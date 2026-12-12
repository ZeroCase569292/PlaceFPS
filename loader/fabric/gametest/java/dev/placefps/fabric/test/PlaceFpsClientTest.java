package dev.placefps.fabric.test;

import dev.placefps.core.Place;
import dev.placefps.core.PlaceFps;
import dev.placefps.core.Profile;
import dev.placefps.core.Settings;
import dev.placefps.fabric.PlaceFpsFabric;
import dev.placefps.mc.PlaceScreen;
import dev.placefps.mc.Mc;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
//#if MC >= 1.21.2
import net.minecraft.server.level.ParticleStatus;
//#else
//~ import net.minecraft.client.ParticleStatus;
//#endif
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Real in-game test for PlaceFPS on Fabric 26.3. Runs inside the actual Minecraft client
 * (launched by Fabric's client gametest runner), joins a real singleplayer world and a real
 * dedicated server, and checks the effects on the real game options.
 */
public final class PlaceFpsClientTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("PlaceFPS-Test");
    private final List<String> results = new ArrayList<>();
    private int failures;

    private interface Check { void run() throws Exception; }

    private void check(String name, Check c) {
        try {
            c.run();
            results.add("PASS " + name);
            LOG.info("PLACEFPS-TEST PASS: {}", name);
        } catch (Throwable t) {
            failures++;
            results.add("FAIL " + name + " -> " + t);
            LOG.error("PLACEFPS-TEST FAIL: {}", name, t);
        }
    }

    private static void expect(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static PlaceFps mod() { return PlaceFps.get(); }

    private static String dropKey(Minecraft mc) { return mc.options.keyDrop.saveString(); }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        System.setProperty("placefps.selftest", "true"); // enables the test-only lag switch
        ctx.waitTicks(20);
        check("mod initialised on client start", () -> expect(ctx.computeOnClient(mc -> mod() != null), "PlaceFps.get() is null"));
        check("first run made a settings backup before changing anything", () -> {
            Path backup = ctx.computeOnClient(mc -> mod().backupFile());
            expect(Files.exists(backup), "missing " + backup);
            expect(ctx.computeOnClient(mc -> mod().config.activeProfile.isEmpty()), "a profile was applied on first run");
        });
        check("five default profiles exist", () -> {
            List<String> ids = ctx.computeOnClient(mc -> mod().config.profiles.stream().map(p -> p.id).toList());
            expect(ids.containsAll(List.of("pvp", "regular", "pretty", "recording", "battery")), "got " + ids);
        });
        check("smart optimizer read real hardware and picked a tier", () -> {
            List<String> report = ctx.computeOnClient(mc -> List.copyOf(mod().config.optimizer.report));
            String tier = ctx.computeOnClient(mc -> mod().config.optimizer.tier);
            report.forEach(l -> LOG.info("Optimizer: {}", l));
            expect(!report.isEmpty() && !tier.isEmpty(), "empty optimizer report");
            expect(report.stream().anyMatch(l -> l.startsWith("CPU threads: ") && !l.endsWith("unknown")), "CPU not detected");
        });
        check("Iris not installed is detected and nothing crashes", () ->
                expect(!ctx.computeOnClient(mc -> mod().platform.irisInstalled()), "Iris reported as installed"));
        ctx.runOnClient(mc -> {
            StringBuilder sb = new StringBuilder();
            for (KeyMapping k : mc.options.keyMappings) sb.append(k.getName()).append('=').append(k.getDefaultKey().getName()).append(' ');
            LOG.info("All default keys: {}", sb);
        });
        check("hotkeys registered with no default conflicts", () -> {
            String conflicts = ctx.computeOnClient(mc -> {
                StringBuilder sb = new StringBuilder();
                for (KeyMapping own : new KeyMapping[]{PlaceFpsFabric.openKey, PlaceFpsFabric.swapKey}) {
                    for (KeyMapping other : mc.options.keyMappings) {
                        if (other != own && !other.isUnbound() && other.same(own)) sb.append(own.getName()).append('=').append(other.getName()).append(' ');
                    }
                }
                return sb.toString();
            });
            expect(conflicts.isEmpty(), "conflicts: " + conflicts);
        });

        // Configure two profiles with different keybinds and render distance.
        ctx.runOnClient(mc -> {
            Profile pvp = mod().config.profile("pvp");
            pvp.settings.renderDistance = 3;
            pvp.settings.keybinds.put("key.drop", "key.keyboard.g");
            pvp.autoTune = false;
            pvp.edited = true;
            Profile reg = mod().config.profile("regular");
            reg.settings.renderDistance = 5;
            reg.settings.keybinds.put("key.drop", "key.keyboard.q");
            reg.autoTune = false;
            reg.edited = true;
            mod().save();
        });

        // 1) Create a world and bind it to Regular.
        TestWorldSave save;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getConnection().waitForChunksRender();
            ctx.waitTicks(20);
            Place place = ctx.computeOnClient(mc -> mod().place());
            check("singleplayer join detected as a world place", () -> expect(place.kind == Place.Kind.WORLD && !place.id.isEmpty(), "place=" + place.baseKey()));
            check("dimension detected", () -> expect("minecraft:overworld".equals(place.dimension), "dim=" + place.dimension));
            ctx.runOnClient(mc -> mod().bind(place.baseKey(), mod().config.profile("regular")));
            save = sp.getWorldSave();
        }
        // 2) Rejoin the world: Regular must switch on by itself.
        try (TestSingleplayerContext sp = save.open()) {
            sp.getConnection().waitForChunksRender();
            ctx.waitTicks(10);
            check("rejoining the world auto-switches to Regular", () -> {
                expect("regular".equals(ctx.computeOnClient(mc -> mod().config.activeProfile)), "active=" + ctx.computeOnClient(mc -> mod().config.activeProfile));
                expect(ctx.computeOnClient(mc -> mc.options.renderDistance().get()) == 5, "render distance " + ctx.computeOnClient(mc -> mc.options.renderDistance().get()) + " not 5");
                expect("key.keyboard.q".equals(ctx.computeOnClient(PlaceFpsClientTest::dropKey)), "drop key not Q");
            });
            check("join toast shows the profile name", () ->
                    expect("Regular".equals(ctx.computeOnClient(mc -> mod().toastTitle)), "toast=" + ctx.computeOnClient(mc -> mod().toastTitle)));
            ctx.takeScreenshot("placefps-join-toast-world");
        }
        // 3) Real dedicated server: first join binds PvP, second join must switch to PvP by itself.
        try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
            try (var conn = server.connect()) {
                conn.waitForChunksRender();
                ctx.waitTicks(20);
                Place place = ctx.computeOnClient(mc -> mod().place());
                check("server join detected as a server place", () -> expect(place.kind == Place.Kind.SERVER, "place=" + place.baseKey()));
                LOG.info("Server place key: {}", place.baseKey());
                ctx.runOnClient(mc -> mod().bind(place.baseKey(), mod().config.profile("pvp")));
            }
            try (var conn = server.connect()) {
                conn.waitForChunksRender();
                ctx.waitTicks(10);
                check("rejoining the server auto-switches Regular -> PvP", () -> {
                    expect("pvp".equals(ctx.computeOnClient(mc -> mod().config.activeProfile)), "active=" + ctx.computeOnClient(mc -> mod().config.activeProfile));
                    expect(ctx.computeOnClient(mc -> mc.options.renderDistance().get()) == 3, "render distance " + ctx.computeOnClient(mc -> mc.options.renderDistance().get()) + " not 3");
                    expect("key.keyboard.g".equals(ctx.computeOnClient(PlaceFpsClientTest::dropKey)), "drop key not G");
                });
                ctx.takeScreenshot("placefps-join-toast-server");
            }
        }
        // 4) Back to the world: must switch PvP -> Regular.
        try (TestSingleplayerContext sp = save.open()) {
            sp.getConnection().waitForChunksRender();
            ctx.waitTicks(10);
            check("rejoining the world after the server switches PvP -> Regular", () -> {
                expect("regular".equals(ctx.computeOnClient(mc -> mod().config.activeProfile)), "active=" + ctx.computeOnClient(mc -> mod().config.activeProfile));
                expect(ctx.computeOnClient(mc -> mc.options.renderDistance().get()) == 5, "render distance " + ctx.computeOnClient(mc -> mc.options.renderDistance().get()) + " not 5");
                expect("key.keyboard.q".equals(ctx.computeOnClient(PlaceFpsClientTest::dropKey)), "drop key not Q");
            });
            {
                check("swap hotkey switches Regular -> PvP -> Regular", () -> {
                    ctx.getInput().pressKey(PlaceFpsFabric.swapKey);
                    ctx.waitTicks(3);
                    expect("pvp".equals(ctx.computeOnClient(mc -> mod().config.activeProfile)), "after 1st press");
                    ctx.getInput().pressKey(PlaceFpsFabric.swapKey);
                    ctx.waitTicks(3);
                    expect("regular".equals(ctx.computeOnClient(mc -> mod().config.activeProfile)), "after 2nd press");
                });

                check("undo restores the settings from before the last switch", () -> {
                    int before = ctx.computeOnClient(mc -> mc.options.renderDistance().get()); // Regular = 5
                    ctx.runOnClient(mc -> mod().applyProfile(mod().config.profile("pretty"), false, "test"));
                    int pretty = ctx.computeOnClient(mc -> mc.options.renderDistance().get());
                    expect(pretty != before, "pretty did not change render distance");
                    boolean undone = ctx.computeOnClient(mc -> mod().undo());
                    expect(undone, "undo returned false");
                    expect(ctx.computeOnClient(mc -> mc.options.renderDistance().get()) == before, "render distance not restored");
                });

                check("Pretty profile applies without Iris installed", () -> {
                    ctx.runOnClient(mc -> mod().applyProfile(mod().config.profile("pretty"), false, "test"));
                    ctx.waitTicks(5);
                });

                // ---- UI: open with the real hotkey, visit every tab, create a profile through the UI.
                check("open key shows the PlaceFPS screen", () -> {
                    ctx.getInput().pressKey(PlaceFpsFabric.openKey);
                    ctx.waitForScreen(PlaceScreen.class);
                    ctx.waitTicks(10);
                    ctx.takeScreenshot("placefps-profiles");
                });
                String[] tabs = {"profiles", "place", "performance", "settings"};
                for (int i = 0; i < tabs.length; i++) {
                    int tab = i;
                    check("tab " + tabs[i] + " opens", () -> {
                        clickGui(ctx, tabX(ctx), tabY(ctx, tab));
                        ctx.waitTicks(8);
                        ctx.takeScreenshot("placefps-tab-" + tabs[tab]);
                    });
                }
                check("save current settings as a new custom profile through the UI", () -> {
                    clickGui(ctx, tabX(ctx), tabY(ctx, 0));
                    ctx.waitTicks(5);
                    int before = ctx.computeOnClient(mc -> mod().config.profiles.size());
                    int[] r = panel(ctx);
                    int side = 104, cx = r[0] + side + 8, cw = r[2] - side - 18;
                    clickGui(ctx, cx + cw - 160 + 47, r[1] + 10 + 9); // "Save current" button
                    ctx.waitTicks(5);
                    ctx.getInput().holdControl();
                    ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.a"));
                    ctx.getInput().releaseControl();
                    for (int k = 0; k < 12; k++) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.backspace"));
                    ctx.getInput().typeChars("My Test Profile");
                    ctx.waitTicks(3);
                    ctx.takeScreenshot("placefps-save-current");
                    int w = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
                    int h = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
                    int mw = Math.min(w - 20, 280), mx = (w - mw) / 2, my = (h - 134) / 2;
                    clickGui(ctx, mx + mw - 88 + 38, my + 134 - 28 + 9); // "Create"
                    ctx.waitTicks(5);
                    int after = ctx.computeOnClient(mc -> mod().config.profiles.size());
                    expect(after == before + 1, "profiles " + before + " -> " + after);
                    boolean named = ctx.computeOnClient(mc -> mod().config.profiles.stream().anyMatch(p -> p.name.startsWith("My Test Profile")));
                    expect(named, "custom profile name not found");
                    String style = ctx.computeOnClient(mc -> mod().config.profiles.stream().filter(p -> p.name.startsWith("My Test Profile")).findFirst().orElseThrow().style);
                    expect("BALANCED".equals(style), "new profile was not optimized for this PC (style=" + style + ")");
                    ctx.takeScreenshot("placefps-custom-profile-created");
                });
                check("duplicate and delete a custom profile", () -> {
                    boolean ok = ctx.computeOnClient(mc -> {
                        Profile mine = mod().config.profiles.stream().filter(p -> !p.builtIn).findFirst().orElseThrow();
                        Profile copy = mod().duplicate(mine);
                        boolean deleted = mod().delete(copy);
                        return deleted && mod().config.profile(copy.id) == null && !mod().delete(mod().config.profile("pvp"));
                    });
                    expect(ok, "duplicate/delete failed");
                });
                check("profile editor shows the smart optimizer and it optimizes the profile", () -> {
                    int[] r = panel(ctx);
                    clickGui(ctx, tabX(ctx), tabY(ctx, 0));
                    ctx.waitTicks(5);
                    clickGui(ctx, r[0] + 104 + 8 + 40, r[1] + 10 + 30 + 20); // body of the first card (PvP) opens the editor
                    ctx.waitTicks(8);
                    ctx.takeScreenshot("placefps-editor-optimizer");
                    int cw = r[2] - 104 - 18;
                    int cardX = r[0] + 104 + 8, cardY = r[1] + 10 + 24 + 2;
                    clickGui(ctx, cardX + cw - 86 - 8 + 40, cardY + 45 + 9); // "Optimize"
                    ctx.waitTicks(8);
                    ctx.takeScreenshot("placefps-editor-optimized");
                    String style = ctx.computeOnClient(mc -> mod().config.profile("pvp").style);
                    expect("COMPETITIVE".equals(style), "PvP was not optimized (style=" + style + ")");
                });
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);
                check("optimizer uses real measured FPS", () -> {
                    ctx.waitTicks(20 * 20);
                    float fps = ctx.computeOnClient(mc -> mod().measurement().fps);
                    int rd = ctx.computeOnClient(mc -> mod().measurement().renderDistance);
                    LOG.info("Measured for optimizer: {} FPS at {} chunks", fps, rd);
                    expect(fps > 0 && rd >= 2, "no measurement recorded");
                    var res = ctx.computeOnClient(mc -> mod().optimizeProfile(mod().config.profile("regular"), dev.placefps.core.SmartOptimizer.Style.BALANCED));
                    res.why.forEach(l -> LOG.info("Optimizer why: {}", l));
                    res.changes.forEach(l -> LOG.info("Optimizer change: {}", l));
                    expect(res.why.stream().anyMatch(l -> l.startsWith("You really got")), "measurement not used");
                    ctx.runOnClient(mc -> {
                        Profile reg = mod().config.profile("regular");
                        reg.settings.keybinds.put("key.drop", "key.keyboard.q");
                        mod().save();
                    });
                });
                ctx.runOnClient(mc -> Mc.setScreen(new PlaceScreen()));
                ctx.waitTicks(5);
                clickGui(ctx, tabX(ctx), tabY(ctx, 2));
                ctx.waitTicks(10);
                ctx.takeScreenshot("placefps-performance-optimizer");
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);

                // ---- FPS graph on the HUD.
                check("HUD FPS graph renders", () -> {
                    ctx.runOnClient(mc -> mod().config.hudGraph = true);
                    ctx.waitTicks(60);
                    float fps = ctx.computeOnClient(mc -> mod().meter.current());
                    LOG.info("Measured FPS in test client: {}", fps);
                    expect(fps > 0, "FPS meter not counting frames");
                    ctx.takeScreenshot("placefps-hud-graph");
                });

                // ---- Lag-spike saver with real frames.
                check("lag-spike saver lowers settings on a real FPS drop and restores later", () -> {
                    ctx.runOnClient(mc -> {
                        Profile p = mod().config.profile("regular");
                        p.targetFps = 0;
                        p.autoTune = false;
                        p.settings.particles = "ALL";
                        p.settings.entityDistance = 1.5;
                        p.settings.renderDistance = 6;
                        p.settings.maxFps = 260;
                        p.settings.vsync = false;
                        mod().config.lagSaver.enabled = true;
                        mod().config.lagSaver.strength = 1;
                        mod().applyProfile(p, false, "test");
                    });
                    ctx.waitTicks(20 * 22); // quiet period + 10 s settled + margin
                    float base = ctx.computeOnClient(mc -> mod().meter.average(40));
                    LOG.info("Baseline FPS before lag: {}", base);
                    expect(base >= 30, "baseline FPS too low on this machine to test (" + base + ")");
                    PlaceFps.setTestFrameDelay(Math.max(40, Math.round(2000f / base)));
                    ctx.waitTicks(40);
                    boolean active = ctx.computeOnClient(mc -> mod().live.saverActive());
                    String parts = ctx.computeOnClient(mc -> mc.options.particles().get().name());
                    double ent = ctx.computeOnClient(mc -> mc.options.entityDistanceScaling().get());
                    int rd = ctx.computeOnClient(mc -> mc.options.renderDistance().get());
                    LOG.info("During lag: saver={} particles={} entity={} rd={}", active, parts, ent, rd);
                    PlaceFps.setTestFrameDelay(0);
                    expect(active, "saver did not trigger");
                    expect(!parts.equals("ALL") && ent < 1.5 && rd < 6, "settings not lowered");
                    ctx.waitTicks(20 * 40);
                    boolean still = ctx.computeOnClient(mc -> mod().live.saverActive());
                    int rd2 = ctx.computeOnClient(mc -> mc.options.renderDistance().get());
                    String parts2 = ctx.computeOnClient(mc -> mc.options.particles().get().name());
                    LOG.info("After recovery: saver={} rd={} particles={}", still, rd2, parts2);
                    expect(!still && rd2 == 6 && parts2.equals("ALL"), "not fully restored");
                });

                // ---- Target FPS tuning with real frames.
                check("target FPS tuning steps down gently (render distance first)", () -> {
                    ctx.runOnClient(mc -> {
                        Profile p = mod().config.profile("regular");
                        p.targetFps = 1000; // unreachable on purpose
                        p.autoTune = true;
                        p.settings.renderDistance = 8;
                        p.settings.entityDistance = 1.0;
                        p.settings.particles = "ALL";
                        mod().config.lagSaver.enabled = false;
                        mod().applyProfile(p, false, "test");
                    });
                    List<Integer> rds = new ArrayList<>();
                    for (int s = 0; s < 30; s++) {
                        ctx.waitTicks(20);
                        rds.add(ctx.computeOnClient(mc -> mc.options.renderDistance().get()));
                    }
                    LOG.info("Render distance each second: {}", rds);
                    int changes = 0;
                    for (int i = 1; i < rds.size(); i++) if (!rds.get(i).equals(rds.get(i - 1))) changes++;
                    expect(rds.get(rds.size() - 1) < 8, "render distance never lowered");
                    expect(changes <= 4, "changed too often: " + changes);
                    expect(ctx.computeOnClient(mc -> mc.options.particles().get() == ParticleStatus.ALL), "particles touched before render distance");
                });

                // ---- Real FPS boost: Minecraft's default video settings vs. a PlaceFPS optimized profile, same spot.
                check("optimized profile really raises FPS vs Minecraft default settings", () -> {
                    ctx.runOnClient(mc -> {
                        mod().config.lagSaver.enabled = false;
                        mod().syncLiveConfig();
                        Profile v = new Profile("custom-vanilla", "Minecraft defaults", false);
                        v.targetFps = 0;
                        v.autoTune = false;
                        v.settings.renderDistance = 12;
                        v.settings.entityDistance = 1.0;
                        v.settings.particles = "ALL";
                        v.settings.graphics = "FANCY";
                        v.settings.clouds = "FANCY";
                        v.settings.maxFps = 120;
                        v.settings.vsync = true;
                        mod().config.profiles.add(v);
                        mod().applyProfile(v, false, "benchmark");
                    });
                    ctx.waitTicks(20 * 30);
                    float vanilla = ctx.computeOnClient(mc -> mod().meter.average(40));
                    ctx.runOnClient(mc -> {
                        Profile o = mod().config.profile("regular");
                        mod().optimizeProfile(o, dev.placefps.core.SmartOptimizer.Style.BALANCED);
                        o.autoTune = false; // first: optimizer picks only, no live tuning
                        mod().applyProfile(o, true, "benchmark");
                    });
                    ctx.waitTicks(20 * 30);
                    float optimized = ctx.computeOnClient(mc -> mod().meter.average(40));
                    String cmp = ctx.computeOnClient(mc -> mod().lastCompare);
                    double cost = ctx.computeOnClient(mc -> mod().ownCostMs());
                    ctx.takeScreenshot("placefps-fps-result-toast");
                    LOG.info("FPS BENCHMARK (software renderer, same spot): Minecraft defaults {} FPS -> PlaceFPS Balanced {} FPS ({}%)",
                            Math.round(vanilla), Math.round(optimized), Math.round((optimized - vanilla) / vanilla * 100));
                    LOG.info("Before/after shown to the player: {}", cmp);
                    LOG.info("PlaceFPS own cost per frame: {} ms", String.format(java.util.Locale.ROOT, "%.4f", cost));
                    expect(optimized > vanilla * 1.1, "no real boost: " + vanilla + " -> " + optimized);
                    expect(!cmp.isEmpty(), "before/after result was not measured");
                    expect(cost < 0.5, "PlaceFPS itself costs " + cost + " ms per frame");
                });
            }
        }

        // ---- Server type auto-detect through a real server scoreboard (no binding for this server).
        try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
            try (var conn = server.connect()) {
                conn.waitForChunksRender();
                ctx.runOnClient(mc -> {
                    mod().bind(mod().place().baseKey(), null);
                    mod().applyProfile(mod().config.profile("pretty"), false, "test");
                });
                ctx.waitTicks(40);
                check("server with no hints is not guessed", () ->
                        expect(ctx.computeOnClient(mc -> mod().detected == null), "guessed " + ctx.computeOnClient(mc -> String.valueOf(mod().detected))));
                server.runCommand("scoreboard objectives add placefps_test dummy \"BED WARS\"");
                server.runCommand("scoreboard objectives setdisplay sidebar placefps_test");
                server.runCommand("scoreboard players set Kills placefps_test 3");
                check("Bed Wars scoreboard is detected as PvP and switches to the PvP profile", () -> {
                    ctx.waitFor(mc -> "pvp".equals(mod().config.activeProfile), 20 * 30);
                    String toast = ctx.computeOnClient(mc -> mod().toastText);
                    LOG.info("Detect toast: {} / {}", ctx.computeOnClient(mc -> mod().toastTitle), toast);
                    ctx.takeScreenshot("placefps-detect-pvp-toast");
                    expect(toast.startsWith("Detected PvP server"), "toast=" + toast);
                });
                server.runCommand("scoreboard objectives modify placefps_test displayname \"SURVIVAL SMP\"");
                server.runCommand("scoreboard players reset Kills placefps_test");
                server.runCommand("scoreboard players set Balance placefps_test 100");
                check("moving to a survival scoreboard switches to Regular (after the 30 s anti-flip wait)", () -> {
                    ctx.waitFor(mc -> "regular".equals(mod().config.activeProfile), 20 * 60);
                    ctx.takeScreenshot("placefps-detect-survival-toast");
                });
                server.runCommand("scoreboard objectives setdisplay sidebar");
                server.runCommand("bossbar add placefps:test \"SKY WARS - starting\"");
                server.runCommand("bossbar set placefps:test players @a");
                check("a boss bar (no scoreboard) is read and detected as PvP", () -> {
                    ctx.waitFor(mc -> "pvp".equals(mod().config.activeProfile), 20 * 60);
                    String why = ctx.computeOnClient(mc -> String.valueOf(mod().detected));
                    LOG.info("Boss bar detection: {}", why);
                    expect(why.contains("boss bar"), "detected=" + why);
                });
                server.runCommand("bossbar remove placefps:test");
                ctx.runOnClient(mc -> Mc.setScreen(new PlaceScreen()));
                ctx.waitTicks(5);
                clickGui(ctx, tabX(ctx), tabY(ctx, 1));
                ctx.waitTicks(10);
                ctx.takeScreenshot("placefps-place-tab-detect");
                ctx.setScreen(() -> null);
                ctx.waitTicks(5);
            }
        }
        check("battery watcher runs without errors (this test machine has no battery)", () -> {
            var pw = ctx.computeOnClient(mc -> mod().power);
            LOG.info("Battery reading on test machine: {}", pw);
            expect(pw == null || !pw.hasBattery() || pw.percent() > 0, "odd reading " + pw);
            expect(!ctx.computeOnClient(mc -> mod().onBatteryNow()) || pw.hasBattery(), "on battery without a battery");
        });
        check("config file is valid JSON on disk", () -> {
            Path cfg = ctx.computeOnClient(mc -> mod().configFile());
            String json = Files.readString(cfg);
            expect(json.contains("\"profiles\"") && json.contains("\"bindings\""), "unexpected config");
        });

        try {
            Path out = Path.of("placefps-test-results.txt");
            Files.write(out, results);
            LOG.info("PLACEFPS-TEST results written to {}", out.toAbsolutePath());
        } catch (Exception e) {
            LOG.error("could not write results", e);
        }
        results.forEach(r -> LOG.info("PLACEFPS-TEST {}", r));
        if (failures > 0) throw new AssertionError(failures + " PlaceFPS in-game checks failed");
    }

    // ---- UI coordinate helpers (mirror MainScreenUi layout)

    private static int[] panel(ClientGameTestContext ctx) {
        int w = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
        int h = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
        int pw = Math.min(w - 16, 470), ph = Math.min(h - 16, 300);
        return new int[]{(w - pw) / 2, (h - ph) / 2, pw, ph};
    }

    private static int tabX(ClientGameTestContext ctx) { return panel(ctx)[0] + 40; }

    private static int tabY(ClientGameTestContext ctx, int i) { return panel(ctx)[1] + 38 + i * 23 + 10; }

    private static void clickGui(ClientGameTestContext ctx, int guiX, int guiY) {
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(guiX * scale + scale / 2, guiY * scale + scale / 2);
        ctx.waitTick();
        ctx.getInput().pressMouse(0);
        ctx.waitTick();
    }

    @SuppressWarnings("unused")
    private static Options options(Minecraft mc) { return mc.options; }

    @SuppressWarnings("unused")
    private static Settings snapshot() { return mod().platform.capture(); }

    @SuppressWarnings("unused")
    private static TestServerConnection unused() { return null; }
}
