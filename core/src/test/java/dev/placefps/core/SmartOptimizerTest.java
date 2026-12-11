package dev.placefps.core;

import dev.placefps.core.SmartOptimizer.Measurement;
import dev.placefps.core.SmartOptimizer.Style;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SmartOptimizerTest {
    static Optimizer.Hardware hw(String gpu, int threads, long memMb, int hz) {
        Optimizer.Hardware h = new Optimizer.Hardware();
        h.gpu = gpu;
        h.cpuCores = threads;
        h.maxMemoryMb = memMb;
        h.screenWidth = 1920;
        h.screenHeight = 1080;
        h.refreshRate = hz;
        return h;
    }

    static Profile base() {
        Profile p = new Profile("custom-x", "Mine", false);
        p.settings.renderDistance = 12;
        p.settings.entityDistance = 1.0;
        p.settings.particles = "ALL";
        p.settings.graphics = "FANCY";
        p.settings.clouds = "FANCY";
        p.settings.maxFps = 120;
        p.settings.vsync = false;
        p.settings.fov = 90;
        p.settings.keybinds.put("key.drop", "key.keyboard.g");
        p.settings.volumes.put("master", 0.4);
        return p;
    }

    static final Optimizer.Hardware GAMING = hw("NVIDIA GeForce RTX 4070/PCIe/SSE2", 16, 8192, 165);
    static final Optimizer.Hardware LAPTOP = hw("Intel(R) UHD Graphics 620", 4, 2048, 60);

    @Test
    void scoresGamingPcAboveLaptopAboveSoftware() {
        int gaming = SmartOptimizer.score(GAMING, new ArrayList<>());
        int laptop = SmartOptimizer.score(LAPTOP, new ArrayList<>());
        int soft = SmartOptimizer.score(hw("llvmpipe (LLVM 20.1.2, 256 bits)", 2, 1984, 0), new ArrayList<>());
        assertTrue(gaming > 80, "gaming " + gaming);
        assertTrue(laptop < gaming && soft < laptop, laptop + " " + soft);
    }

    @Test
    void stylesOrderRenderDistanceSensibly() {
        int comp = rd(GAMING, Style.COMPETITIVE, null), bal = rd(GAMING, Style.BALANCED, null),
                q = rd(GAMING, Style.QUALITY, null), bat = rd(GAMING, Style.BATTERY, null);
        assertTrue(bat < comp && comp < bal && bal < q, bat + " " + comp + " " + bal + " " + q);
        assertTrue(rd(LAPTOP, Style.BALANCED, null) < bal);
    }

    @Test
    void realFpsSteersTheResult() {
        int slow = rd(GAMING, Style.BALANCED, new Measurement(40, 16));
        int fast = rd(GAMING, Style.BALANCED, new Measurement(400, 16));
        assertTrue(slow < fast, slow + " vs " + fast);
    }

    @Test
    void memoryCapsRenderDistance() {
        assertTrue(rd(hw("NVIDIA GeForce RTX 4090", 32, 2048, 144), Style.QUALITY, new Measurement(900, 32)) <= 8);
    }

    @Test
    void onlyPerformanceSettingsChangeAndTheyAreReported() {
        Profile p = base();
        SmartOptimizer.Result r = SmartOptimizer.optimize(p, Style.COMPETITIVE, LAPTOP, null, false);
        assertEquals(90, p.settings.fov);
        assertEquals("key.keyboard.g", p.settings.keybinds.get("key.drop"));
        assertEquals(Map.of("master", 0.4), p.settings.volumes);
        assertEquals("FAST", p.settings.graphics);
        assertEquals("OFF", p.settings.clouds);
        assertTrue(p.autoTune && p.targetFps > 0);
        assertEquals("COMPETITIVE", p.style);
        assertTrue(r.changes.stream().anyMatch(c -> c.startsWith("Graphics: Fancy -> Fast")), r.changes.toString());
        assertTrue(r.why.stream().anyMatch(w -> w.startsWith("PC score")));
        // running it again changes nothing
        assertTrue(SmartOptimizer.optimize(p, Style.COMPETITIVE, LAPTOP, null, false).changes.isEmpty());
    }

    @Test
    void shadersOnlyTouchedWithIris() {
        Profile p = base();
        SmartOptimizer.optimize(p, Style.QUALITY, GAMING, null, false);
        assertNull(p.settings.shadersEnabled);
        SmartOptimizer.optimize(p, Style.QUALITY, GAMING, null, true);
        assertEquals(Boolean.TRUE, p.settings.shadersEnabled);
    }

    @Test
    void softwareRenderingNeverGetsFabulous() {
        Profile p = base();
        SmartOptimizer.optimize(p, Style.QUALITY, hw("llvmpipe", 2, 1984, 60), null, false);
        assertNotEquals("FABULOUS", p.settings.graphics);
    }

    @Test
    void styleGuessFollowsBuiltIns() {
        assertEquals(Style.COMPETITIVE, Style.guess(new Profile("pvp", "PvP", true)));
        assertEquals(Style.BATTERY, Style.guess(new Profile("battery", "B", true)));
        assertEquals(Style.BALANCED, Style.guess(new Profile("custom-1", "x", false)));
    }

    private static int rd(Optimizer.Hardware h, Style s, Measurement m) {
        Profile p = base();
        SmartOptimizer.optimize(p, s, h, m, false);
        return p.settings.renderDistance;
    }
}
