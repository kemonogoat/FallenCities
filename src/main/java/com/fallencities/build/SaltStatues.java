package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Figuras talladas en sal: mineros de tamaño mayor que el natural, relieves y lámparas de araña. */
public final class SaltStatues {
    static final int W = 7, H = 8, D = 5;

    private SaltStatues() {}

    /** Figura mirando al norte dentro de 7x8x5; (x,y,z) de paste = esquina. El cuerpo está en x 2..4 y z 2..3. */
    private static Vox body(boolean kneel) {
        Vox v = new Vox(W, H, D, 0);
        String[] S = {"polished_diorite", "smooth_quartz"};
        int y = 0;
        if (kneel) { // una pierna doblada delante y la otra apoyada
            v.set(2, 0, 1, "smooth_quartz_stairs[facing=south]"); v.set(2, 0, 2, S[0]); v.set(4, 0, 2, S[0]); v.set(4, 0, 3, "quartz_stairs[facing=north]"); v.set(3, 0, 2, "smooth_quartz_slab"); v.set(2, 1, 1, "smooth_quartz_slab");
            y = 1;
        } else {
            for (int x = 2; x <= 4; x += 2) { v.set(x, 0, 2, "polished_andesite"); v.set(x, 0, 1, "polished_andesite_slab"); v.set(x, 1, 2, S[0]); }
            v.set(3, 1, 2, "diorite_wall");
            y = 2;
        }
        // abrigo: faldón abierto, cinturón oscuro y hombros
        for (int x = 2; x <= 4; x++) { v.set(x, y, 2, x == 3 ? S[1] : S[0]); v.set(x, y + 1, 2, S[1]); v.set(x, y + 2, 2, S[1]); }
        v.set(3, y, 1, "polished_andesite_stairs[facing=south,half=top]");
        v.set(3, y + 1, 1, "quartz_stairs[facing=south,half=top]"); // barriga y pecho
        v.set(3, y + 1, 3, "quartz_stairs[facing=north,half=top]"); v.set(3, y + 2, 3, "quartz_stairs[facing=north]");
        // cabeza: barba clara, cara y casco con visera
        v.set(3, y + 3, 2, "chiseled_quartz_block"); v.set(3, y + 3, 1, "smooth_quartz_slab"); // la barba asoma por debajo de la visera
        v.set(3, y + 4, 2, "polished_andesite_slab"); v.set(2, y + 3, 2, "stone_button[face=wall,facing=west]"); v.set(4, y + 3, 2, "stone_button[face=wall,facing=east]");
        return v;
    }

    private static void arm(Vox v, int side, int y, int pose) {
        int x = 3 + side * 2; String in = side < 0 ? "east" : "west";
        v.set(x, y, 2, "smooth_quartz_stairs[facing=" + in + "]"); // hombro caído
        switch (pose) {
            case 0 -> { v.set(x, y - 1, 2, "diorite_wall"); v.set(x, y - 2, 2, "diorite_wall"); } // caído
            case 1 -> { v.set(x, y - 1, 2, "calcite"); v.set(x, y - 1, 1, "quartz_stairs[facing=south,half=top]"); } // antebrazo hacia delante
            case 2 -> { v.set(x, y, 1, "calcite"); v.set(x, y, 0, "quartz_stairs[facing=south,half=top]"); } // extendido al frente
            default -> { v.set(x, y + 1, 2, "diorite_wall"); v.set(x, y + 2, 2, "diorite_wall"); } // en alto
        }
    }

