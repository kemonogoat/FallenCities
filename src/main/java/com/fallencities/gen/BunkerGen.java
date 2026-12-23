package com.fallencities.gen;

import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Bunker;
import com.fallencities.build.Vox;
import com.fallencities.plan.Bunkers;
import com.fallencities.util.Noise;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Refugio subterráneo: abre la explanada en la ladera, arropa la entrada con tierra y mete el interior en el monte. */
public final class BunkerGen {
    /** Marca de CityGen.SKIP: sin mazmorras ni geodas, que romperían las paredes. */
    public static final int DEEP = 1 << 10;

    static void run(W w, Bunkers.Bunker b) {
        int x1 = w.x0 + 15, z1 = w.z0 + 15, pad = 22;
        int[] a = {b.lx(w.x0, w.z0), b.lx(x1, z1), b.lz(w.x0, w.z0), b.lz(x1, z1)};
        int lx0 = Math.min(a[0], a[1]), lx1 = Math.max(a[0], a[1]), lz0 = Math.min(a[2], a[3]), lz1 = Math.max(a[2], a[3]);
        if (lx1 < -pad || lx0 > Bunker.SX + pad || lz1 < -pad - 8 || lz0 > Bunker.SZ + pad) return;
        Outskirts.Land p = new Outskirts.Land(w);
        int front = 0;
        for (int z = w.z0; z <= z1; z++) for (int x = w.x0; x <= x1; x++) if (land(w, p, b, x, z)) front++;
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.UNDER | DEEP | (front > 60 ? CityGen.NATURE : 0));
        Vox v = b.vox();
        w.blit(v, b.x0, b.g - Bunker.G, b.z0, false);
        vent(w, p, b);
        // la puerta es una pieza: el pegamento de Create la mueve entera, sin tocar el marco que asoma entre los dientes
        for (int[] g : glued(b)) w.entity(g[0], g[1], g[2], Models.glue(g[3], g[4], g[5]));
    }

    /** Rectángulos (dx0, dy0, dx1, dy1) que cubren Bunker.gear y nada más. */
    private static final int[][] GLUE = {{-3, -2, 3, 2}, {-2, -3, 2, 3}, {-4, 0, 4, 0}, {0, -4, 0, 4}, {2, 3, 3, 3}, {-3, 3, -2, 3}, {2, -3, 3, -3}, {-3, -3, -2, -3}};

    /** Cajas de pegamento de la puerta: esquina y tamaño en el mundo. */
    public static int[][] glued(Bunkers.Bunker b) {
        int[][] o = new int[GLUE.length][];
        for (int i = 0; i < o.length; i++) {
            int[] g = GLUE[i];
            int ax = b.wx(Bunker.CX + g[0], Bunker.DOOR), bx = b.wx(Bunker.CX + g[2], Bunker.DOOR), az = b.wz(Bunker.CX + g[0], Bunker.DOOR), bz = b.wz(Bunker.CX + g[2], Bunker.DOOR);
            o[i] = new int[]{Math.min(ax, bx), b.g + Bunker.HUB + g[1], Math.min(az, bz), Math.abs(ax - bx) + 1, g[3] - g[1] + 1, Math.abs(az - bz) + 1};
        }
        return o;
    }

    /** Ajusta el suelo de la columna; true si es de la explanada. */
    private static boolean land(W w, Outskirts.Land p, Bunkers.Bunker b, int x, int z) {
        int dx = Math.abs(b.lx(x, z) - Bunker.CX), lz = b.lz(x, z), t = p.top(x, z), y;
        double wob = (Noise.fbm(b.seed ^ 5, x / 9.0, z / 9.0) - .5) * 5;
        boolean flat = false;
        if (lz <= 6) {
            double d = Math.hypot(Math.max(0, dx - 14), Math.max(0, -8 - lz));
            flat = d == 0;
            double k = d == 0 ? 0 : wob * Math.min(1, d / 6);
            y = (int) Math.round(Math.max(b.g - d * .7 + k, Math.min(b.g + d * 1.15 + k, t)));
            if (d > 26) return false;
        } else {
            double up = b.g + (dx <= 20 ? 9 : 7 + (dx - 20) * 1.15) + Math.max(0, lz - 10) * 1.5 + (dx > 20 ? wob * .6 : 0), d = Math.hypot(Math.max(0, dx - 20), Math.max(0, lz - 26)), low = Math.min(up, b.g + 9 - d * 1.05 + (d > 0 ? wob * .5 : 0));
            if (dx > 46) return false;
            y = (int) Math.round(Math.max(low, Math.min(up, t)));
        }
        BlockState skin = w.get(x, t, z);
        if (flat || y < t) p.clear(x, z, y + 1);
        if (y == t) return flat;
        if (y > t && (skin.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || !skin.getFluidState().isEmpty())) skin = B.s("grass_block");
        if (y < t - 2 && !flat && Noise.n2(b.seed ^ 6, x / 5.0, z / 5.0) < .55) skin = B.s("stone"); // corte reciente: asoma la roca
        for (int k = t; k < y; k++) w.set(x, k, z, y - k > 3 ? "stone" : "dirt");
        w.set(x, y, z, skin);
        for (int k = y - 1; k > y - 4; k--) { BlockState s = w.get(x, k, z); if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, k, z, "stone"); }
        p.top[(z & 15) << 4 | x & 15] = y;
        return flat;
    }

    /** Sigue el respiradero hasta la ladera: camino para quien no quiera pasar por delante de las torretas. */
    private static void vent(W w, Outskirts.Land p, Bunkers.Bunker b) {
        int[] v = b.vent();
        int cx = b.wx(v[0], v[1]), cz = b.wz(v[0], v[1]);
        if (!w.in(cx, cz)) return;
        int top = p.top(cx, cz);
        BlockState up = B.f("ladder", b.front.getOpposite());
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            boolean mid = x == cx && z == cz;
            for (int y = b.g - 1; y <= top + 1; y++) w.set(x, y, z, mid ? up : B.s(y > top ? "createdeco:industrial_iron_sheet_metal|smooth_stone" : "gray_concrete"));
            if (mid) w.set(x, top + 2, z, "spruce_trapdoor[half=bottom,open=false]");
        }
    }
}
