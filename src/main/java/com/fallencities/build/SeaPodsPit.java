package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Restos de la obra en el foso de la base submarina: taladro, grúa, andamio y vigas. Todo bajo el agua: lo que no es un bloque entero va inundado. La capa 0 se apoya en el fondo. */
public final class SeaPodsPit {
    public enum Kind {
        DRILL(13, 13, 14), CRANE(19, 9, 15), SCAFFOLD(11, 7, 12), BEAMS(13, 9, 5);
        public final int w, d, h;
        Kind(int w, int d, int h) { this.w = w; this.d = d; this.h = h; }
    }

    private static final String YELLOW = "yellow_concrete*7,yellow_terracotta*2,orange_concrete", STEEL = "polished_deepslate", IRON = "iron_block*4,create:industrial_iron_block|iron_block*2,waxed_weathered_cut_copper";

    private final Vox v;
    private final long s;
    private final Rand r;

    private SeaPodsPit(Kind k, long seed) { v = new Vox(k.w, k.h, k.d, 0); r = new Rand(seed); s = r.next(); }

    public static Vox make(Kind k, long seed) {
        SeaPodsPit p = new SeaPodsPit(k, seed);
        switch (k) { case DRILL -> p.drill(); case CRANE -> p.crane(); case SCAFFOLD -> p.scaffold(); default -> p.beams(); }
        Finish.connect(p.v);
        for (int y = 0; y < k.h; y++) for (int z = 0; z < k.d; z++) for (int x = 0; x < k.w; x++) { BlockState b = p.v.get(x, y, z); if (b != null) p.v.set(x, y, z, B.set(b, "waterlogged", "true")); }
        return p.v;
    }

    private void set(int x, int y, int z, String mix) { v.set(x, y, z, B.mix(mix).at(s, x, y, z)); }

    /** Foco de obra sobre su poste; f = hacia dónde mira. */
    private void lamp(int x, int y, int z, Direction f) {
        for (int h = 0; h < y; h++) if (v.get(x, h, z) == null) v.set(x, h, z, "iron_bars");
        v.set(x, y, z, "sea_lantern"); v.set(x, y + 1, z, "gray_concrete"); v.set(x - f.getStepX(), y, z - f.getStepZ(), "gray_concrete");
    }

    /** Torre de perforación de cuatro patas; la broca sigue clavada en la roca. */
    private void drill() {
        int c = 6;
        for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) for (int y = 0; y < 12; y++) {
            int o = y < 4 ? 5 : y < 8 ? 4 : 3;
            set(c + a * o, y, c + b * o, YELLOW);
            if (y == 4 || y == 8) { set(c + a * (o + 1), y, c + b * o, YELLOW); set(c + a * (o + 1), y, c + b * (o + 1), YELLOW); }
        }
        for (int y : new int[]{4, 8, 11}) { int o = y == 4 ? 5 : y == 8 ? 4 : 3; for (int k = -o; k <= o; k++) for (int e = -1; e <= 1; e += 2) { if (v.get(c + k, y, c + e * o) == null) v.set(c + k, y, c + e * o, STEEL); if (v.get(c + e * o, y, c + k) == null) v.set(c + e * o, y, c + k, STEEL); } }
        for (int k = -3; k <= 3; k++) { v.set(c + k, 11, c, STEEL); v.set(c, 11, c + k, STEEL); }
        // motor, eje y broca
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int y = 9; y < 11; y++) set(c + a, y, c + b, IRON);
        v.set(c, 12, c, "sea_lantern");
        for (int y = 5; y < 9; y++) set(c, y, c, IRON);
        for (int y = 0; y < 5; y++) { int o = y == 0 ? 0 : y < 3 ? 1 : 2; for (int a = -o; a <= o; a++) for (int b = -o; b <= o; b++) if (Math.abs(a) + Math.abs(b) < 2 * o || o == 0) v.set(c + a, y, c + b, y == 0 ? "netherite_block" : (a + b + y & 1) == 0 ? "iron_block" : STEEL); }
        lamp(1, 5, 1, Direction.SOUTH);
        v.set(c + 5, 0, c - 1, "polished_deepslate"); // cuadro de mandos
        v.set(c + 5, 1, c - 1, "create:brass_casing|gold_block");
    }

    /** Grúa de obra con la pluma sobre el foso y una viga todavía colgada. */
    private void crane() {
        int c = 4;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) v.set(4 + a, 0, c + b, "smooth_stone");
        for (int y = 1; y < 12; y++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            boolean post = a != 0 && b != 0;
            if (post || y % 3 == 0) set(4 + a, y, c + b, YELLOW); else if (Math.abs(a) + Math.abs(b) == 1 && y % 3 == 1) v.set(4 + a, y, c + b, "iron_bars");
        }
        for (int x = 0; x < 19; x++) { set(x, 12, c, YELLOW); if (x % 3 != 1) v.set(x, 13, c, "iron_bars"); else set(x, 13, c, YELLOW); if (x > 1 && x < 17) v.set(x, 14, c, STEEL); }
        for (int x = 0; x < 3; x++) for (int b = -1; b <= 1; b++) for (int y = 11; y < 13; y++) v.set(x, y, c + b, "gray_concrete"); // contrapeso
        for (int a = 0; a < 2; a++) for (int y = 11; y < 13; y++) { v.set(5 + a, y, c + 2, y == 12 ? "yellow_concrete" : "light_blue_stained_glass"); v.set(5 + a, y, c + 1, "yellow_concrete"); }
        for (int y = 6; y < 12; y++) v.set(16, y, c, "chain[axis=y]");
        for (int b = -3; b <= 3; b++) set(16, 5, c + b, IRON);
        v.set(18, 11, c, "sea_lantern");
        lamp(9, 3, 0, Direction.SOUTH);
    }

    private void scaffold() {
        for (int x = 1; x < 10; x++) for (int z = 2; z < 5; z++) {
            int top = x < 4 ? 10 : x < 7 ? 7 : 4;
            for (int y = 0; y < top; y++) if (x % 3 == 1 || y % 3 == 2) v.set(x, y, z, x % 3 == 1 ? z == 3 ? null : B.s("scaffolding[distance=0,bottom=false]") : B.s("smooth_stone_slab[type=top]"));
            if (x % 3 == 1) v.set(x, top - 1, 3, "smooth_stone_slab[type=top]");
        }
        new Rooms(v, r.fork(1)).loot(7, 4, 3, "tools");
        lamp(10, 5, 0, Direction.WEST);
        set(0, 0, 5, IRON); set(0, 0, 6, IRON); set(1, 0, 6, IRON);
    }

    private void beams() {
        for (int k = 0; k < 11; k++) { int z = 2 + k / 4; set(k, k < 6 ? 0 : 1, z, IRON); if (k == 6) set(k, 0, z, IRON); if (k > 0 && k % 4 == 0) set(k, k < 6 ? 0 : 1, z - 1, IRON); if (k > 1) set(k, 0, 7 - k / 5, IRON); if (k % 5 == 0 && k > 1) set(k, 0, 8 - k / 5, IRON); }
        for (int z = 1; z < 8; z++) set(7, 2, z, IRON);
        for (int x = 9; x < 12; x++) for (int z = 1; z < 4; z++) for (int y = 0; y < (x + z) % 3 + 1; y++) v.set(x, y, z, y == 0 ? "smooth_stone" : "orange_concrete");
        lamp(2, 3, 7, Direction.NORTH);
    }
}
