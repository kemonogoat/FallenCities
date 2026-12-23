package com.fallencities.gen;

import com.fallencities.build.Vox;
import com.fallencities.plan.Halt;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Stand;
import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Baja andando de la acera a los dos andenes por cada boca y comprueba la obra: ancho de 4 y alto de 3 en todo el recorrido,
 * acera y plazoleta a la misma altura, macizo bajo cada peldaño, nada flotando ni sobre la calzada, ni huecos hacia la tierra.
 * Coordenadas r (desde el centro), o (a lo ancho), y. Con nivel mira el mundo generado; sin él, el volumen de la estación.
 */
public final class MetroProbe {
    /** Medio ancho de la estación con sus bocas, y lo que se apartan estas en las avenidas de más de 17. */
    private static final int W = MetroStation.W, A = W - 25;
    private final Metro m;
    private final Metro.Station s;
    private final Vox v;
    private final int base, lo, hi, top;
    private final BlockState[] g;
    private final boolean world;

    public static String walk(ServerLevel l, Metro m, Metro.Station s) {
        Stand st = null;
        for (Object o : m.city.metroIn(m.alongX ? s.u() >> 4 : m.line >> 4, m.alongX ? m.line >> 4 : s.u() >> 4)) if (o instanceof Stand q && q.s() == s) st = q;
        return st == null ? "sin indice" : new MetroProbe(l, st).all();
    }

    public static String widths(java.util.List<Metro> l) {
        int[] n = new int[3]; int no = 0, st = 0;
        for (Metro m : l) for (Metro.Station s : m.stations) { st++; if (s.at().mouths.isEmpty()) no++; for (Halt.Mouth b : s.at().mouths) n[(b.fw() - 5) / 2]++; }
        return "anchos 5/7/9 = " + n[0] + "/" + n[1] + "/" + n[2] + " en " + st + " estaciones, sin bocas " + no;
    }

    /** Trenes abandonados de un tramo: {principio, fin, lado, descarrilado, vagones}. */
    public static java.util.List<int[]> lost(Metro m) {
        java.util.List<int[]> l = new java.util.ArrayList<>();
        for (int k = Math.floorDiv(m.u0, 130) - 1; k <= Math.floorDiv(m.u1, 130); k++) { var t = MetroGen.lost(m, k); if (t != null) l.add(new int[]{t.from(), t.from() + com.fallencities.Models.length(t.parts()), t.side(), t.off(), t.parts().size()}); }
        return l;
    }

