package dev.placefps.core;

import java.util.Locale;

/**
 * Where the player currently is. Binding keys are plain strings so they serialize cleanly:
 * "server:play.example.net", "world:My World", and either of those plus "|dim:minecraft:the_nether".
 */
public final class Place {
    public enum Kind { SERVER, WORLD, NONE }

    public final Kind kind;
    public final String id;        // normalized server address or world folder/name
    public final String dimension; // e.g. minecraft:overworld, may be null

    public Place(Kind kind, String id, String dimension) {
        this.kind = kind;
        this.id = id == null ? "" : id;
        this.dimension = dimension;
    }

    public static final Place NONE = new Place(Kind.NONE, "", null);

    public static String normalizeServer(String address) {
        if (address == null) return "";
        String a = address.trim().toLowerCase(Locale.ROOT);
        if (a.endsWith(":25565")) a = a.substring(0, a.length() - 6);
        if (a.endsWith(".")) a = a.substring(0, a.length() - 1);
        return a;
    }

    public Place withDimension(String dim) {
        return new Place(kind, id, dim);
    }

    /** Key for the place itself, ignoring dimension. */
    public String baseKey() {
        return switch (kind) {
            case SERVER -> "server:" + id;
            case WORLD -> "world:" + id;
            case NONE -> "";
        };
    }

    /** Key for the place plus the current dimension. */
    public String dimensionKey() {
        return dimension == null || kind == Kind.NONE ? null : baseKey() + "|dim:" + dimension;
    }

    /** Key for a dimension anywhere (e.g. "always use Pretty in the End"). */
    public String anyDimensionKey() {
        return dimension == null ? null : "dim:" + dimension;
    }

    public String displayName() {
        String base = switch (kind) {
            case SERVER -> id;
            case WORLD -> id;
            case NONE -> "Menu";
        };
        return dimension == null ? base : base + " / " + prettyDimension(dimension);
    }

    public static String prettyDimension(String dim) {
        if (dim == null) return "";
        String path = dim.contains(":") ? dim.substring(dim.indexOf(':') + 1) : dim;
        String[] parts = path.replace('/', '_').split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Place p && p.kind == kind && p.id.equals(id)
                && (p.dimension == null ? dimension == null : p.dimension.equals(dimension));
    }

    @Override
    public int hashCode() { return kind.hashCode() * 31 + id.hashCode(); }
}
