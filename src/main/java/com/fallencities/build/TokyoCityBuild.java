package com.fallencities.build;

import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Los edificios de la ciudad blanca de la meseta. La capa 0 de cada volumen es el suelo de la calle. Todo está limpio: sin desgaste,
 * sin plantas y con luz en cada planta, para que no salga nada. Los que se repiten comparten volumen.
 */
public final class TokyoCityBuild {
    /** Volumen y sitios de sus barriles (x, y, z, cámara): el loot se pone al escribirlo, para que cada copia tenga el suyo. */
    public record Piece(Vox v, List<int[]> barrels) {}

    static final String WHITE = "white_concrete", TRIM = "smooth_quartz", GRAY = "light_gray_concrete", DARK = "gray_concrete",
            GLASS = "light_blue_stained_glass", LIGHT = "sea_lantern", FLOOR = "calcite", STEEL = "create:industrial_iron_block|iron_block",
            SNOWPROOF = "light[level=15]"; // sobre una luz de azotea: sigue alumbrando aunque nieve

    private static final Map<Long, Piece> CACHE = new ConcurrentHashMap<>();

    public static Piece make(TokyoCityPlan.Bld b, long seed) {
        return CACHE.computeIfAbsent(Rand.hash(seed, b.key(), 0x7C17), k -> {
            Rand r = new Rand(k);
            List<int[]> bar = new ArrayList<>();
            Vox v = switch (b.kind()) {
                case TOWER, BLOCK -> tower(b, r, bar, false);
                case ARMOR -> tower(b, r, bar, true);
                case HOUSE -> house(b, r, bar);
                case HALL -> TokyoCityTech.hall(b.variant(), bar);
                case MAST -> TokyoCityTech.mast(b.variant(), bar);
                case SPIRE -> spire(b, bar);
            };
            return new Piece(v, List.copyOf(bar));
        });
    }

    /* ---------- planta ---------- */

    /** Qué celdas son del edificio, con las esquinas cortadas. */
    interface Shape { boolean in(int x, int z); }

    private static Shape chamfer(int w, int d, int inset, int c) {
        return (x, z) -> x >= inset && z >= inset && x < w - inset && z < d - inset && Math.min(x - inset, w - 1 - inset - x) + Math.min(z - inset, d - 1 - inset - z) >= c;
    }

    private static boolean edge(Shape s, int x, int z) {
        return s.in(x, z) && !(s.in(x - 1, z) && s.in(x + 1, z) && s.in(x, z - 1) && s.in(x, z + 1) && s.in(x - 1, z - 1) && s.in(x + 1, z + 1) && s.in(x - 1, z + 1) && s.in(x + 1, z - 1));
    }

    private static void layer(Vox v, Shape s, int y, String block) {
        BlockState b = B.s(block);
        for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (s.in(x, z)) v.set(x, y, z, b);
    }

    /* ---------- torres ---------- */

