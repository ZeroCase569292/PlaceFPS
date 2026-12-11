package dev.placefps.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MiscTest {
    @Test
    void sanitizeClampsDangerousValues() {
        Settings s = new Settings();
        s.renderDistance = 999;
        s.entityDistance = -3.0;
        s.particles = "LOTS";
        s.maxFps = 0;
        s.fov = 500;
        s.sanitize();
        assertEquals(32, s.renderDistance);
        assertEquals(0.5, s.entityDistance);
        assertNull(s.particles);
        assertEquals(10, s.maxFps);
        assertEquals(110, s.fov);
    }

    @Test
    void fillFromOnlyFillsMissingValues() {
        Settings a = new Settings();
        a.renderDistance = 6;
        a.keybinds.put("key.drop", "key.keyboard.g");
        Settings b = new Settings();
        b.renderDistance = 12;
        b.fov = 90;
        b.keybinds.put("key.drop", "key.keyboard.q");
        b.keybinds.put("key.jump", "key.keyboard.space");
        a.fillFrom(b);
        assertEquals(6, a.renderDistance);
        assertEquals(90, a.fov);
        assertEquals("key.keyboard.g", a.keybinds.get("key.drop"));
        assertEquals("key.keyboard.space", a.keybinds.get("key.jump"));
    }

    @Test
    void keyConflictsFound() {
        Map<String, String> k = new LinkedHashMap<>();
        k.put("key.drop", "key.keyboard.q");
        k.put("key.other", "key.keyboard.q");
        k.put("key.jump", "key.keyboard.space");
        k.put("key.unused1", "key.keyboard.unknown");
        k.put("key.unused2", "key.keyboard.unknown");
        List<List<String>> c = KeyConflicts.find(k);
        assertEquals(1, c.size());
        assertEquals(List.of("key.drop", "key.other"), c.get(0));
        assertEquals(List.of("key.other"), KeyConflicts.using(k, "key.keyboard.q", "key.drop"));
    }

    @Test
    void placeKeysAndNormalization() {
        assertEquals("play.example.net", Place.normalizeServer(" Play.Example.NET:25565 "));
        assertEquals("1.2.3.4:25570", Place.normalizeServer("1.2.3.4:25570"));
        Place p = new Place(Place.Kind.SERVER, "a.net", "minecraft:the_nether");
        assertEquals("server:a.net", p.baseKey());
        assertEquals("server:a.net|dim:minecraft:the_nether", p.dimensionKey());
        assertEquals("dim:minecraft:the_nether", p.anyDimensionKey());
        assertEquals("The Nether", Place.prettyDimension("minecraft:the_nether"));
    }

    @Test
    void optimizerTiers() {
        Optimizer.Hardware low = new Optimizer.Hardware();
        low.gpu = "Intel(R) UHD Graphics 620";
        low.cpuCores = 8;
        low.maxMemoryMb = 4096;
        assertEquals(Optimizer.Tier.LOW, Optimizer.classify(low, new ArrayList<>()));
        Optimizer.Hardware high = new Optimizer.Hardware();
        high.gpu = "NVIDIA GeForce RTX 4070/PCIe/SSE2";
        high.cpuCores = 16;
        high.maxMemoryMb = 8192;
        assertEquals(Optimizer.Tier.HIGH, Optimizer.classify(high, new ArrayList<>()));
        Optimizer.Hardware arc = new Optimizer.Hardware();
        arc.gpu = "Intel(R) Arc(TM) A770 Graphics";
        arc.cpuCores = 8;
        arc.maxMemoryMb = 4096;
        assertEquals(Optimizer.Tier.MID, Optimizer.classify(arc, new ArrayList<>()));
        assertEquals(Optimizer.Tier.LOW, Optimizer.calibrate(Optimizer.Tier.MID, 35, 12, new ArrayList<>()));
        assertEquals(Optimizer.Tier.HIGH, Optimizer.calibrate(Optimizer.Tier.MID, 300, 12, new ArrayList<>()));
        assertEquals(Optimizer.Tier.MID, Optimizer.calibrate(Optimizer.Tier.MID, 100, 12, new ArrayList<>()));
    }

    @Test
    void fpsMeterMeasuresSteadyFrameRate() {
        FpsMeter m = new FpsMeter();
        long t = 0;
        for (int i = 0; i < 600; i++) { // 5 seconds at 120 FPS
            t += 8_333_333L;
            m.onFrame(t);
        }
        assertEquals(120, m.current(), 2);
        assertEquals(120, m.average(8), 3);
        assertTrue(m.low() > 100);
        assertTrue(m.sampleCount() >= 18);
    }

    @Test
    void fpsMeterLowCatchesStutter() {
        FpsMeter m = new FpsMeter();
        long t = 0;
        for (int i = 0; i < 480; i++) {
            t += (i % 60 == 0) ? 100_000_000L : 8_333_333L; // one 100 ms hitch per 60 frames
            m.onFrame(t);
        }
        assertTrue(m.low() < 20, "1% low should reflect hitches, was " + m.low());
    }

    @org.junit.jupiter.api.Test
    void conflictsIgnoreGameDefaultOverlapsButCatchPlayerChanges() {
        java.util.Map<String, String> defaults = java.util.Map.of("a", "key.keyboard.f", "b", "key.keyboard.f", "c", "key.keyboard.g");
        java.util.Map<String, String> binds = new java.util.HashMap<>(defaults);
        org.junit.jupiter.api.Assertions.assertTrue(KeyConflicts.find(binds, defaults).isEmpty());
        binds.put("c", "key.keyboard.f");
        org.junit.jupiter.api.Assertions.assertEquals(1, KeyConflicts.find(binds, defaults).size());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("a", "b"),
                KeyConflicts.using(binds, "key.keyboard.f", "c", defaults).stream().sorted().toList());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("c"), KeyConflicts.using(binds, "key.keyboard.f", "a", defaults));
    }
}