    /** 0 de pie con pico al hombro, 1 de pie con lámpara, 2 arrodillado golpeando, 3 apoyado en la pala, 4 señala. */
    static Vox miner(int pose) {
        boolean kneel = pose == 2; Vox v = body(kneel); int y = kneel ? 3 : 4;
        switch (pose) {
            case 0 -> { // el mango cruza el hombro y la cabeza del pico asoma por detrás
                arm(v, -1, y, 0); arm(v, 1, y, 1);
                v.set(5, y - 1, 0, "spruce_fence"); v.set(5, y, 0, "spruce_fence"); v.set(5, y + 1, 0, "spruce_fence"); v.set(5, y + 2, 0, "polished_andesite"); v.set(4, y + 2, 0, "andesite_stairs[facing=east]"); v.set(6, y + 2, 0, "andesite_stairs[facing=west]"); v.fill(5, 0, 0, 5, y - 2, 0, "spruce_fence");
            }
            case 1 -> { arm(v, -1, y, 2); arm(v, 1, y, 0); v.set(1, y - 1, 0, "lantern[hanging=true]"); }
            case 2 -> { arm(v, -1, y, 1); arm(v, 1, y, 3); v.set(5, y + 2, 1, "polished_andesite"); v.set(5, y + 2, 0, "andesite_stairs[facing=south]"); v.set(5, y + 2, 2, "spruce_fence"); v.set(1, 0, 0, "calcite"); v.set(2, 0, 0, "calcite"); v.set(1, 1, 0, "smooth_quartz_slab"); }
            case 3 -> { arm(v, -1, y, 1); arm(v, 1, y, 1); v.fill(1, 1, 0, 1, y, 0, "spruce_fence"); v.set(1, 0, 0, "polished_andesite_stairs[facing=south]"); }
            default -> { arm(v, -1, y, 0); arm(v, 1, y, 2); }
        }
        return v;
    }

    static void put(Vox v, int pose, int cx, int y, int cz, Direction face) {
        Vox s = miner(pose).facing(face);
        v.paste(s, cx - s.sx / 2, y, cz - s.sz / 2);
    }

    /** Busto que sale de la pared con una lámpara en cada mano. (x,z) = primera celda libre delante de la pared; y = base. */
    static void bust(Vox v, int x, int y, int z, Direction f) {
        Direction l = f.getClockWise();
        for (int i = -3; i <= 3; i++) for (int h = 0; h < 7; h++) { // losa tallada de fondo
            int a = x - f.getStepX() + l.getStepX() * i, c = z - f.getStepZ() + l.getStepZ() * i;
            v.set(a, y + h, c, Math.abs(i) == 3 || h == 6 ? "polished_andesite" : "andesite");
        }
        String in = f.getOpposite().getName();
        for (int i = -1; i <= 1; i++) { at(v, x, z, l, i, y, "polished_diorite"); at(v, x, z, l, i, y + 1, i == 0 ? "smooth_quartz" : "calcite"); at(v, x, z, l, i, y + 2, "smooth_quartz"); }
        at(v, x, z, l, 0, y + 3, "chiseled_quartz_block"); at(v, x, z, l, 0, y + 4, "polished_andesite_slab");
        v.set(x + f.getStepX(), y + 3, z + f.getStepZ(), "smooth_quartz_slab"); v.set(x + f.getStepX(), y + 1, z + f.getStepZ(), "quartz_stairs[half=top,facing=" + in + "]");
        for (int s = -1; s <= 1; s += 2) { at(v, x, z, l, 2 * s, y + 2, "calcite"); at(v, x, z, l, 3 * s, y + 2, "quartz_stairs[half=top,facing=" + (s > 0 ? l.getOpposite() : l).getName() + "]"); at(v, x, z, l, 3 * s, y + 1, "lantern[hanging=true]"); }
    }

    private static void at(Vox v, int x, int z, Direction l, int i, int y, String s) { v.set(x + l.getStepX() * i, y, z + l.getStepZ() * i, s); }

    /* Relieves: '.' fondo, '#' figura, 'o' cabeza, 'l' luz, '=' mesa, '|' pilar. De arriba abajo. */
    static final String[] SUPPER = {
            "|.............|",
            "|......o......|",
            "|.o.o.o#o.o.o.|",
            "|o#o#o###o#o#o|",
            "|#############|",
            "|=============|",
            "|.=....=....=.|"},
            NATIVITY = {
            "|.....l.....|",
            "|....###....|",
            "|...#...#...|",
            "|.o.#.o.#.o.|",
            "|.#o.###.o#.|",
            "|##.#.#.#.##|",
            "|##.#===#.##|"},
            MINERS = {
            "|.#...........|",
            "|##.o....###..|",
            "|.####...#o...|",
            "|...##...###..|",
            "|o..##..#.##.o|",
            "|#..##....##.#|",
            "|#.#..#..#..##|"};