    private static Vox tower(TokyoCityPlan.Bld b, Rand r, List<int[]> bar, boolean armor) {
        int w = b.w(), d = b.d(), n = b.floors(), top = n * 5;
        Vox v = new Vox(w, top + 14, d, 0);
        int style = armor ? 3 : b.variant(), c = w >= 17 ? 4 : w >= 15 ? 2 : 1;
        int step = w >= 17 && n >= 9 ? n * 2 / 3 : n + 1; // a partir de esa planta se retranquea
        Shape low = chamfer(w, d, 0, c), high = chamfer(w, d, 2, c);
        Core core = w >= 13 ? new Core((w - 7) / 2, (d - 8) / 2) : null;
        for (int f = 0; f <= n; f++) {
            Shape s = f < step ? low : high, under = f <= step ? low : high;
            int y = f * 5;
            layer(v, under, y, f == n ? GRAY : FLOOR);
            // canto blanco de cada planta, y luces empotradas
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
                if (edge(under, x, z)) v.set(x, y, z, TRIM);
                else if (under.in(x, z) && x % 5 == 2 && z % 5 == 2) { v.set(x, y, z, LIGHT); if (f == n) v.set(x, y + 1, z, SNOWPROOF); }
            }
            if (f == n) break;
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
                if (!s.in(x, z)) continue;
                boolean wall = edge(s, x, z);
                for (int h = 1; h <= 4; h++) v.set(x, y + h, z, wall ? B.s(facade(style, x, z, h, f)) : B.AIR);
            }
            if (core != null) interior(v, s, core, y, f, n, w, d, b.variant(), bar);
            else small(v, s, y, f, n, w, d, b.variant(), bar);
        }
        // puertas: un hueco de 3 en cada cara, con su marquesina
        door(v, w / 2, 0, d / 2, 0, w, d);
        if (core != null) { core.open(v, top - 5); core.roof(v, top); }
        roof(v, n >= step ? high : low, top, b.variant(), armor, core);
        if (armor) armor(v, low, w, d, top);
        else if (b.variant() == 1 && w >= 13 && n >= 6) sign(v, w, d, Math.min(step * 5 - 2, 24), r);
        return v;
    }

    /** Las cuatro fachadas. */
    private static String facade(int style, int x, int z, int h, int f) {
        int k = x + z;
        return switch (style) {
            case 0 -> k % 3 == 0 ? WHITE : GLASS; // lamas verticales
            case 1 -> h == 1 || h == 4 ? WHITE : GLASS; // bandas corridas
            case 2 -> (k % 4 < 2 && h > 1 && h < 4) ? GLASS : WHITE; // ventanas iguales
            default -> h == 3 && k % 4 == 1 ? GLASS : (h == 2 ? GRAY : WHITE); // blindada: rendijas
        };
    }

    private static void door(Vox v, int cx, int z0, int cz, int x0, int w, int d) {
        for (int k = -1; k <= 1; k++) for (int h = 1; h <= 3; h++) {
            v.set(cx + k, h, 0, B.AIR); v.set(cx + k, h, d - 1, B.AIR);
            v.set(0, h, cz + k, B.AIR); v.set(w - 1, h, cz + k, B.AIR);
        }
        for (int k = -2; k <= 2; k++) {
            v.set(cx + k, 4, 0, TRIM); v.set(cx + k, 4, d - 1, TRIM); v.set(0, 4, cz + k, TRIM); v.set(w - 1, 4, cz + k, TRIM);
        }
        v.set(cx, 4, 0, LIGHT); v.set(cx, 4, d - 1, LIGHT); v.set(0, 4, cz, LIGHT); v.set(w - 1, 4, cz, LIGHT);
    }

    /**
     * Caja de escalera de 7 x 8 con dos tiros por planta (tres peldaños, descansillo y dos más). Se entra por el norte.
     * Interior: x0+1..x0+5, z0+1..z0+6.
     */
    record Core(int x0, int z0) {
        boolean in(int x, int z) { return x >= x0 && x < x0 + 7 && z >= z0 && z < z0 + 8; }

        /** Los peldaños y las paredes de la planta que empieza en y. El forjado de arriba se abre después con {@link #open}. */
        void draw(Vox v, int y) {
            for (int z = z0; z < z0 + 8; z++) for (int x = x0; x < x0 + 7; x++) {
                boolean wall = x == x0 || x == x0 + 6 || z == z0 + 7 || z == z0 && (x < x0 + 1 || x > x0 + 5);
                for (int h = 1; h <= 4; h++) v.set(x, y + h, z, wall ? B.s(x == x0 + 3 && z == z0 + 7 && h > 1 ? GLASS : WHITE) : B.AIR);
            }
            BlockState up = B.s("quartz_stairs[facing=south]"), back = B.s("quartz_stairs[facing=north]"), slab = B.s(TRIM);
            for (int a = 1; a <= 2; a++) {
                for (int k = 1; k <= 3; k++) v.set(x0 + a, y + k, z0 + 1 + k, up);
                v.set(x0 + 3 + a, y + 4, z0 + 4, back);
                v.set(x0 + 3 + a, y + 5, z0 + 3, back);
                v.set(x0 + 3 + a, y + 5, z0 + 2, slab);
            }
            for (int x = x0 + 1; x < x0 + 6; x++) for (int z = z0 + 5; z < z0 + 7; z++) v.set(x, y + 3, z, slab); // descansillo
            for (int z = z0 + 1; z < z0 + 5; z++) v.fill(x0 + 3, y + 1, z, x0 + 3, y + 4, z, TRIM); // tabique entre tiros
            v.set(x0 + 3, y + 4, z0 + 3, LIGHT);
            // por fuera: en las plantas retranqueadas las luces del suelo quedan bajo la fachada
            v.set(x0, y + 3, z0 + 4, LIGHT);
            v.set(x0 + 6, y + 3, z0 + 4, LIGHT);
        }

        /** El hueco del forjado de la planta de arriba (cota y + 5), sin quitar los peldaños que lo cruzan. */
        void open(Vox v, int y) {
            for (int a = 1; a <= 2; a++) {
                for (int z = z0 + 2; z < z0 + 7; z++) v.set(x0 + a, y + 5, z, B.AIR);
                for (int z = z0 + 4; z < z0 + 7; z++) v.set(x0 + 3 + a, y + 5, z, B.AIR);
                v.set(x0 + 3 + a, y + 5, z0 + 3, B.s("quartz_stairs[facing=north]"));
                v.set(x0 + 3 + a, y + 5, z0 + 2, B.s(TRIM));
                v.set(x0 + 3 + a, y + 5, z0 + 1, B.s(FLOOR));
            }
            for (int z = z0 + 5; z < z0 + 7; z++) v.set(x0 + 3, y + 5, z, B.AIR);
        }

        /** Casetón de salida a la azotea. */
        void roof(Vox v, int top) {
            for (int z = z0; z < z0 + 8; z++) for (int x = x0; x < x0 + 7; x++) {
                boolean wall = x == x0 || x == x0 + 6 || z == z0 + 7 || z == z0;
                for (int h = 1; h <= 3; h++) v.set(x, top + h, z, wall && !(z == z0 && x >= x0 + 4 && x <= x0 + 5 && h < 3) ? B.s(WHITE) : B.AIR);
                v.set(x, top + 4, z, x == x0 + 3 && z == z0 + 4 ? B.s(LIGHT) : B.s(TRIM));
            }
        }
    }

    /** Escalera y muebles de una planta: los mismos en todas. */
    private static void interior(Vox v, Shape s, Core core, int y, int f, int n, int w, int d, int variant, List<int[]> bar) {
        core.draw(v, y);
        if (f > 0) core.open(v, y - 5);
        for (int z = 2; z < d - 2; z++) for (int x = 2; x < w - 2; x++) {
            if (!s.in(x, z) || edge(s, x, z) || near(core, x, z)) continue;
            boolean byWall = edge(s, x - 1, z) || edge(s, x + 1, z) || edge(s, x, z - 1) || edge(s, x, z + 1);
            if (!byWall) continue;
            if (f == 0) { if ((x + z) % 6 == 0 && z > d / 2) v.set(x, y + 1, z, "another_furniture:white_sofa|smooth_quartz_stairs"); continue; }
            // un puesto de trabajo cada cuatro: mesa y taburete
            boolean alongX = edge(s, x, z - 1) || edge(s, x, z + 1);
            if ((alongX ? x : z) % 3 != 0) continue;
            v.set(x, y + 1, z, "smooth_quartz_slab[type=top]");
            int ix = alongX ? x : x + (edge(s, x - 1, z) ? 1 : -1), iz = alongX ? z + (edge(s, x, z - 1) ? 1 : -1) : z;
            if (s.in(ix, iz) && !near(core, ix, iz)) v.set(ix, y + 1, iz, "another_furniture:white_stool|quartz_slab");
        }
        if (f == 0) { // mostrador de recepción, vacío
            int x = w / 2, z = core.z0 - 2;
            if (z > 2) for (int a = -2; a <= 2; a++) v.set(x + a, y + 1, z, TRIM);
        }
        if (f == n / 2 + variant && f > 0) barrel(v, bar, core.x0 - 1, y + 1, core.z0 + 3, false);
    }

    private static boolean near(Core c, int x, int z) { return x >= c.x0 - 1 && x <= c.x0 + 7 && z >= c.z0 - 1 && z <= c.z0 + 8; }

    /** Los edificios estrechos suben por una escala en un rincón. */
    private static void small(Vox v, Shape s, int y, int f, int n, int w, int d, int variant, List<int[]> bar) {
        int x = w / 2, z = d - 2;
        v.fill(x, y + 1, z, x, y + 4, z, B.s("ladder[facing=north]"));
        v.set(x, y + 5, z, B.s("ladder[facing=north]"));
        v.fill(x, y + 1, z + 1, x, y + 5, z + 1, B.s(WHITE));
        if (f > 0) for (int a = 2; a < w - 2; a += 3) { v.set(a, y + 1, 1, "smooth_quartz_slab[type=top]"); v.set(a, y + 1, 2, "another_furniture:white_stool|quartz_slab"); }
        if (f > 0) v.set(w / 2, y, d / 2, LIGHT); // el techo de la planta de abajo
        if (f == n / 2 && variant == 0) barrel(v, bar, 1, y + 1, d / 2, false);
    }

    private static void roof(Vox v, Shape s, int top, int variant, boolean armor, Core core) {
        int w = v.sx, d = v.sz;
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            if (!s.in(x, z)) continue;
            if (edge(s, x, z)) v.set(x, top + 1, z, "diorite_wall");
        }
        if (core == null) { // la escala sale por una trampilla
            v.set(w / 2, top, d - 2, B.s("ladder[facing=north]"));
            v.set(w / 2, top, d - 1, B.s(TRIM));
            return;
        }
        if (armor) return;
        // máquinas de aire iguales en las esquinas y, en una de cada tres, antena
        for (int[] q : new int[][]{{3, 3}, {w - 5, 3}, {3, d - 5}}) {
            if (!s.in(q[0], q[1]) || core.in(q[0], q[1]) || core.in(q[0] + 1, q[1] + 1)) continue;
            v.fill(q[0], top + 1, q[1], q[0] + 1, top + 1, q[1] + 1, GRAY);
            v.set(q[0], top + 2, q[1], "create:encased_fan[facing=up]|iron_trapdoor");
        }
        if (variant == 0) { for (int h = 5; h <= 11; h++) v.set(core.x0 + 3, top + h, core.z0 + 4, h == 11 ? B.s("lightning_rod") : B.s("iron_bars")); v.set(core.x0 + 3, top + 4, core.z0 + 4, LIGHT); }
        if (variant == 1) for (int h = 1; h <= 7; h++) for (int z = 2; z < d - 2; z++) { if (s.in(1, z) && h <= 7 - Math.abs(z - d / 2) / 2) v.set(1, top + h, z, h % 3 == 0 ? GLASS : WHITE); }
    }

    /** Cartel de neón apagado en la fachada sur: un panel negro con tubos sin encender que no dicen nada. */
    private static void sign(Vox v, int w, int d, int high, Rand r) {
        String tube = r.chance(.5) ? "pink_stained_glass" : "cyan_stained_glass";
        for (int y = 7; y <= high; y++) for (int a = -2; a <= 2; a++) {
            boolean frame = y == 7 || y == high || Math.abs(a) == 2;
            int k = (y - 8) % 4;
            boolean on = !frame && k != 3 && (k == 0 ? r.chance(.8) : a == 0 || r.chance(.3));
            v.set(w / 2 + a, y, d - 1, frame ? GRAY : on ? tube : "black_concrete");
        }
    }

    /** Torres retráctiles: zócalo con franjas, aletas y placas de blindaje, como si fueran a hundirse. */
    private static void armor(Vox v, Shape s, int w, int d, int top) {
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            if (!edge(s, x, z)) continue;
            boolean door = x == 0 || x == w - 1 ? Math.abs(z - d / 2) <= 2 : (z == 0 || z == d - 1) && Math.abs(x - w / 2) <= 2;
            boolean corner = Math.min(x, w - 1 - x) + Math.min(z, d - 1 - z) <= 4;
            for (int y = 1; y <= top; y++) {
                if (y <= 2 && !door) v.set(x, y, z, (x + z + y) % 4 < 2 ? "black_concrete" : "yellow_concrete");
                else if (corner && y > 2) v.set(x, y, z, y % 10 == 0 ? LIGHT : STEEL);
            }
        }
        for (int y = top + 1; y <= top + 3; y++) { v.fill(2, y, 2, w - 3, y, d - 3, y == top + 3 ? "smooth_stone" : STEEL); }
        v.set(w / 2, top + 4, d / 2, LIGHT);
        v.set(w / 2, top + 5, d / 2, SNOWPROOF);
    }

    static void barrel(Vox v, List<int[]> bar, int x, int y, int z, boolean vault) {
        v.set(x, y, z, "barrel[facing=up]");
        bar.add(new int[]{x, y, z, vault ? 1 : 0});
    }

    /* ---------- casas ---------- */

    private static Vox house(TokyoCityPlan.Bld b, Rand r, List<int[]> bar) {
        int w = b.w(), n = b.floors(), top = n * 4;
        Vox v = new Vox(w, top + 5, w, 0);
        Shape s = chamfer(w, w, 0, 0);
        for (int f = 0; f <= n; f++) {
            int y = f * 4;
            layer(v, s, y, f == n ? GRAY : FLOOR);
            if (f > 0) v.set(w / 2, y, w / 2, LIGHT); // el techo de la planta de abajo
            if (f == n) break;
            for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) {
                boolean wall = x == 0 || z == 0 || x == w - 1 || z == w - 1;
                boolean win = wall && (x + z) % 3 != 0 && Math.min(x, w - 1 - x) + Math.min(z, w - 1 - z) > 1;
                for (int h = 1; h <= 3; h++) v.set(x, y + h, z, wall ? B.s(win && h == 2 ? GLASS : WHITE) : B.AIR);
            }
        }
        v.door(w / 2, 1, 0, "birch_door", Direction.SOUTH, false, false);
        v.set(w / 2, 3, 0, TRIM);
        // la misma habitación en todas
        v.set(1, 1, w - 3, "white_bed[facing=south,part=foot]"); v.set(1, 1, w - 2, "white_bed[facing=south,part=head]");
        v.set(w - 2, 1, w - 2, "smooth_quartz_slab[type=top]");
        v.set(w - 3, 1, w - 2, "another_furniture:white_stool|quartz_slab");
        if (b.variant() == 0) barrel(v, bar, w - 2, 1, 2, false);
        if (n == 2) {
            for (int y = 1; y <= 4; y++) v.set(w - 2, y, w / 2, "ladder[facing=west]");
            v.set(w - 2, 5, w / 2, "iron_trapdoor[facing=west,half=bottom,open=false]");
            v.set(w - 2, 5, w / 2, B.AIR);
            v.set(1, 5, 1, "smooth_quartz_slab[type=top]");
        }
        for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) if (x == 0 || z == 0 || x == w - 1 || z == w - 1) v.set(x, top + 1, z, "smooth_quartz_slab[type=bottom]");
        v.set(w / 2, top + 1, w / 2, SNOWPROOF);
        for (int a : new int[]{2, w - 3}) { v.set(a, top, a, LIGHT); v.set(a, top + 1, a, SNOWPROOF); } // que en la azotea no salga nada
        if (b.variant() == 2) for (int x = 2; x < w - 2; x++) v.set(x, top + 1, 1, "daylight_detector[inverted=true]"); // placas en fila
        return v;
    }

    /* ---------- las gemelas ---------- */

    /** Las dos torres mayores: planta hexagonal, lamas verticales y una corona cortada al bies que mira a su pareja. */
    private static Vox spire(TokyoCityPlan.Bld b, List<int[]> bar) {
        int w = 25, d = 25, n = b.floors(), top = n * 5, side = b.variant();
        Vox v = new Vox(w, top + 28, d, 0);
        Shape s = (x, z) -> TokyoCityPlan.hex(x - 12, z - 12) <= 11.6;
        Core core = new Core(9, 9);
        for (int f = 0; f <= n; f++) {
            int y = f * 5;
            layer(v, s, y, f == n ? GRAY : FLOOR);
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
                if (edge(s, x, z)) v.set(x, y, z, TRIM);
                else if (s.in(x, z) && x % 5 == 2 && z % 5 == 2) { v.set(x, y, z, LIGHT); if (f == n) v.set(x, y + 1, z, SNOWPROOF); }
            }
            if (f == n) break;
            for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
                if (!s.in(x, z)) continue;
                boolean wall = edge(s, x, z);
                // seis aristas macizas con una línea de luz y el resto cristal
                boolean rib = wall && (Math.abs(Math.abs(x - 12) - 6) <= 1 && Math.abs(z - 12) >= 9 || Math.abs(z - 12) <= 1 && Math.abs(x - 12) >= 11);
                for (int h = 1; h <= 4; h++) v.set(x, y + h, z, !wall ? B.AIR : rib ? B.s(WHITE) : B.s((x + z) % 4 == 0 ? TRIM : GLASS));
            }
            interior(v, s, core, y, f, n, w, d, 9, bar);
            if (f == n - 1) barrel(v, bar, 6, y + 1, 12, true);
            else if (f % 9 == 4) barrel(v, bar, core.x0 - 1, y + 1, core.z0 + 3, false);
        }
        door(v, 12, 0, 12, 0, w, d);
        // hueco de entrada: las puertas quedan en la pared del hexágono
        for (int k = -1; k <= 1; k++) for (int h = 1; h <= 3; h++) for (int q = 0; q < 6; q++) {
            if (s.in(12 + k, q) && edge(s, 12 + k, q)) v.set(12 + k, h, q, B.AIR);
            if (s.in(12 + k, 24 - q) && edge(s, 12 + k, 24 - q)) v.set(12 + k, h, 24 - q, B.AIR);
        }
        core.open(v, top - 5);
        core.roof(v, top);
        // corona al bies: sube hacia la otra torre
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            if (!edge(s, x, z)) continue;
            int across = side == 0 ? x : side == 1 ? 24 - x : side == 2 ? z : 24 - z;
            int h = 4 + across * 3 / 4;
            for (int k = 1; k <= h; k++) v.set(x, top + k, z, k == h ? LIGHT : (x + z) % 3 == 0 ? GLASS : WHITE);
        }
        return v;
    }

    private TokyoCityBuild() {}
}
