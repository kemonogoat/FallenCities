package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.plan.Bend;
import com.fallencities.plan.Metro;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Túneles entre estaciones. Fuera del tramo que funciona, casi cada 28 bloques hay algo: techo hundido, escombros junto a la pared,
 * agua, un socavón, raíces, lianas con telarañas o un control abandonado. Nada ocupa el hueco por el que pasan los trenes (de 1 a 5
 * bloques del eje): los escombros van en la pasarela o entre las dos vías.
 */
final class MetroTunnel {
    static final String BRICK = "stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks,deepslate_bricks*2";
    private static final String BASE = "deepslate_tiles*5,cracked_deepslate_tiles*2,polished_deepslate*2", BED = "tuff*4,andesite*2,cobblestone,stone,cobbled_deepslate";
    static final String RUBBLE = "cobblestone*4,cracked_stone_bricks*3,stone_bricks*2,cobbled_deepslate*3,tuff*2,coarse_dirt*2,mossy_cobblestone";
    static final String EARTH = "dirt*4,coarse_dirt*3,rooted_dirt*2,stone*3,andesite", RUBBLE_SLAB = "cobblestone_slab*3,stone_brick_slab*2,cobbled_deepslate_slab*2";
    private static final int CAVE = 1, HEAP = 2, FLOOD = 3, PIT = 4, ROOTS = 5, POST = 6, VINES = 7, LONG = 28;

    /** Destrozo de un tramo, centrado en mid; oc = cuánto se aparta del eje. */
    private record Hurt(int kind, int mid, double oc, long seed) {}

    private static final Hurt NONE = new Hurt(0, 0, 0, 0);

    private final W w;
    private final Metro m;
    private final Direction du, dv;
    private int last = Integer.MIN_VALUE;
    private Hurt hurt = NONE;

    MetroTunnel(W w, Metro m) { this.w = w; this.m = m; du = m.alongX ? Direction.EAST : Direction.SOUTH; dv = m.alongX ? Direction.SOUTH : Direction.EAST; }

    /**
     * ¿Sigue ahí la vía? De la primera a la última estación es una sola, y Trains pide todos sus chunks antes de apuntarla en Create. Más allá va en tramos de unos 340 bloques con
     * cortes de 2 o 3 entre ellos, el primero pegado a la parte unida: Create recorre toda la vía unida y no debe salir de ahí.
     */
    static boolean railed(Metro m, int u, int o) {
        if (Math.abs(o) != 3) return false;
        if (m.joined(u)) return true;
        if (m.joined(u - 2) || m.joined(u - 1) || m.joined(u + 1) || m.joined(u + 2)) return false;
        for (int k = Math.floorDiv(u - 36, WHOLE); k <= Math.floorDiv(u + 36, WHOLE); k++) {
            long q = Rand.hash(m.seed ^ 3, k, o);
            int c = k * WHOLE + (int) Math.floorMod(q, 57L) - 28;
            if (u >= c && u < c + 2 + (int) Math.floorMod(q >> 20, 2L)) return false;
        }
        return true;
    }

    /** Media entre dos cortes de la vía. */
    private static final int WHOLE = 340;

    /** Techo hundido a la salida de una estación fuera de servicio, para que se vea desde el andén. */
    private Hurt gate(int u) {
        for (Metro.Station s : m.stations) {
            int d = Math.abs(u - s.u()), side = u > s.u() ? 1 : -1, mid = s.u() + side * (Metro.HALF + 13);
            if (d <= Metro.HALF + 1 || d > Metro.HALF + 28 || mid - 14 < m.u0 && side < 0 || mid + 14 > m.u1 && side > 0) continue;
            for (int k = -18; k <= 18; k += 3) if (m.intact(mid + k)) return NONE;
            Rand r = new Rand(Rand.hash(m.seed ^ 0x3B, s.u(), side));
            double q = r.d() / Math.max(.05, FCConfig.RUIN.get());
            int kind = q < .62 ? CAVE : q < .8 ? FLOOD : q < .9 ? HEAP : 0;
            return kind == 0 ? NONE : new Hurt(kind == CAVE && m.crossed(mid, 28) ? HEAP : kind, mid, r.d(-2, 2), r.next());
        }
        return NONE;
    }

    /** ¿Está hundido el techo a la salida de la estación? Para las pruebas. */
    static boolean caved(Metro m, int u) { return new MetroTunnel(null, m).gate(u).kind == CAVE; }

