package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.TokyoCityBuild;
import com.fallencities.build.TokyoCityPlan;
import com.fallencities.cable.Link;
import com.fallencities.plan.Tokyo;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** La ciudad blanca de arriba de la meseta: suelo, edificios, compuertas, estanques, alumbrado, cables y lo que une las gemelas. */
public final class TokyoCity {
    /** Lo que se lleva y en cuántos chunks; lo leen las pruebas. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();

    static void run(W w, Tokyo t, WorldPlan p) {
        if (t.dist(w.x0 + 8, w.z0 + 8) > Tokyo.R + 24) return;
        long t0 = System.nanoTime();
        TokyoCityPlan plan = TokyoCityPlan.of(t);
        ground(w, t, plan);
        for (TokyoCityPlan.Bld b : plan.chunk(w.x0 >> 4, w.z0 >> 4)) building(w, t, b);
        hatches(w, t);
        twins(w, t, plan);
        poles(w, t, plan);
        NANOS.add(System.nanoTime() - t0); CHUNKS.increment();
    }

    /* ---------- suelo ---------- */

    private static void ground(W w, Tokyo t, TokyoCityPlan plan) {
        int top = t.top;
        BlockState stone = B.s("stone"), air = B.AIR;
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) {
            int u = x - t.x, v = z - t.z;
            byte c = plan.at(u, v);
            if (c == TokyoCityPlan.OUT) continue;
            // el pozo central sale por aquí: si ya está construido, no se toca
            if (u * u + v * v <= 120 && (!w.get(x, top + 5, z).isAir() || !w.get(x, top + 6, z).isAir())) continue;
            int high = Math.min(w.max - 1, w.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z));
            for (int y = top + 1; y <= high; y++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, air);
            for (int y = top - 3; y < top; y++) { BlockState s = w.get(x, y, z); if (s.isAir() || !s.getFluidState().isEmpty()) w.set(x, y, z, stone); }
            flush(w, x, top, z, paving(u, v, c));
            if (c == TokyoCityPlan.POND) {
                w.set(x, top, z, "water");
                w.set(x, top - 1, z, "water");
                w.set(x, top - 2, z, (u & 3) == 0 && (v & 3) == 0 ? "sea_lantern" : "white_concrete");
            } else if (c == TokyoCityPlan.RIM) w.set(x, top + 1, z, "smooth_quartz_slab");
            else if (c == TokyoCityPlan.EDGE) {
                int au = Math.abs(u), av = Math.abs(v);
                if (au > TokyoCityPlan.AVE + 2 && av > TokyoCityPlan.AVE + 2 && Math.hypot(u, v) > Tokyo.R - 1) { w.set(x, top + 1, z, "diorite_wall"); if (((u * 7 + v * 3) & 15) == 0) w.set(x, top + 2, z, "sea_lantern"); }
            } else if (c == TokyoCityPlan.WALK && Math.floorMod(u, 12) == 0 && Math.floorMod(v, 12) < 2 && (plan.at(u + 2, v) == TokyoCityPlan.STREET || plan.at(u - 2, v) == TokyoCityPlan.STREET
                    || plan.at(u, v + 2) == TokyoCityPlan.STREET || plan.at(u, v - 2) == TokyoCityPlan.STREET || plan.at(u + 3, v) == TokyoCityPlan.AVENUE || plan.at(u - 3, v) == TokyoCityPlan.AVENUE)) {
                // farolas iguales, todas encendidas
                for (int h = 1; h <= 4; h++) w.set(x, top + h, z, "diorite_wall");
                w.set(x, top + 5, z, "sea_lantern");
                w.set(x, top + 6, z, "smooth_quartz_slab");
            }
        }
    }

    /**
     * Pone un bloque del suelo; si alumbra, deja encima una luz invisible: con nieve, la capa de arriba taparía la del farol
     * empotrado y en la calle podrían salir monstruos.
     */
    private static void flush(W w, int x, int y, int z, String s) {
        w.set(x, y, z, B.s(s));
        if (s.equals("sea_lantern")) w.set(x, y + 1, z, B.s("light[level=15]"));
    }

    /** El pavimento: blanco y gris, con las líneas y las luces empotradas que impiden que salga nada. */
    private static String paving(int u, int v, byte c) {
        boolean light = (u & 7) == 3 && (v & 7) == 3;
        int au = Math.abs(u), av = Math.abs(v);
        switch (c) {
            case TokyoCityPlan.AVENUE -> {
                double d1 = Math.abs(u - v) * .7071, d2 = Math.abs(u + v) * .7071, h = TokyoCityPlan.hex(u, v);
                boolean cardinal = au <= TokyoCityPlan.AVE || av <= TokyoCityPlan.AVE;
                int across = au <= TokyoCityPlan.AVE ? au : av, along = au <= TokyoCityPlan.AVE ? av : au;
                if (cardinal) {
                    if (across == 0) return (along & 7) < 4 ? "sea_lantern" : "gray_concrete";
                    if (across == TokyoCityPlan.AVE - 1) return "white_concrete";
                    return across == 3 && (along & 7) == 2 ? "sea_lantern" : "gray_concrete";
                }
                if (d1 < .8 || d2 < .8) return (au & 7) < 4 ? "sea_lantern" : "gray_concrete";
                if (Math.abs(h - 100) < .6 || Math.abs(h - 172) < .6) return ((u + v) & 7) < 4 ? "sea_lantern" : "white_concrete";
                return light ? "sea_lantern" : "gray_concrete";
            }
            case TokyoCityPlan.STREET -> { return light ? "sea_lantern" : "light_gray_concrete"; }
            case TokyoCityPlan.PLAZA -> {
                double h = TokyoCityPlan.hex(u, v);
                if (Math.abs(h - 14) < .5 || Math.abs(h - 22) < .5) return "sea_lantern";
                if (Math.abs(h - 27) < 1) return "light_gray_concrete";
                return light ? "sea_lantern" : "white_concrete";
            }
            case TokyoCityPlan.WALK -> { return light ? "sea_lantern" : "smooth_quartz"; }
            case TokyoCityPlan.EDGE -> { return light ? "sea_lantern" : "smooth_quartz"; }
            case TokyoCityPlan.RIM -> { return "smooth_quartz"; }
            default -> { return light ? "sea_lantern" : "calcite"; }
        }
    }

    /* ---------- edificios ---------- */

    private static void building(W w, Tokyo t, TokyoCityPlan.Bld b) {
        TokyoCityBuild.Piece q = TokyoCityBuild.make(b, t.seed);
        w.blit(q.v(), b.x0(), t.top, b.z0(), false);
        for (int[] k : q.barrels()) {
            int x = b.x0() + k[0], y = t.top + k[1], z = b.z0() + k[2];
            if (!w.in(x, z)) continue;
            Rand r = new Rand(Rand.hash(t.seed, x, z, y));
            double m = FCConfig.LOOT.get();
            if (m < 1 && !r.chance(m)) continue;
            CompoundTag n = new CompoundTag();
            n.putString("id", "minecraft:barrel");
            n.putString("LootTable", "fallencities:chests/" + (k[3] == 1 ? "tokyo3_vault" : "tokyo3"));
            n.putLong("LootTableSeed", r.next());
            w.set(x, y, z, B.s("barrel[facing=up]"), n);
        }
    }

    /* ---------- compuertas ---------- */

    /** Sobre cada edificio colgado, dos hojas de metal cerradas a ras de calle. */
    private static void hatches(W w, Tokyo t) {
        for (Tokyo.Hang h : t.hanging()) {
            int m = h.half() + 1;
            if (h.x() + m < w.x0 || h.x() - m > w.x0 + 15 || h.z() + m < w.z0 || h.z() - m > w.z0 + 15) continue;
            for (int a = -m; a <= m; a++) for (int b = -m; b <= m; b++) {
                int x = h.x() + a, z = h.z() + b;
                if (!w.in(x, z) || t.dist(x, z) <= Tokyo.PLAZA) continue;
                int q = Math.max(Math.abs(a), Math.abs(b));
                String s;
                if (q == m) s = Math.abs(a) == m && Math.abs(b) == m ? "sea_lantern" : "polished_deepslate";
                else if (a == 0) s = "gray_concrete"; // la junta de las dos hojas
                else if (q == h.half() && ((a + b) & 3) == 0) s = "sea_lantern";
                else s = Math.abs(b) % 3 == 0 ? "smooth_stone" : "create:industrial_iron_block|iron_block";
                w.set(x, t.top, z, s);
                w.set(x, t.top + 1, z, B.AIR);
            }
        }
    }

    /* ---------- gemelas ---------- */

    /** Dos pasarelas acristaladas y un aro de luz que flota alrededor de las dos torres. */
    private static void twins(W w, Tokyo t, TokyoCityPlan plan) {
        TokyoCityPlan.Bld a = null, b = null;
        for (TokyoCityPlan.Bld o : plan.all) if (o.kind() == TokyoCityPlan.Kind.SPIRE) { if (a == null) a = o; else b = o; }
        if (b == null) return;
        int ax = a.x0() + 12, az = a.z0() + 12, bx = b.x0() + 12, bz = b.z0() + 12, n = a.floors();
        boolean alongX = az == bz;
        int cx = (ax + bx) / 2, cz = (az + bz) / 2, sep = Math.abs(alongX ? bx - ax : bz - az);
        double ring = sep / 2.0 + 15;
        if (Math.hypot(w.x0 + 8 - cx, w.z0 + 8 - cz) > ring + 16) return;
        int halo = t.top + n * 5 - 7;
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) {
            double ha = TokyoCityPlan.hex(x - ax, z - az), hb = TokyoCityPlan.hex(x - bx, z - bz);
            int along = alongX ? x - cx : z - cz, across = alongX ? z - cz : x - cx;
            if (Math.abs(across) <= 2 && Math.abs(along) <= sep / 2 - 8) {
                for (int f : new int[]{n / 3, n * 2 / 3}) {
                    int y = t.top + f * 5;
                    if (ha > 11.6 && hb > 11.6) { // por fuera de las torres: pasillo de cristal
                        boolean side = Math.abs(across) == 2;
                        w.set(x, y, z, side ? "smooth_quartz" : across == 0 && (along & 3) == 0 ? "sea_lantern" : "white_concrete");
                        for (int k = 1; k <= 3; k++) w.set(x, y + k, z, side ? B.s("light_blue_stained_glass") : B.AIR);
                        w.set(x, y + 4, z, "smooth_quartz");
                    } else if (Math.abs(across) < 2) for (int k = 1; k <= 3; k++) w.set(x, y + k, z, B.AIR); // la puerta en la torre
                }
            }
            double d = Math.hypot(x - cx, z - cz);
            if (d >= ring - 1.5 && d <= ring + 2 && ha > 11.6 && hb > 11.6) {
                w.set(x, halo, z, "sea_lantern");
                w.set(x, halo + 1, z, "white_concrete");
                if (d <= ring - .2 || d >= ring + .9) w.set(x, halo + 2, z, "smooth_quartz_slab");
            }
        }
    }

    /* ---------- postes y cables ---------- */

    /** Postes a lo largo de la segunda ronda, con dos cables de uno a otro. */
    private static void poles(W w, Tokyo t, TokyoCityPlan plan) {
        double rad = 179;
        if (Math.abs(TokyoCityPlan.hex(w.x0 + 8 - t.x, w.z0 + 8 - t.z) - rad) > 16) return;
        for (int side = 0; side < 6; side++) {
            double a0 = Math.PI / 3 * side, a1 = Math.PI / 3 * (side + 1), c = rad * 1.1547;
            double x0 = c * Math.cos(a0), z0 = c * Math.sin(a0), x1 = c * Math.cos(a1), z1 = c * Math.sin(a1);
            int n = 10;
            for (int k = 0; k < n; k++) {
                int[] o = pole(plan, x0, z0, x1, z1, k, n);
                if (o == null) continue;
                int x = t.x + o[0], z = t.z + o[1];
                if (Math.abs(x - w.x0 - 8) > 10 || Math.abs(z - w.z0 - 8) > 10) continue;
                // el brazo va atravesado respecto al lado
                boolean armX = Math.abs(x1 - x0) < Math.abs(z1 - z0);
                for (int h = 1; h <= 9; h++) w.set(x, t.top + h, z, "andesite_wall");
                for (int s = -1; s <= 1; s += 2) {
                    int px = x + (armX ? s : 0), pz = z + (armX ? 0 : s);
                    w.set(px, t.top + 9, pz, "smooth_stone_slab[type=top]");
                    if (!w.in(px, pz)) continue;
                    List<Link> links = new java.util.ArrayList<>();
                    for (int q : new int[]{k - 1, k + 1}) {
                        int[] m = q < 0 || q >= n ? null : pole(plan, x0, z0, x1, z1, q, n);
                        if (m == null) continue;
                        int dx = m[0] - o[0], dz = m[1] - o[1];
                        links.add(new Link(dx, 0, dz, Link.sag(Math.hypot(dx, dz)), Link.WHOLE));
                    }
                    if (links.isEmpty() || !B.exists("fallencities:cable_connector")) continue;
                    w.set(px, t.top + 10, pz, B.f("fallencities:cable_connector", net.minecraft.core.Direction.UP), Link.tag(links));
                }
            }
        }
    }

    /** Sitio del poste k de un lado, o null si cae en una calzada, una compuerta o un edificio. */
    private static int[] pole(TokyoCityPlan plan, double x0, double z0, double x1, double z1, int k, int n) {
        double f = (k + .5) / n;
        int u = (int) Math.round(x0 + (x1 - x0) * f), v = (int) Math.round(z0 + (z1 - z0) * f);
        byte c = plan.at(u, v);
        return c == TokyoCityPlan.LOT || c == TokyoCityPlan.WALK || c == TokyoCityPlan.STREET ? new int[]{u, v} : null;
    }

    private TokyoCity() {}
}
