package dev.placefps.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds keys bound to more than one action in a profile. */
public final class KeyConflicts {
    private KeyConflicts() {}

    public static final String UNBOUND = "key.keyboard.unknown";

    /** Returns groups of mapping names that share the same key (with the same modifier). */
    public static List<List<String>> find(Map<String, String> keybinds) {
        Map<String, List<String>> byKey = new LinkedHashMap<>();
        if (keybinds == null) return List.of();
        for (Map.Entry<String, String> e : keybinds.entrySet()) {
            String key = e.getValue();
            if (key == null || key.isEmpty() || key.startsWith(UNBOUND)) continue;
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(e.getKey());
        }
        List<List<String>> out = new ArrayList<>();
        for (List<String> names : byKey.values()) {
            if (names.size() < 2) continue;
            // Hotbar slots / debug keys commonly share keys on purpose in some setups; still report, UI explains.
            out.add(names);
        }
        return out;
    }

    /**
     * Like {@link #find(Map)}, but ignores groups where every action is still on its game default
     * (the game itself ships some actions sharing a key on purpose, e.g. debug or spectator keys).
     */
    public static List<List<String>> find(Map<String, String> keybinds, Map<String, String> defaults) {
        List<List<String>> out = new ArrayList<>();
        for (List<String> g : find(keybinds)) {
            boolean allDefault = true;
            for (String n : g) if (!keybinds.get(n).equals(defaults.get(n))) allDefault = false;
            if (!allDefault) out.add(g);
        }
        return out;
    }

    /** Like {@link #using(Map, String, String)}, but ignores pairs that are both still on game defaults. */
    public static List<String> using(Map<String, String> keybinds, String key, String self, Map<String, String> defaults) {
        List<String> out = using(keybinds, key, self);
        if (key != null && key.equals(defaults.get(self))) out.removeIf(n -> keybinds.get(n).equals(defaults.get(n)));
        return out;
    }

    /** Returns the names of mappings (other than {@code self}) that already use {@code key}. */
    public static List<String> using(Map<String, String> keybinds, String key, String self) {
        List<String> out = new ArrayList<>();
        if (key == null || key.startsWith(UNBOUND)) return out;
        keybinds.forEach((name, k) -> {
            if (!name.equals(self) && key.equals(k)) out.add(name);
        });
        return out;
    }
}
