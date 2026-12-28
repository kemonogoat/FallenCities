package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Arch;
import com.fallencities.build.Theme;
import com.fallencities.plan.Mineshafts;
import com.fallencities.plan.Mineshafts.Entry;
import com.fallencities.plan.Mineshafts.House;
import com.fallencities.plan.Mineshafts.Mine;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** El pueblo abandonado de la boca de una mina: allana lo justo bajo cada edificio, traza la calle y pone las casas. */
final class MineTownGen {
    /** Margen de cada edificio en el que el terreno se va fundiendo con el de alrededor. */
    private static final int SKIRT = 7;

    private final W w;
    private final Mine m;
    private final Outskirts.Land p;
    private final int sea;
    private final boolean west;
    private final long s;

    private MineTownGen(W w, Mine m, int sea) {
        this.w = w; this.m = m; this.sea = sea; s = m.seed;
        west = m.theme == Theme.DRY;
        p = new Outskirts.Land(w);
    }

    static void run(W w, Mine m, int sea) {
        if (!touches(w, m)) return;
        MineTownGen g = new MineTownGen(w, m, sea);
        g.ground();
        g.street();
        for (House h : m.town) {
            if (h.x0 > w.x0 + 15 || h.x0 + h.w <= w.x0 || h.z0 > w.z0 + 15 || h.z0 + h.d <= w.z0) continue;
            var v = h.vox();
            w.blit(v, h.x0, h.y - v.g, h.z0, false);
        }
        g.signs();
    }

    private static boolean touches(W w, Mine m) {
        int cx = w.x0 + 8, cz = w.z0 + 8;
        for (House h : m.town) if (cx >= h.x0 - 16 && cx <= h.x0 + h.w + 16 && cz >= h.z0 - 16 && cz <= h.z0 + h.d + 16) return true;
        for (int v = -Mineshafts.STREET - 2; v <= 0; v += 8) if (Math.abs(cx - m.sx(0, v)) <= 24 && Math.abs(cz - m.sz(0, v)) <= 24) return true;
        return false;
    }

    /** ¿Es la zanja de la boca, o el hueco de la mina a cielo abierto? Eso no se rellena. */
    private boolean keep(int x, int z) {
        Direction f = m.f, side = f.getClockWise();
        int dx = x - m.x, dz = z - m.z, u = dx * side.getStepX() + dz * side.getStepZ(), v = dx * f.getStepX() + dz * f.getStepZ();
        if (m.pit == null) return Math.abs(u) <= 3 && v >= -1 && v <= m.start();
        return m.pit.rim(x, z) < m.pit.R + 2;
    }

