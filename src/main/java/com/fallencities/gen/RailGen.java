package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Depot;
import com.fallencities.plan.Terminal;
import com.fallencities.plan.Rail;
import com.fallencities.plan.Road;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.state.BlockState;

/** Vía de superficie: balasto, viaductos, vías y trenes de la estación de {@link Rail}. */
public final class RailGen {
    /** Balasto de una columna de la plataforma. d = distancia al eje, en décimas. y = bloque de suelo; half = medio bloque más. */
    static void bed(W w, Rail r, int x, int y, int z, boolean half, int aux, int f, BlockState nat) {
        double d = (aux & 255) / 10.0, k = Rand.at(r.seed ^ 0x61, x, z), n = Noise.fbm(r.seed ^ 0x62, x * .09, z * .09);
        if ((aux & 256) != 0) { w.set(x, y, z, B.mix(CityGen.ASPHALT[1]).at(r.seed, x, y, z)); return; } // paso a nivel
        boolean wild = f > r.good(), stone = d < 2.3 - (wild ? n * 1.2 : 0) || d < 3 && k < .3;
        w.set(x, y, z, stone ? wild && n > .6 && k < .5 ? B.s("coarse_dirt") : B.mix("andesite*4,cobblestone*2,tuff*2,stone").at(r.seed, x, y, z) : k < .3 ? B.s("coarse_dirt") : nat);
        if (half) w.set(x, y + 1, z, stone ? B.mix("andesite_slab*3,cobblestone_slab*2").at(r.seed, x, y, z) : B.s("cobblestone_slab"));
        else if (k > .97 - (wild ? .25 : .06) * FCConfig.GREEN.get() && d > 1.7) {
            if (stone) w.set(x, y, z, "coarse_dirt"); // la hierba no aguanta sobre la grava
            w.set(x, y + 1, z, k > .985 ? "tall_grass[half=lower]" : "short_grass");
        }
        if (!half && k > .985 && d > 1.7) w.set(x, y + 2, z, "tall_grass[half=upper]");
    }

    /** Pavimento de la explanada: paso central hasta la puerta, cuadrícula y grietas con hierba. */
    static void plaza(W w, Rail r, int x, int y, int z, double wear, double fine) {
        int f = r.h.f(x, z), q = Math.abs(r.h.q(x, z));
        boolean path = q <= 6, edge = q == 7 || q == Terminal.RIGHT - 3 || f == -Terminal.FORE, grid = Math.floorMod(q, 5) == 2 || Math.floorMod(f, 5) == 0;
        if (wear > .64 && !path && fine < .7 || wear > .72 && fine < .4) { w.set(x, y, z, fine < .3 ? "moss_block" : "grass_block"); if (fine > .2) w.set(x, y + 1, z, fine > .45 ? "short_grass" : "moss_carpet"); return; }
        w.set(x, y, z, edge ? B.s("stone_bricks") : path ? B.mix("smooth_stone*8,andesite,stone").at(r.seed, x, y, z) : grid ? B.s("polished_andesite") : B.mix("stone_bricks,andesite*3,stone*2,cobblestone").at(r.seed, x, y, z));
    }

