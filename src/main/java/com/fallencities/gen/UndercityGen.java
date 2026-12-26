package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Undercity;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** {@link com.fallencities.Struct#UNDERCITY}: vacía la caverna, sella su roca y dibuja encima la ciudad. */
final class UndercityGen {
    private final W w;
    private final Undercity u;
    private final long seed;
    /** Suelo y techo de las columnas del chunk; iguales en roca maciza. */
    private final int[] g = new int[256], c = new int[256];
    private int low = 9999, high = -9999;

    private UndercityGen(W w, Undercity u) { this.w = w; this.u = u; seed = u.seed; }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) <= 12) draw(w, l, Undercity.of(s, p.t::near, w.min));
    }

    static void draw(W w, Outskirts.Land l, Undercity u) {
        UndercityGen q = new UndercityGen(w, u);
        if (q.cave()) q.city();
    }

    /* ---------- caverna ---------- */

    private static final int SHELL = 4, DEEP = 9;

    /** Falso si aquí no hay ni caverna ni pared. */
    private boolean cave() {
        B.Mix rock = B.mix(u.kind == Undercity.Kind.LAVA ? "deepslate*5,basalt*2,blackstone*2,tuff" : "deepslate*7,cobbled_deepslate,tuff*2"), vein = B.mix(u.kind == Undercity.Kind.LAVA ? "blackstone*3,smooth_basalt*2,basalt" : "tuff*5,deepslate,andesite");
        BlockState deep = B.s("deepslate");
        boolean any = false;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int wx = w.x0 + x, wz = w.z0 + z, i = z << 4 | x, lo = 9999, hi = -9999;
            for (int b = -SHELL; b <= SHELL; b++) for (int a = -SHELL; a <= SHELL; a++) if (u.open(wx + a, wz + b)) { lo = Math.min(lo, u.ground(wx + a, wz + b)); hi = Math.max(hi, u.ceil(wx + a, wz + b)); }
            boolean open = u.open(wx, wz);
            g[i] = u.ground(wx, wz); c[i] = open ? u.ceil(wx, wz) : g[i];
            if (hi < lo) continue;
            any = true; low = Math.min(low, lo); high = Math.max(high, hi);
            for (int y = Math.max(w.min + 1, lo - DEEP); y <= hi + SHELL + 1; y++) {
                LevelChunkSection q = w.chunk.getSection(w.chunk.getSectionIndex(y));
                BlockState b = q.getBlockState(x, y & 15, z);
                if (open && y > g[i] && y < c[i]) {
                    if (b.isAir()) continue;
                    if (b.hasBlockEntity()) w.set(wx, y, wz, B.AIR); else q.setBlockState(x, y & 15, z, B.AIR, false);
                } else if (b.isAir() || !b.getFluidState().isEmpty() || !b.blocksMotion() || b.getBlock() instanceof FallingBlock) q.setBlockState(x, y & 15, z, deep, false);
            }
            // cara vista de la roca
            for (int k = 0; k < 4; k++) {
                int nx = wx + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = wz + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (!u.open(nx, nz)) continue;
                int ng = u.ground(nx, nz), nc = u.ceil(nx, nz);
                for (int y = ng + 1; y < nc; y++) if (!open || y >= c[i] || y <= g[i]) face(wx, y, wz, rock, vein);
            }
            if (open) face(wx, c[i], wz, rock, vein);
        }
        if (!any) return false;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) if (c[z << 4 | x] > g[z << 4 | x]) floor(w.x0 + x, g[z << 4 | x], w.z0 + z);
        return true;
    }

    private void face(int x, int y, int z, B.Mix rock, B.Mix vein) { w.set(x, y, z, (Noise.n3(seed + 21, x * .09, y * .2, z * .09) > .62 ? vein : rock).at(seed, x, y, z)); }

    private void floor(int x, int y, int z) {
        long s = seed + 31;
        int a = u.across(x - u.cx), b = u.across(z - u.cz);
        double n = Noise.fbm(s, x * .08, z * .08);
        boolean slab = u.slab(x, z);
        BlockState top, half = null;
        if (u.street(x, z)) {
            boolean walk = Math.abs(a) == 99 ? Math.abs(b) > 2 : Math.abs(b) == 99 ? Math.abs(a) > 2 : Math.abs(a) > 2 && Math.abs(b) > 2, line = (a == 0 && b == 99 && Math.floorMod(z, 6) < 3) || (b == 0 && a == 99 && Math.floorMod(x, 6) < 3);
            if (n > .7) { top = B.mix("cobbled_deepslate*3,tuff*2,coarse_dirt*2,deepslate").at(s, x, y, z); half = B.s("cobbled_deepslate_slab"); }
            else if (walk) { top = B.mix("smooth_stone*4,andesite*2,polished_andesite,stone").at(s, x, y, z); half = B.s("smooth_stone_slab"); }
            else { top = line ? B.s("light_gray_concrete") : B.mix("gray_concrete*8,cyan_terracotta*2,black_concrete").at(s, x, y, z); half = B.s("polished_deepslate_slab"); }
        } else top = B.mix("cobbled_deepslate*3,deepslate*2,tuff*3,coarse_dirt*2,andesite").at(s, x, y, z);
        w.set(x, y, z, top);
        if (slab) w.set(x, y + 1, z, half != null ? half : B.s("cobbled_deepslate_slab"));
    }

    /* ---------- ciudad ---------- */

    private void city() {
        for (Lot l : u.lots) if (l.x0 < w.x0 + 16 && l.x1 >= w.x0 && l.z0 < w.z0 + 16 && l.z1 >= w.z0) paste(l.vox(), l.x0, l.level, l.z0);
        for (Undercity.Work k : u.works) if (k.x0 < w.x0 + 16 && k.x0 + k.w > w.x0 && k.z0 < w.z0 + 16 && k.z0 + k.d > w.z0) paste(k.vox(), k.x0, k.level, k.z0);
        for (int[] f : u.falls) fall(f);
    }

    /** Copia un volumen dentro de la caverna: lo que choca con la roca se queda dentro de ella. */
    private void paste(Vox v, int ox, int level, int oz) {
        int y0 = level - v.g;
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) {
            int i = (z & 15) << 4 | x & 15, top = Math.min(v.sy, c[i] - y0);
            if (c[i] <= g[i]) continue;
            for (int y = 0; y < top; y++) {
                BlockState b = v.get(x - ox, y, z - oz);
                if (b == null || b.isAir() && y0 + y > g[i] + 1 && w.get(x, y0 + y, z).isAir()) continue;
                w.set(x, y0 + y, z, wear(b), v.tagAt(x - ox, y, z - oz));
            }
        }
        for (Vox.Ent e : v.ents) if (u.open((int) Math.floor(ox + e.x()), (int) Math.floor(oz + e.z())) && y0 + e.y() < u.ceil((int) Math.floor(ox + e.x()), (int) Math.floor(oz + e.z()))) w.entity(ox + e.x(), y0 + e.y(), oz + e.z(), e.tag());
    }

    private static final java.util.concurrent.ConcurrentHashMap<BlockState, BlockState> WEAR = new java.util.concurrent.ConcurrentHashMap<>();

    /** Aquí no llega el sol: ni plantas ni arena. */
    private static BlockState wear(BlockState b) {
        return WEAR.computeIfAbsent(b, k -> {
            String n = B.key(k);
            if (n.equals("vine") || n.endsWith("_leaves") || n.endsWith("dead_bush") && !n.startsWith("potted") || n.equals("short_grass") || n.equals("fern") || n.equals("tall_grass") || n.startsWith("cave_vines") || k.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)) return B.AIR;
            if (n.equals("grass_block") || n.equals("dirt_path")) return B.s("coarse_dirt");
            if (n.equals("sandstone_slab")) return B.s("cobbled_deepslate_slab");
            if (n.equals("sand")) return B.s("tuff");
            return k;
        });
    }

    /** Montón de roca caída del techo, con peñascos. */
    private void fall(int[] f) {
        int fx = u.cx + f[0], fz = u.cz + f[1], r = f[2];
        if (fx + r < w.x0 || fx - r > w.x0 + 15 || fz + r < w.z0 || fz - r > w.z0 + 15) return;
        B.Mix m = B.mix("deepslate*4,cobbled_deepslate*4,tuff*2,andesite");
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int i = (z & 15) << 4 | x & 15;
            double q = Math.hypot(x - fx, z - fz) / r;
            if (q >= 1 || c[i] <= g[i]) continue;
            double big = Noise.n2(seed + 41, x * .22, z * .22);
            int h = (int) (f[3] * (1 - q) * (.55 + .7 * Noise.n2(seed + 40, x * .1, z * .1)) + (big > .62 ? (big - .62) * 16 : 0));
            for (int y = g[i] + 1; y <= Math.min(g[i] + h, c[i] - 1); y++) if (!w.get(x, y, z).isSolid()) w.set(x, y, z, m.at(seed, x >> 1, y >> 1, z >> 1));
        }
    }
}