    private void ground() {
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) {
            double best = SKIRT + 1;
            int y = 0;
            for (House h : m.town) {
                double d = Math.hypot(Math.max(0, Math.max(h.x0 - x, x - (h.x0 + h.w - 1))), Math.max(0, Math.max(h.z0 - z, z - (h.z0 + h.d - 1))));
                if (d < best) { best = d; y = h.y; }
            }
            if (best > SKIRT || keep(x, z)) continue;
            int e = (int) (best * .9 + Rand.at(s ^ 41, x, z) * .7);
            level(x, z, best == 0 ? y : Math.max(y - e, Math.min(y + e, p.top(x, z))), best < 2.5);
            CityGen.SKIP.set(CityGen.SKIP.get() | (best < 3 ? CityGen.NATURE : 0));
        }
    }

    /**
     * Como MastGen.level, pero con la tierra del lugar: en el desierto no asoman hierba ni tierra negra bajo la arena.
     * bare = además sin árboles encima.
     */
    private void level(int x, int z, int y, boolean bare) {
        int t = p.top(x, z);
        BlockState skin = w.get(x, t, z);
        if (bare || y < t) p.clear(x, z, y + 1);
        if (y == t) return;
        boolean dry = m.theme == Theme.DRY;
        if (skin.is(BlockTags.BASE_STONE_OVERWORLD) && y > t || skin.is(BlockTags.ICE) || skin.is(BlockTags.LOGS) || skin.is(Blocks.SANDSTONE) || skin.is(Blocks.RED_SANDSTONE))
            skin = B.s(m.red ? "red_sand" : dry && m.gold ? "sand" : dry ? "coarse_dirt" : "grass_block");
        String fill = m.red ? "red_sandstone" : dry && m.gold ? "sandstone" : "dirt";
        for (int k = t; k < y; k++) w.set(x, k, z, y - k > 3 ? "stone" : fill);
        for (int k = y - 1; k > y - 4; k--) { BlockState s = w.get(x, k, z); if (s.isAir() || !s.getFluidState().isEmpty() || s.is(BlockTags.SAND)) w.set(x, k, z, fill); }
        w.set(x, y, z, y < sea ? B.s("gravel") : skin);
        p.top[(z & 15) << 4 | x & 15] = y;
    }

    private void street() {
        int[] y = m.road;
        Direction f = m.tf, side = f.getClockWise();
        boolean cantera = m.entry == Entry.CANTERA;
        B.Mix path = B.mix(west ? "coarse_dirt*3,dirt_path*3,packed_mud*2,gravel" : m.theme == Theme.COLD ? "dirt_path*3,gravel*2,coarse_dirt" : "dirt_path*4,coarse_dirt*2,gravel");
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) {
            int dx = x - m.tx, dz = z - m.tz, u = dx * side.getStepX() + dz * side.getStepZ(), v = dx * f.getStepX() + dz * f.getStepZ(), k = -v;
            if (k < (cantera ? 0 : 10) || k > Mineshafts.STREET + 24 || Math.abs(u) > 6 || cantera && keep(x, z) || house(x, z)) continue;
            if (Math.abs(u) > 4 || Math.abs(u) == 4 && Rand.at(s ^ 42, x, z) < .65) {
                // la cuneta, sin bordillos: a ras de la calle y, junto a las casas, un escalón como mucho
                if (k > Mineshafts.STREET) continue;
                int t = p.top(x, z), off = Math.abs(u) == 4 ? 0 : 1;
                level(x, z, Math.max(y[k] - off, Math.min(y[k] + off, t)), false);
                continue;
            }
            int h = y[Math.min(k, Mineshafts.STREET)], past = k - Mineshafts.STREET;
            if (past > 0) {
                // al acabarse el pueblo, el camino sube o baja de uno en uno hasta dar con el campo
                if (Math.abs(u) > 2) continue;
                int top = p.top(x, z);
                h = Math.max(sea, Math.max(h - past, Math.min(h + past, top)));
                if (h == top && Rand.at(s ^ 46, x, z) < past / 14.) continue;
            }
            level(x, z, h, true);
            w.set(x, h, z, path.at(s ^ 43, x, 0, z));
            CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.NATURE);
        }
        // las vías siguen un trecho por la calle, hasta el almacén
        if (!cantera) for (int k = 10; k <= 30; k++) {
            int x = m.sx(0, -k), z = m.sz(0, -k);
            if (!w.in(x, z) || Rand.at(s ^ 44, x, z) < .05) continue;
            // en cuesta, el tramo bajo sube hacia el alto
            Direction up = y[k + 1] > y[k] ? f.getOpposite() : y[k - 1] > y[k] ? f : null;
            w.set(x, y[k] + 1, z, B.s("rail[shape=" + (up != null ? "ascending_" + up.getName() : f.getAxis() == Direction.Axis.X ? "east_west" : "north_south") + "]"));
        }
        // faroles a los lados
        String wood = west ? "spruce" : m.theme == Theme.LUSH ? "jungle" : m.theme == Theme.COLD ? "spruce" : "oak";
        for (int k = 14; k < Mineshafts.STREET; k += 13) for (int u : new int[]{-4, 4}) {
            if (Math.floorMod(k / 13 + u / 4, 2) != 0) continue;
            int x = m.sx(u, -k), z = m.sz(u, -k);
            if (!w.in(x, z) || house(x, z) || cantera && keep(x, z)) continue;
            level(x, z, y[k], true);
            for (int q = 1; q <= 2; q++) w.set(x, y[k] + q, z, B.s(wood + "_fence"));
            if (Rand.at(s ^ 45, x, z) < .7) w.set(x, y[k] + 3, z, B.s("lantern"));
        }
    }

    private boolean house(int x, int z) {
        for (House h : m.town) if (x >= h.x0 && x < h.x0 + h.w && z >= h.z0 && z < h.z0 + h.d) return true;
        return false;
    }

    /** Los carteles de la entrada del pueblo y el que manda a la boca. */
    private void signs() {
        int[] y = m.road;
        Direction f = m.tf;
        post(3, Mineshafts.STREET - 2, y, f.getOpposite(), "", m.gold ? "MINA DE ORO" : "MINAS", m.gold ? "se busca gente" : "pueblo minero", "");
        if (m.entry == Entry.CANTERA) post(-3, 3, y, f.getOpposite(), "A LA MINA", "baje por la", "rampa del tajo", "v v v");
        else post(-3, 14, y, f.getOpposite(), "", "A LA MINA", "^ ^ ^", "");
    }

    private void post(int u, int k, int[] y, Direction face, String... lines) {
        int x = m.sx(u, -k), z = m.sz(u, -k);
        if (!w.in(x, z) || house(x, z)) return;
        level(x, z, y[k], true);
        w.set(x, y[k] + 1, z, B.s("spruce_fence"));
        w.set(x, y[k] + 2, z, B.s("spruce_sign[rotation=" + Math.floorMod((int) face.toYRot() * 16 / 360, 16) + "]"), Arch.signTag("black", false, lines));
    }
}
