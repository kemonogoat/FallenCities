package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Masts;
import com.fallencities.build.Vox;
import com.fallencities.cable.Cables;
import com.fallencities.plan.Cable;
import com.fallencities.plan.Grid;
import com.fallencities.plan.Mast;
import com.fallencities.plan.PowerLine;
import com.fallencities.plan.PowerLine.Model;
import com.fallencities.plan.PowerLine.State;
import com.fallencities.plan.PowerLine.Support;
import com.fallencities.plan.Rail;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Torres, postes y pilares nuestros sobre los que otro mod ha puesto su vía. Esa vía llega después de generarse el chunk, así que
 * no se puede evitar al planear: se retira la torre entera, chunk a chunk. Se vuelve a dibujar con una goma que solo borra los
 * bloques iguales a los suyos, y nunca una vía ni lo que haya puesto otro.
 */
public final class RailFell {
    /** Algo nuestro que estorba, con su identidad y lo que ocupa. */
    public record Thing(long id, int x, int y, int z, int x0, int z0, int x1, int z1, String kind) {}

    /** Lo que pisa la vía. rails = {x, y, z} de la vía ajena que hay dentro del chunk. */
    public static List<Thing> hits(ServerLevel l, LevelChunk ch, WorldPlan p, List<int[]> rails) {
        List<Thing> o = new ArrayList<>();
        int cx = ch.getPos().x, cz = ch.getPos().z, x = (cx << 4) + 8, z = (cz << 4) + 8;
        for (PowerLine q : lines(p, x, z)) for (Support s : q.supportsAt(cx, cz)) for (int[] r : rails) if (on(l, s, r)) {
            int m = s.model() == Model.LATTICE ? 13 : 7, e = s.stands() ? 0 : m + s.h();
            o.add(new Thing(id(s), s.x(), s.g(), s.z(), s.x() - m + Math.min(0, s.fx() * e), s.z() - m + Math.min(0, s.fz() * e), s.x() + m + Math.max(0, s.fx() * e), s.z() + m + Math.max(0, s.fz() * e), "apoyo"));
            break;
        }
        Mast m = p.mastNear(x, z);
        if (m != null) for (int[] r : rails) if (on(l, m, r)) {
            int q = m.kind == Masts.Kind.GUYED ? 34 : 14, e = down(m) ? m.h() + 16 : 0;
            o.add(new Thing(id(m), m.x(), m.g(), m.z(), Math.min(m.x0, m.x() - q + Math.min(0, m.fx * e)), Math.min(m.z0, m.z() - q + Math.min(0, m.fz * e)), Math.max(m.x1, m.x() + q + Math.max(0, m.fx * e)), Math.max(m.z1, m.z() + q + Math.max(0, m.fz * e)), "torre"));
            break;
        }
        Cable c = p.cableNear(x, z);
        if (c != null) for (int i = 0; i < c.p.length; i++) {
            int[] k = c.p[i];
            int w = i == 0 || i == c.p.length - 1 ? 7 : 3;
            for (int[] r : rails) if (Math.abs(r[0] - k[0]) <= w && Math.abs(r[2] - k[1]) <= w && r[1] >= k[2] - 14 && r[1] <= k[3] + 2 && !covered(l, r, k[2])) { o.add(new Thing(id(k), k[0], k[2], k[1], k[0] - 6, k[1] - 6, k[0] + 6, k[1] + 6, "pilar")); break; }
        }
        return o;
    }

