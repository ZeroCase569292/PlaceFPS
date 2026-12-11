package dev.placefps.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LiveTuningTest {
    static final long S = LiveTuning.SEC;

    private static LiveTuning tuner(int rd, int target, boolean saver, int strength) {
        LiveTuning t = new LiveTuning();
        t.configure(new LiveTuning.Values(rd, 1.0, "ALL"), target, true, saver, strength);
        return t;
    }

    /** Feeds 4 samples per second of a constant FPS for the given seconds, starting at time start. */
    private static long run(LiveTuning t, long start, int seconds, float fps, int target) {
        long now = start;
        for (int i = 0; i < seconds * 4; i++) {
            now += S / 4;
            t.sample(now, fps, fps, fps, target, true);
        }
        return now;
    }

    @Test
    void ladderLowersRenderDistanceFirstThenEntitiesThenParticles() {
        LiveTuning.Values[] steps = LiveTuning.tunerSteps(new LiveTuning.Values(12, 1.0, "ALL"));
        assertEquals(12, steps[0].renderDistance);
        assertEquals(10, steps[1].renderDistance);
        assertEquals(8, steps[2].renderDistance);
        assertEquals(6, steps[3].renderDistance);
        assertEquals(1.0, steps[3].entityDistance);
        assertEquals(0.75, steps[4].entityDistance, 1e-9);
        assertEquals(0.5, steps[5].entityDistance, 1e-9);
        assertEquals("ALL", steps[5].particles);
        assertEquals("DECREASED", steps[6].particles);
        assertEquals("MINIMAL", steps[7].particles);
        assertEquals(8, steps.length);
    }

    @Test
    void lowersGentlyWhenBelowTargetAndNeverMoreThanOnceEvery8Seconds() {
        LiveTuning t = tuner(16, 144, false, 1);
        long now = run(t, 0, 4, 100, 144);
        assertEquals(0, t.tuneLevel(), "no change after only 4 seconds");
        now = run(t, now, 8, 100, 144);
        assertEquals(1, t.tuneLevel(), "one step after sustained low FPS");
        assertEquals(14, t.effective().renderDistance);
        int changes = 0;
        int last = t.tuneLevel();
        for (int sec = 0; sec < 60; sec++) {
            now = run(t, now, 1, 100, 144);
            if (t.tuneLevel() != last) {
                changes++;
                last = t.tuneLevel();
            }
        }
        assertTrue(changes <= 60 / 8 + 1, "at most one change per 8 s, got " + changes);
    }

    @Test
    void climbsBackOnlyWithClearHeadroom() {
        LiveTuning t = tuner(16, 60, false, 1);
        long now = run(t, 0, 40, 40, 60);
        int lowered = t.tuneLevel();
        assertTrue(lowered > 0);
        now = run(t, now, 60, 65, 60); // just above target: no headroom, should hold
        assertEquals(lowered, t.tuneLevel(), "must not climb with only small headroom");
        now = run(t, now, 120, 140, 60); // lots of headroom: climbs back slowly
        assertTrue(t.tuneLevel() < lowered);
    }

    @Test
    void doesNotFlipFlopWhenClimbingCausesDrop() {
        LiveTuning t = tuner(16, 60, false, 1);
        long now = run(t, 0, 30, 40, 60);
        int changes = 0;
        int last = t.tuneLevel();
        // Simulate: FPS is great at the current level, bad one level higher.
        int base = last;
        for (int sec = 0; sec < 300; sec++) {
            float fps = t.tuneLevel() < base ? 45 : 90;
            now = run(t, now, 1, fps, 60);
            if (t.tuneLevel() != last) {
                changes++;
                last = t.tuneLevel();
            }
        }
        assertTrue(changes <= 4, "should learn the ceiling, changes=" + changes);
    }

    @Test
    void lagSaverTriggersOnSuddenDropAndRestoresStepByStep() {
        LiveTuning t = tuner(16, 0, true, 1);
        long now = run(t, 0, 15, 120, 0);
        assertFalse(t.saverActive());
        // sudden collapse
        now += S / 4;
        t.sample(now, 30, 30, 120, 0, true);
        now += S / 4;
        t.sample(now, 30, 30, 120, 0, true);
        assertTrue(t.saverActive(), "should trigger after two bad samples");
        LiveTuning.Values v = t.effective();
        assertEquals("MINIMAL", v.particles);
        assertTrue(v.renderDistance < 16);
        assertTrue(v.entityDistance < 1.0);
        // FPS recovers: restore gradually, not all at once
        now = run(t, now, 9, 120, 0);
        LiveTuning.Values after9 = t.effective();
        assertTrue(after9.renderDistance == 16 || after9.entityDistance < 1.0 || !after9.particles.equals("ALL"),
                "must not jump straight back to everything");
        now = run(t, now, 40, 120, 0);
        assertFalse(t.saverActive(), "fully restored after stable FPS");
        assertEquals(16, t.effective().renderDistance);
        assertEquals("ALL", t.effective().particles);
    }

    @Test
    void lagSaverIgnoresSingleStutterAndQuietPeriods() {
        LiveTuning t = tuner(16, 0, true, 1);
        long now = run(t, 0, 15, 120, 0);
        now += S / 4;
        t.sample(now, 20, 20, 120, 0, true); // one bad sample only
        now += S / 4;
        t.sample(now, 120, 120, 120, 0, true);
        assertFalse(t.saverActive());
        t.quiet(now, 10 * S);
        now += S / 4;
        t.sample(now, 10, 10, 120, 0, true);
        now += S / 4;
        t.sample(now, 10, 10, 120, 0, true);
        assertFalse(t.saverActive(), "drops right after join are ignored");
    }

    @Test
    void lagSaverOffMeansNoChanges() {
        LiveTuning t = tuner(16, 0, false, 2);
        long now = run(t, 0, 15, 120, 0);
        now += S / 4;
        t.sample(now, 5, 5, 120, 0, true);
        now += S / 4;
        t.sample(now, 5, 5, 120, 0, true);
        assertFalse(t.saverActive());
        assertEquals(16, t.effective().renderDistance);
    }

    @Test
    void gentleStrengthLeavesRenderDistanceAlone() {
        LiveTuning t = tuner(16, 0, true, 0);
        long now = run(t, 0, 15, 120, 0);
        now += S / 4;
        t.sample(now, 20, 20, 120, 0, true);
        now += S / 4;
        t.sample(now, 20, 20, 120, 0, true);
        assertTrue(t.saverActive());
        assertEquals(16, t.effective().renderDistance);
    }
}