    private Hurt hurt(int u) {
        int k = Math.floorDiv(u, LONG);
        if (k == last) return hurt;
        last = k; hurt = NONE;
        Rand r = new Rand(Rand.hash(m.seed ^ 0x3A, k, 9));
        int mid = k * LONG + LONG / 2 + r.i(-2, 2);
        double q = r.d() / Math.max(.05, FCConfig.RUIN.get());
        if (mid - 15 < m.u0 || mid + 15 > m.u1) return hurt;
        for (int d = -16; d <= 16; d += 4) if (m.intact(mid + d)) return hurt;
        for (Metro.Station s : m.stations) if (Math.abs(s.u() - mid) < Metro.HALF + 17) return hurt;
        int kind = q < .24 ? CAVE : q < .36 ? HEAP : q < .48 ? FLOOD : q < .57 ? PIT : q < .7 ? ROOTS : q < .78 ? POST : q < .94 ? VINES : 0;
        if ((kind == CAVE || kind == PIT) && m.crossed(mid, 28)) kind = HEAP; // hay otra línea justo encima o debajo
        return hurt = kind == 0 ? NONE : new Hurt(kind, mid, r.d(-3, 3), r.next());
    }

    void column(int u, int o) {
        for (Metro.Station s : m.stations) if (Math.abs(u - s.u()) <= Metro.HALF + 1) return;
        int x = m.alongX ? u : m.line + o, z = m.alongX ? m.line + o : u, a = Math.abs(o), y = m.y;
        boolean ok = m.intact(u);
        if (!m.open0 && u < m.u0 + 2 || !m.open1 && u > m.u1 - 2) { for (int q = y - 1; q <= y + 7; q++) w.set(x, q, z, B.mix(BRICK).at(m.seed, x, q, z)); return; }
        Hurt h = gate(u);
        if (h.kind == 0) h = hurt(u);
        cell(w, x, z, y, u, o, a == 7, ok, m.seed, h);
        if (a == 6) {
            Direction in = o > 0 ? dv.getOpposite() : dv;
            if (Math.floorMod(u, 20) == 5) {
                boolean on = ok ? Rand.at(m.seed ^ 0x12, u, o) < .85 : Rand.at(m.seed ^ 0x12, u, o) < .12;
                w.set(x, y + 4, z, B.set(B.f("createdeco:yellow_iron_lamp|lantern[hanging=true]", in), "lit", String.valueOf(on)));
            } else if (Math.floorMod(u, 10) != 0 && Noise.n2(m.seed ^ 0x44 ^ o, u / 9.0, 3) > (ok ? .15 : .42) && w.get(x, y + 5, z).isAir()) w.set(x, y + 5, z, m.alongX ? "chain[axis=x]" : "chain[axis=z]"); // cables
        }
        if (railed(m, u, o)) w.set(x, y, z, B.s("create:track[shape=" + (m.alongX ? "xo" : "zo") + "]|rail"));
    }