    /** Retira de este chunk la parte que le toque de lo que gone diga. Devuelve cuántas piezas eran. */
    public static int erase(ServerLevel l, LevelChunk ch, WorldPlan p, LongPredicate gone) {
        int cx = ch.getPos().x, cz = ch.getPos().z, x = (cx << 4) + 8, z = (cz << 4) + 8, n = 0;
        Rubber e = null;
        for (PowerLine q : lines(p, x, z)) for (Support s : q.supportsAt(cx, cz)) if (gone.test(id(s))) {
            if (e == null) e = new Rubber(new W(l, ch));
            // primero los conectores, para que no suelten sus cables
            for (PowerLine.Hook h : q.hooksAt(cx, cz)) if (Math.abs(h.x() - s.x()) < 10 && Math.abs(h.z() - s.z()) < 10 && h.y() > s.g() && h.y() < s.g() + s.h() + 5) { Cables.forget(l, new BlockPos(h.x(), h.y(), h.z())); e.set(h.x(), h.y(), h.z(), B.s(PowerGen.CONNECTOR)); }
            e.g = s.g(); e.loose = !s.stands();
            PowerGen.draw(e, s);
            n++;
        }
        Mast m = p.mastNear(x, z);
        if (m != null && gone.test(id(m))) {
            if (e == null) e = new Rubber(new W(l, ch));
            e.g = m.g(); e.loose = false;
            Vox v = m.yard();
            for (int i = Math.max(e.w.x0, m.x0); i <= Math.min(e.w.x0 + 15, m.x1); i++) for (int k = Math.max(e.w.z0, m.z0); k <= Math.min(e.w.z0 + 15, m.z1); k++) for (int y = v.sy - 1; y > v.g; y--) {
                BlockState s = v.get(i - m.x0, y, k - m.z0);
                if (s != null && !s.isAir()) e.set(i, m.g() - v.g + y, k, s);
            }
            for (int i = 0; i < 256; i++) if (e.w.x0 + (i & 15) >= m.x0 && e.w.x0 + (i & 15) <= m.x1 && e.w.z0 + (i >> 4) >= m.z0 && e.w.z0 + (i >> 4) <= m.z1) e.top[i] = m.g(); // el firme del recinto no es terreno natural
            e.loose = down(m);
            Masts.draw(e, m.kind, m.x(), m.g(), m.z(), m.h(), m.fx, m.fz, m.seed, (a, b) -> m.stay(p.t, a, b));
            n++;
        }
        Cable c = p.cableNear(x, z);
        if (c != null) for (int i = 0; i < c.p.length; i++) if (gone.test(id(c.p[i]))) {
            int[] k = c.p[i];
            if (k[0] + 6 < x - 8 || k[0] - 6 > x + 7 || k[1] + 6 < z - 8 || k[1] - 6 > z + 7) continue;
            if (e == null) e = new Rubber(new W(l, ch));
            e.g = k[2]; e.loose = false;
            CableGen.pillars(e, c, i);
            n++;
        }
        return n;
    }

    /** ¿Hay algo nuestro a menos de m bloques? Para no dejar encima un tren muerto. */
    public static boolean stands(WorldPlan p, int x, int z, int m) {
        for (PowerLine q : lines(p, x >> 4 << 4 | 8, z >> 4 << 4 | 8)) for (Support s : q.supportsAt(x >> 4, z >> 4)) {
            int d = s.model().pad + m, e = s.stands() ? 0 : s.h() + 7;
            if (x >= s.x() - d + Math.min(0, s.fx() * e) && x <= s.x() + d + Math.max(0, s.fx() * e) && z >= s.z() - d + Math.min(0, s.fz() * e) && z <= s.z() + d + Math.max(0, s.fz() * e)) return true;
        }
        Mast t = p.mastNear(x, z);
        return t != null && x >= t.x0 - m && x <= t.x1 + m && z >= t.z0 - m && z <= t.z1 + m;
    }

    private static long id(Support s) { return BlockPos.asLong(s.x(), s.g(), s.z()); }

    private static long id(Mast m) { return BlockPos.asLong(m.x(), m.g(), m.z()); }

    private static long id(int[] pillar) { return BlockPos.asLong(pillar[0], pillar[2], pillar[1]); }

    private static boolean down(Mast m) { return m.kind == Masts.Kind.FALLEN || m.kind == Masts.Kind.SNAPPED; }

    /** Los tendidos que pueden tocar el chunk de centro (x,z): los mismos que miran Outskirts y GridGen al generarlo. */
    private static List<PowerLine> lines(WorldPlan p, int x, int z) {
        List<PowerLine> o = new ArrayList<>();
        for (Road r : p.roadsNear(x, z, 48)) if (r.power != null) o.add(r.power);
        for (Rail r : p.railsNear(x, z, 48)) if (r.power != null) o.add(r.power);
        for (Grid.Line l : p.grid.near(x, z)) { PowerLine q = l.built().power(); if (q != null) o.add(q); }
        return o;
    }

    /* ---------- ¿estorba? ---------- */

    private static boolean on(ServerLevel l, Support s, int[] r) {
        int k = r[1] - s.g(), dx = r[0] - s.x(), dz = r[2] - s.z(), a = s.alongX() ? dz : dx, b = s.alongX() ? dx : dz;
        // {patas a los lados, patas a lo largo, crucetas, desde qué altura estorban}
        int[] m = switch (s.model()) { case LATTICE -> new int[]{5, 5, 9, s.h() - 22}; case H -> new int[]{5, 2, 7, s.h() - 9}; case POLE -> new int[]{2, 2, 4, s.h() - 5}; };
        int e = s.lean(Math.max(0, k)), tall = s.stands() ? s.h() : s.cut() + 3;
        if (s.state() != State.FALLEN && k >= -14 && k <= tall) {
            int u = dx - s.fx() * e, v = dz - s.fz() * e, i = s.alongX() ? v : u, j = s.alongX() ? u : v;
            boolean legs = Math.abs(i) <= m[0] && Math.abs(j) <= m[1], arms = s.stands() && k >= m[3] && Math.abs(i) <= m[2] && Math.abs(j) <= 2;
            if ((legs || arms) && !covered(l, r, s.g())) return true;
        }
        if (s.stands()) return false;
        int f = s.alongX() ? s.fx() : s.fz(), at = b * f;
        return at >= -2 && at <= s.h() + 7 && Math.abs(a) <= m[2] && low(l, r);
    }

