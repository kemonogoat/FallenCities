package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Edificios volcados: una torre de verdad, girada, con sus plantas a la vista. */
final class Toppled {
    /** Cuánto invade la calle uno tumbado. */
    private static final int AHEAD = 12;
    /** Primera fila de fachada y fondo de las torres de {@link Urban#tower}. */
    private static final int Z0 = 3, DEEP = 21;

    private Toppled() {}

    /** toppled: tumbado hacia la calle y partido; slumped: entero e inclinado contra el fondo; snapped: la mitad alta cae y hace rampa. */
    static Vox make(Rand r, int w, int d, String kind, double decay) {
        String use = r.pick("flat", "flat", "office");
        int H = use.equals("office") ? 5 : 4, ahead = kind.equals("toppled") ? AHEAD : 0, D = d + ahead, stump = kind.equals("toppled") ? 2 : kind.equals("snapped") ? r.i(3, 4) : 0;
        int back = D - DEEP, run = back + Z0; // hueco delante del tocón
        int floors = switch (kind) {
            case "toppled" -> stump + (run - 2) / H;
            case "snapped" -> stump + (int) (Math.hypot(run - 2, stump * H) / H);
            default -> r.i(5, 7);
        };
        int tw = Math.min(w - 4, r.i(20, 24));
        Vox t = Urban.tower(r, tw, DEEP, floors, use, 0, decay), v = new Vox(w, t.g + Math.max(34, floors * H + 6), D, t.g);
        v.ahead = ahead;
        int g = v.g, ox = (w - tw) / 2, top = g + floors * H + 1, cut = g + stump * H;
        long s = r.next();
        v.fill(0, g, ahead, w - 1, g, D - 1, B.mix("andesite*3,gravel*3,smooth_stone*3,cobblestone*2,coarse_dirt*2"), s);
        if (stump > 0) {
            for (int y = 0; y <= cut + H - 1; y++) for (int z = 0; z < DEEP; z++) for (int x = 0; x < tw; x++) {
                BlockState b = t.get(x, y, z);
                if (b == null || y <= g && z + back < ahead) continue;
                v.set(ox + x, y, back + z, b);
                var n = t.tagAt(x, y, z);
                if (n != null) v.tag(ox + x, y, back + z, n);
            }
            Finish.shear(v, r, cut + H * .7, H, r.d(-.4, .4), -1, ox, back, ox + tw - 1, D - 1);
        }
        int wide = DEEP - 6; // alto que tiene tumbado
        switch (kind) {
            case "toppled" -> {
                int len = top - cut, a = (int) (len * r.d(.42, .58)), lift = r.i(0, 3), gap = r.i(2, 3);
                tilt(t, v, cut, cut + a, ox, run - 1, g + lift, Math.toRadians(90) + Math.asin(lift / (double) a), r);
                tilt(t, v, cut + a, top, ox + r.pick(-1, 1), run - 1 - a - gap, g + r.i(-1, 0), Math.toRadians(90 - r.d(0, 4)), r);
                corridor(v, r, w / 2 - 1, 1, run - 1);
            }
            case "snapped" -> { int len = top - cut; tilt(t, v, cut, top, ox, run - 1, cut, Math.toRadians(90) + Math.asin(Math.min(.95, stump * H / (double) len)), r); }
            default -> {
                double q = Math.toRadians(r.d(15, 31));
                tilt(t, v, g, top, ox, (int) (D - 2 - wide * Math.cos(q)), g - wide * Math.sin(q) * .55, q, r);
                corridor(v, r, w / 2 - 1, D / 3, D - 2);
            }
        }
        for (int k = 0; k < 3 + d / 12; k++) Finish.blast(v, r, r.chance(.5) ? ox + 2 : ox + tw - 3, g + r.d(3, wide), r.i(ahead / 2, D - 6), r.d(2.2, 4.4));
        Finish.settle(v, r, .4);
        String wall = "cobblestone*3,gravel*2,stone,andesite,cobbled_deepslate,bricks";
        for (int k = 0; k < 7; k++) Finish.rubble(v, r, r.i(2, w - 3), r.i(ahead + 1, D - 4), r.i(3, 5), r.i(2, 4), B.mix(wall));
        // lo que se salvó de dentro
        Rooms rooms = new Rooms(v, r);
        for (int k = 0, n = 0, m = 0; k < 900 && (n < 6 || m < 3); k++) {
            int x = r.i(ox + 2, ox + tw - 4), y = r.i(g + 1, g + wide), z = r.i(ahead + 1, D - 4);
            if (!v.solid(x, y - 1, z) || !v.empty(x, y, z) || !v.empty(x, y + 1, z)) continue;
            boolean roof = false;
            for (int q = 2; q < 9 && !roof; q++) roof = v.solid(x, y + q, z);
            if (!roof) continue;
            if (n < 6) { rooms.loot(x, y, z, r.pick("office", "home", "storage", "home", "medicine")); n++; } else { rooms.spawner(x, y, z, m == 0 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); m++; }
        }
        // el inclinado cae contra el fondo de la parcela, no hacia la calle
        return kind.equals("slumped") ? v.facing(Direction.SOUTH) : v;
    }

    /** Copia las capas y0..y1 de t girándolas q radianes hacia -z sobre su arista inferior delantera, que queda en (pz, py). */
    private static void tilt(Vox t, Vox v, int y0, int y1, int ox, int pz, double py, double q, Rand r) {
        double c = Math.cos(q), s = Math.sin(q);
        long seed = r.next();
        for (int y = v.g + 1; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
            BlockState b;
            for (int x = 0; x < t.sx; x++) {
                b = null;
                // dos muestras por celda: así un muro inclinado de un bloque no queda unido solo por las aristas
                for (int k = 0; k < 2 && b == null; k++) {
                    double dz = z - pz, dy = y + k * .5 - py;
                    int sy = (int) Math.round(-dz * s + dy * c) + y0, sz = (int) Math.round(dz * c + dy * s) + Z0;
                    if (sy < y0 || sy > y1) continue;
                    int m = t.trait(x, sy, sz);
                    if ((m & Vox.GLASS) != 0 ? Rand.at(seed, x, sy, sz) < .4 : (m & Vox.SOLID) != 0) b = t.get(x, sy, sz);
                }
                if (b != null && !b.hasBlockEntity()) v.set(ox + x, y, z, b);
            }
        }
    }

    /** Paso de punta a punta por dentro: los forjados quedaron de pie. */
    private static void corridor(Vox v, Rand r, int x, int z0, int z1) {
        for (int z = z0; z <= z1; z++) {
            if (z % 5 == 0) x = Math.max(6, Math.min(v.sx - 8, x + r.i(-1, 1)));
            v.fill(x, v.g + 1, z, x + 1, v.g + 3, z, B.AIR);
        }
    }
}
