package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Convoy;
import com.fallencities.plan.Crossing;
import com.fallencities.plan.Prop;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.ITrackBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Donde una carretera nuestra se topa con la vía de otro mod. Esos mods la ponen después de generarse el chunk, así que se
 * arregla luego, chunk a chunk y con la misma {@link Crossing} en todos: la norma es el paso a nivel, con la calzada en rampa
 * hasta la cota de la vía; si no hay sitio o el desnivel es mucho, arco por debajo o puente por encima.
 */
public final class RailCross {
    /** Medio ancho del tablero que sostiene la vía. */
    private static final double DECK = 3.3;
    /** Lo que se repasa de la calzada a cada lado aunque su altura no cambie: ahí caen los taludes de la vía ajena. */
    private static final int NEAR = 24;

    public static boolean rail(BlockState s) { return s.getBlock() instanceof ITrackBlock || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().equals("fake_track"); }

    private static boolean road(byte k) { return k == Cols.ROAD || k == Cols.LANE || k == Cols.WALK || k == Cols.MEDIAN; }

    /** ¿Hay calzada en este chunk? */
    public static boolean any(Cols c) { for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) if (road(c.kind[(z + Cols.M) * Cols.N + x + Cols.M])) return true; return false; }

    /* ---------- dónde se cruzan ---------- */

    /** Cruces de la vía cercana (rails = {x, y, z}) con las carreteras que pasan junto a (x,z). Solo los que se ven enteros. */
    public static List<Crossing> find(ServerLevel l, WorldPlan plan, int x, int z, List<int[]> rails) {
        List<Crossing> o = new ArrayList<>();
        for (Road r : plan.roadsNear(x, z, 40)) {
            int a = -1, b = -1;
            for (int i = 0; i < r.n; i += 4) if (Math.abs(r.x[i] - x) < 48 && Math.abs(r.z[i] - z) < 48) { if (a < 0) a = i; b = i; }
            if (a >= 0) o.addAll(Crossing.find(r, a, b, rails, t -> covered(l, t)));
        }
        return o;
    }

    /** ¿Tiene terreno encima ese bloque de vía? */
    private static boolean covered(ServerLevel l, int[] t) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = t[1] + 4; y < t[1] + 14; y++) if (natural(l.getBlockState(p.set(t[0], y, t[2])))) return true;
        return false;
    }

    /** Chunks a los que llega la obra. */
    public static java.util.Set<Long> chunks(WorldPlan plan, Road r, Crossing c) {
        java.util.Set<Long> o = new java.util.LinkedHashSet<>();
        int[] s = c.reach(r);
        for (int i = Math.max(0, Math.min(s[0], c.i0() - NEAR) - 4); i <= Math.min(r.n - 1, Math.max(s[1], c.i1() + NEAR) + 4); i += 4)
            for (int a = -20; a <= 20; a += 10) for (int b = -20; b <= 20; b += 10) o.add(net.minecraft.world.level.ChunkPos.asLong((int) r.x[i] + a >> 4, (int) r.z[i] + b >> 4));
        if (c.real()) for (Road n : plan.roadsNear((int) r.x[c.i0()], (int) r.z[c.i0()], 90)) if (n.into == r) { Crossing b = Crossing.mouth(n, List.of(c)); if (b != null) o.addAll(chunks(plan, n, b)); }
        for (int k = 0; k < c.mast().length; k += 4) o.add(net.minecraft.world.level.ChunkPos.asLong(c.mast()[k] >> 4, c.mast()[k + 2] >> 4));
        return o;
    }

    /* ---------- obra ---------- */

    private final W w;
    private final Cols c;
    private final WorldPlan plan;
    private final List<int[]> rails;
    /** Altura nueva de cada columna de la ventana, en medios bloques, y la obra que le toca; null si no se toca. */
    private final int[] h2 = new int[Cols.N * Cols.N];
    private final Crossing[] of = new Crossing[Cols.N * Cols.N];
    private int done;
    /** Troncos quitados: el resto del árbol se va con ellos. */
    private final List<BlockPos> logs = new ArrayList<>();

    private RailCross(ServerLevel l, LevelChunk ch, WorldPlan plan, Cols c, List<int[]> rails) { w = new W(l, ch); this.c = c; this.plan = plan; this.rails = rails; }

    /** Arregla la parte de este chunk. rails = {x, y, z} de la vía cercana. Devuelve cuántas columnas cambió. Repetirlo no cambia nada. */
    public static int run(ServerLevel l, LevelChunk ch, WorldPlan plan, Cols c, List<int[]> rails, java.util.Map<Long, List<Crossing>> all) {
        RailCross o = new RailCross(l, ch, plan, c, rails);
        java.util.Map<Road, List<Crossing>> by = new java.util.LinkedHashMap<>();
        for (Road r : plan.roadsNear(o.w.x0 + 8, o.w.z0 + 8, 40)) { 
            List<Crossing> m = all.get(Crossing.key(r)), n = r.into == null ? null : all.get(Crossing.key(r.into));
            Crossing b = n == null ? null : Crossing.mouth(r, n);
            if (b != null) { m = m == null ? new ArrayList<>() : new ArrayList<>(m); m.add(b); }
            if (m != null) by.put(r, m);
        }
        if (by.isEmpty()) return 0;
        for (int k = 0; k < o.of.length; k++) {
            o.h2[k] = c.h2[k];
            if (!(road(c.kind[k]) || c.kind[k] == Cols.BRIDGE) || !(c.ref[k] instanceof Road r) || !by.containsKey(r)) continue;
            int i = c.along[k];
            List<Crossing> m = by.get(r).stream().filter(q -> q.far(i) <= Crossing.REACH).sorted(java.util.Comparator.comparingInt(q -> q.far(i))).toList();
            if (m.isEmpty()) continue;
            o.h2[k] = Crossing.height(m, i, c.h2[k]);
            if (o.h2[k] != c.h2[k] || m.get(0).far(i) <= NEAR && c.kind[k] != Cols.BRIDGE || m.get(0).far(i) == 0) o.of[k] = m.get(0);
        }
        o.draw();
        for (BlockPos p : o.logs) Gauge.fell(l, p);
        by.forEach((r, m) -> { for (Crossing q : m) signals(o.w, r, q, i -> Crossing.height(q.far(i) == 0 ? List.of(q) : m, i, r.h2[i]), plan.seed); });
        return o.done;
    }

    private void draw() {
        for (Road r : plan.roadsNear(w.x0 + 8, w.z0 + 8, 40)) for (Prop p : r.props) wreck(p);
        flanks();
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int k = c.i(x, z);
            if (of[k] != null) { column(k, x, z); continue; }
            if (c.kind[k] != Cols.NONE) continue;
            for (int d = 0; d < 9; d++) { int o = k + d % 3 - 1 + (d / 3 - 1) * Cols.N; if (of[o] != null && of[o].mode() != Crossing.Mode.LEVEL) { wall(o, x, z); break; } }
        }
    }

    /** Un coche o una barricada que queda a medias en la rampa se va entero. */
    private void wreck(Prop p) {
        if (p.type().startsWith(com.fallencities.Vehicles.PREFIX) || p.x() > w.x0 + 17 || p.z() > w.z0 + 17 || p.x() + p.w() < w.x0 - 1 || p.z() + p.d() < w.z0 - 1) return;
        boolean hit = false;
        for (int z = p.z(); z < p.z() + p.d() && !hit; z++) for (int x = p.x(); x < p.x() + p.w() && !hit; x++) {
            if (x < c.x0 || z < c.z0 || x >= c.x0 + Cols.N || z >= c.z0 + Cols.N) continue;
            int k = c.i(x, z);
            hit = of[k] != null && (h2[k] != c.h2[k] || of[k].far(c.along[k]) <= 8);
        }
        if (hit) for (int z = p.z() - 1; z <= p.z() + p.d(); z++) for (int x = p.x() - 1; x <= p.x() + p.w(); x++) if (w.in(x, z) && road(c.kind[c.i(x, z)])) for (int y = p.y() + 1; y < p.y() + 7; y++) wipe(x, y, z);
    }

    /** Distancia a la vía más cercana que pase por ahí a esa altura, y su altura; null si queda a más de m. */
    private int[] close(int x, int z, int y, int tall, double m) {
        int[] b = null;
        double best = m;
        for (int[] r : rails) if (Math.abs(r[1] - y) <= tall) { double d = Math.hypot(r[0] - x, r[2] - z); if (d < best) { best = d; b = r; } }
        return b;
    }

    /** Quita lo que haya, salvo vías, señales y agua. Los barriles, sin soltar lo que llevan. */
    private boolean wipe(int x, int y, int z) {
        BlockState s = w.get(x, y, z);
        if (s.isAir() || rail(s) || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().startsWith("track_")) return false;
        if (s.is(BlockTags.LOGS)) logs.add(new BlockPos(x, y, z));
        if (s.hasBlockEntity()) w.chunk.removeBlockEntity(new BlockPos(x, y, z));
        w.set(x, y, z, B.AIR);
        return true;
    }

    private void put(int x, int y, int z, BlockState s) {
        BlockState old = w.get(x, y, z);
        if (old == s || rail(old)) return;
        if (old.hasBlockEntity()) w.chunk.removeBlockEntity(new BlockPos(x, y, z));
        w.set(x, y, z, s);
    }

    private void column(int k, int x, int z) {
        Crossing q = of[k];
        long seed = plan.seed;
        int i = c.along[k], h = h2[k], y = Math.floorDiv(h, 2), was = Math.floorDiv(c.h2[k], 2), t = q.rail(i);
        boolean level = q.mode() == Crossing.Mode.LEVEL, under = q.mode() == Crossing.Mode.UNDER;
        int[] near = close(x, z, t, 3, DECK);
        BlockState skin = w.get(x, was, z), top = !W.ground(skin) || rail(skin) || natural(skin) || skin.hasBlockEntity() ? surface(c, k, x, was, z, seed) : skin;
        done++;
        if (level && near != null) { // a ras de los raíles, también bajo la propia vía
            t = near[1];
            put(x, t - 1, z, line(k, q, i, surface(c, k, x, t, z, seed)));
            for (int o = t; o <= t + 6; o++) wipe(x, o, z);
            fill(x, t - 2, z, t - 5);
            return;
        }
        int lat = lateral(c, k), roof = under ? crown(q, lat, y, t) : Math.max(y, was) + 7;
        for (int o = y + 1; o <= roof; o++) if (level || !rail(w.get(x, o, z))) wipe(x, o, z);
        put(x, y, z, line(k, q, i, top));
        if ((h & 1) != 0) put(x, y + 1, z, half(c, k, x, y, z, seed));
        if (under) { // la bóveda: entera bajo la vía, y en el resto solo donde había terraplén
            int[] over = close(x, z, t, 3, DECK);
            if (over != null) {
                for (int o = roof + 1; o < over[1] - 1; o++) put(x, o, z, q.beams() ? B.s("create:industrial_iron_block|stone_bricks") : stone(seed, x, o, z));
                if (!W.ground(w.get(x, over[1] - 1, z))) put(x, over[1] - 1, z, B.s("stone_bricks"));
            } else if (q.beams()) open(x, roof + 1, z, t);
            else if (W.ground(w.get(x, roof + 1, z))) put(x, roof + 1, z, stone(seed, x, roof + 1, z));
            if (!q.beams()) face(x, roof + 1, z, lat);
        }
        if (q.mode() == Crossing.Mode.OVER && close(x, z, t, 3, 3.8) != null) { for (int o = y - 1; o > y - 3; o--) if (!W.ground(w.get(x, o, z))) put(x, o, z, B.s("stone_bricks")); }
        else fill(x, y - 1, z, y > was ? was - 3 : y - 4);
    }

    /** Junto a un puente de vigas el terraplén se abre hasta arriba, para que no quede tierra colgando; si es un monte, solo se remata el techo. */
    private void open(int x, int y, int z, int t) {
        if (W.ground(w.get(x, t + 2, z)) && W.ground(w.get(x, t + 4, z))) { put(x, y, z, stone(plan.seed, x, y, z)); return; }
        for (int o = y; o <= t + 4; o++) if (!rail(w.get(x, o, z))) wipe(x, o, z);
    }

    /** Relleno bajo la calzada, de y hacia abajo: al menos hasta to y, si la rampa sube, hasta dar con el suelo. */
    private void fill(int x, int y, int z, int to) {
        for (int o = y; o > to; o--) { BlockState s = w.get(x, o, z); if (rail(s)) return; if (!W.ground(s)) put(x, o, z, stone(plan.seed, x, o, z)); }
        for (int o = to; o > to - 24 && !W.ground(w.get(x, o, z)); o--) { if (rail(w.get(x, o, z)) || !w.get(x, o, z).getFluidState().isEmpty()) return; put(x, o, z, stone(plan.seed, x, o, z)); }
    }

    /** Línea de detención, antes de cada señal y solo en el carril que llega. */
    private BlockState line(int k, Crossing q, int i, BlockState s) {
        if (q.mode() != Crossing.Mode.LEVEL || (h2[k] & 1) != 0 || c.kind[k] != Cols.ROAD && c.kind[k] != Cols.LANE || Rand.at(plan.seed ^ 0x57, c.along[k], k % Cols.N) < .12) return s;
        int o = (c.aux[k] & 255) - 64;
        int e = i < q.i0() ? -1 : 1, at = e < 0 ? q.i0() - Crossing.FLAT - q.off() - 2 : q.i1() + Crossing.FLAT + q.off() + 2;
        return i == at && o * -e >= 1 && Math.abs(o) <= 6 ? B.s("white_concrete") : s;
    }

    /** Taludes: el terreno de al lado sube o baja con la calzada, sin tocar la plataforma de la vía ni lo construido. */
    private void flanks() {
        int N = Cols.N;
        float[] dist = new float[N * N];
        int[] src = new int[N * N];
        boolean any = false;
        for (int k = 0; k < N * N; k++) { src[k] = k; dist[k] = road(c.kind[k]) ? 0 : 999; any |= of[k] != null && of[k].mode() == Crossing.Mode.LEVEL && h2[k] != c.h2[k]; }
        if (!any) return;
        for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) { int k = z * N + x; if (x > 0) near(dist, src, k, k - 1, 1); if (z > 0) { near(dist, src, k, k - N, 1); if (x > 0) near(dist, src, k, k - N - 1, 1.41f); if (x < N - 1) near(dist, src, k, k - N + 1, 1.41f); } }
        for (int z = N - 1; z >= 0; z--) for (int x = N - 1; x >= 0; x--) { int k = z * N + x; if (x < N - 1) near(dist, src, k, k + 1, 1); if (z < N - 1) { near(dist, src, k, k + N, 1); if (x < N - 1) near(dist, src, k, k + N + 1, 1.41f); if (x > 0) near(dist, src, k, k + N - 1, 1.41f); } }
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int k = c.i(x, z), s = src[k];
            if (c.kind[k] != Cols.NONE || dist[k] > 15 || of[s] == null || of[s].mode() != Crossing.Mode.LEVEL || h2[s] == c.h2[s]) continue;
            int y = Math.floorDiv(h2[s], 2), was = Math.floorDiv(c.h2[s], 2);
            if (close(x, z, of[s].rail(c.along[s]), 14, 4.2) != null || RailFell.stands(plan, x, z, 0)) continue;
            double e = dist[k] <= 2 ? 0 : (dist[k] - 2) * .75 + (Rand.at(plan.seed ^ 0x51, x, z) - .5) * .8;
            int lo = (int) Math.round(y - e), hi = (int) Math.round(y + e), g = Math.max(y, was) + 14;
            while (g > w.min + 2 && !W.ground(w.get(x, g, z))) g--;
            BlockState skin = w.get(x, g, z);
            if (!natural(skin) || !w.get(x, g + 1, z).getFluidState().isEmpty() && g >= lo) continue;
            if (g < lo && lo - g < 26) {
                for (int o = g; o < lo; o++) put(x, o, z, B.s(lo - o > 3 ? "stone" : "dirt"));
                put(x, lo, z, skin.is(BlockTags.BASE_STONE_OVERWORLD) || skin.is(net.minecraft.world.level.block.Blocks.DIRT) ? B.s("grass_block") : skin);
                for (int o = lo + 1; o < lo + 3; o++) if (!w.get(x, o, z).is(BlockTags.LOGS)) wipe(x, o, z);
                done++;
            } else if (g > hi && !bank(x, z, hi)) {
                for (int o = hi + 1, n = 0; o < g + 26 && n < 4; o++) n = wipe(x, o, z) || o <= g ? 0 : n + 1;
                put(x, hi, z, skin.is(BlockTags.BASE_STONE_OVERWORLD) ? B.s("grass_block") : skin);
                done++;
            }
        }
    }

    /** ¿Es el terraplén de una vía que pasa más alta? Rebajarlo la dejaría en el aire. */
    private boolean bank(int x, int z, int y) { for (int[] r : rails) if (r[1] > y && r[1] < y + 16 && Math.hypot(r[0] - x, r[2] - z) < 4 + r[1] - y) return true; return false; }

    private static void near(float[] dist, int[] src, int k, int o, float s) { if (dist[o] + s < dist[k]) { dist[k] = dist[o] + s; src[k] = src[o]; } }

    /** Estribos de un paso inferior o superior: la columna pegada a la calzada. */
    private void wall(int side, int x, int z) {
        Crossing q = of[side];
        long seed = plan.seed;
        int t = q.rail(c.along[side]), y = Math.floorDiv(h2[side], 2);
        boolean deck = close(x, z, t, 3, DECK) != null, under = q.mode() == Crossing.Mode.UNDER;
        int up = under ? deck ? t - 2 : q.beams() ? t : crown(q, 8, y, t) + 2 : y + 1;
        for (int o = y - 2; o <= up; o++) {
            BlockState s = w.get(x, o, z);
            if (rail(s) || !under && close(x, z, t, 3, 3.8) != null && o < y - 2) continue;
            if (W.ground(s) || deck && under || !under && q.far(c.along[side]) < 8 && o > y - 2) put(x, o, z, !under && o == y + 1 ? B.s("stone_brick_wall") : stone(seed, x, o, z));
        }
        if (deck && under) for (int o = y - 3; o > y - 12 && !W.ground(w.get(x, o, z)); o--) put(x, o, z, stone(seed, x, o, z));
        done++;
    }

    private static int lateral(Cols c, int k) { return c.kind[k] == Cols.ROAD || c.kind[k] == Cols.LANE ? Math.abs((c.aux[k] & 255) - 64) : 8; }

    /** Altura libre sobre la calzada: bóveda según lo lejos que se esté del centro, o vigas rectas si la vía cruza muy en diagonal. */
    private static int crown(Crossing q, int lat, int y, int t) { return Math.min(t - 3, y + 7) - (q.beams() || lat <= 3 ? 0 : lat <= 6 ? 1 : 2); }

    /** Las dovelas de la boca: donde la bóveda da al aire por delante. */
    private void face(int x, int y, int z, int lat) {
        if (!W.ground(w.get(x, y, z))) return;
        for (int d = 0; d < 4; d++) {
            int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), b = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (w.in(a, b) && w.get(a, y, b).isAir() && w.get(a, y + 1, b).isAir()) { put(x, y, z, B.s(lat == 0 ? "chiseled_stone_bricks" : (lat & 1) == 0 ? "polished_andesite" : "stone_bricks")); return; }
        }
    }

    /* ---------- señales ---------- */

    /**
     * Señales de un paso a nivel: a los cuatro lados, poste con aspa y dos luces rojas; en el carril que llega, media barrera
     * bajada, rota o levantada; y un semáforo para los trenes a cada lado. Solo adorno: nada de aquí se conecta a la vía ni programa ticks.
     */
    static void signals(W w, Road r, Crossing q, IntUnaryOperator height, long seed) {
        if (q.mode() != Crossing.Mode.LEVEL || !q.real()) return;
        Rand all = new Rand(Rand.hash(seed ^ 0x5167, q.i0(), q.road()));
        boolean on = all.chance(.6);
        for (int e = -1; e <= 1; e += 2) {
            Rand own = all.fork(e);
            int i = e < 0 ? q.i0() - Crossing.FLAT - q.off() : q.i1() + Crossing.FLAT + q.off(), h = i < 3 || i > r.n - 4 ? 0 : height.applyAsInt(i), y = Math.floorDiv(h + 1, 2);
            if (i < 3 || i > r.n - 4 || r.mode[i] == City.TUNNEL) continue;
            if (Math.abs(r.x[i] - w.x0 - 8) > 28 || Math.abs(r.z[i] - w.z0 - 8) > 28) continue;
            double[] n = Crossing.normal(r, i);
            Direction to = Crossing.face(e * n[1], -e * n[0]); // hacia los coches que llegan
            for (int s = -1; s <= 1; s += 2) {
                int x = (int) Math.round(r.x[i] + n[0] * s * (r.hw + 2)), z = (int) Math.round(r.z[i] + n[1] * s * (r.hw + 2));
                double k = own.d();
                boolean lost = own.chance(.08);
                if (lost) continue; // alguna se la llevaron
                post(w, x, y, z, to, n, on && own.chance(.9), own);
                if (s != -e) continue; // la barrera, a la derecha de quien llega
                for (int d = 1; d <= r.hw + 1; d++) {
                    int a = (int) Math.round(r.x[i] + n[0] * s * (r.hw + 2 - d)), b = (int) Math.round(r.z[i] + n[1] * s * (r.hw + 2 - d));
                    BlockState bar = B.s(d % 2 == 0 ? "quartz_slab[type=bottom]" : "mangrove_slab[type=bottom]");
                    if (k < .45 || k < .75 && d <= 3) soft(w, a, y + 2, b, bar);
                    else if (k < .75 && d > r.hw - 2 && d <= r.hw) soft(w, a, y + 1, b, bar); // el trozo roto, en el suelo
                    else if (k >= .75 && d == 1) for (int o = 3; o < 9; o++) soft(w, a, y + o, b, B.s(o % 2 == 0 ? "birch_fence" : "mangrove_fence"));
                }
                soft(w, (int) Math.round(r.x[i] + n[0] * s * (r.hw + 1)), y + 1, (int) Math.round(r.z[i] + n[1] * s * (r.hw + 1)), B.s("polished_andesite"));
            }
        }
        for (int k = 0; k + 3 < q.mast().length; k += 4) mast(w, q.mast()[k], q.mast()[k + 1] - 1, q.mast()[k + 2], Direction.from3DDataValue(q.mast()[k + 3]), on, all.fork(9 + k));
    }

    private static void soft(W w, int x, int y, int z, BlockState s) { if (w.in(x, z) && !rail(w.get(x, y, z)) && !w.get(x, y, z).hasBlockEntity()) w.set(x, y, z, s); }

    /** Poste: aspa de San Andrés en lo alto y debajo un tablero negro con las dos luces. */
    private static void post(W w, int x, int y, int z, Direction to, double[] n, boolean on, Rand r) {
        if (w.in(x, z)) for (int o = y; o > y - 8 && !W.ground(w.get(x, o, z)); o--) w.set(x, o, z, "stone_bricks");
        soft(w, x, y + 1, z, B.s("polished_andesite"));
        for (int o = 2; o <= 6; o++) soft(w, x, y + o, z, o == 4 ? B.s("black_concrete") : B.s("create:metal_girder|andesite_wall"));
        int one = r.i(0, 2); // a veces solo funciona una
        for (int s = -1; s <= 1; s += 2) {
            int a = (int) Math.round(x + n[0] * s), b = (int) Math.round(z + n[1] * s);
            boolean lit = on && (one == 2 || one == (s + 1) / 2);
            soft(w, a, y + 4, b, B.s(lit ? "red_concrete" : "red_terracotta"));
            soft(w, a + to.getStepX(), y + 4, b + to.getStepZ(), lamp("red", to, lit));
        }
        int a = x + to.getStepX(), b = z + to.getStepZ();
        if (!w.in(a, b) || !w.get(a, y + 6, b).isAir()) return;
        CompoundTag t = new CompoundTag(), p = new CompoundTag();
        ListTag l = new ListTag();
        t.putString("id", "minecraft:banner");
        p.putString("pattern", "minecraft:cross"); p.putString("color", "red");
        l.add(p);
        t.put("patterns", l);
        w.set(a, y + 6, b, B.f("white_wall_banner", to), t);
    }

    /** Semáforo para los trenes: dos focos en un poste junto a la vía. */
    private static void mast(W w, int x, int y, int z, Direction to, boolean on, Rand r) {
        if (w.in(x, z)) for (int o = y; o > y - 8 && !W.ground(w.get(x, o, z)); o--) w.set(x, o, z, "stone_bricks");
        boolean go = r.chance(.3);
        for (int o = 1; o <= 6; o++) soft(w, x, y + o, z, B.s(o == 6 ? "blackstone_slab" : o == 5 ? on && go ? "lime_concrete" : "black_concrete" : o == 4 ? on && !go ? "red_concrete" : "black_concrete" : "create:metal_girder|andesite_wall"));
        soft(w, x + to.getStepX(), y + 5, z + to.getStepZ(), lamp("green", to, on && go));
        soft(w, x + to.getStepX(), y + 4, z + to.getStepZ(), lamp("red", to, on && !go));
    }

    private static BlockState lamp(String color, Direction to, boolean on) { return B.s("createdeco:" + color + "_iron_lamp[facing=" + to.getName() + ",lit=" + on + "]|" + (color.equals("red") ? "red_nether_bricks" : "green_terracotta")); }

    static boolean natural(BlockState s) { return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA) || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK); }

    private static BlockState stone(long seed, int x, int y, int z) { return B.mix("stone_bricks*6,cracked_stone_bricks*2,mossy_stone_bricks*2,andesite").at(seed, x, y, z); }

    private static BlockState surface(Cols c, int k, int x, int y, int z, long seed) {
        if (c.kind[k] == Cols.WALK) return B.s("smooth_stone");
        int q = c.kind[k] == Cols.ROAD ? c.aux[k] >>> 20 : 1;
        return B.mix(q < 2 ? CityGen.ASPHALT[q] : CityGen.DIRT[Math.min(1, q - 2)]).at(seed, x, y, z);
    }

    /** El medio bloque de las rampas, del mismo tono que el firme. */
    private static BlockState half(Cols c, int k, int x, int y, int z, long seed) {
        if (c.kind[k] == Cols.WALK) return B.s("smooth_stone_slab");
        int q = c.kind[k] == Cols.ROAD ? c.aux[k] >>> 20 : 1;
        return B.mix(q < 2 ? CityGen.HALF : q == 2 ? "cobblestone_slab,cobbled_deepslate_slab" : "mud_brick_slab").at(seed, x, y, z);
    }

    /* ---------- apartaderos con un tren muerto ---------- */

    /** Dibuja en este chunk la parte que le toca de un tren abandonado junto a la vía. */
    public static void siding(ServerLevel l, LevelChunk ch, Convoy v, int sea) { ConvoyGen.run(new W(l, ch), v, sea); }
}