    private static boolean on(ServerLevel l, Mast m, int[] r) {
        int k = r[1] - m.g();
        if (r[0] >= m.x0 - 2 && r[0] <= m.x1 + 2 && r[2] >= m.z0 - 2 && r[2] <= m.z1 + 2) return k >= -14 && k <= m.h() && !covered(l, r, m.g());
        int dx = r[0] - m.x(), dz = r[2] - m.z();
        if (m.kind == Masts.Kind.GUYED) return Math.hypot(dx, dz) <= Masts.far(m.h()) + 3 && k <= m.h() && low(l, r);
        int s = dx * m.fx + dz * m.fz;
        return down(m) && s > 0 && s <= m.h() + 12 && Math.abs(dx * m.fz) + Math.abs(dz * m.fx) <= 10 && low(l, r);
    }

    /** ¿Va la vía por un túnel, con terreno entre ella y el suelo g? */
    private static boolean covered(ServerLevel l, int[] r, int g) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int y = r[1] + 4; y <= g; y++) if (W.ground(l.getBlockState(q.set(r[0], y, r[2])))) return true;
        return false;
    }

    /** ¿Va la vía a ras de suelo, ni en túnel ni en un viaducto alto? */
    private static boolean low(ServerLevel l, int[] r) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        if (covered(l, r, r[1] + 12)) return false;
        for (int y = r[1] - 1; y > r[1] - 12; y--) if (natural(l.getBlockState(q.set(r[0], y, r[2])))) return true;
        return false;
    }

    private static boolean natural(BlockState s) { return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA) || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK); }

    /* ---------- goma ---------- */

    /** Lienzo que borra en vez de dibujar: solo donde está el mismo bloque que se dibujaría. */
    static final class Rubber extends Outskirts.Land {
        /** Suelo de lo que se borra: de ahí para abajo no se dejan agujeros. */
        int g;
        /** Lo tendido por el suelo puede haber quedado algo más arriba o más abajo que lo que ahora se mide. */
        boolean loose;

        Rubber(W w) {
            super(w);
            // la torre sigue en pie y cuenta como suelo: se busca el natural que tiene debajo
            for (int k = 0; k < 256; k++) {
                int x = w.x0 + (k & 15), z = w.z0 + (k >> 4), y = top[k];
                while (y > w.min + 1 && !(ground(w.get(x, y, z)) && ground(w.get(x, y - 1, z)))) y--; // una pieza suelta de terracota no es suelo
                top[k] = y;
            }
        }

        /** Natural y que no sea de los colores con que se pintan las torres. */
        private static boolean ground(BlockState s) { return natural(s) && !s.is(net.minecraft.world.level.block.Blocks.RED_TERRACOTTA) && !s.is(net.minecraft.world.level.block.Blocks.WHITE_TERRACOTTA); }

        @Override public void set(int x, int y, int z, BlockState s, net.minecraft.nbt.CompoundTag t) { set(x, y, z, s); }

        @Override public void soft(int x, int y, int z, BlockState s) { set(x, y, z, s); }

        @Override public void set(int x, int y, int z, BlockState s) {
            if (s.isAir() || !w.in(x, z)) return;
            for (int d = 0; d < (loose ? 7 : 1); d++) wipe(x, y + (d % 2 == 0 ? d / 2 : -(d + 1) / 2), z, s);
        }

        private void wipe(int x, int y, int z, BlockState s) {
            BlockState old = w.get(x, y, z);
            int g = loose ? Math.min(this.g, top[(z & 15) << 4 | x & 15]) : this.g; // lo caído ladera abajo queda por debajo del pie
            if (!old.is(s.getBlock()) || y <= g && natural(old) || RailCross.rail(old)) return;
            if (old.hasBlockEntity()) w.chunk.removeBlockEntity(new BlockPos(x, y, z)); // sin esto un cofre soltaría su botín
            w.set(x, y, z, y > g ? B.AIR : fill(x, y, z));
        }

        /** En el suelo, lo que tenga al lado; aire si el cimiento asomaba. */
        private BlockState fill(int x, int y, int z) {
            BlockState s = null;
            int n = 0;
            for (int d = 0; d < 4; d++) { BlockState o = w.get(x + (d == 0 ? 1 : d == 1 ? -1 : 0), y, z + (d == 2 ? 1 : d == 3 ? -1 : 0)); if (natural(o)) { s = o; n++; } }
            return n > 1 || n == 1 && ((x & 15) % 15 == 0 || (z & 15) % 15 == 0) ? s : B.AIR;
        }
    }

    private RailFell() {}
}
