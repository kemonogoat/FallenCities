package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Undercity;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import com.fallencities.plan.Prop;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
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
        if (s.dist(w.x0 + 8, w.z0 + 8) <= 12) draw(w, l, Undercity.of(s, p.t::near, w.min), s.g);
    }

    static void draw(W w, Outskirts.Land l, Undercity u, int top) {
        UndercityGen q = new UndercityGen(w, u);
        if (q.cave()) { q.city(); q.fluid(); q.skin(); }
        q.descent(l, top);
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

    private void face(int x, int y, int z, B.Mix rock, B.Mix vein) {
        if (u.kind == Undercity.Kind.SCULK && Noise.n3(seed + 61, x * .07, y * .07, z * .07) > .54) { w.set(x, y, z, Blocks.SCULK.defaultBlockState()); return; }
        if (u.kind == Undercity.Kind.LAVA && y < u.fluid + 9 && Rand.at(seed + 62, x, y, z) < (u.fluid + 9 - y) * .035) { w.set(x, y, z, MAGMA); return; }
        w.set(x, y, z, (Noise.n3(seed + 21, x * .09, y * .2, z * .09) > .62 ? vein : rock).at(seed, x, y, z));
    }

    private static final BlockState MAGMA = Blocks.MAGMA_BLOCK.defaultBlockState();

    private void floor(int x, int y, int z) {
        long s = seed + 31;
        int a = u.across(x - u.cx), b = u.across(z - u.cz);
        double n = Noise.fbm(s, x * .08, z * .08);
        boolean slab = u.slab(x, z);
        BlockState top, half = null;
        if (y < u.fluid + 2 && u.kind == Undercity.Kind.LAVA) {
            top = y < u.fluid ? B.mix("blackstone*2,basalt*2,magma_block").at(s, x, y, z) : n > .55 ? B.mix("magma_block*2,blackstone*2,smooth_basalt*3").at(s, x, y, z) : B.mix("smooth_basalt*3,blackstone*2,basalt,polished_deepslate").at(s, x, y, z);
        } else if (y < u.fluid && !u.street(x, z)) top = B.mix("gravel*2,clay,tuff*2,deepslate").at(s, x, y, z);
        else if (u.street(x, z)) {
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
        for (Prop q : u.props) {
            int pad = PropArt.pad(q.type());
            if (q.x() - pad > w.x0 + 15 || q.x() + q.w() + pad <= w.x0 || q.z() - pad > w.z0 + 15 || q.z() + q.d() + pad <= w.z0) continue;
            Vox v = PropArt.make(q, com.fallencities.build.Theme.DRY);
            if (q.type().equals("lamp") && Rand.at(q.seed(), 1, 2) < .45) light(v);
            paste(v, q.x() - (v.sx - q.w()) / 2, q.y(), q.z() - (v.sz - q.d()) / 2, false);
        }
        for (Lot l : u.lots) if (!l.type.equals(Undercity.PAD) && l.x0 < w.x0 + 16 && l.x1 >= w.x0 && l.z0 < w.z0 + 16 && l.z1 >= w.z0) paste(l.vox(), l.x0, l.level, l.z0, true);
        for (Undercity.Work k : u.works) if (k.x0 < w.x0 + 16 && k.x0 + k.w > w.x0 && k.z0 < w.z0 + 16 && k.z0 + k.d > w.z0) paste(k.vox(), k.x0, k.level, k.z0, false);
        for (int[] f : u.falls) fall(f);
        if (u.ancient && near(u.cx, u.cz, u.core) && !UnderAncient.draw(w, u)) {
            Vox v;
            synchronized (u) { if (u.shrine == null) u.shrine = com.fallencities.build.UnderWorks.make("shrine", u.core * 2 + 1, u.core * 2 + 1, 0, seed + 9).facing(u.front); v = u.shrine; }
            paste(v, u.cx - u.core, u.plaza, u.cz - u.core, false);
        }
    }

    /** Enciende la farola. */
    private void light(Vox v) {
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) { BlockState b = v.get(x, y, z); if (b != null && (b.is(Blocks.REDSTONE_LAMP) || b.is(Blocks.LANTERN))) v.set(x, y, z, u.kind == Undercity.Kind.SCULK ? "soul_lantern[hanging=true]" : "lantern[hanging=true]"); }
    }

    /** Copia un volumen dentro de la caverna: lo que choca con la roca se queda dentro de ella. */
    private void paste(Vox v, int ox, int level, int oz, boolean dig) {
        int y0 = level - v.g;
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) {
            int i = (z & 15) << 4 | x & 15, top = Math.min(v.sy, c[i] - y0);
            if (c[i] <= g[i]) continue;
            for (int y = 0; y < top; y++) {
                BlockState b = v.get(x - ox, y, z - oz);
                if (b == null || b.isAir() && (!dig && y0 + y < g[i] || w.get(x, y0 + y, z).isAir())) continue;
                w.set(x, y0 + y, z, wear(b), prize(v.tagAt(x - ox, y, z - oz), x, y0 + y, z));
            }
        }
        for (Vox.Ent e : v.ents) if (u.open((int) Math.floor(ox + e.x()), (int) Math.floor(oz + e.z())) && y0 + e.y() < u.ceil((int) Math.floor(ox + e.x()), (int) Math.floor(oz + e.z()))) w.entity(ox + e.x(), y0 + e.y(), oz + e.z(), e.tag());
    }

    /** Parte de los barriles de los edificios llevan el botín de aquí; más cuanto más abajo. */
    private net.minecraft.nbt.CompoundTag prize(net.minecraft.nbt.CompoundTag t, int x, int y, int z) {
        if (t == null || !t.contains("LootTable") || Rand.at(seed + 51, x, y, z) > .5 - (y - u.base) * .008) return t;
        t = t.copy(); t.putString("LootTable", "fallencities:chests/undercity");
        return t;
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

    /* ---------- variantes ---------- */

    private static boolean full(BlockState b) { return b.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO); }

    /** Agua o lava quieta: por debajo de su nivel no queda ningún hueco en toda la caverna, tampoco en los sótanos, así que no tiene adónde correr. */
    private void fluid() {
        if (u.fluid < w.min) return;
        boolean lava = u.kind == Undercity.Kind.LAVA;
        BlockState f = (lava ? Blocks.LAVA : Blocks.WATER).defaultBlockState(), fall = B.s("lava[level=8]");
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int i = z << 4 | x, wx = w.x0 + x, wz = w.z0 + z;
            if (c[i] <= g[i]) continue;
            for (int y = u.fluid; y > Math.max(w.min + 1, g[i] - DEEP); y--) if (!full(w.get(wx, y, wz))) w.set(wx, y, wz, f);
            if (!lava) continue;
            for (int y = u.fluid + 1; y <= Math.min(u.fluid + 6, c[i]); y++) { // nada que arda cerca
                BlockState b = w.get(wx, y, wz);
                if (b.ignitedByLava()) w.set(wx, y, wz, full(b) ? B.mix("blackstone*2,smooth_basalt,basalt").at(seed, wx, y, wz) : B.AIR);
            }
            for (int[] p : u.pours) { // nace en un caño de roca, a la misma altura todo él, para que no se derrame por los lados
                double d = Math.hypot(wx - u.cx - p[0], wz - u.cz - p[1]);
                if (d >= p[2] + 1.5) continue;
                for (int y = p[3]; y <= c[i] + 1; y++) w.set(wx, y, wz, MAGMA);
                if (d >= p[2]) continue;
                w.set(wx, p[3], wz, f);
                for (int y = u.fluid + 1; y < p[3]; y++) w.set(wx, y, wz, fall);
            }
        }
    }

    /** Lo que ha ido cubriendo la ciudad: sculk y sus venas, líquenes que dan algo de luz, o costras de basalto y magma. */
    private void skin() {
        int y0 = Math.max(w.min + 2, low - 6), n = high + 2 - y0;
        boolean[] solid = new boolean[256 * (n + 2)], air = new boolean[256 * (n + 2)];
        for (int y = 0; y < n; y++) {
            LevelChunkSection q = w.chunk.getSection(w.chunk.getSectionIndex(y0 + y));
            for (int k = 0; k < 256; k++) { BlockState b = q.getBlockState(k & 15, y0 + y & 15, k >> 4); if (b.isAir()) air[y << 8 | k] = true; else solid[y << 8 | k] = full(b) && !b.hasBlockEntity() && !b.is(Blocks.REINFORCED_DEEPSLATE); }
        }
        boolean all = u.kind == Undercity.Kind.SCULK, lava = u.kind == Undercity.Kind.LAVA;
        BlockState sk = Blocks.SCULK.defaultBlockState();
        for (int k = 0; k < 256; k++) {
            int x = w.x0 + (k & 15), z = w.z0 + (k >> 4);
            if (c[k] <= g[k]) continue;
            // alrededor de la ciudad ancestral hay sculk aunque el resto de la caverna no lo tenga
            boolean old = u.ancient && Math.max(Math.abs(x - u.cx), Math.abs(z - u.cz)) < u.core + 24 * (Noise.n2(seed + 64, x * .05, z * .05) - .5), sculk = all || old;
            String cling = sculk ? "sculk_vein" : "glow_lichen";
            for (int y = Math.max(1, g[k] - 1 - y0); y < Math.min(n - 1, c[k] - y0 + 1); y++) {
                int i = y << 8 | k, wy = y0 + y;
                if (!solid[i] && !air[i]) continue;
                boolean seen = air[i] || air[i + 256] || air[i - 256] || (k & 15) == 0 || (k & 15) == 15 || k < 16 || k > 239 || air[i + 1] || air[i - 1] || air[i + 16] || air[i - 16];
                if (!seen) continue;
                boolean bed = air[i] && solid[i - 256];
                if (!sculk && air[i] && !bed && !solid[i + 256] && ((k & 15) == 0 || !solid[i - 1]) && ((k & 15) == 15 || !solid[i + 1]) && (k < 16 || !solid[i - 16]) && (k > 239 || !solid[i + 16])) continue;
                double d = Noise.n3(seed + 61, x * .07, wy * .07, z * .07), h = Rand.at(seed + 63, x, wy, z);
                if (sculk) {
                    double t = (wy > c[k] - 4 ? .52 : air[i] || g[k] >= wy ? .54 : .57) + (wy - u.base) * .0008 + (all ? 0 : .04);
                    if (solid[i]) { if (d + (h - .5) * .08 > (air[i + 256] ? t - .07 : t)) { w.set(x, wy, z, sk); } continue; }
                    if (bed && d > t + .02) {
                        // pocos sensores (cada uno escucha) y chilladores que no llaman al Warden
                        if (h < .005) { w.set(x, wy, z, h < .0015 ? "sculk_shrieker[can_summon=false]" : "sculk_sensor"); continue; }
                        if (h > .996) { w.set(x, wy - 1, z, "sculk_catalyst"); continue; }
                    }
                    if (d > t - .11 && d < t + .06 && h > .25) hold(cling, x, wy, z, i, k, solid);
                } else if (!lava) {
                    if (air[i] && d > .62 && h > .55) hold(cling, x, wy, z, i, k, solid);
                } else if (solid[i] && wy < u.fluid + 16) {
                    double t = .52 + (wy - u.fluid) * .02;
                    if (d > t) w.set(x, wy, z, h < .13 && wy < u.fluid + 7 ? MAGMA : B.mix("smooth_basalt*3,blackstone*3,basalt*2,deepslate").at(seed, x, wy, z));
                }
            }
        }
    }

    private static final Direction[] ALL = Direction.values();
    private static final java.util.concurrent.ConcurrentHashMap<String, BlockState[]> CLING = new java.util.concurrent.ConcurrentHashMap<>();

    /** Venas o liquen en las caras macizas de alrededor que caen en este chunk. */
    private void hold(String id, int x, int y, int z, int i, int k, boolean[] solid) {
        int m = 0;
        for (Direction d : ALL) {
            boolean in = switch (d) { case WEST -> (k & 15) > 0; case EAST -> (k & 15) < 15; case NORTH -> k > 15; case SOUTH -> k < 240; default -> true; };
            if (in && solid[i + d.getStepX() + d.getStepZ() * 16 + d.getStepY() * 256]) m |= 1 << d.ordinal();
        }
        if (m != 0) w.set(x, y, z, cling(id, m));
    }

    /** Venas o liquen pegados a las caras de la máscara (un bit por {@link Direction}). */
    static BlockState cling(String id, int m) {
        return CLING.computeIfAbsent(id, q -> {
            BlockState[] t = new BlockState[64];
            for (int a = 0; a < 64; a++) { t[a] = B.s(id); for (Direction d : ALL) t[a] = B.set(t[a], d.getName(), String.valueOf((a >> d.ordinal() & 1) != 0)); }
            return t;
        })[m];
    }

    /* ---------- bajada ---------- */

    private static final B.Mix LINING = B.mix("deepslate_bricks*5,cracked_deepslate_bricks*2,polished_deepslate,deepslate_tiles"), PAVE = B.mix("polished_andesite*3,smooth_stone*3,andesite");

    /** Boca en la superficie, escalera, galería por encima del techo y otra escalera por dentro de una columna de roca, hasta la calle. */
    private void descent(Outskirts.Land l, int top) {
        Direction f = u.front, side = f.getClockWise();
        int m = com.fallencities.plan.Under.MOUTH, bx = u.cx + u.sx, bz = u.cz + u.sz, gy = u.gallery;
        if (near(u.cx, u.cz, m + 1)) {
            for (int z = Math.max(w.z0, u.cz - m); z <= Math.min(w.z0 + 15, u.cz + m); z++) for (int x = Math.max(w.x0, u.cx - m); x <= Math.min(w.x0 + 15, u.cx + m); x++) {
                int q = Math.max(Math.abs(x - u.cx), Math.abs(z - u.cz)), t = l.top(x, z), room = Math.max(0, q - 9) * 2;
                MastGen.level(w, l, x, z, Math.max(top - room, Math.min(top + room, t)), true, -999);
            }
            Vox v;
            synchronized (u) { if (u.mouth == null) u.mouth = com.fallencities.build.UnderWorks.make("mouth", m * 2 + 1, m * 2 + 1, 0, seed + 5).facing(f); v = u.mouth; }
            LandmarkGen.blit(w, v, u.cx - m, top, u.cz - m);
            stair(u.cx, u.cz, top, gy, f, null);
        }
        boolean turn = u.ancient;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            if (Math.max(Math.abs(x - u.cx), Math.abs(z - u.cz)) <= 5 || Math.max(Math.abs(x - bx), Math.abs(z - bz)) <= 5) continue;
            int a = way(x - u.cx, z - u.cz, f, side, turn);
            if (a == 0) continue;
            for (int y = gy - 1; y <= gy + 5; y++) {
                boolean in = a > 1 && y > gy && y < gy + 5;
                if (in) { if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR); } else w.set(x, y, z, y == gy && a > 1 ? PAVE.at(seed, x, y, z) : LINING.at(seed, x, y, z));
            }
            if (a == 2 && Rand.at(seed + 71, x, z) < .05) w.set(x, gy + 1, z, B.mix("cobbled_deepslate,cobblestone_slab,polished_deepslate_slab").at(seed, x, gy, z));
            if (a == 3 && Math.floorMod(x + z - u.cx - u.cz, 9) == 0) w.set(x, gy + 4, z, "lantern[hanging=true]");
        }
        if (near(bx, bz, 24)) {
            stair(bx, bz, gy, u.foot, f.getOpposite(), turn ? side.getOpposite() : f.getOpposite());
            Direction o = f.getOpposite();
            for (int k = 5; k <= 21; k++) for (int q = -1; q <= 1; q++) { // salida a la calle
                int x = bx + o.getStepX() * k + side.getStepX() * q, z = bz + o.getStepZ() * k + side.getStepZ() * q;
                if (!w.in(x, z)) continue;
                for (int y = u.foot + 1; y <= u.foot + 3; y++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
                w.set(x, u.foot, z, PAVE.at(seed, x, 0, z)); if (k < 14) w.set(x, u.foot - 1, z, "deepslate");
            }
            // miradores: un ventanal por vuelta hacia la caverna
            for (int y = u.foot + 10; y < gy - 14; y += 20) for (int k = 5; k <= 17; k++) for (int q = -4; q <= -3; q++) window(bx, bz, y, k, q, side);
        }
    }

    private boolean near(int x, int z, int m) { return x + m >= w.x0 && x - m < w.x0 + 16 && z + m >= w.z0 && z - m < w.z0 + 16; }

    /** 0 fuera de la galería, 1 en sus muros, 2 dentro, 3 en el eje. Coordenadas relativas al centro. */
    private int way(int x, int z, Direction f, Direction side, boolean turn) {
        int d = x * f.getStepX() + z * f.getStepZ(), q = x * side.getStepX() + z * side.getStepZ(), far = u.sx * f.getStepX() + u.sz * f.getStepZ(), lat = u.sx * side.getStepX() + u.sz * side.getStepZ();
        int e = d < 6 || d > (turn ? far + 2 : far - 6) ? 99 : Math.abs(q), h = !turn || q < -2 || q > lat - 6 ? 99 : Math.abs(d - far), m = Math.min(e, h);
        if (m <= 2) return m == 0 ? 3 : 2;
        int e2 = d < 5 || d > (turn ? far + 3 : far - 5) ? 99 : Math.abs(q), h2 = !turn || q < -3 || q > lat - 5 ? 99 : Math.abs(d - far);
        return Math.min(e2, h2) <= 3 ? 1 : 0;
    }

    /** Un paso de un mirador: túnel de dos de ancho desde el rellano hasta que se abre a la caverna, con reja al final. */
    private void window(int bx, int bz, int y, int k, int q, Direction side) {
        // el rellano de media vuelta es la esquina suroeste mirando a la puerta, que da al lado contrario al frente
        Direction o = u.front.getOpposite(), out = o.getCounterClockWise();
        int x = bx + out.getStepX() * k - o.getStepX() * -q, z = bz + out.getStepZ() * k - o.getStepZ() * -q;
        if (u.open(x, z) && u.ceil(x, z) > y + 4) return;
        if (!w.in(x, z)) return;
        int nx = x + out.getStepX(), nz = z + out.getStepZ();
        boolean last = u.open(nx, nz) && u.ceil(nx, nz) > y + 4;
        w.set(x, y, z, PAVE.at(seed, x, y, z)); w.set(x, y + 4, z, LINING.at(seed, x, y, z));
        for (int h = 1; h <= 3; h++) w.set(x, y + h, z, last ? B.s("iron_bars") : B.AIR);
    }

    /** Altura del peldaño de una celda del anillo, de 0 a 19, con la puerta de abajo al norte: el tramo del norte queda por encima de ella. */
    private static int step(int a, int b) {
        if (a >= 3 && b <= -3) return 0;
        if (a >= 3 && b >= 3) return 5;
        if (a <= -3 && b >= 3) return 10;
        if (a <= -3 && b <= -3) return 15;
        return a >= 3 ? 3 + b : b >= 3 ? 8 - a : a <= -3 ? 13 - b : 18 + a;
    }

    /** Escalera cuadrada de dos de ancho, con baranda y rellanos: 20 de alto por vuelta. entry = lado por el que se llega arriba; null, al aire libre. */
    private void stair(int ox, int oz, int top, int bot, Direction door, Direction entry) {
        if (!near(ox, oz, 6)) return;
        int roof = entry == null ? top : top + 5;
        for (int z = Math.max(w.z0, oz - 5); z <= Math.min(w.z0 + 15, oz + 5); z++) for (int x = Math.max(w.x0, ox - 5); x <= Math.min(w.x0 + 15, ox + 5); x++) {
            int a = x - ox, b = z - oz, m = Math.max(Math.abs(a), Math.abs(b));
            if (m == 5) {
                int e = entry == null ? -9 : a * entry.getStepX() + b * entry.getStepZ(), e2 = entry == null ? 9 : Math.abs(a * entry.getStepZ()) + Math.abs(b * entry.getStepX()), d = a * door.getStepX() + b * door.getStepZ(), d2 = Math.abs(a * door.getStepZ()) + Math.abs(b * door.getStepX());
                for (int y = bot - 1; y <= roof; y++) w.set(x, y, z, d == 5 && d2 <= 1 && y > bot && y < bot + 4 || e == 5 && e2 <= 1 && y > top && y < top + 4 ? B.AIR : (y == top && entry == null ? PAVE : LINING).at(seed, x, y, z));
                continue;
            }
            int ca = switch (door) { case EAST -> b; case SOUTH -> -a; case WEST -> -b; default -> a; }, cb = switch (door) { case EAST -> -a; case SOUTH -> -b; case WEST -> a; default -> b; };
            if (entry != null) w.set(x, roof, z, LINING.at(seed, x, roof, z));
            for (int y = bot + 1; y < (entry == null ? top + 4 : roof); y++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
            w.set(x, bot, z, PAVE.at(seed, x, bot, z)); w.set(x, bot - 1, z, LINING.at(seed, x, bot - 1, z));
            boolean hole = false;
            if (m >= 2) {
                int ra = ca, rb = cb;
                if (m == 2) { if (Math.abs(ca) == 2) ra = ca * 2; if (Math.abs(cb) == 2) rb = cb * 2; }
                int h = step(ra, rb), last = bot;
                boolean corner = Math.abs(ra) >= 3 && Math.abs(rb) >= 3;
                Direction up = corner ? null : ra >= 3 ? Direction.SOUTH : rb >= 3 ? Direction.WEST : ra <= -3 ? Direction.NORTH : Direction.EAST;
                if (up != null) up = switch (door) { case EAST -> up.getClockWise(); case SOUTH -> up.getOpposite(); case WEST -> up.getCounterClockWise(); default -> up; };
                for (int y = bot + (h == 0 ? 20 : h); y <= top; y += 20) {
                    last = y;
                    if (y == top) break;
                    w.set(x, y - 1, z, LINING.at(seed, x, y - 1, z));
                    if (m == 2) { w.set(x, y, z, LINING.at(seed, x, y, z)); w.set(x, y + 1, z, "iron_bars"); }
                    else if (corner) { w.set(x, y, z, PAVE.at(seed, x, y, z)); if (m == 4 && Math.abs(a) == 4 && Math.abs(b) == 4) w.set(x, y + 1, z, "lantern"); }
                    else w.set(x, y, z, B.f("polished_andesite_stairs", up));
                }
                hole = top - last > 0 && top - last <= 4;
                if (hole && m == 2) { w.set(x, top, z, PAVE.at(seed, x, top, z)); w.set(x, top + 1, z, "iron_bars"); }
            }
            if (!hole) { w.set(x, top, z, PAVE.at(seed, x, top, z)); if (m == 4 && Math.abs(a) == 4 && Math.abs(b) == 4) w.set(x, top + 1, z, "lantern"); }
            if (m == 4 && Math.abs(a) == 4 && Math.abs(b) == 4) w.set(x, bot + 1, z, "lantern");
        }
    }
}