    /** Una columna de túnel. s = avance; o = distancia al eje. */
    private static void cell(W w, int x, int z, int y, int s, int o, boolean wall, boolean ok, long seed, Hurt h) {
        int a = Math.abs(o), ds = s - h.mid;
        boolean rib = Math.floorMod(s, 10) == 0;
        double fine = Rand.at(seed ^ 0x12, x, z), n = Noise.n2(seed ^ 0x11, x / 3.5, z / 3.5);
        if (wall) {
            for (int q = y - 2; q <= y + 8; q++) w.set(x, q, z, rib ? B.s("polished_deepslate") : B.mix(q < y + 2 ? BASE : BRICK).at(seed, x, q, z));
            if (h.kind == CAVE) for (int q = y + 8; q <= y + 14; q++) w.set(x, q, z, B.mix(EARTH).at(seed, x, q, z));
            if ((h.kind == ROOTS || h.kind == CAVE) && fine < .5) for (int q = y + 2; q <= y + 6; q++) if (Rand.at(seed ^ 0x77, x, q, z) < .3) w.set(x, q, z, "mossy_stone_bricks");
            return;
        }
        w.set(x, y - 2, z, "stone");
        w.set(x, y - 1, z, B.mix(BED).at(seed, x, y - 1, z));
        for (int q = y; q <= y + 6; q++) w.set(x, q, z, B.AIR);
        w.set(x, y + 7, z, rib ? B.s("polished_deepslate") : B.mix(BRICK).at(seed, x, y + 7, z));
        w.set(x, y + 8, z, B.mix(BRICK).at(seed, x, y + 8, z));
        if (a == 6) {
            w.set(x, y, z, "stone_brick_slab");
            w.set(x, y + 6, z, rib ? "polished_deepslate" : "stone_brick_slab[type=top]");
            if (rib) w.set(x, y + 5, z, "polished_deepslate_slab[type=top]");
        }
        if (ok) return;
        boolean clean = a == 0 || a == 6; // fuera del hueco por el que pasan los trenes
        if (fine > .985 && clean) { SewerGen.barrel(w, x, y + (a == 6 ? 1 : 0), z, "metro", seed); if (a == 6) w.set(x, y, z, "stone_bricks"); }
        else if (a == 0 && fine < .014 && Rand.at(seed ^ 6, x, z) < FCConfig.SPAWNERS.get()) w.set(x, y, z, B.s("spawner"), Mobs.spawner(Mobs.Kind.SEWER, new Rand(Rand.hash(seed, x, z))));
        else if (fine > .955) w.set(x, y + (a == 6 ? 5 : 6), z, "cobweb");
        else if (a == 0 && n > .8) w.set(x, y, z, B.mix(RUBBLE_SLAB).at(seed, x, y, z));
        switch (h.kind) {
            case CAVE -> {
                double e = Math.hypot(ds / 9.5, (o - h.oc) / 8.5) + (n - .5) * .4;
                if (e > 1.45) return;
                int up = e < .95 ? (int) Math.round((.95 - e) * 6) + 1 : 0;
                for (int q = y + 7; q <= y + 14; q++) w.set(x, q, z, q < y + 7 + up ? B.AIR : B.mix(EARTH).at(seed, x, q, z));
                if (up > 0 && fine < .3) w.set(x, y + 6 + up, z, "hanging_roots");
                else if (up == 0 && fine < .4) w.set(x, y + 7, z, B.mix(BRICK).at(seed, x, y, z));
                if (clean) pile(w, x, z, y, a == 0 ? fine < .35 ? .6 : 0 : e < 1 ? (1 - e * e) * 5.4 : e < 1.2 && fine < .35 ? 1.6 : 0, seed);
                if (up > 0) beams(w, x, z, y, ds, o, h.seed, up);
                if (a < 6 && e > 1.05 && n > .5) { w.set(x, y - 1, z, "water"); w.set(x, y - 2, z, "mud"); w.set(x, y - 3, z, "stone"); } // charcos de lo que se filtra
            }
            case HEAP -> { double e = Math.abs(ds) / 7.0 + (n - .5) * .5; if (e < 1 && (a == 6 && o > 0 == h.oc > 0 || a == 0)) pile(w, x, z, y, a == 0 ? .6 : (1 - e * e) * 3.6, seed); }
            case FLOOD -> {
                if (Math.abs(ds) > 12 || a == 6 && fine > .3) return;
                if (a < 6) { w.set(x, y - 3, z, "stone"); w.set(x, y - 2, z, B.mix("mud*3,gravel*2,clay").at(seed, x, y, z)); w.set(x, y - 1, z, fine < .1 ? "seagrass" : "water"); if (w.get(x, y, z).isAir() && clean && fine > .96) w.set(x, y, z, "lily_pad"); }
                if (fine > .2 && fine < .34) { w.set(x, y + 7, z, "dripstone_block"); if (a < 6) w.set(x, y + 6, z, "pointed_dripstone[vertical_direction=down,thickness=tip]"); }
                return;
            }
            case PIT -> {
                double e = Math.hypot(ds / 6.5, (o - h.oc * .6) / 5.2) + (n - .5) * .45;
                if (e >= 1 || a == 6) return;
                int d = 1 + (int) Math.round((1 - e) * 10);
                for (int q = y - 1; q > y - 1 - d; q--) w.set(x, q, z, B.AIR);
                for (int q = y - 1 - d; q > y - 4 - d; q--) w.set(x, q, z, B.mix(RUBBLE).at(seed, x, q, z));
                if (d >= 6) w.set(x, y - 7, z, "water");
                for (int q = y - 8; q > y - 1 - d; q--) w.set(x, q, z, "water");
                w.set(x, y, z, B.AIR);
                if (o == (h.oc > 0 ? -1 : 1) && fine > .15) w.set(x, y - 1, z, "spruce_slab[type=top]"); // tablas para cruzar
                // la vía queda colgando sobre el hueco
            }
            case ROOTS -> {
                double e = Math.abs(ds) / 13.0 + (n - .5) * .5;
                if (e > 1) return;
                double k = Rand.at(seed ^ 0x51, x, z);
                if (n > .3) { if (a < 6) w.set(x, y - 1, z, k < .6 ? "moss_block" : "rooted_dirt"); if (clean && a < 6) w.set(x, y, z, k < .4 ? B.s("short_grass") : k < .55 ? B.s("fern") : k < .8 ? B.s("moss_carpet") : B.AIR); }
                if (k > .7 && a == 0) MetroStation.hang(w::set, x, y + 6, z, 1 + (int) (fine * 4), k > .9); // solo entre las dos vías: sobre los trenes quedaban en el aire
                else if (k > .7) w.set(x, y + 6, z, a == 6 ? "moss_block" : "hanging_roots");
                return;
            }
            case POST -> { // control abandonado: sacos entre las vías y cajas en la pasarela
                if (Math.abs(ds) <= 1 && a == 0) { if (ds == 0 || fine < .4) w.set(x, y, z, fine < .5 ? "spruce_planks" : "smooth_sandstone"); if (ds == 0 && fine < .75) w.set(x, y + 1, z, fine < .4 ? "createdeco:industrial_iron_bars|iron_bars" : "spruce_slab"); }
                if (ds == 4 && a == 6) { w.set(x, y, z, "stone_bricks"); SewerGen.barrel(w, x, y + 1, z, o > 0 ? "camp" : "medicine", seed); return; }
                if (ds == 5 && o == 0) { w.set(x, y, z, "campfire[lit=false]"); return; }
                if (ds == 6 && a == 6) { w.set(x, y, z, "stone_bricks"); w.set(x, y + 1, z, fine < .5 ? "crafting_table" : "white_wool"); }
                return;
            }
            case VINES -> { // lianas y telarañas entre las vías y junto a la pared, sin tocar el hueco de los trenes
                double e = Math.abs(ds) / 6.0 + (n - .5) * .8, k = Rand.at(seed ^ 0x52, x, z);
                if (e > 1 || k > .8 || !clean) return;
                int l = 1 + (int) (k * 8);
                if (a == 6) l = Math.min(l, 3);
                if (fine < .75) MetroStation.hang(w::set, x, y + (a == 6 ? 5 : 6), z, l, k < .1);
                else w.set(x, y + 1 + (int) (k * 7), z, "cobweb");
                if (a == 0 && k < .2) w.set(x, y, z, "moss_carpet");
            }
            default -> { }
        }
    }

