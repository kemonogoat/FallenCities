package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Lo que comparten la mina de sal y la cueva de cristales: roca de alrededor, galerías entibadas y vagonetas. */
final class SaltKit {
    interface Rock { BlockState at(int x, int y, int z); }

    interface Skip { boolean at(int x, int y, int z); }

    static final String POST = "stripped_spruce_log", PLANK = "spruce_planks", LAMP = "createdeco:yellow_andesite_lamp[facing=down,lit=true]|lantern[hanging=true]";
    private static final B.Mix[] BANDS = {B.mix("calcite*12,white_concrete"), B.mix("calcite*7,stone*2,diorite"), B.mix("stone*7,andesite*2,calcite"), B.mix("andesite*9,stone*2"), B.mix("tuff*7,andesite*3")};

    private SaltKit() {}

    /** Sal en capas onduladas, de blanca a gris, con alguna veta oscura. */
    static BlockState salt(long s, int x, int y, int z) { return salt(s, x, y, z, 0); }

    /** dark = cuánto se oscurece (0 a 1), para que destaquen las figuras blancas. */
    static BlockState salt(long s, int x, int y, int z, double dark) {
        double h = (y + (Noise.fbm(s, x / 19., z / 19.) - .5) * 15 + (Noise.n3(s ^ 3, x / 5., y / 3., z / 5.) - .5) * 1.6) * .62;
        int lay = (int) Math.floor(h);
        double t = Rand.at(s ^ 9, lay, 5) * .75 + Noise.n3(s ^ 7, x / 11., y / 7., z / 11.) * .3 + dark;
        return BANDS[t < .3 ? 0 : t < .52 ? 1 : t < .72 ? 2 : t < .9 ? 3 : 4].at(s, x, y, z);
    }

    /** Forra de roca todo lo que quede a menos de t bloques de un hueco: ni cuevas ajenas ni acuíferos llegan dentro. skip = lo que se deja sin definir para que siga otra pieza. */
    static void shell(Vox v, int t, Rock rock, Skip skip) {
        int sx = v.sx, sy = v.sy, sz = v.sz, lay = sx * sz;
        boolean[] a = new boolean[sx * sy * sz];
        for (int y = 0, i = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++, i++) a[i] = v.get(x, y, z) != null && !v.solid(x, y, z);
        for (int k = 0; k < 3; k++) {
            int step = k == 0 ? 1 : k == 1 ? sx : lay, n = k == 0 ? sx : k == 1 ? sz : sy;
            boolean[] b = new boolean[a.length];
            for (int i = 0; i < a.length; i++) if (a[i]) {
                int c = k == 0 ? i % sx : k == 1 ? i / sx % sz : i / lay;
                for (int q = Math.max(-t, -c); q <= Math.min(t, n - 1 - c); q++) b[i + q * step] = true;
            }
            a = b;
        }
        for (int y = 0, i = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++, i++)
            if (a[i] && v.get(x, y, z) == null && (skip == null || !skip.at(x, y, z))) v.set(x, y, z, rock.at(x, y, z));
    }

    /**
     * Galería recta de 5 de ancho y 5 de alto entre dos puntos alineados con un eje. y = suelo. Marcos de madera cada 4, tablas en el techo y vía en medio.
     */
    static void gallery(Vox v, Rand r, long seed, int x0, int z0, int x1, int z1, int y, boolean rails, Rock floor) {
        boolean ew = z0 == z1;
        int n = Math.abs(ew ? x1 - x0 : z1 - z0), sx = Integer.signum(x1 - x0), sz = Integer.signum(z1 - z0);
        for (int k = 0; k <= n; k++) for (int i = -2; i <= 2; i++) {
            int x = x0 + sx * k + (ew ? 0 : i), z = z0 + sz * k + (ew ? i : 0);
            v.set(x, y, z, floor.at(x, y, z));
            for (int h = 1; h <= 5; h++) v.set(x, y + h, z, B.AIR);
        }
        for (int k = 1; k < n; k++) {
            int x = x0 + sx * k, z = z0 + sz * k;
            boolean post = k % 4 == 2 && k < n - 1;
            for (int i = -2; i <= 2; i++) {
                int a = x + (ew ? 0 : i), c = z + (ew ? i : 0);
                if (post) { v.set(a, y + 5, c, POST + "[axis=" + (ew ? "z" : "x") + "]"); if (Math.abs(i) == 2) v.fill(a, y + 1, c, a, y + 4, c, POST); }
                else if (r.chance(.55)) v.set(a, y + 5, c, r.chance(.7) ? "spruce_slab[type=top]" : "spruce_planks");
            }
            if (post && k % 8 == 2) v.set(x, y + 4, z, LAMP);
            else if (post && r.chance(.35)) v.set(x + (ew ? 0 : 1), y + 4, z + (ew ? 1 : 0), "cobweb");
        }
        if (rails) for (int k = 0; k <= n; k++) if (r.chance(.93)) v.set(x0 + sx * k, y + 1, z0 + sz * k, "rail[shape=" + (ew ? "east_west" : "north_south") + "]");
    }

    static void cart(Vox v, double x, double y, double z) { CompoundTag t = new CompoundTag(); t.putString("id", "minecraft:minecart"); v.ents.add(new Vox.Ent(x + .5, y + .1, z + .5, t)); }

    /** Vagoneta volcada o cargada, de bloques. */
    static void tub(Vox v, int x, int y, int z, boolean ew, String load) {
        for (int k = -1; k <= 1; k++) v.set(x + (ew ? k : 0), y, z + (ew ? 0 : k), k == 0 ? "create:andesite_casing|iron_block" : "cauldron");
        v.set(x, y + 1, z, load);
    }

    /** Pilar de troncos cruzados, como los que aguantan el techo de las cámaras. */
    static void crib(Vox v, int x, int y, int z, int top) {
        for (int h = y; h <= top; h++) for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            boolean ew = (h - y) % 2 == 0;
            if (ew ? j != 1 : i != 1) v.set(x + i, h, z + j, POST + "[axis=" + (ew ? "x" : "z") + "]");
        }
    }

    /** Montón de bloques sueltos, sin tapar paredes ni lo ya puesto. */
    static void heap(Vox v, long seed, int cx, int y, int cz, double rad, B.Mix m) {
        int n = (int) Math.ceil(rad);
        for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
            double h = (1 - Math.hypot(i, j) / (rad + .3)) * rad * .8 + (Rand.at(seed, cx + i, cz + j) - .5);
            for (int k = 0; k < h && v.empty(cx + i, y + k, cz + j) && v.solid(cx + i, y + k - 1, cz + j); k++) v.set(cx + i, y + k, cz + j, m.at(seed, cx + i, y + k, cz + j));
        }
    }

    static Direction dir(int dx, int dz) { return dx > 0 ? Direction.EAST : dx < 0 ? Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH; }
}
