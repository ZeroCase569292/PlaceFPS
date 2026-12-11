package dev.placefps.core.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Small hand-drawn pixel icons (9x9), rendered as merged horizontal runs.
 * No fonts, no emoji, no textures.
 */
public final class Icons {
    private Icons() {}

    public static final Icon PROFILES = Icon.of(
            ".........",
            ".##...##.",
            ".##...##.",
            ".........",
            ".##...##.",
            ".##...##.",
            ".........",
            ".........",
            ".........");
    public static final Icon SLIDERS = Icon.of(
            "...#.....",
            "#########",
            "...#.....",
            ".........",
            "......#..",
            "#########",
            "......#..",
            ".........",
            ".........");
    public static final Icon PIN = Icon.of(
            "..#####..",
            ".##...##.",
            ".#..#..#.",
            ".##...##.",
            "..##.##..",
            "...###...",
            "....#....",
            ".........",
            ".........");
    public static final Icon CHART = Icon.of(
            "#........",
            "#.....##.",
            "#....#...",
            "#.##.#...",
            "##..#....",
            "#........",
            "#########",
            ".........",
            ".........");
    public static final Icon KEYBOARD = Icon.of(
            ".........",
            "#########",
            "#.#.#.#.#",
            "#########",
            "#.#####.#",
            "#########",
            ".........",
            ".........",
            ".........");
    public static final Icon GEAR = Icon.of(
            "...#.#...",
            ".#######.",
            "..##.##..",
            "###...###",
            "..##.##..",
            ".#######.",
            "...#.#...",
            ".........",
            ".........");
    public static final Icon UNDO = Icon.of(
            "..#......",
            ".##......",
            "#######..",
            ".##....#.",
            "..#.....#",
            "........#",
            ".......#.",
            "....###..",
            ".........");
    public static final Icon PLUS = Icon.of(
            "....#....",
            "....#....",
            "....#....",
            "#########",
            "....#....",
            "....#....",
            "....#....",
            ".........",
            ".........");
    public static final Icon COPY = Icon.of(
            "#####....",
            "#...#....",
            "#..#####.",
            "#..#...#.",
            "####...#.",
            "...#...#.",
            "...#####.",
            ".........",
            ".........");
    public static final Icon SHARE = Icon.of(
            "....#....",
            "...###...",
            "..#.#.#..",
            "....#....",
            "#...#...#",
            "#.......#",
            "#########",
            ".........",
            ".........");
    public static final Icon IMPORT = Icon.of(
            "....#....",
            "....#....",
            "..#.#.#..",
            "...###...",
            "#...#...#",
            "#.......#",
            "#########",
            ".........",
            ".........");
    public static final Icon TRASH = Icon.of(
            "...###...",
            "#########",
            ".#.....#.",
            ".#.#.#.#.",
            ".#.#.#.#.",
            ".#.....#.",
            "..#####..",
            ".........",
            ".........");
    public static final Icon CHECK = Icon.of(
            ".........",
            "........#",
            ".......#.",
            "#.....#..",
            ".#...#...",
            "..#.#....",
            "...#.....",
            ".........",
            ".........");
    public static final Icon PLAY = Icon.of(
            ".#.......",
            ".###.....",
            ".#####...",
            ".#######.",
            ".#####...",
            ".###.....",
            ".#.......",
            ".........",
            ".........");
    public static final Icon BACK = Icon.of(
            "...#.....",
            "..#......",
            ".#.......",
            "#########",
            ".#.......",
            "..#......",
            "...#.....",
            ".........",
            ".........");
    public static final Icon CLOSE = Icon.of(
            "#.......#",
            ".#.....#.",
            "..#...#..",
            "...#.#...",
            "..#...#..",
            ".#.....#.",
            "#.......#",
            ".........",
            ".........");
    public static final Icon EDIT = Icon.of(
            "......##.",
            ".....#..#",
            "....#..#.",
            "...#..#..",
            "..#..#...",
            ".##.#....",
            ".###.....",
            ".........",
            ".........");
    public static final Icon WARN = Icon.of(
            "....#....",
            "...#.#...",
            "...#.#...",
            "..#.#.#..",
            "..#...#..",
            ".#..#..#.",
            "#########",
            ".........",
            ".........");
    public static final Icon LINK = Icon.of(
            "....###..",
            "...#...#.",
            "...#...#.",
            "..#.###..",
            "..###.#..",
            ".#...#...",
            ".#...#...",
            "..###....",
            ".........");
    public static final Icon GAUGE = Icon.of(
            "..#####..",
            ".#.....#.",
            "#.....#.#",
            "#....#..#",
            "#...#...#",
            "#.......#",
            ".#.....#.",
            ".........",
            ".........");

    /** A 9x9 bitmap stored as runs so drawing costs a handful of fills. */
    public static final class Icon {
        final int[] runs; // groups of (row, startCol, endColExclusive)

        private Icon(int[] runs) { this.runs = runs; }

        static Icon of(String... rows) {
            List<Integer> r = new ArrayList<>();
            for (int y = 0; y < rows.length; y++) {
                String row = rows[y];
                int x = 0;
                while (x < row.length()) {
                    if (row.charAt(x) == '#') {
                        int s = x;
                        while (x < row.length() && row.charAt(x) == '#') x++;
                        r.add(y);
                        r.add(s);
                        r.add(x);
                    } else {
                        x++;
                    }
                }
            }
            int[] a = new int[r.size()];
            for (int i = 0; i < a.length; i++) a[i] = r.get(i);
            return new Icon(a);
        }

        /** Draws at (x, y) with pixel size px (1 = 9x9 GUI pixels). */
        public void draw(Gfx g, int x, int y, int px, int color) {
            for (int i = 0; i < runs.length; i += 3) {
                g.fill(x + runs[i + 1] * px, y + runs[i] * px, x + runs[i + 2] * px, y + (runs[i] + 1) * px, color);
            }
        }
    }
}