    /** Montón con la cima en media altura, para subirlo sin saltos imposibles. */
    private static void pile(W w, int x, int z, int y, double h, long seed) {
        int k = (int) h;
        for (int q = 0; q < k; q++) w.set(x, y + q, z, B.mix(RUBBLE).at(seed, x, y + q, z));
        if (h - k > .45) w.set(x, y + k, z, B.mix(RUBBLE_SLAB).at(seed, x, y, z));
    }

    /** Vigas torcidas en el hueco del techo hundido, por encima de los trenes. */
    private static void beams(W w, int x, int z, int y, int ds, int o, long seed, int up) {
        for (int k = 0; k < 4; k++) {
            Rand r = new Rand(Rand.hash(seed, k, 5));
            double o0 = r.d(-5, 5), s0 = r.d(-7, 7), run = r.d(-1.1, 1.1), rise = r.d(.35, .9) * r.pick(-1, 1);
            int len = r.i(5, 8);
            double t = ds - s0;
            if (Math.abs(t) > len / 2.0 || Math.abs(o - o0 - run * t) > .55) continue;
            int b = (int) Math.round(y + 8.5 + rise * t);
            if (b < y + 7 || b > y + 6 + up) continue;
            String s = k % 2 == 0 ? "create:industrial_iron_block|polished_deepslate" : "createdeco:industrial_iron_bars|iron_bars";
            w.set(x, b, z, s);
            if (Math.abs(rise) > .6 && b < y + 6 + up && b > y + 7) w.set(x, b + (rise > 0 ? 1 : -1), z, s);
        }
    }

    /* ---------- curvas ---------- */

