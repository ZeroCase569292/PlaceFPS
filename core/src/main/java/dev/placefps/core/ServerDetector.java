package dev.placefps.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Guesses what kind of server you are playing on from things the game already shows you:
 * the server address and name, its MOTD, the sidebar scoreboard (title and lines) and your game mode.
 * Big networks change the sidebar per game, so the guess follows you from lobby to game.
 *
 * <p>It is a keyword guess, so it can be wrong; a profile you pick for a place yourself always wins.
 */
public final class ServerDetector {
    private ServerDetector() {}

    public enum Kind {
        PVP("PvP"), SURVIVAL("Survival"), CREATIVE("Creative / build"), UNKNOWN("Unknown");

        public final String label;

        Kind(String label) { this.label = label; }
    }

    /** What the client can see. Any field may be empty. */
    public static final class Signals {
        public String address = "";
        public String listName = "";
        public String motd = "";
        public String sidebarTitle = "";
        public List<String> sidebarLines = new ArrayList<>();
        /** survival, creative, adventure, spectator */
        public String gameMode = "";
        /** Tab list header and footer text. */
        public String tabList = "";
        /** Boss bar titles. */
        public List<String> bossBars = new ArrayList<>();
        /** Names of the items in your hotbar (lobby items like "Play Bed Wars"). */
        public List<String> hotbar = new ArrayList<>();
    }

    public static final class Guess {
        public final Kind kind;
        /** Short human reason, e.g. "scoreboard says \"BED WARS\"". */
        public final String reason;
        /** How far ahead the winning kind is (0 for UNKNOWN). Big margins are trusted at once. */
        public final int margin;

        Guess(Kind kind, String reason) { this(kind, reason, 0); }

        Guess(Kind kind, String reason, int margin) {
            this.kind = kind;
            this.reason = reason;
            this.margin = margin;
        }

        @Override
        public String toString() { return kind.label + (reason.isEmpty() ? "" : " (" + reason + ")"); }
    }

    private record Rule(String word, Kind kind, int weight) {}