    /** Relieve en una pared: rebaja un marco y deja las figuras a ras. (x,z) = primera celda de pared por la izquierda de quien mira; f = hacia dónde mira la pared. */
    static void relief(Vox v, long seed, String[] art, int x, int y, int z, Direction f) {
        Direction l = f.getCounterClockWise();
        int w = art[0].length();
        for (int i = -1; i <= w; i++) for (int j = -1; j <= art.length; j++) {
            int a = x + l.getStepX() * i, c = z + l.getStepZ() * i, h = y + art.length - 1 - j;
            char q = i < 0 || i >= w || j < 0 || j >= art.length ? '|' : art[j].charAt(i);
            for (int k = 0; k < 4; k++) v.set(a + f.getStepX() * k, h, c + f.getStepZ() * k, B.AIR); // la pared es irregular: delante, despejado
            boolean deep = q == '.' || q == 'l';
            v.set(a, h, c, switch (q) { case '|' -> "polished_andesite"; case '#' -> Rand.at(seed, a, h, c) < .3 ? "polished_diorite" : "calcite"; case 'o' -> "chiseled_quartz_block"; case '=' -> "smooth_quartz"; case 'l' -> "ochre_froglight"; default -> "air"; });
            if (deep || q != '|') v.set(a - f.getStepX(), h, c - f.getStepZ(), q == 'l' ? "ochre_froglight" : "tuff");
            for (int k = 2; k < 4; k++) if (v.empty(a - f.getStepX() * k, h, c - f.getStepZ() * k)) v.set(a - f.getStepX() * k, h, c - f.getStepZ() * k, "andesite");
        }
    }

    /** Lámpara de araña: campana de cristales colgantes. top = primera celda libre bajo el techo; y = punta de abajo; rad = 2 o 4. */
    static void chandelier(Vox v, int x, int top, int y, int z, int rad) {
        double[] p = rad > 3 ? new double[]{0, 1, 2, 3, 4, 4, 2.8, 1.6, 1} : new double[]{0, 1, 2, 2, 1};
        int hub = y + p.length;
        v.fill(x, hub, z, x, top, z, "chain[axis=y]"); v.fill(x, y + 1, z, x, hub - 1, z, "ochre_froglight"); v.set(x, y, z, "end_rod[facing=down]"); v.set(x, hub, z, "gold_block");
        for (int h = 1; h < p.length; h++) {
            double q = p[h]; int n = (int) Math.ceil(q); boolean ring = q == rad && p[h - 1] == rad || h == p.length - 1;
            for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
                double d = Math.hypot(i, j); if (d > q + .4 || d < q - .6 || d < .5) continue;
                if (ring) { v.set(x + i, y + h, z + j, "smooth_quartz_slab[type=bottom]"); if (h < p.length - 1 && (i + j & 1) == 0) v.set(x + i, y + h + 1, z + j, "white_candle[candles=3,lit=true]"); }
                else if ((i + j + h & 1) == 0 || d < 1.1) v.set(x + i, y + h, z + j, "end_rod[facing=down]");
                else v.set(x + i, y + h, z + j, "white_stained_glass_pane");
            }
            if (ring) for (Direction o : Direction.Plane.HORIZONTAL) for (int k = 1; k < q - .4; k++) v.set(x + o.getStepX() * k, y + h, z + o.getStepZ() * k, "smooth_quartz_slab[type=bottom]");
        }
    }

    /** Todas las figuras en fila, para verlas sueltas. */
    public static Vox make(long seed, Theme t) {
        Vox v = new Vox(44, 16, 14, 1); v.fill(0, 0, 0, 43, 0, 13, "polished_andesite");
        for (int x = 0; x < 44; x++) for (int y = 1; y < 12; y++) for (int z = 10; z < 14; z++) v.set(x, y, z, SaltKit.salt(seed, x, y, z, .4));
        for (int k = 0; k < 5; k++) put(v, k, 4 + k * 7, 1, 6, Direction.NORTH);
        bust(v, 39, 1, 9, Direction.NORTH); chandelier(v, 8, 15, 8, 5, 2); Finish.connect(v);
        return v;
    }
}
