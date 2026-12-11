package dev.placefps.core;

/**
 * Gentle runtime adjustments on top of the active profile:
 *
 * <ul>
 *   <li><b>Target FPS auto-tuning</b>: when average FPS stays below target, step down render distance first,
 *   then entity distance, then particles. Steps back up slowly when there is clear headroom.
 *   Decisions are made every few seconds with hysteresis and cooldowns, never per tick.</li>
 *   <li><b>Lag-spike saver</b>: when FPS suddenly collapses, apply a temporary reduction at once,
 *   then restore one setting at a time once FPS has been stable for a while.</li>
 * </ul>
 *
 * The profile's own values are the ceiling: this class only ever lowers settings, and only temporarily.
 * Pure logic with an explicit clock so it can be unit tested.
 */
public final class LiveTuning {
    public static final String[] PARTICLE_ORDER = {"ALL", "DECREASED", "MINIMAL"};

    /** The three settings this class may adjust. */
    public static final class Values {
        public int renderDistance;
        public double entityDistance;
        public String particles;

        public Values(int rd, double ed, String particles) {
            this.renderDistance = rd;
            this.entityDistance = ed;
            this.particles = particles;
        }

        public Values copy() { return new Values(renderDistance, entityDistance, particles); }

        public boolean same(Values o) {
            return o != null && o.renderDistance == renderDistance
                    && Math.abs(o.entityDistance - entityDistance) < 1e-6 && o.particles.equals(particles);
        }
    }

    // ---- configuration ----
    private Values base = new Values(12, 1.0, "ALL");
    private int targetFps;          // 0 = tuning disabled
    private boolean tuneEnabled;
    private boolean saverEnabled = true;
    private int saverStrength = 1;  // 0 gentle, 1 normal, 2 strong

    // ---- tuner state ----
    private int tuneLevel;          // number of steps taken down
    private int lowStreak, highStreak;
    private long lastTuneChange = Long.MIN_VALUE / 2;
    private long lastEval = Long.MIN_VALUE / 2;
    private int ceilingLevel = -1;  // learned: do not climb above this level (lower number = higher quality)
    private long ceilingUntil;
    private long ceilingBackoff = 120 * SEC_CONST; // doubles each time a climb fails, up to 15 minutes

    // ---- lag saver state ----
    private int saverLevel;         // 0 = inactive, otherwise number of reductions still applied (3 = full)
    private float preDropFps;
    private int dropStreak;
    private long stableSince = -1;
    private long lastSaverChange = Long.MIN_VALUE / 2;
    private long lastTrigger = Long.MIN_VALUE / 2;
    private long quietUntil;        // ignore FPS right after joins and reloads
    private long settledSince = Long.MIN_VALUE / 2; // start of the current run of normal in-world samples

    static final long SEC = 1_000_000_000L;
    private static final long SEC_CONST = 1_000_000_000L;

    public void configure(Values base, int targetFps, boolean tuneEnabled, boolean saverEnabled, int saverStrength) {
        boolean baseChanged = !base.same(this.base);
        this.base = base.copy();
        this.targetFps = targetFps;
        this.tuneEnabled = tuneEnabled && targetFps > 0;
        this.saverEnabled = saverEnabled;
        this.saverStrength = Math.max(0, Math.min(2, saverStrength));
        if (baseChanged) resetState();
        if (!this.tuneEnabled) tuneLevel = 0;
        if (!saverEnabled) saverLevel = 0;
    }

    public void resetState() {
        tuneLevel = 0;
        lowStreak = highStreak = 0;
        saverLevel = 0;
        dropStreak = 0;
        stableSince = -1;
        ceilingLevel = -1;
        ceilingBackoff = 120 * SEC;
    }

    /** Ignore FPS for a few seconds (world join, dimension change, resource reload, settings applied). */
    public void quiet(long now, long nanos) {
        quietUntil = Math.max(quietUntil, now + nanos);
        dropStreak = 0;
        lowStreak = 0;
        highStreak = 0;
    }

    public boolean saverActive() { return saverLevel > 0; }

    /** True once the 10 s FPS average only contains frames from normal play (and no lag spike is being handled). */
    public boolean steady(long now) { return settled(now) && saverLevel == 0; }

    /** True once the 10 s FPS average only contains frames from normal play. */
    private boolean settled(long now) { return now - settledSince >= 10 * SEC; }

    public int tuneLevel() { return tuneLevel; }

    /** Number of steps the tuner can take from the current base. */
    public int maxTuneLevel() { return tunerSteps(base).length - 1; }

    /**
     * Feed one FPS sample (call every 250 ms while in a world).
     * @param effectiveTarget the target after caps (max FPS, vsync) are taken into account
     */
    public void sample(long now, float currentFps, float avg5s, float avg10s, int effectiveTarget, boolean inWorld) {
        if (!inWorld || now < quietUntil) {
            dropStreak = 0;
            settledSince = now; // averages still hold loading-screen / menu frames: wait for 10 s of real play
            return;
        }
        updateSaver(now, currentFps, avg10s);
        if (now - lastEval >= 5 * SEC && settled(now)) {
            lastEval = now;
            updateTuner(now, avg5s, avg10s, effectiveTarget);
        }
    }

