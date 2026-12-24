package com.fallencities.build;

import net.minecraft.core.Direction;

/** Rótulos de fachada con bloques: letras de cinco de alto y tres de ancho, salvo la N, la M y algunas cirílicas. */
final class Glyphs {
    /** Las que se usan: cinco filas. */
    private static final java.util.Map<Character, String> ART = java.util.Map.ofEntries(
            // cirílico, para los rótulos de Prípiat
            e('А', "###,#.#,###,#.#,#.#"), e('В', "##.,#.#,##.,#.#,##."), e('Г', "###,#..,#..,#..,#.."), e('Е', "###,#..,##.,#..,###"), e('И', "#...#,#..##,#.#.#,##..#,#...#"),
            e('І', "###,.#.,.#.,.#.,###"), e('Й', "#.#.#,#...#,#..##,#.#.#,##..#"), e('К', "#.#,#.#,##.,#.#,#.#"), e('Л', ".##,#.#,#.#,#.#,#.#"), e('М', "#...#,##.##,#.#.#,#...#,#...#"),
            e('Н', "#.#,#.#,###,#.#,#.#"), e('О', "###,#.#,#.#,#.#,###"), e('П', "###,#.#,#.#,#.#,#.#"), e('Р', "###,#.#,###,#..,#.."), e('С', "###,#..,#..,#..,###"),
            e('Т', "###,.#.,.#.,.#.,.#."), e('У', "#.#,#.#,###,..#,###"), e('Ь', "#..,#..,###,#.#,###"), e('Э', "###,..#,.##,..#,###"), e('Я', ".###,#..#,.###,.#.#,#..#"),
            e('A', "###,#.#,###,#.#,#.#"), e('C', "###,#..,#..,#..,###"), e('D', "##.,#.#,#.#,#.#,##."), e('E', "###,#..,##.,#..,###"),
            e('I', "###,.#.,.#.,.#.,###"), e('L', "#..,#..,#..,#..,###"), e('N', "#..#,##.#,#.##,#..#,#..#"), e('O', "###,#.#,#.#,#.#,###"),
            e('P', "###,#.#,###,#..,#.."), e('R', "##.,#.#,##.,#.#,#.#"), e('S', "###,#..,###,..#,###"), e('T', "###,.#.,.#.,.#.,.#."),
            e('U', "#.#,#.#,#.#,#.#,###"), e('M', "#...#,##.##,#.#.#,#...#,#...#"), e('Z', "###,..#,.#.,#..,###"), e('-', "...,...,###,...,..."),
            e('0', "###,#.#,#.#,#.#,###"), e('1', ".#.,##.,.#.,.#.,###"), e('2', "###,..#,###,#..,###"), e('3', "###,..#,.##,..#,###"), e('4', "#.#,#.#,###,..#,..#"),
            e('6', "###,#..,###,#.#,###"), e('7', "###,..#,..#,.#.,.#."), e('9', "###,#.#,###,..#,###"));

    private static java.util.Map.Entry<Character, String> e(char c, String art) { return java.util.Map.entry(c, art); }

    static int width(String t) { int w = -1; for (char c : t.toCharArray()) w += wide(c) + 1; return w; }

    private static int wide(char c) { String a = ART.get(c); return a == null ? 3 : a.indexOf(','); }

    /** Desde (x, y, z), esquina de abajo a la izquierda según lo lee quien mira la cara f. Falta alguna pieza según miss. */
    static void put(Vox v, com.fallencities.util.Rand r, int x, int y, int z, Direction f, String text, String block, double miss) {
        int dx = f == Direction.NORTH ? -1 : f == Direction.SOUTH ? 1 : 0, dz = f == Direction.EAST ? -1 : f == Direction.WEST ? 1 : 0;
        for (int k = 0, o = 0; k < text.length(); o += wide(text.charAt(k++)) + 1) {
            String a = ART.get(text.charAt(k));
            if (a == null) continue;
            int w = wide(text.charAt(k));
            for (int q = 0; q < 5; q++) for (int c = 0; c < w; c++) if (a.charAt(q * (w + 1) + c) == '#' && !r.chance(miss)) v.set(x + dx * (o + c), y + 4 - q, z + dz * (o + c), block);
        }
    }

    private Glyphs() {}
}
