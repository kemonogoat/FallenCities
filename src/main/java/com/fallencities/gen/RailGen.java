package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Depot;
import com.fallencities.plan.Cols;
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

/** Vía de superficie: balasto, viaductos, túneles, vías y trenes de la estación de {@link Rail}. */
public final class RailGen {
    /** Balasto de una columna de la plataforma. d = distancia al eje, en décimas. y = bloque de suelo; half = medio bloque más. */
    static void bed(W w, Rail r, int x, int y, int z, boolean half, int aux, int f, BlockState nat) {
        double d = (aux & 255) / 10.0, k = Rand.at(r.seed ^ 0x61, x, z), n = Noise.fbm(r.seed ^ 0x62, x * .09, z * .09);
        if ((aux & 256) != 0) { w.set(x, y, z, B.mix(CityGen.ASPHALT[1]).at(r.seed, x, y, z)); return; } // paso a nivel
        boolean stone = d < 2.3 || d < 3 && k < .3;
        w.set(x, y, z, stone ? B.mix("andesite*4,cobblestone*2,tuff*2,stone").at(r.seed, x, y, z) : k < .3 ? B.s("coarse_dirt") : nat);
        if (half) w.set(x, y + 1, z, stone ? B.mix("andesite_slab*3,cobblestone_slab*2").at(r.seed, x, y, z) : B.s("cobblestone_slab"));
        else if (k > .97 - .06 * FCConfig.GREEN.get() && d > 1.7) {
            if (stone) w.set(x, y, z, "coarse_dirt"); // la hierba no aguanta sobre la grava
            w.set(x, y + 1, z, k > .985 && d > 2.6 ? "tall_grass[half=lower]" : "short_grass");
        }
        if (!half && k > .985 && d > 2.6) w.set(x, y + 2, z, "tall_grass[half=upper]");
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
        boolean edge = d > 2.5, pier = Math.floorMod(f, 14) < 2;
        if (d > 3) return;
        for (int q = y + 1; q < y + 8; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
        w.set(x, y, z, edge ? B.s("create:industrial_iron_block") : k < .12 ? B.s("cobbled_deepslate") : B.s("spruce_planks"));
        if (half && !edge) w.set(x, y + 1, z, "spruce_slab");
        if (edge) { w.set(x, y - 1, z, "create:industrial_iron_block"); if (k > .08) w.set(x, y + 1, z, "createdeco:industrial_iron_bars|iron_bars"); }
        if (pier) for (int q = y - 1; q > t - 2; q--) w.set(x, q, z, B.mix("bricks*5,granite,stone_bricks*2,mossy_stone_bricks").at(r.seed, x, q, z));
        else if (d < .8 && Math.floorMod(f, 14) % 4 == 0) w.set(x, y - 1, z, "create:metal_girder|iron_bars");
    }

    /** Túnel: caja de piedra con el hueco del tren. y = balasto; t = suelo natural. */
    static void tunnel(W w, Rail r, int x, int y, int z, boolean half, int aux, int f, int t) {
        double d = (aux & 255) / 10.0, k = Rand.at(r.seed ^ 0x67, x, z);
        boolean wall = d > Rail.HW;
        int roof = y + 7;
        if (t <= roof) w.set(x, roof + 1, z, "dirt"); // donde el monte no llega, tierra sobre la bóveda
        for (int q = t + 1; q < y; q++) w.set(x, q, z, "stone");
        B.Mix lining = B.mix("stone_bricks*6,cracked_stone_bricks,mossy_stone_bricks,andesite*2,cobblestone");
        for (int q = wall ? y : roof; q <= roof; q++) w.set(x, q, z, lining.at(r.seed, x, q, z));
        if (wall) return;
        w.set(x, y - 1, z, "stone");
        w.set(x, y, z, B.mix("andesite*4,cobblestone*2,tuff*2,stone").at(r.seed, x, y, z));
        for (int q = y + 1; q < roof; q++) w.set(x, q, z, d > 2.8 && q == roof - 1 ? lining.at(r.seed, x, q, z) : B.AIR);
        if (half) w.set(x, y + 1, z, "cobblestone_slab");
        if (d < .8 && Math.floorMod(f, 16) == 0) w.set(x, roof - 1, z, k < .35 ? "lantern[hanging=true]" : "cobweb");
    }

    /** Donde la vía pasa muy por encima o por debajo de una carretera: la calzada se queda y aquí va el puente o el paso. */
    private static void separated(W w, Rail r, Cols c) {
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int k = c.i(x, z);
            if (c.kind[k] != Cols.ROAD && c.kind[k] != Cols.TUBE || !(c.ref[k] instanceof Road)) continue;
            int[] n = r.nearest(x, z);
            if (n == null || n[0] > Rail.HW * 10) continue;
            int y = n[1] - 1, road = Math.floorDiv(c.h2[k], 2), f = r.h.f(x, z);
            if (y - road > 4) { // puente sin pilas sobre la calzada
                double d = n[0] / 10.0;
                w.set(x, y, z, d > 2.5 ? "create:industrial_iron_block|stone_bricks" : "spruce_planks");
                for (int q = y + 1; q < y + 7; q++) w.set(x, q, z, B.AIR);
                if (d > 2.5) { w.set(x, y - 1, z, "create:industrial_iron_block|stone_bricks"); w.set(x, y + 1, z, "createdeco:industrial_iron_bars|iron_bars"); }
            } else if (road - y > 4) tunnel(w, r, x, y, z, false, n[0], f, road);
        }
    }