    // Longer phrases first: "survival games" is PvP, plain "survival" is not.
    private static final Rule[] RULES = {
            new Rule("survival games", Kind.PVP, 3), new Rule("hunger games", Kind.PVP, 3), new Rule("battle royale", Kind.PVP, 3),
            new Rule("build battle", Kind.CREATIVE, 3), new Rule("speed builders", Kind.CREATIVE, 3),
            new Rule("bed wars", Kind.PVP, 3), new Rule("bedwars", Kind.PVP, 3), new Rule("sky wars", Kind.PVP, 3), new Rule("skywars", Kind.PVP, 3),
            new Rule("kitpvp", Kind.PVP, 3), new Rule("kit pvp", Kind.PVP, 3), new Rule("pvp", Kind.PVP, 3), new Rule("practice", Kind.PVP, 2),
            new Rule("duels", Kind.PVP, 3), new Rule("duel", Kind.PVP, 2), new Rule("uhc", Kind.PVP, 3), new Rule("the bridge", Kind.PVP, 3),
            new Rule("sumo", Kind.PVP, 2), new Rule("boxing", Kind.PVP, 2), new Rule("nodebuff", Kind.PVP, 3), new Rule("hcf", Kind.PVP, 3),
            new Rule("factions", Kind.PVP, 2), new Rule("ranked", Kind.PVP, 2), new Rule("elo", Kind.PVP, 2), new Rule("kills", Kind.PVP, 2),
            new Rule("killstreak", Kind.PVP, 2), new Rule("arena", Kind.PVP, 1), new Rule("combo", Kind.PVP, 1), new Rule("minemen", Kind.PVP, 3),
            new Rule("pvp.land", Kind.PVP, 3), new Rule("lifesteal", Kind.PVP, 2), new Rule("final kills", Kind.PVP, 3), new Rule("beds broken", Kind.PVP, 3),
            new Rule("survival", Kind.SURVIVAL, 3), new Rule("smp", Kind.SURVIVAL, 3), new Rule("towny", Kind.SURVIVAL, 3), new Rule("skyblock", Kind.SURVIVAL, 3),
            new Rule("oneblock", Kind.SURVIVAL, 3), new Rule("earth", Kind.SURVIVAL, 1), new Rule("economy", Kind.SURVIVAL, 2), new Rule("vanilla", Kind.SURVIVAL, 1),
            new Rule("claims", Kind.SURVIVAL, 2), new Rule("anarchy", Kind.SURVIVAL, 2), new Rule("prison", Kind.SURVIVAL, 2), new Rule("balance", Kind.SURVIVAL, 1),
            new Rule("creative", Kind.CREATIVE, 3), new Rule("plots", Kind.CREATIVE, 3), new Rule("plot", Kind.CREATIVE, 2), new Rule("freebuild", Kind.CREATIVE, 3),
            new Rule("builders", Kind.CREATIVE, 2),
            // PvP game modes and stats
            new Rule("crystal pvp", Kind.PVP, 3), new Rule("cpvp", Kind.PVP, 3), new Rule("crystal", Kind.PVP, 1), new Rule("ffa", Kind.PVP, 3),
            new Rule("egg wars", Kind.PVP, 3), new Rule("eggwars", Kind.PVP, 3), new Rule("build uhc", Kind.PVP, 3), new Rule("buhc", Kind.PVP, 3),
            new Rule("nethpot", Kind.PVP, 3), new Rule("netherite pot", Kind.PVP, 3), new Rule("pot pvp", Kind.PVP, 3), new Rule("gapple", Kind.PVP, 2),
            new Rule("mace", Kind.PVP, 1), new Rule("boxpvp", Kind.PVP, 3), new Rule("the pit", Kind.PVP, 3), new Rule("capture the flag", Kind.PVP, 3),
            new Rule("ctf", Kind.PVP, 2), new Rule("kdr", Kind.PVP, 2), new Rule("k d", Kind.PVP, 2), new Rule("deaths", Kind.PVP, 1),
            new Rule("streak", Kind.PVP, 1), new Rule("kit", Kind.PVP, 1), new Rule("kits", Kind.PVP, 1), new Rule("opponent", Kind.PVP, 2),
            new Rule("1v1", Kind.PVP, 3), new Rule("2v2", Kind.PVP, 2), new Rule("pvp arena", Kind.PVP, 3),
            new Rule("team deathmatch", Kind.PVP, 3), new Rule("hardcore factions", Kind.PVP, 3),
            // Survival-style servers and their sidebar words
            new Rule("money", Kind.SURVIVAL, 1), new Rule("claim", Kind.SURVIVAL, 2), new Rule("land", Kind.SURVIVAL, 1), new Rule("island", Kind.SURVIVAL, 2),
            new Rule("jobs", Kind.SURVIVAL, 2), new Rule("mcmmo", Kind.SURVIVAL, 3), new Rule("homes", Kind.SURVIVAL, 2), new Rule("auction", Kind.SURVIVAL, 2),
            new Rule("playtime", Kind.SURVIVAL, 1), new Rule("nations", Kind.SURVIVAL, 2), new Rule("civilization", Kind.SURVIVAL, 2),
            new Rule("hardcore", Kind.SURVIVAL, 1), new Rule("season", Kind.SURVIVAL, 1), new Rule("2b2t", Kind.SURVIVAL, 3),
            new Rule("semi vanilla", Kind.SURVIVAL, 3), new Rule("cobblemon", Kind.SURVIVAL, 3), new Rule("pixelmon", Kind.SURVIVAL, 3),
            new Rule("rpg", Kind.SURVIVAL, 1), new Rule("mmo", Kind.SURVIVAL, 1), new Rule("gens", Kind.SURVIVAL, 1),
            // Building
            new Rule("plot id", Kind.CREATIVE, 3), new Rule("plotsquared", Kind.CREATIVE, 3), new Rule("worldedit", Kind.CREATIVE, 2),
            new Rule("build", Kind.CREATIVE, 1), new Rule("creative plots", Kind.CREATIVE, 3),
    };

