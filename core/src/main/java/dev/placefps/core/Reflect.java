package dev.placefps.core;

import java.lang.reflect.Method;

/**
 * Small reflection helpers for optional integrations (Iris) and for reading GPU / monitor info
 * whose API changed between Minecraft versions. Every call is guarded: failures return null.
 */
public final class Reflect {
    private Reflect() {}

    public static Object call(Object target, String method, Object... args) {
        if (target == null) return null;
        try {
            Class<?> c = target instanceof Class<?> k ? k : target.getClass();
            for (Method m : c.getMethods()) {
                if (m.getName().equals(method) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    return m.invoke(target instanceof Class<?> ? null : target, args);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static Object staticCall(String className, String method, Object... args) {
        try {
            Class<?> c = Class.forName(className);
            for (Method m : c.getMethods()) {
                if (m.getName().equals(method) && m.getParameterCount() == args.length) return m.invoke(null, args);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Best-effort GPU name across versions. Never throws. */
    public static String gpuName() {
        // 1.21.5+ : RenderSystem.getDevice().getRenderer()
        Object device = staticCall("com.mojang.blaze3d.systems.RenderSystem", "getDevice");
        Object r = call(device, "getRenderer");
        if (r instanceof String s && !s.isBlank()) return s;
        // 26.x : device.getDeviceInfo() -> some name accessor
        Object info = call(device, "getDeviceInfo");
        if (info != null) {
            for (String m : new String[]{"name", "deviceName", "getName", "getDeviceName", "renderer", "getRenderer"}) {
                Object v = call(info, m);
                if (v instanceof String s && !s.isBlank()) return s;
            }
        }
        // <= 1.21.4 : GlUtil.getRenderer()
        Object gl = staticCall("com.mojang.blaze3d.platform.GlUtil", "getRenderer");
        if (gl instanceof String s && !s.isBlank()) return s;
        Object desc = staticCall("com.mojang.blaze3d.systems.RenderSystem", "getBackendDescription");
        if (desc instanceof String s && !s.isBlank()) return s;
        return "";
    }

    // ------------------------------------------------------------------ battery (OSHI ships with Minecraft)

    private static Object oshiHal;

    /** Reads laptop battery state through OSHI. Slow-ish: call from a background thread. Null if unavailable. */
    public static PlaceFps.Power power() {
        try {
            if (oshiHal == null) {
                Object si = Class.forName("oshi.SystemInfo").getConstructor().newInstance();
                oshiHal = Class.forName("oshi.SystemInfo").getMethod("getHardware").invoke(si);
            }
            Class<?> hal = Class.forName("oshi.hardware.HardwareAbstractionLayer");
            Class<?> ps = Class.forName("oshi.hardware.PowerSource");
            java.util.List<?> sources = (java.util.List<?>) hal.getMethod("getPowerSources").invoke(oshiHal);
            boolean battery = false, online = true;
            double best = 0;
            for (Object s : sources) {
                double pct = ((Number) ps.getMethod("getRemainingCapacityPercent").invoke(s)).doubleValue();
                if (pct <= 0) continue; // desktops report no usable battery
                battery = true;
                best = Math.max(best, pct);
                boolean on = (Boolean) ps.getMethod("isPowerOnLine").invoke(s);
                boolean discharging = (Boolean) ps.getMethod("isDischarging").invoke(s);
                if (!on || discharging) online = false;
            }
            return new PlaceFps.Power(battery, !battery || online, (int) Math.round(best * 100));
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Iris (optional)

    private static Object irisConfig() {
        Object api = staticCall("net.irisshaders.iris.api.v0.IrisApi", "getInstance");
        return call(api, "getConfig");
    }

    public static boolean irisPresent() {
        try {
            Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Boolean irisShadersEnabled() {
        Object v = call(irisConfig(), "areShadersEnabled");
        return v instanceof Boolean b ? b : null;
    }

    public static void irisSetShaders(boolean enabled) {
        Boolean now = irisShadersEnabled();
        if (now != null && now == enabled) return;
        call(irisConfig(), "setShadersEnabledAndApply", enabled);
    }
}