    /** Marquesina, rótulo, bancos, jardineras y farolas delante de la puerta. */
    private static void forecourt(W w, Rail r) {
        Terminal h = r.h;
        int g = r.level;
        BlockState steel = B.s("create:industrial_iron_block"), post = B.s("create:metal_girder|polished_andesite"), glass = B.s("create:framed_glass|glass");
        for (int f = -6; f <= 0; f++) for (int q = -8; q <= 8; q++) {
            int x = h.x(f, q), z = h.z(f, q);
            if (!w.in(x, z)) continue;
            boolean rim = f == -6 || Math.abs(q) == 8, beam = q % 4 == 0;
            if (Rand.at(r.seed ^ 0x71, f, q) > .12 || rim || beam) w.set(x, g + 6, z, rim || beam ? steel : glass);
            if (f == -5 && (Math.abs(q) == 7 || Math.abs(q) == 3)) { w.set(x, g + 1, z, "polished_andesite"); for (int y = g + 2; y < g + 6; y++) w.set(x, y, z, post); }
            if (f == -3 && q % 4 == 2) w.set(x, g + 5, z, "createdeco:yellow_iron_lamp[facing=down,lit=" + (Rand.at(r.seed ^ 0x72, f, q) < .5) + "]|lantern[hanging=true]");
        }
        for (int s = -1; s <= 1; s += 2) {
            for (int f = -12; f <= -4; f += 8) lamp(w, h.x(f, 11 * s), g, h.z(f, 11 * s), Rand.at(r.seed ^ 0x73, f, s) < .45);
            for (int k = 0; k < 2; k++) { // bancos de espaldas a la jardinera
                Direction to = k == 0 ? r.out().getOpposite() : r.out();
                int f = k == 0 ? -10 : -6;
                for (int q = 13; q <= 17; q++) seat(w, h.x(f, q * s), g + 1, h.z(f, q * s), to, q == 15 || Rand.at(r.seed ^ 0x74, f, q * s) < .15);
            }
            for (int f = -9; f <= -7; f++) for (int q = 13; q <= 17; q++) {
                int x = h.x(f, q * s), z = h.z(f, q * s);
                boolean in = f == -8 && q > 13 && q < 17;
                w.set(x, g + 1, z, in ? "dirt" : "stone_bricks");
                if (in) w.set(x, g + 2, z, q == 15 ? "azalea" : Rand.at(r.seed ^ 0x75, x, z) < .5 ? "fern" : "dead_bush");
            }
        }
        // el nombre, sobre el panel de la fachada
        int x = h.x(0, 0), z = h.z(0, 0);
        if (!w.in(x, z)) return;
        String n = r.city.name.toUpperCase(java.util.Locale.ROOT);
        float k = (float) Math.min(9, 21 / (n.length() * .15));
        CompoundTag t = new CompoundTag(), m = new CompoundTag();
        t.putString("id", "minecraft:text_display");
        t.putString("text", "{\"text\":\"" + n.replace("\\", "").replace("\"", "") + "\",\"color\":\"#e8e2cf\"}");
        t.putString("billboard", "fixed");
        t.putString("alignment", "center");
        t.putInt("background", 0);
        t.putInt("line_width", 1000);
        t.putFloat("view_range", 2);
        m.put("scale", floats(k, k, 1)); m.put("translation", floats(0, 0, 0)); m.put("left_rotation", floats(0, 0, 0, 1)); m.put("right_rotation", floats(0, 0, 0, 1));
        t.put("transformation", m);
        t.put("Rotation", floats((float) Math.toDegrees(Math.atan2(h.dx(), -h.dz())), 0));
        w.entity(x + .5 + h.dx() * .45, g + 11.5 - k * .125, z + .5 + h.dz() * .45, t);
    }

    private static ListTag floats(float... v) { ListTag l = new ListTag(); for (float f : v) l.add(net.minecraft.nbt.FloatTag.valueOf(f)); return l; }

    private static void lamp(W w, int x, int g, int z, boolean lit) {
        if (!w.in(x, z)) return;
        w.set(x, g + 1, z, "polished_andesite");
        for (int y = 2; y <= 5; y++) w.set(x, g + y, z, "create:metal_girder|andesite_wall");
        w.set(x, g + 6, z, "create:industrial_iron_block");
        w.set(x, g + 7, z, "createdeco:yellow_iron_lamp[facing=up,lit=" + lit + "]|lantern");
    }

    private static void seat(W w, int x, int y, int z, Direction to, boolean gap) {
        if (!gap && w.in(x, z)) w.set(x, y, z, B.f("another_furniture:spruce_bench|spruce_stairs", to));
    }