    static void run(W w, Rail r, Cols c) {
        separated(w, r, c); // antes que las vías
        Terminal h = r.h;
        Direction out = r.out();
        String track = "create:track[shape=" + (h.dx() != 0 ? "xo" : "zo") + "]|rail";
        for (int[] s : r.straight) for (int f = Math.max(s[0], Terminal.DEPTH); f <= s[1]; f++) {
            int x = h.x(f, s[2]), z = h.z(f, s[2]);
            if (w.in(x, z)) w.set(x, s[3], z, B.s(track));
        }
        for (int[] s : r.stubs) for (int f = s[0]; f <= s[1]; f++) {
            int x = h.x(f, s[2]), z = h.z(f, s[2]);
            if (!w.in(x, z)) continue;
            if (Rand.at(r.seed ^ 0x66, f, s[2]) > .06) w.set(x, s[3], z, B.s(track));
            if (f == s[0] || f == s[1]) for (int q = -1; q <= 1; q++) for (int y = 0; y < 2; y++) w.set(h.x(f, s[2] + q), s[3] + y, h.z(f, s[2] + q), y == 0 ? B.s("create:industrial_iron_block|stone_bricks") : B.s(q == 0 ? "red_concrete" : "white_concrete")); // topera
        }
        // las curvas guardan sus datos en los dos extremos
        Map<BlockPos, ListTag> ends = new HashMap<>();
        for (BezierConnection b : r.curves) {
            BlockPos p = b.bePositions.getFirst(), q = b.bePositions.getSecond();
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
        for (Dead d : dead(r)) TrainGen.train(w, d.parts, h.dx() != 0, h.x(d.f, d.q), d.y, h.z(d.f, d.q), h.dx() + h.dz(), d.seed, 1.1, "metro", false, d.off);
    }

    /** Uno en marcha en la vía principal, solo en una punta de la línea, y restos en otras dos. */
    private static void trains(W w, Rail r, Direction out) {
        Terminal h = r.h;
        Rand q = new Rand(r.seed ^ 0x7E1);
        boolean ax = h.dx() != 0;
        int dir = h.dx() + h.dz(), skip = q.i(3);
        for (int k = 0, n = 0; k < 4; k++) {
            boolean main = Terminal.BAYS[k] == Terminal.MAIN;
            Rand own = q.fork(k + 1);
            if (main ? !r.head() : n++ == skip) continue;
            int f = Depot.STOP + 1 + (main ? 0 : own.i(0, 4));
            TrainGen.train(w, main ? r.train() : Models.train(own, own.i(24, 36), false), ax, h.x(f, Terminal.BAYS[k]), r.level + 1, h.z(f, Terminal.BAYS[k]), dir, Rand.hash(r.seed, k, 9), main ? 0 : 1, "metro");
        }
    }

    /** Señales en los pasos a nivel. */
    private static void crossings(W w, Rail r) { for (var c : r.cross) { Road q = r.road(c); RailCross.signals(w, q, c, i -> c.height(i, q.h2[i]), r.seed); } }

    /** Tren abandonado en una vía muerta: primer bogie en f, sobre la vía q a la altura y. off = lo que se salieron los últimos vagones. */
    record Dead(int f, int q, int y, List<Models.Part> parts, int off, long seed) {}

    /** Trenes abandonados junto a la línea, uno por vía muerta. La línea, por donde circulan los que funcionan, queda libre. */
    static List<Dead> dead(Rail r) {
        List<Dead> o = new ArrayList<>();
        if (!FCConfig.TRAINS.get() || !com.fallencities.Struct.LOST_TRAIN.on()) return o;
        for (int[] s : r.stubs) {
            Rand own = new Rand(Rand.hash(r.seed ^ 0x7E3, s[0], 1));
            int room = s[1] - s[0] - 5;
            List<Models.Part> l = Models.train(own, room, false);
            if (!l.isEmpty()) o.add(new Dead(s[0] + 3 + own.i(0, Math.max(0, room - 1 - Models.length(l))), s[2], s[3], l, own.chance(.35) ? own.pick(-1, 1) : 0, own.next()));
        }
        return o;
    }

    private RailGen() {}
}
