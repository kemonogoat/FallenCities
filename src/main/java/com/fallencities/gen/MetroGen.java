package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.Arch;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.plan.Metro;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Metro: dos vías de Create, estaciones con andenes y escaleras a la calle. La primera estación de cada línea conserva
 * un tren entero que {@link com.fallencities.Trains} pone en marcha; los demás convoyes son restos.
 */
public final class MetroGen {
    /** Desde el centro de la estación hasta el punto donde para la cabeza del tren. */
    public static final int STOP = -14;
    /** Largo de vagón y separación entre comienzos. */
    static final int CAR = 10, PITCH = 11;
    private static final String BRICK = "stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks,deepslate_bricks*2";
    private static final String[] COLORS = {"red", "blue", "green", "orange", "purple", "cyan"};

    private final W w;
    private final Metro m;
    private final Direction du, dv;
    private final String line;
    private final long seed;

    private MetroGen(W w, Metro m) {
        this.w = w; this.m = m; seed = m.seed;
        du = m.alongX ? Direction.EAST : Direction.SOUTH; dv = m.alongX ? Direction.SOUTH : Direction.EAST;
        line = COLORS[(int) Math.floorMod(seed, COLORS.length)];
    }

    static void run(W w, Metro m) {
        int a = m.alongX ? w.z0 : w.x0, b = m.alongX ? w.x0 : w.z0;
        if (a > m.line + 14 || a + 15 < m.line - 14 || b > m.u1 + 16 || b + 15 < m.u0 - 16) return;
        MetroGen g = new MetroGen(w, m);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int u = m.alongX ? x : z, o = (m.alongX ? z : x) - m.line;
            if (Math.abs(o) > 14 || u < m.u0 || u > m.u1) continue;
            Metro.Station s = m.at(u);
            if (s != null) g.station(u, o, s); else if (Math.abs(o) <= 7) g.tunnel(u, o);
        }
        for (Metro.Station s : m.stations) { g.stairs(s, 1); g.stairs(s, -1); g.train(s); g.signs(s); }
    }

    private int x(int u, int o) { return m.alongX ? u : m.line + o; }

    private int z(int u, int o) { return m.alongX ? m.line + o : u; }

    private void set(int u, int o, int y, BlockState s) { w.set(x(u, o), y, z(u, o), s); }

    private void set(int u, int o, int y, String s) { w.set(x(u, o), y, z(u, o), B.s(s)); }

    private void set(int u, int o, int y, BlockState s, CompoundTag t) { w.set(x(u, o), y, z(u, o), s, t); }

    private BlockState mix(String k, int u, int o, int y) { return B.mix(k).at(seed, u, y, o); }

    private Direction side(int s) { return s > 0 ? dv : dv.getOpposite(); }

    private void rail(int u, int o) {
        int a = Math.abs(o), y = m.y;
        if (a != 3) return;
        boolean ok = m.intact(u);
        // el tramo del tren queda cortado del resto: Create recorre toda la vía unida, y así solo mira esos chunks (Trains.rails)
        if (!ok && (u >= m.first() - 2 && u <= m.last() + 2 || Noise.n2(seed ^ o, u / 7.0, 2) > .7 || Rand.at(seed ^ 3, u, o) < .06)) { if (Rand.at(seed ^ 4, u, o) < .4) set(u, o, y, "gravel"); return; }
        set(u, o, y, B.s("create:track[shape=" + (m.alongX ? "xo" : "zo") + "]|rail"));
    }

    private void tunnel(int u, int o) {
        int a = Math.abs(o), y = m.y;
        boolean rib = Math.floorMod(u, 10) == 0, end = u < m.u0 + 2 || u > m.u1 - 2, ok = m.intact(u);
        double n = Noise.n2(seed ^ 0x11, u / 9.0, o / 6.0), k = Rand.at(seed ^ 0x12, u, o);
        if (a == 7 || end) { for (int q = y - 1; q <= y + 7; q++) set(u, o, q, rib && a == 7 ? B.s("polished_deepslate") : mix(BRICK, u, o, q)); return; }
        set(u, o, y - 1, mix("gravel*4,andesite*2,cobblestone", u, o, y - 1).is(net.minecraft.world.level.block.Blocks.GRAVEL) ? B.s("tuff") : mix("andesite*2,cobblestone,stone", u, o, y - 1));
        set(u, o, y - 2, "stone");
        for (int q = y; q <= y + 6; q++) set(u, o, q, B.AIR);
        set(u, o, y + 7, rib ? B.s("polished_deepslate") : mix(BRICK, u, o, y + 7));
        if (a == 6) { set(u, o, y, "stone_brick_slab"); if (rib) set(u, o, y + 6, "polished_deepslate"); }
        rail(u, o);
        if (a == 6 && Math.floorMod(u, 20) == 5) set(u, o, y + 4, ok && k < .7 ? "createdeco:yellow_iron_lamp[facing=down,lit=true]|lantern[hanging=true]" : "cobweb");
        if (!ok) {
            if (n > .8) { int h = (int) ((n - .78) * 26); for (int q = 0; q < Math.min(6, h); q++) if (a != 3 || q > 0) set(u, o, y + q, k < .4 ? "gravel" : k < .7 ? "cobblestone" : "cobbled_deepslate"); }
            else if (k > .985) SewerGen.barrel(w, x(u, o), y + (a == 3 ? 1 : a == 6 ? 1 : 0), z(u, o), "metro", seed);
            else if (a == 0 && k < .02 && Rand.at(seed ^ 6, u, o) < FCConfig.SPAWNERS.get()) set(u, o, y, B.s("spawner"), Mobs.spawner(Mobs.Kind.SEWER, new Rand(Rand.hash(seed, u, o))));
            else if (k > .95) set(u, o, y + 6, "cobweb");
        }
    }

    private void station(int u, int o, Metro.Station s) {
        int a = Math.abs(o), y = m.y, r = u - s.u();
        boolean cap = Math.abs(r) == Metro.HALF, works = s.works();
        double k = Rand.at(seed ^ 0x21, u, o), n = Noise.n2(seed ^ 0x22, u / 6.0, o / 6.0);
        if (a >= 13 || cap && a >= 7) {
            if (a == 14) return;
            for (int q = y - 1; q <= y + 9; q++) set(u, o, q, a == 13 && q == y + 6 ? B.s(line + "_concrete") : a == 13 && q > y + 2 && q < y + 9 ? mix("white_concrete*5,smooth_quartz*3,calcite,light_gray_concrete", u, o, q) : mix(BRICK, u, o, q));
            return;
        }
        set(u, o, y - 2, "stone");
        set(u, o, y - 1, mix("andesite*3,tuff*2,cobblestone", u, o, y - 1));
        for (int q = y; q <= y + 8; q++) set(u, o, q, B.AIR);
        set(u, o, y + 9, a % 4 == 0 || Math.floorMod(r, 6) == 0 ? B.s("polished_deepslate") : mix("smooth_stone*4,andesite,stone", u, o, y + 9));
        rail(u, o);
        if (a == 0 && Math.floorMod(r, 7) == 0) for (int q = y; q <= y + 8; q++) set(u, o, q, q == y + 4 ? line + "_concrete" : "polished_andesite");
        if (a >= 6) {
            for (int q = y; q <= y + 1; q++) set(u, o, q, "stone_bricks");
            set(u, o, y + 2, a == 6 ? B.s("yellow_concrete") : (u + o & 1) == 0 ? mix("polished_diorite*4,diorite", u, o, 2) : mix("polished_andesite*4,andesite", u, o, 2));
            boolean stair = a == 7 || a == 8;
            if (a == 9 && Math.floorMod(r, 7) == 0) for (int q = y + 3; q <= y + 8; q++) set(u, o, q, q == y + 5 ? line + "_concrete" : "polished_andesite");
            else if (a == 12 && Math.floorMod(r, 7) == 3) set(u, o, y + 3, B.f("another_furniture:spruce_bench|spruce_stairs", side(-o)));
            else if (a == 12 && Math.floorMod(r, 14) == 6) { set(u, o, y + 3, line + "_concrete"); set(u, o, y + 4, k < .5 ? "redstone_lamp" : "glass"); set(u, o, y + 5, line + "_concrete"); }
            else if (a >= 10 && k < .03) SewerGen.barrel(w, x(u, o), y + 3, z(u, o), "metro", seed);
            else if (!stair && !works && k > .994 && Rand.at(seed ^ 7, u, o) < FCConfig.SPAWNERS.get()) set(u, o, y + 3, B.s("spawner"), Mobs.spawner(Rand.at(seed ^ 8, u, o) < .4 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS, new Rand(Rand.hash(seed, u, o))));
            else if (!stair && !works && n > .85) set(u, o, y + 3, k < .5 ? "cobblestone_slab" : "gravel");
            else if (!stair && k > .97) set(u, o, y + 3, k > .985 ? "moss_carpet" : "brown_mushroom");
        }
        if (works && a == 3 && Math.floorMod(r, 8) == 4 && k < .8) set(u, o, y + 8, "createdeco:yellow_iron_lamp[facing=down,lit=true]|lantern[hanging=true]");
        if (a == 10 && Math.floorMod(r, 7) == 3) set(u, o, y + 8, k < (works ? .85 : .3) ? "createdeco:yellow_iron_lamp[facing=down,lit=true]|lantern[hanging=true]" : "redstone_lamp");
        if (a == 4 && !works && k < .08) set(u, o, y + 8, "cobweb");
        // refugio de supervivientes en la que funciona
        if (works && o >= 10 && Math.abs(r) <= 4) {
            if (o == 11 && r == 0) set(u, o, y + 3, "campfire[lit=true]");
            else if (o == 12 && (r == -3 || r == 1)) set(u, o, y + 3, B.set(B.f("red_bed", du), "part", "foot"));
            else if (o == 12 && (r == -2 || r == 2)) set(u, o, y + 3, B.set(B.f("red_bed", du), "part", "head"));
            else if (o == 10 && r == 4) SewerGen.barrel(w, x(u, o), y + 3, z(u, o), "camp", seed);
            else if (o == 10 && r == -4) SewerGen.barrel(w, x(u, o), y + 3, z(u, o), "medicine", seed);
        }
    }

    /** Escalera del andén a la acera. s = lado y sentido. */
    private void stairs(Metro.Station st, int s) {
        int y = m.y + 2, from = st.u() - s * 17, len = 0;
        while (len < 44 && y + 1 + len <= m.city.axisY(m.alongX, m.line, from + s * len) + 1) len++;
        if (len >= 44) return;
        Direction f = s > 0 ? du : du.getOpposite();
        for (int k = 0; k < len + 1; k++) {
            int u = from + s * k, h = y + 1 + k, g = m.city.axisY(m.alongX, m.line, u) + 1, roof = m.y + 9;
            for (int a = 6; a <= 9; a++) {
                int o = a * s;
                boolean wall = a == 6 || a == 9;
                if (k == len) { if (!wall) for (int q = g + 1; q < g + 5; q++) set(u, o, q, B.AIR); continue; }
                if (wall) {
                    if (h + 3 >= roof) for (int q = Math.max(roof - 1, h - 1); q <= Math.min(g - 1, h + 5); q++) set(u, o, q, mix(BRICK, u, o, q));
                    if (h + 4 > g && a == 6) { set(u, o, g, "smooth_stone"); set(u, o, g + 1, "polished_deepslate_wall"); }
                    continue;
                }
                set(u, o, h - 1, k == 0 ? B.s("polished_andesite") : mix(BRICK, u, o, h - 1));
                if (k > 1) set(u, o, h - 2, "stone_bricks");
                set(u, o, h, B.f("stone_brick_stairs", f));
                for (int q = h + 1; q <= h + 4; q++) set(u, o, q, B.AIR);
                if (h + 5 < g) { if (h + 5 >= roof) set(u, o, h + 5, mix(BRICK, u, o, h + 5)); if (a == 7 && k % 9 == 4 && h + 5 >= roof) set(u, o, h + 4, "lantern[hanging=true]"); }
                else for (int q = h + 5; q <= g + 3; q++) set(u, o, q, B.AIR);
            }
        }
        // cierre trasero de la boca y cartel
        for (int k = 0; k < len; k++) {
            int u = from + s * k, h = y + 1 + k, g = m.city.axisY(m.alongX, m.line, u) + 1;
            if (h + 5 < g) continue;
            for (int a = 7; a <= 8; a++) if (k > 0) { int b = u - s; set(b, a * s, g, "smooth_stone"); set(b, a * s, g + 1, "polished_deepslate_wall"); }
            for (int q = g; q <= g + 4; q++) set(u - s, 6 * s, q, q == g + 4 ? line + "_concrete" : "polished_deepslate_wall");
            BlockState sg = B.f("dark_oak_wall_sign", f.getOpposite());
            set(u - s - s, 6 * s, g + 4, sg, Arch.signTag("white", true, "METRO", st.name(), "", st.works() ? "Linea abierta" : "Cerrada"));
            break;
        }
    }

    private void signs(Metro.Station s) {
        for (int sd = -1; sd <= 1; sd += 2) for (int r = -14; r <= 14; r += 7)
            set(s.u() + r, 12 * sd, m.y + 6, B.f("dark_oak_wall_sign", side(-sd)), Arch.signTag("white", true, "", s.name(), "", r == 0 && s.works() ? "Tren en servicio" : ""));
        // bloque de estación de Create, junto a la cabeza del tren
        int u = s.u() + STOP;
        if (!m.intact(u)) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "create:track_station");
        t.putUUID("Id", new java.util.UUID(Rand.hash(seed, s.u(), 1), Rand.hash(seed, s.u(), 2)));
        BlockPos at = new BlockPos(x(u, 7), m.y + 3, z(u, 7)), tr = new BlockPos(x(u, 3), m.y, z(u, 3)).subtract(at);
        t.put("TargetTrack", new IntArrayTag(new int[]{tr.getX(), tr.getY(), tr.getZ()}));
        t.putBoolean("TargetDirection", true);
        t.putBoolean("Ortho", false);
        set(u, 7, m.y + 3, B.s("create:track_station|polished_andesite"), t);
    }

    /* ---------- trenes ---------- */

    private void train(Metro.Station s) {
        int head = s.u() + STOP;
        if (s.works()) {
            for (int c = 0; c < 2; c++) {
                int u0 = head + c * PITCH;
                car(u0, 3, 1, true, c == 0, c == 1);
                // pegamento: une todo el vagón y nada más
                CompoundTag g = new CompoundTag();
                g.putString("id", "create:super_glue");
                double ax = Math.min(x(u0, 1), x(u0 + CAR - 1, 5)), az = Math.min(z(u0, 1), z(u0 + CAR - 1, 5));
                g.put("From", vec(0, 0, 0));
                g.put("To", vec(m.alongX ? CAR : 5, 6, m.alongX ? 5 : CAR));
                w.entity(ax, m.y + 1, az, g);
            }
        } else {
            Rand r = new Rand(Rand.hash(seed, s.u(), 77));
            int cars = r.i(1, 3), side = m.intact(s.u()) ? -1 : r.pick(-1, 1); // nunca en la vía del tren que funciona
            for (int c = 0; c < cars; c++) car(head + c * PITCH, 3 * side, side, false, c == 0, false);
        }
    }

    private static ListTag vec(double x, double y, double z) { ListTag l = new ListTag(); l.add(DoubleTag.valueOf(x)); l.add(DoubleTag.valueOf(y)); l.add(DoubleTag.valueOf(z)); return l; }

    /** Vagón de 10x5. door = lado del andén (+1/-1). */
    private void car(int u0, int c, int door, boolean whole, boolean front, boolean back) {
        int y = m.y;
        String axis = m.alongX ? "x" : "z";
        for (int k = 0; k < CAR; k++) for (int q = -2; q <= 2; q++) {
            int u = u0 + k, o = c + q, a = Math.abs(q);
            if (!whole && Rand.at(seed ^ 0x55, u, o) < .1) continue;
            boolean end = k == 0 || k == CAR - 1;
            set(u, o, y + 2, a == 2 ? "create:railway_casing|polished_deepslate" : "create:andesite_casing|polished_andesite");
            boolean open = q == 2 * door && (k == 4 || k == 5), pass = q == 0 && end;
            for (int h = 3; h <= 5; h++) {
                BlockState s = B.AIR;
                if (a == 2 || end) {
                    if (open && h < 5) s = B.AIR;
                    else if (h == 4 && !(a == 2 && end)) s = whole || Rand.at(seed ^ h, u, o) < .5 ? B.s("create:framed_glass|glass") : B.AIR;
                    else s = B.s(h == 5 || a == 2 && end ? "light_gray_concrete" : line + "_concrete");
                }
                if (pass && !(k == 0 && front) && !(k == CAR - 1 && back)) s = h < 5 ? B.AIR : B.s("light_gray_concrete");
                if (!whole && Rand.at(seed ^ h * 31L, u, o) < .12) s = B.AIR;
                set(u, o, y + h, s);
            }
            if (whole || Rand.at(seed ^ 0x91, u, o) > .15) set(u, o, y + 6, "smooth_stone_slab");
            if (!end && a == 1 && !(q == door && (k == 4 || k == 5)) && k % 2 == 1) set(u, o, y + 3, "create:" + line + "_seat|" + line + "_carpet");
            if (!whole && a == 1 && !end && Rand.at(seed ^ 0x61, u, o) < .12) SewerGen.barrel(w, x(u, o), y + 3, z(u, o), "metro", seed);
        }
        for (int k = 1; k < CAR; k += 7) set(u0 + k, c, y + 1, "create:small_bogey[axis=" + axis + "]|polished_deepslate");
        if (whole) {
            if (front) set(u0 + 1, c, y + 3, B.f("create:controls|lever", du));
            if (back) set(u0 + CAR - 2, c, y + 3, B.f("create:controls|lever", du.getOpposite()));
        } else if (Rand.at(seed, u0, c) < .6 * FCConfig.SPAWNERS.get()) set(u0 + 4, c, y + 3, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(seed, u0, c))));
    }
}