    static void bend(W w, Bend b) {
        Rand r = new Rand(b.seed);
        double q = r.d();
        int kind = b.intact ? 0 : q < .3 ? CAVE : q < .45 ? FLOOD : q < .65 ? ROOTS : 0;
        Hurt h = kind == 0 ? NONE : new Hurt(kind, b.run(b.nx + b.sx * (b.end - 16) / 2 + b.sx * 4, b.nz + b.sz * (b.end - 16) / 2 + b.sz * 4), r.d(-2, 2), r.next());
        for (int z = Math.max(w.z0, b.z0); z < Math.min(w.z0 + 16, b.z0 + b.size); z++) for (int x = Math.max(w.x0, b.x0); x < Math.min(w.x0 + 16, b.x0 + b.size); x++) {
            int k = b.kind(x, z);
            if (k == 0) continue;
            int s = b.run(x, z), o = b.off(x, z);
            cell(w, x, z, b.y, s, k == 2 ? 7 : o, k == 2, b.intact, b.seed, h);
            if (k == 1 && Math.abs(o) == 6 && Math.floorMod(s, 14) == 6) w.set(x, b.y + 4, z, b.intact || Rand.at(b.seed, x, z) < .12 ? "createdeco:yellow_iron_lamp[facing=down,lit=true]|lantern[hanging=true]" : "cobweb");
        }
        int cut = b.joined || !b.ended && r.chance(.5) ? -99 : r.i(12, 40); // como mucho un corte corto
        for (int[] t : b.rails) {
            if (!w.in(t[0], t[1]) || Math.abs(b.run(t[0], t[1]) - cut) < 2 && !joint(b, t)) continue;
            w.set(t[0], b.y, t[1], rail(b, t[2], false));
        }
        arcs(w, b);
    }

    /** La vía de una curva que se ha llevado un cráter o una grieta. */
    static void relay(W w, Bend b) {
        boolean gone = false;
        for (int[] t : b.rails) {
            if (!w.in(t[0], t[1]) || w.get(t[0], b.y, t[1]).getBlock() instanceof com.simibubi.create.content.trains.track.ITrackBlock) continue;
            MetroGen.support(w, t[0], b.y - 1, t[1], t[2] != 1);
            w.set(t[0], b.y, t[1], rail(b, t[2], false));
            gone = true;
        }
        if (gone) arcs(w, b); // los extremos de las curvas guardan la unión
    }

    private static void arcs(W w, Bend b) {
        for (Bend.Arc a : b.arcs) {
            if (!w.in(a.x1(), a.z1()) && !w.in(a.x2(), a.z2())) continue;
            BlockPos p = new BlockPos(a.x1(), b.y, a.z1()), t = new BlockPos(a.x2(), b.y, a.z2());
            Vec3 up = new Vec3(0, 1, 0);
            BezierConnection c = new BezierConnection(Couple.create(p, t), Couple.create(new Vec3(a.ax(), b.y, a.az()), new Vec3(a.bx(), b.y, a.bz())), Couple.create(new Vec3(a.ux(), 0, a.uz()), new Vec3(a.vx(), 0, a.vz())), Couple.create(up, up), true, false, TrackMaterial.ANDESITE);
            end(w, b, p, c);
            end(w, b, t, c.secondary());
        }
    }

    /** ¿Sale de aquí una curva? Ese bloque lo guarda la propia curva y no se puede quitar. */
    private static boolean joint(Bend b, int[] t) { for (Bend.Arc a : b.arcs) if (a.x1() == t[0] && a.z1() == t[1] || a.x2() == t[0] && a.z2() == t[1]) return true; return false; }

    /** Vía de la que sale una curva: Create guarda la unión en los datos del bloque de los dos extremos. */
    private static void end(W w, Bend b, BlockPos p, BezierConnection c) {
        if (!w.in(p.getX(), p.getZ())) return;
        int shape = 0;
        for (int[] t : b.rails) if (t[0] == p.getX() && t[1] == p.getZ()) shape = t[2];
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        l.add(c.write(p));
        t.putString("id", "create:track");
        t.put("Connections", l);
        w.set(p.getX(), p.getY(), p.getZ(), rail(b, shape, true), t);
    }

    private static BlockState rail(Bend b, int shape, boolean turn) { return B.s("create:track[shape=" + (shape == 0 ? "xo" : shape == 1 ? "zo" : b.sx * b.sz < 0 ? "pd" : "nd") + ",turn=" + turn + "]"); }
}