    /** Viaducto de hierro con pilas de ladrillo. t = suelo natural. */
    static void trestle(W w, Rail r, int x, int y, int z, boolean half, int aux, int f, int t) {
        double d = (aux & 255) / 10.0, k = Rand.at(r.seed ^ 0x63, x, z);
        boolean edge = d > 2.4, pier = Math.floorMod(f, 14) < 2;
        if (d > 3) return;
        for (int q = y + 1; q < y + 8; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
        w.set(x, y, z, edge ? B.s("create:industrial_iron_block") : k < .12 ? B.s("cobbled_deepslate") : B.s("spruce_planks"));
        if (half && !edge) w.set(x, y + 1, z, "spruce_slab");
        if (edge) { w.set(x, y - 1, z, "create:industrial_iron_block"); if (k > .08) w.set(x, y + 1, z, "createdeco:industrial_iron_bars|iron_bars"); }
        if (pier) for (int q = y - 1; q > t - 2; q--) w.set(x, q, z, B.mix("bricks*5,granite,stone_bricks*2,mossy_stone_bricks").at(r.seed, x, q, z));
        else if (d < .8 && Math.floorMod(f, 14) % 4 == 0) w.set(x, y - 1, z, "create:metal_girder|iron_bars");
    }

    static void run(W w, Rail r) {
        Terminal h = r.h;
        Direction out = r.out();
        String track = "create:track[shape=" + (h.dx() != 0 ? "xo" : "zo") + "]|rail";
        for (int[] s : r.straight) for (int f = Math.max(s[0], Terminal.DEPTH); f <= s[1]; f++) {
            int x = h.x(f, s[2]), z = h.z(f, s[2]);
            if (w.in(x, z) && !gone(r, f)) w.set(x, s[3], z, B.s(track));
        }
        // las curvas guardan sus datos en los dos extremos
        Map<BlockPos, ListTag> ends = new HashMap<>();
        for (BezierConnection b : r.curves) {
            BlockPos p = b.bePositions.getFirst(), q = b.bePositions.getSecond();
            if (h.f(q.getX(), q.getZ()) > r.good()) continue; // tramo perdido
            if (w.in(p.getX(), p.getZ())) ends.computeIfAbsent(p, k -> new ListTag()).add(b.write(p));
            if (w.in(q.getX(), q.getZ())) ends.computeIfAbsent(q, k -> new ListTag()).add(b.secondary().write(q));
        }
        ends.forEach((p, l) -> {
            CompoundTag t = new CompoundTag();
            t.putString("id", "create:track");
            t.put("Connections", l);
            w.set(p.getX(), p.getY(), p.getZ(), B.set(B.s(track), "turn", "true"), t);
        });
        forecourt(w, r);
        trains(w, r, out);
        crossings(w, r);
        if (r.whole < r.cells || !Rail.LIVE) wreck(w, r, out);
        for (Dead d : dead(r)) TrainGen.train(w, d.parts, h.dx() != 0, h.x(d.f, d.q), d.y, h.z(d.f, d.q), h.dx() + h.dz(), d.seed, 1.1, "metro", false, d.off);
    }

    /** Pasado el tramo bueno faltan vías: primero alguna y al final casi todas. Los 3 primeros bloques nunca están, para cortar la red. */
    private static boolean gone(Rail r, int f) {
        int o = f - r.good();
        return o > 0 && (o < 4 || Noise.n2(r.seed ^ 0x64, f / 6.0, 1) < .25 + o * .006 || Rand.at(r.seed ^ 0x65, f, 0) < .1);
    }

    /** Uno en marcha en la vía principal y restos en otras dos. */
    private static void trains(W w, Rail r, Direction out) {
        Terminal h = r.h;
        Rand q = new Rand(r.seed ^ 0x7E1);
        boolean ax = h.dx() != 0;
        int dir = h.dx() + h.dz(), skip = q.i(3);
        for (int k = 0, n = 0; k < 4; k++) {
            boolean main = Terminal.BAYS[k] == Terminal.MAIN;
            Rand own = q.fork(k + 1);
            if (!main && n++ == skip) continue;
            int f = Depot.STOP + 1 + (main ? 0 : own.i(0, 4));
            TrainGen.train(w, main ? r.train() : Models.train(own, own.i(24, 36), false), ax, h.x(f, Terminal.BAYS[k]), r.level + 1, h.z(f, Terminal.BAYS[k]), dir, Rand.hash(r.seed, k, 9), main ? 0 : 1, "metro");
        }
    }

    /** Señales en los pasos a nivel. */
    private static void crossings(W w, Rail r) {
        // la calzada ya la dibuja bed(); aquí van los postes, a los lados de la vía y antes de la calzada, sin pisarla
        for (int f = Terminal.START; f < Terminal.START + r.cells * Terminal.CELL; f++) {
            double[] p = r.at(f);
            int x = (int) Math.round(p[0]), z = (int) Math.round(p[2]);
            if (!r.crossed(f) || r.crossed(f - 1)) continue;
            for (int s = -1; s <= 1; s += 2) {
                int e = Road.HW + 1, a = x - 4 * s * r.h.dz() - e * r.h.dx(), b = z + 4 * s * r.h.dx() - e * r.h.dz(), y = (int) p[1];
                if (!w.in(a, b)) continue;
                w.set(a, y - 1, b, "stone_bricks");
                for (int q = 0; q < 4; q++) w.set(a, y + q, b, q == 3 ? B.s("redstone_lamp") : q % 2 == 0 ? B.s("red_concrete") : B.s("white_concrete"));
            }
        }
    }

    /** Tren abandonado en la vía principal: primer bogie en f, sobre la vía q a la altura y. off = lo que se salieron los últimos vagones. */
    record Dead(int f, int q, int y, List<Models.Part> parts, int off, long seed) {}

    /**
     * Trenes parados en la línea, también sobre los viaductos: en tramos rectos y llanos, a partir del segundo, así que la playa de
     * vías y la parada del tren que funciona quedan libres. Tampoco en pasos a nivel ni en el último tramo, donde se une la red de
     * otro mod. Al menos uno por línea si cabe. La vía sigue entera debajo.
     */
    static List<Dead> dead(Rail r) {
        List<Dead> o = new ArrayList<>();
        if (!FCConfig.TRAINS.get() || !com.fallencities.Struct.LOST_TRAIN.on()) return o;
        int[] path = r.h.path();
        Dead spare = null;
        for (int i = 1; i < r.whole - 1; i++) {
            int n = i;
            while (n < r.whole - 1 && n - i < 4 && path[n] == path[n + 1] && r.y[n] == r.y[n + 1]) n++;
            if (n == i) continue;
            Rand own = new Rand(Rand.hash(r.seed ^ 0x7E3, i, 1));
            boolean want = own.chance(.6);
            int lo = Terminal.START + i * Terminal.CELL + 4, hi = Terminal.START + n * Terminal.CELL - 4;
            for (int f = lo; f <= hi; f++) if (r.crossed(f)) { if (f - lo > hi - f) hi = f - Road.HW - 5; else lo = f + Road.HW + 5; } // el lado más largo del paso a nivel
            List<Models.Part> l = Models.train(own, Math.min(hi - lo, own.i(30, 100)), false);
            if (!l.isEmpty()) {
                int f = lo + 3 + own.i(0, Math.max(0, hi - lo - 6 - Models.length(l)));
                Dead d = new Dead(f, path[i], r.y[i], l, own.chance(.35) ? own.pick(-1, 1) : 0, own.next());
                if (want) o.add(d); else if (spare == null) spare = d;
            }
            i = n - 1; // el siguiente empieza donde acaba este
        }
        if (o.isEmpty() && spare != null) o.add(spare);
        return o;
    }

    /** Lo que toca en este chunk de un tren abandonado en plena vía ajena. No toca la vía ni nada de lo que haya. */
    public static void stranded(net.minecraft.server.level.ServerLevel l, net.minecraft.world.level.chunk.LevelChunk ch, List<Models.Part> parts, boolean alongX, int x, int y, int z, long seed) { TrainGen.train(new W(l, ch), parts, alongX, x, y, z, 1, seed, 1.1, "metro", true, 0); }

    /** Un convoy que se quedó en el campo, donde empieza a faltar la vía. */
    private static void wreck(W w, Rail r, Direction out) {
        if (r.cells <= r.whole + 1 || r.y[r.whole] != r.y[r.whole + 1] || r.h.path()[r.whole] != r.h.path()[r.whole + 1]) return;
        int f = r.good() + 6, q = r.h.path()[r.whole];
        Rand own = new Rand(r.seed ^ 0x7E2);
        TrainGen.train(w, Models.train(own, 24, false), r.h.dx() != 0, r.h.x(f, q), r.y[r.whole], r.h.z(f, q), r.h.dx() + r.h.dz(), r.seed ^ 5, 1.6, "metro");
    }

    private RailGen() {}
}