    /** Largo de cada tramo de vía unida fuera del que funciona. */
    public static java.util.List<Integer> runs(Metro m) {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int o = -3; o <= 3; o += 6) { int n = 0; for (int u = m.u0; u <= m.u1 + 1; u++) if (u <= m.u1 && !m.intact(u) && MetroTunnel.railed(m, u, o)) n++; else { if (n > 0) l.add(n); n = 0; } }
        return l;
    }

    /** Bloques sólidos en el hueco de los trenes entre dos puntos ya generados, sin contar los propios trenes. */
    public static String gap(ServerLevel l, Metro m, int from, int to) {
        java.util.List<int[]> t = lost(m);
        for (Metro.Station s : m.stations) { int f = s.u() + MetroGen.STOP; int n = com.fallencities.Models.length(MetroGen.parts(m, s)); t.add(new int[]{f - 4, f + 1 + n, 0}); }
        java.util.Map<String, Integer> bad = new java.util.TreeMap<>();
        int seen = 0, rail = 0;
        for (int u = Math.max(m.u0 + 2, from); u <= Math.min(m.u1 - 2, to); u++) for (int o = -5; o <= 5; o++) {
            if (o == 0) continue;
            final int a = u, sd = Integer.signum(o);
            if (t.stream().anyMatch(q -> a >= q[0] - 5 && a <= q[1] + 1 && (q[2] == 0 || q[2] == sd))) continue;
            seen++;
            for (int y = 0; y <= 5; y++) {
                var p = m.alongX ? new net.minecraft.core.BlockPos(u, m.y + y, m.line + o) : new net.minecraft.core.BlockPos(m.line + o, m.y + y, u);
                var b = l.getBlockState(p);
                if (b.getBlock() instanceof com.simibubi.create.content.trains.track.ITrackBlock) { rail++; continue; }
                if (!b.getCollisionShape(l, p).isEmpty()) bad.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath() + "@" + (u - m.u0) + "/" + o + "/" + y, 1, Integer::sum);
            }
        }
        return seen + " columnas, vías " + rail + ", estorbos " + bad.size() + " " + bad.keySet().stream().limit(12).toList();
    }

    public static boolean cave(Metro m, int u) { return MetroTunnel.caved(m, u); }

    private MetroProbe(ServerLevel l, Stand t) {
        m = t.m(); s = t.s(); world = l != null;
        v = MetroStation.of(t, m.city.theme); base = MetroStation.base(t); lo = t.lo(); hi = t.hi(); top = base + v.sy;
        g = new BlockState[(hi - lo + 1) * (2 * W + 1) * v.sy];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int r = lo; r <= hi; r++) for (int o = -W; o <= W; o++) for (int y = base; y < top; y++) g[i(r, o, y)] = l == null ? vox(r, o, y) : l.getBlockState(m.alongX ? p.set(s.u() + r, y, m.line + o) : p.set(m.line + o, y, s.u() + r));
    }

    private int i(int r, int o, int y) { return ((r - lo) * (2 * W + 1) + o + W) * v.sy + y - base; }

    private BlockState vox(int r, int o, int y) { return m.alongX ? v.get(r - lo, y - base, o + W) : v.get(o + W, y - base, r - lo); }

    private BlockState at(int r, int o, int y) { return r < lo || r > hi || o < -W || o > W || y < base || y >= top ? null : g[i(r, o, y)]; }

    private boolean free(int r, int o, int y) {
        BlockState b = at(r, o, y);
        if (b == null) return y >= top;
        if (b.isAir() || b.getBlock() instanceof FenceGateBlock || !b.getFluidState().isEmpty()) return true;
        var q = b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return q.isEmpty() || q.max(Direction.Axis.Y) < .3;
    }

    /** Altura de lo que se pisa en esa columna, en medios bloques. */
    private int surface(int r, int o, int y) { for (int q = y; q > y - 4; q--) if (!free(r, o, q)) return (int) Math.round((q + at(r, o, q).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(Direction.Axis.Y)) * 2); return -9999; }

    /** Se está de pie en y con n bloques libres. */
    private boolean stand(int r, int o, int y, int n) { if (free(r, o, y - 1)) return false; for (int q = 0; q < n; q++) if (!free(r, o, y + q)) return false; return true; }

    /** Fila de 4 a la misma altura, atravesada a la marcha. */
    private boolean wide(int r, int o, int y, boolean alongR) {
        int n = 1;
        for (int e = -1; e <= 1; e += 2) for (int q = 1; q < 4 && row(alongR ? r : r + e * q, alongR ? o + e * q : o, y); q++) n++;
        return n >= 4;
    }

    private boolean row(int r, int o, int y) { return stand(r, o, y, 3) || !free(r, o, y) && stand(r, o, y + 1, 3) && surface(r, o, y) == 2 * y + 1; }

    private String all() {
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (Halt.Mouth b : s.at().mouths) { String e = mouth(b); if (!e.isEmpty()) sb.append(" [boca ").append(k).append(e).append(']'); k++; }
        int leak = 0; String where = "";
        for (int r = lo; r <= hi; r++) for (int o = -W; o <= W; o++) for (int y = base; y < s.at().hall + 17; y++) {
            BlockState q = vox(r, o, y);
            if (q == null || q.isSolid() || Math.abs(r) >= Metro.HALF + 1 && y < m.y + 7 && Math.abs(o) < 8 || s.at().cross != 0 && Math.hypot(r - s.at().cross, o) < 13) continue;
            for (Direction d : Direction.values()) { int a = m.alongX ? d.getStepX() : d.getStepZ(), c = m.alongX ? d.getStepZ() : d.getStepX(); if (vox2(r + a, o + c, y + d.getStepY()) == null) { leak++; where = r + "," + o + "," + (y - s.at().hall); break; } }
        }
        if (leak > 0) sb.append(" abierto a la tierra ").append(leak).append(" (").append(where).append(")");
        return sb.isEmpty() ? null : sb.toString();
    }

    private BlockState vox2(int r, int o, int y) { return r < lo || r > hi || o < -W || o > W || y < base || y >= top ? null : vox(r, o, y); }

    private String mouth(Halt.Mouth b) {
        StringBuilder sb = new StringBuilder();
        int sd = b.side(), f1 = b.f1() - s.u(), c0 = b.u0() - s.u(), c1 = c0 + b.w() - 1, n = b.n(), deck = 2 * n + (b.half() ? 3 : 2), y0 = n + (b.half() ? 2 : 1);
        for (int r = f1; r < f1 + b.fw(); r++) for (int a = world ? 6 : 9; a <= 9; a++) if (surface(r, (a + A) * sd, n + 2) != deck) { sb.append(" acera a ").append((surface(r, (a + A) * sd, n + 2) - deck) / 2.0).append(" en a=").append(a).append(';'); r = 999; break; }
        // peldaños: cada uno con macizo debajo
        int hollow = 0, steps = 0;
        for (int r = lo; r <= hi; r++) for (int a = 6; a <= 24; a++) for (int y = m.y + 3; y <= n; y++) {
            BlockState q = at(r, (a + A) * sd, y), u = at(r, (a + A) * sd, y - 1);
            if (q == null || !(q.getBlock() instanceof StairBlock) || q.getValue(StairBlock.HALF) != net.minecraft.world.level.block.state.properties.Half.BOTTOM || !q.getBlock().getDescriptionId().contains("stone_brick")) continue;
            steps++;
            if (u == null || !u.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) hollow++;
        }
        if (hollow > 0) sb.append(" peldaños huecos ").append(hollow).append('/').append(steps).append(';');
        // las paredes del hueco, revestidas: ni un bloque natural a la vista
        int bare = 0; String at = "";
        for (int r = c0 - 1; r <= c1 + 1; r++) for (int a = 10; a <= 24; a++) for (int y = s.at().hall; y < n; y++) {
            BlockState q = at(r, (a + A) * sd, y);
            BlockState own = vox2(r, (a + A) * sd, y);
            if (q == null || q.isSolid() || own == null || own.isSolid()) continue; // solo el hueco de la boca, no las cuevas de al lado
            for (Direction d : Direction.values()) { BlockState z = at(r + d.getStepX(), (a + A) * sd + d.getStepZ(), y + d.getStepY()); if (y + d.getStepY() < n && (z == null || natural(z))) { bare++; if (bare == 1) at = (r - f1) + "," + a + "," + (y - s.at().hall) + " " + z; } }
        }
        if (bare > 0) sb.append(" tierra a la vista ").append(bare).append(" (").append(at).append(")").append(';');
        // nada sobre la calzada
        int road = 0;
        for (int r = c0 - 2; r <= c1 + 2; r++) for (int a = -A; a <= 5; a++) for (int y = s.at().hall + 9; y < top; y++) { BlockState q = vox2(r, (a + A) * sd, y); if (q != null) road++; }
        if (road > 0) sb.append(" sobre la calle ").append(road).append(';');
        // todo lo que se levanta en la plazoleta está unido al suelo
        boolean[] seen = new boolean[g.length];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        for (int r = c0; r <= c1; r++) for (int a = 9; a <= 24; a++) if (hard(r, (a + A) * sd, n)) { q.add(new int[]{r, (a + A) * sd, n}); seen[i(r, (a + A) * sd, n)] = true; }
        while (!q.isEmpty()) { int[] p = q.poll(); for (Direction d : Direction.values()) { int[] t = {p[0] + d.getStepX(), p[1] + d.getStepZ(), p[2] + d.getStepY()}; if (t[0] < c0 || t[0] > c1 || Math.abs(t[1]) < 8 + A || Math.abs(t[1]) > 24 + A || t[2] < n || t[2] >= top || seen[i(t[0], t[1], t[2])] || !hard(t[0], t[1], t[2])) continue; seen[i(t[0], t[1], t[2])] = true; q.add(t); } }
        int fly = 0;
        for (int r = c0; r <= c1; r++) for (int a = 9; a <= 24; a++) for (int y = n + 1; y < top; y++) if (hard(r, (a + A) * sd, y) && !seen[i(r, (a + A) * sd, y)] && !(at(r, (a + A) * sd, y).getBlock() instanceof LeavesBlock)) fly++;
        if (fly > 0) sb.append(" flotando ").append(fly).append(';');
        // recorrido
        for (int w = 0; w < 2; w++) {
            String e = descend(b, y0, f1, sd, w == 1);
            if (e != null) { sb.append(w == 0 ? " a pie: " : " con 4 x 3: ").append(e).append(';'); break; }
        }
        return sb.toString();
    }

    private static boolean natural(BlockState b) {
        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
        return b.is(net.minecraft.tags.BlockTags.DIRT) && !n.equals("moss_block") && !n.equals("grass_block") && !n.equals("rooted_dirt") || b.is(net.minecraft.tags.BlockTags.SAND) || n.equals("stone") || n.equals("deepslate") || n.equals("gravel") || n.endsWith("_ore");
    }

    private boolean hard(int r, int o, int y) { BlockState b = at(r, o, y); return b != null && !b.isAir(); }

    private String descend(Halt.Mouth b, int y0, int f1, int sd, boolean big) {
        boolean[] ok = new boolean[g.length];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        int[] p = {f1 + b.fw() / 2, ((world ? 7 : 9) + A) * sd, y0};
        if (!stand(p[0], p[1], p[2], 2)) return "entrada tapada";
        q.add(p); ok[i(p[0], p[1], p[2])] = true;
        boolean hall = false, left = false, right = false;
        int low = y0;
        while (!q.isEmpty()) {
            int[] a = q.poll();
            low = Math.min(low, a[2]);
            if (a[2] == s.at().hall + 1) hall = true;
            if (a[2] == m.y + 3 && Math.abs(a[1]) >= 7) { if (a[1] > 0) right = true; else left = true; }
            for (int d = 0; d < 4; d++) for (int e = 1; e >= -1; e--) {
                int r = a[0] + (d == 0 ? 1 : d == 1 ? -1 : 0), o = a[1] + (d == 2 ? 1 : d == 3 ? -1 : 0), y = a[2] + e;
                if (r < lo || r > hi || Math.abs(o) > W || y <= base || y >= top - 1 || ok[i(r, o, y)] || !stand(r, o, y, big ? 3 : 2) || e > 0 && !free(a[0], a[1], a[2] + 2)) continue;
                if (big && !wide(r, o, y, d < 2)) continue;
                ok[i(r, o, y)] = true; q.add(new int[]{r, o, y});
                break;
            }
        }
        return !hall ? "no llega al vestibulo, se queda a " + (low - s.at().hall - 1) : !left || !right ? "andenes " + left + "/" + right : null;
    }
}