    static {
        // Longest phrase first, so "final kills" wins over "kills" and "survival games" over "survival".
        java.util.Arrays.sort(RULES, (a, b) -> b.word.length() - a.word.length());
    }

    /** Removes colour codes and odd characters, lowercases, and pads with spaces for word matching. */
    static String clean(String s) {
        if (s == null) return " ";
        // Fancy server fonts: full-width letters (NFKC) and small caps like ʙᴇᴅᴡᴀʀꜱ become plain letters.
        String n = java.text.Normalizer.normalize(s.replaceAll("§.", ""), java.text.Normalizer.Form.NFKC);
        StringBuilder b = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            int k = SMALL_CAPS.indexOf(c);
            b.append(k >= 0 ? (char) ('a' + k) : c);
        }
        String t = b.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.]+", " ").trim();
        return " " + t + " ";
    }

    /** Small-caps letters a..z as servers use them in scoreboards (x has no small cap, so plain x stands in). */
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private static boolean has(String text, String word) {
        if (word.contains(".")) return text.contains(word);
        return text.contains(" " + word + " ") || text.contains(" " + word + "s ");
    }

    public static Guess guess(Signals s) {
        Map<Kind, Integer> score = new EnumMap<>(Kind.class);
        String[] reason = new String[Kind.values().length];
        int[] best = new int[Kind.values().length];
        addText(score, reason, best, clean(s.sidebarTitle), 4, "scoreboard says \"" + trim(s.sidebarTitle) + "\"");
        StringBuilder lines = new StringBuilder();
        for (String l : s.sidebarLines) lines.append(' ').append(l);
        addText(score, reason, best, clean(lines.toString()), 3, "scoreboard shows \"%s\"");
        addText(score, reason, best, clean(s.motd), 2, "server message mentions \"%s\"");
        addText(score, reason, best, clean(s.listName), 2, "server name mentions \"%s\"");
        addText(score, reason, best, clean(s.address), 2, "address mentions \"%s\"");
        addText(score, reason, best, clean(s.tabList), 2, "tab list mentions \"%s\"");
        StringBuilder bars = new StringBuilder();
        for (String l : s.bossBars) bars.append(' ').append(l);
        addText(score, reason, best, clean(bars.toString()), 3, "boss bar says \"%s\"");
        StringBuilder items = new StringBuilder();
        for (String l : s.hotbar) items.append(" | ").append(l);
        addText(score, reason, best, clean(items.toString()), 1, "hotbar item \"%s\"");
        if ("creative".equalsIgnoreCase(s.gameMode)) add(score, reason, best, Kind.CREATIVE, 4, "you are in creative mode");

        Kind top = Kind.UNKNOWN;
        int topScore = 0, second = 0;
        for (Map.Entry<Kind, Integer> e : score.entrySet()) {
            int v = e.getValue();
            if (v > topScore) {
                second = topScore;
                topScore = v;
                top = e.getKey();
            } else if (v > second) {
                second = v;
            }
        }
        if (topScore < 3 || topScore - second < 2) return new Guess(Kind.UNKNOWN, topScore == 0 ? "no hints" : "mixed hints");
        return new Guess(top, reason[top.ordinal()], topScore - second);
    }

    private static void addText(Map<Kind, Integer> score, String[] reason, int[] best, String text, int sourceWeight, String why) {
        if (text.isBlank()) return;
        String t = text;
        for (Rule r : RULES) {
            if (has(t, r.word)) {
                add(score, reason, best, r.kind, r.weight * sourceWeight, why.contains("%s") ? String.format(why, r.word) : why);
                t = t.replace(" " + r.word + " ", " ").replace(" " + r.word + "s ", " "); // count each phrase once
            }
        }
    }

    private static void add(Map<Kind, Integer> score, String[] reason, int[] best, Kind k, int points, String why) {
        score.merge(k, points, Integer::sum);
        if (points > best[k.ordinal()]) {
            best[k.ordinal()] = points;
            reason[k.ordinal()] = why;
        }
    }

    private static String trim(String s) {
        String t = s == null ? "" : s.replaceAll("§.", "").trim();
        return t.length() > 24 ? t.substring(0, 24) + "..." : t;
    }
}