    private void updateSaver(long now, float current, float avg10s) {
        if (!saverEnabled) {
            saverLevel = 0;
            return;
        }
        float threshold = switch (saverStrength) {
            case 0 -> 0.45f;
            case 2 -> 0.65f;
            default -> 0.55f;
        };
        if (saverLevel == 0) {
            // Detect a sudden, real drop: two consecutive samples far below the recent average.
            if (settled(now) && avg10s >= 30 && current < avg10s * threshold && now - lastTrigger > 20 * SEC) {
                dropStreak++;
                if (dropStreak >= 2) {
                    saverLevel = 3;
                    preDropFps = avg10s;
                    lastTrigger = now;
                    lastSaverChange = now;
                    stableSince = -1;
                    dropStreak = 0;
                }
            } else {
                dropStreak = 0;
            }
            return;
        }
        // Active: wait for stable FPS, then restore one setting at a time.
        boolean stable = current >= preDropFps * 0.85f;
        if (!stable) {
            stableSince = -1;
            if (saverLevel < 3 && current < preDropFps * threshold && now - lastSaverChange > 3 * SEC) {
                saverLevel = 3; // got worse again while restoring: go back to full reduction
                lastSaverChange = now;
            }
            return;
        }
        if (stableSince < 0) stableSince = now;
        long needStable = saverLevel == 3 ? 8 * SEC : 5 * SEC;
        if (now - stableSince >= needStable && now - lastSaverChange >= 5 * SEC) {
            saverLevel--;
            lastSaverChange = now;
            stableSince = now;
        }
    }

    private void updateTuner(long now, float avg5s, float avg10s, int target) {
        if (!tuneEnabled || target <= 0 || saverLevel > 0) {
            lowStreak = highStreak = 0;
            return;
        }
        int max = maxTuneLevel();
        if (avg5s < target * 0.92f) {
            lowStreak++;
            highStreak = 0;
            if (lowStreak >= 2 && tuneLevel < max && now - lastTuneChange >= 8 * SEC) {
                // If we just climbed and immediately had to come back down, remember that ceiling for a while.
                if (now - lastTuneChange < 30 * SEC && highWasLastMove) {
                    ceilingLevel = tuneLevel + 1;
                    ceilingUntil = now + ceilingBackoff;
                    ceilingBackoff = Math.min(ceilingBackoff * 2, 900 * SEC);
                }
                tuneLevel++;
                highWasLastMove = false;
                lastTuneChange = now;
                lowStreak = 0;
            }
        } else if (avg10s > target * 1.25f) {
            highStreak++;
            lowStreak = 0;
            boolean ceilingBlocks = ceilingLevel >= 0 && now < ceilingUntil && tuneLevel - 1 < ceilingLevel;
            if (highStreak >= 3 && tuneLevel > 0 && !ceilingBlocks && now - lastTuneChange >= 15 * SEC) {
                tuneLevel--;
                highWasLastMove = true;
                lastTuneChange = now;
                highStreak = 0;
            }
        } else {
            lowStreak = highStreak = 0;
        }
    }

    private boolean highWasLastMove;

    /** The values that should currently be live in the game. */
    public Values effective() {
        Values[] steps = tunerSteps(base);
        Values v = steps[Math.min(tuneLevel, steps.length - 1)].copy();
        if (saverLevel > 0) {
            // Reductions, released in reverse order: level 3 = all three, 2 = entity+particles, 1 = particles only.
            if (saverLevel >= 1) v.particles = lower(v.particles, saverStrength == 0 ? 1 : 2);
            if (saverLevel >= 2) v.entityDistance = Math.max(0.5, v.entityDistance - (saverStrength == 0 ? 0.25 : 0.5));
            if (saverLevel >= 3 && saverStrength > 0) {
                double factor = saverStrength == 2 ? 0.6 : 0.75;
                v.renderDistance = Math.max(2, Math.min(v.renderDistance, (int) Math.floor(base.renderDistance * factor)));
            }
        }
        return v;
    }

    static String lower(String particles, int steps) {
        int i = indexOf(particles);
        return PARTICLE_ORDER[Math.min(PARTICLE_ORDER.length - 1, i + steps)];
    }

    static int indexOf(String particles) {
        for (int i = 0; i < PARTICLE_ORDER.length; i++) if (PARTICLE_ORDER[i].equals(particles)) return i;
        return 0;
    }

    /** Step ladder: render distance (2 chunks at a time) first, then entity distance, then particles. */
    static Values[] tunerSteps(Values base) {
        java.util.List<Values> list = new java.util.ArrayList<>();
        Values v = base.copy();
        list.add(v.copy());
        int rdFloor = Math.min(base.renderDistance, Math.max(4, base.renderDistance / 2));
        while (v.renderDistance - 2 >= rdFloor) {
            v.renderDistance -= 2;
            list.add(v.copy());
        }
        double edFloor = Math.min(base.entityDistance, Math.max(0.5, base.entityDistance * 0.5));
        while (v.entityDistance - 0.25 >= edFloor - 1e-9) {
            v.entityDistance = Math.round((v.entityDistance - 0.25) * 100) / 100.0;
            list.add(v.copy());
        }
        while (indexOf(v.particles) < PARTICLE_ORDER.length - 1) {
            v.particles = lower(v.particles, 1);
            list.add(v.copy());
        }
        return list.toArray(new Values[0]);
    }

    /** Short status line for the UI. */
    public String status() {
        if (saverLevel > 0) return "Lag-spike saver active, restoring gently";
        if (!tuneEnabled) return "Auto-tuning off";
        if (tuneLevel == 0) return "At profile settings";
        return "Lowered " + tuneLevel + " step" + (tuneLevel == 1 ? "" : "s") + " to reach target";
    }
}
