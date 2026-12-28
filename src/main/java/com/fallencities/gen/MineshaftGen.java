package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.build.Theme;
import com.fallencities.plan.Mineshafts;
import com.fallencities.plan.Mineshafts.Box;
import com.fallencities.plan.Mineshafts.Entry;
import com.fallencities.plan.Mineshafts.Gallery;
import com.fallencities.plan.Mineshafts.Layout;
import com.fallencities.plan.Mineshafts.Mine;
import com.fallencities.plan.Mineshafts.Room;
import com.fallencities.plan.Mineshafts.Shaft;
import com.fallencities.plan.Mineshafts.Step;
import com.fallencities.plan.Mineshafts.Zone;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Dibuja la parte de una mina gigante ({@link Mineshafts}) que cae en el chunk. */
public final class MineshaftGen {
    public static final LongAdder NANOS = new LongAdder(), CHUNKS = new LongAdder();
    private static final byte AIR = 1, WATER = 2;

    private final W w;
    private final Mine m;
    private final Layout l;
    private final long s;
    private final String wood;
    /** Huecos de este chunk y de una fila alrededor, para saber qué toca pared. */
    private byte[] mask;
    private int y0, h;

    private MineshaftGen(W w, Mine m, Layout l) {
        this.w = w; this.m = m; this.l = l; s = m.seed;
        wood = m.theme == Theme.DRY ? "dark_oak" : m.theme == Theme.LUSH ? "oak" : "spruce";
    }

    static void run(W w, WorldPlan p) {
        for (Mine m : p.mineshafts.near(w.x0 + 8, w.z0 + 8, 12)) {
            Layout l = m.layout();
            if (l.x1 < w.x0 || l.x0 > w.x0 + 15 || l.z1 < w.z0 || l.z0 > w.z0 + 15) continue;
            long t = System.nanoTime();
            MineshaftGen g = new MineshaftGen(w, m, l);
            if (g.carve()) {
                g.shell();
                // ni manantiales, mazmorras ni geodas dentro de las galerías; las menas naturales siguen
                CityGen.SKIP.set(CityGen.SKIP.get() | BunkerGen.DEEP);
            }
            g.build();
            g.entrance(p);
            g.exit();
            MineTownGen.run(w, m, p.t.sea);
            NANOS.add(System.nanoTime() - t); CHUNKS.increment();
        }
    }

    /* ---------- excavar ---------- */

    private boolean near(Box b) { return b.touches(w.x0 - 1, w.z0 - 1, w.x0 + 16, w.z0 + 16); }

    private boolean carve() {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (Room o : l.rooms) if (near(wide(o))) { lo = Math.min(lo, o.y() - 3); hi = Math.max(hi, o.y() + o.height() + 6); }
        for (Gallery o : l.galleries) if (near(o.box())) { lo = Math.min(lo, o.y()); hi = Math.max(hi, o.y() + o.height() + 2); }
        for (Shaft o : l.shafts) if (near(o.box())) { lo = Math.min(lo, o.bottom()); hi = Math.max(hi, o.top() + 10); }
        for (Step o : l.cave) if (near(new Box(o.x() - 5, o.y(), o.z() - 5, o.x() + 5, o.y(), o.z() + 5))) { lo = Math.min(lo, o.y() - 1); hi = Math.max(hi, o.y() + 9); }
        boolean ramp = near(rampBox());
        if (ramp) { lo = Math.min(lo, m.deep); hi = Math.max(hi, m.g + 11); }
        if (lo > hi) return false;
        y0 = Math.max(w.min + 2, lo - 1);
        h = Math.min(w.max - 1, hi + 2) - y0;
        mask = new byte[18 * 18 * h];
        for (Gallery o : l.galleries) if (near(o.box())) box(o.box(), AIR);
        for (Shaft o : l.shafts) if (near(o.box())) box(o.box(), AIR);
        for (Room o : l.rooms) if (near(wide(o))) room(o);
        if (ramp) {
            for (int v = 0; v <= m.start(); v++) {
                int u = v < 6 ? 2 : 3, f = m.floor(v);
                box(flat(-u, v, u, v, f + 1, f + (v < 6 ? 5 : 6)), AIR);
            }
            // boca reventada; en llano se baja por una zanja limpia
            if (m.entry != Entry.LLANO) ball(m.wx(0, 0), m.g + 3, m.wz(0, 0), m.entry == Entry.CANTERA ? 3.6 : 5.6, m.g + 1);
        }
        for (Step o : l.cave) ball(o.x(), o.y() + 2, o.z(), 2.7, o.y() + 1);
        if (!l.cave.isEmpty()) { Step e = l.cave.get(l.cave.size() - 1); ball(e.x(), e.y() + 2, e.z(), 3.8, e.y() + 1); }
        boolean any = false;
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) for (int y = y0; y < y0 + h; y++) {
            byte k = at(x, y, z);
            if (k == 0 || w.get(x, y, z).is(Blocks.BEDROCK)) continue;
            w.set(x, y, z, k == WATER ? Blocks.WATER.defaultBlockState() : B.AIR);
            any = true;
        }
        return any;
    }

    private static Box wide(Room o) {
        Box b = o.box();
        return o.zone() == Zone.EXTRACT ? new Box(b.x0() - 5, b.y0(), b.z0() - 5, b.x1() + 5, b.y1() + 3, b.z1() + 5) : b;
    }

    private void room(Room o) {
        if (o.zone() == Zone.FLOODED) {
            box(new Box(o.x() - o.half(), o.y() - 1, o.z() - o.half(), o.x() + o.half(), o.y(), o.z() + o.half()), WATER);
            box(new Box(o.x() - o.half(), o.y() + 1, o.z() - o.half(), o.x() + o.half(), o.y() + o.height(), o.z() + o.half()), AIR);
            return;
        }
        box(o.box(), AIR);
        Rand r = new Rand(o.seed()).fork(2);
        if (o.zone() == Zone.EXTRACT) for (int k = 0; k < 14; k++) {
            // el frente de la veta, picado a trozos
            int a = r.i(-o.half(), o.half()), side = r.i(4), x = o.x() + (side == 0 ? a : side == 1 ? o.half() : side == 2 ? a : -o.half()), z = o.z() + (side == 0 ? -o.half() : side == 1 ? a : side == 2 ? o.half() : a);
            ball(x, o.y() + r.i(2, o.height() - 4), z, r.d(2.5, 4.8), o.y() + 1);
        } else if (o.zone() == Zone.COLLAPSE) {
            ball(o.x() + r.i(-4, 4), o.y() + o.height() - 2, o.z() + r.i(-4, 4), r.d(4, 5.5), o.y() + 1);
        }
    }

    private void box(Box b, byte k) {
        int ax = Math.max(b.x0(), w.x0 - 1), bx = Math.min(b.x1(), w.x0 + 16), az = Math.max(b.z0(), w.z0 - 1), bz = Math.min(b.z1(), w.z0 + 16);
        int ay = Math.max(b.y0(), y0), by = Math.min(b.y1(), y0 + h - 1);
        for (int y = ay; y <= by; y++) for (int z = az; z <= bz; z++) for (int x = ax; x <= bx; x++) mask[((y - y0) * 18 + z - w.z0 + 1) * 18 + x - w.x0 + 1] = k;
    }

    /** Hueco irregular, sin bajar de floor. */
    private void ball(int cx, int cy, int cz, double r, int floor) {
        int q = (int) Math.ceil(r * 1.3);
        if (cx + q < w.x0 - 1 || cx - q > w.x0 + 16 || cz + q < w.z0 - 1 || cz - q > w.z0 + 16) return;
        for (int y = Math.max(Math.max(floor, cy - q), y0); y <= Math.min(cy + q, y0 + h - 1); y++)
            for (int z = Math.max(cz - q, w.z0 - 1); z <= Math.min(cz + q, w.z0 + 16); z++) for (int x = Math.max(cx - q, w.x0 - 1); x <= Math.min(cx + q, w.x0 + 16); x++) {
                double d = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy) * 1.3 + (z - cz) * (z - cz));
                if (d < r * (.7 + .6 * Noise.n3(s ^ 0xBA11, x / 3.0, y / 3.0, z / 3.0))) mask[((y - y0) * 18 + z - w.z0 + 1) * 18 + x - w.x0 + 1] = AIR;
            }
    }

    private byte at(int x, int y, int z) {
        int i = x - w.x0 + 1, k = z - w.z0 + 1;
        if (mask == null || y < y0 || y >= y0 + h || i < 0 || i >= 18 || k < 0 || k >= 18) return 0;
        return mask[((y - y0) * 18 + k) * 18 + i];
    }

    /* ---------- paredes, suelo y menas ---------- */

    private void shell() {
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) for (int y = y0; y < y0 + h; y++) {
            if (at(x, y, z) != 0) continue;
            byte up = at(x, y + 1, z), side = (byte) Math.max(Math.max(at(x - 1, y, z), at(x + 1, y, z)), Math.max(at(x, y, z - 1), at(x, y, z + 1)));
            if (up == 0 && side == 0 && at(x, y - 1, z) == 0) continue;
            BlockState b = w.get(x, y, z);
            if (!b.getFluidState().isEmpty()) w.set(x, y, z, rock(x, y, z));
            else if (up == AIR && !b.isSolidRender(w.level, new BlockPos(x, y, z))) bridge(x, y, z);
            else if ((up == WATER || side == WATER) && (b.isAir() || !b.blocksMotion())) w.set(x, y, z, rock(x, y, z));
            else if (b.getBlock() instanceof FallingBlock) w.set(x, y, z, rock(x, y, z));
            else if (b.isAir()) continue; // una cueva de verdad: queda abierta
            else if (blasted(x, y, z)) w.set(x, y, z, Rand.at(s ^ 3, x, y, z) < .5 ? B.s("cobblestone") : Rand.at(s ^ 4, x, y, z) < .5 ? B.s("tuff") : B.s("blackstone"));
            else if (!ore(x, y, z, b) && up == AIR) {
                double n = Noise.n3(s ^ 0xF1, x / 5.0, y / 2.0, z / 5.0);
                if (n > .68) w.set(x, y, z, B.s("cobblestone"));
                else if (n < .24) w.set(x, y, z, B.s(wood + "_planks"));
            }
        }
    }

    private BlockState rock(int x, int y, int z) {
        double q = Rand.at(s ^ 5, x, y, z);
        return B.s(y < 4 ? q < .7 ? "deepslate" : "tuff" : q < .6 ? "stone" : q < .8 ? "andesite" : "cobblestone");
    }

    /** Donde la galería cruza una cueva: tablones y, cada pocos bloques, un puntal hasta el fondo. */
    private void bridge(int x, int y, int z) {
        if (porch(x, y, z)) { // en la salida de la gruta, solo un talud de piedra bajo el paso: nada de tarimas al aire
            if (onPath(x, z)) for (int q = y; q > y - 16 && q > w.min + 1 && !W.ground(w.get(x, q, z)); q--) w.set(x, q, z, rock(x, q, z));
            return;
        }
        w.set(x, y, z, B.s(wood + "_planks"));
        if (Math.floorMod(x, 4) != 0 || Math.floorMod(z, 4) != 0) return;
        for (int q = y - 1; q > y - 24 && q > w.min + 1; q--) {
            BlockState b = w.get(x, q, z);
            if (b.blocksMotion()) break;
            w.set(x, q, z, B.s(wood + "_fence"));
        }
    }

    private boolean porch(int x, int y, int z) {
        if (l.cave.isEmpty()) return false;
        Step e = l.cave.get(l.cave.size() - 1);
        return Math.abs(x - e.x()) <= 9 && Math.abs(z - e.z()) <= 9 && y >= e.y() - 2 && y <= e.y() + 1;
    }

    private boolean onPath(int x, int z) {
        for (int k = Math.max(0, l.cave.size() - 12); k < l.cave.size(); k++) if (Math.abs(x - l.cave.get(k).x()) <= 2 && Math.abs(z - l.cave.get(k).z()) <= 2) return true;
        return false;
    }

    private boolean blasted(int x, int y, int z) {
        if (m.entry == Entry.LLANO) return false;
        double d = Math.hypot(x - m.x, z - m.z);
        return d < 10 && y > m.g - 2 && y < m.g + 11 && Rand.at(s ^ 6, x, y, z) < 1 - d / 12;
    }

    private boolean ore(int x, int y, int z, BlockState b) {
        boolean deep = b.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES);
        if (!deep && !b.is(BlockTags.STONE_ORE_REPLACEABLES)) return false;
        double rich = .045;
        for (Room o : l.rooms) if (o.zone() == Zone.EXTRACT && Math.abs(x - o.x()) <= o.half() + 9 && Math.abs(z - o.z()) <= o.half() + 9 && y >= o.y() - 2 && y <= o.y() + o.height() + 5) rich = .24;
        for (Gallery o : l.galleries) if (o.stub() && Math.abs(x - o.x1()) <= 4 && Math.abs(z - o.z1()) <= 4 && y >= o.y() && y <= o.y() + 6) rich = .3;
        // las menas salen en vetas: trozos de ruido del mismo mineral
        if (Noise.n3(s ^ 0x07E, x / 2.6, y / 2.6, z / 2.6) < .5 || Rand.at(s ^ 7, x, y, z) > rich * 2.3) return false;
        double q = Rand.at(s ^ 8, Math.floorDiv(x, 5), Math.floorDiv(y, 4), Math.floorDiv(z, 5));
        // en desierto y badlands el oro pasa a ser la veta principal, a costa de las comunes; el diamante no cambia
        String kind = m.gold ? y > 16 ? q < .26 ? "coal" : q < .48 ? "iron" : q < .58 ? "copper" : q < .64 ? "zinc" : q < .965 ? "gold" : y > 50 && q > .985 ? "emerald" : "lapis"
                        : y > -20 ? q < .19 ? "iron" : q < .29 ? "coal" : q < .43 ? "redstone" : q < .79 ? "gold" : q < .86 ? "lapis" : q < .93 ? "zinc" : "diamond"
                        : q < .2 ? "redstone" : q < .6 ? "gold" : q < .7 ? "iron" : q < .76 ? "lapis" : "diamond"
                : y > 16 ? q < .34 ? "coal" : q < .62 ? "iron" : q < .8 ? "copper" : q < .9 ? "zinc" : q < .965 ? "gold" : y > 50 && q > .985 ? "emerald" : "lapis"
                : y > -20 ? q < .26 ? "iron" : q < .4 ? "coal" : q < .58 ? "redstone" : q < .72 ? "gold" : q < .82 ? "lapis" : q < .93 ? "zinc" : "diamond"
                : q < .3 ? "redstone" : q < .48 ? "gold" : q < .66 ? "iron" : q < .76 ? "lapis" : "diamond";
        String id = (deep ? "deepslate_" : "") + kind + "_ore";
        w.set(x, y, z, B.s(kind.equals("zinc") ? "create:" + id + "|" + (deep ? "deepslate_iron_ore" : "iron_ore") : id));
        return true;
    }

    /* ---------- entibado, vías y salas ---------- */

    private void put(int x, int y, int z, String b) { w.set(x, y, z, B.s(b)); }

    private void build() {
        if (mask == null) return;
        for (Gallery o : l.galleries) if (near(o.box())) frames(o);
        for (Room o : l.rooms) if (near(wide(o))) furnish(o);
        for (Shaft o : l.shafts) if (near(o.box())) shaft(o);
        for (var e : l.rails.entrySet()) {
            int x = BlockPos.getX(e.getKey()), y = BlockPos.getY(e.getKey()), z = BlockPos.getZ(e.getKey());
            if (!w.in(x, z)) continue;
            if (!w.get(x, y - 1, z).blocksMotion()) put(x, y - 1, z, wood + "_planks");
            put(x, y, z, "rail[shape=" + e.getValue() + "]");
        }
        for (Mineshafts.Cart c : l.carts) cart(c.x(), c.y(), c.z(), c.load());
    }

    private void cart(int x, int y, int z, String load) {
        if (!w.in(x, z)) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:minecart");
        if (!load.isEmpty()) {
            CompoundTag d = new CompoundTag();
            d.putString("Name", load);
            t.putBoolean("CustomDisplayTile", true);
            t.put("DisplayState", d);
            t.putInt("DisplayOffset", 6);
        }
        w.entity(x + .5, y + .07, z + .5, t);
    }

    /** ¿Cae dentro de una sala o un pozo? Ahí no van los marcos de las galerías. */
    private boolean open(int x, int y, int z) {
        for (Room o : l.rooms) if (Math.abs(x - o.x()) <= o.half() && Math.abs(z - o.z()) <= o.half() && y >= o.y() && y <= o.y() + o.height()) return true;
        for (Shaft o : l.shafts) if (Math.abs(x - o.x()) <= Shaft.HALF && Math.abs(z - o.z()) <= Shaft.HALF && y >= o.bottom() && y <= o.top() + 8) return true;
        return false;
    }

    private void frames(Gallery o) {
        int sx = Integer.signum(o.x1() - o.x0()), sz = Integer.signum(o.z1() - o.z0()), len = Math.abs(o.x1() - o.x0()) + Math.abs(o.z1() - o.z0()), h = o.height(), u = o.half();
        for (int k = 3; k < len; k += 5) {
            int x = o.x0() + sx * k, z = o.z0() + sz * k;
            if (open(x, o.y() + 1, z)) continue;
            Rand r = new Rand(Rand.hash(o.seed(), k, 3));
            boolean broken = r.chance(.08);
            for (int c = -u; c <= u; c++) {
                int px = x + sz * c, pz = z + sx * c;
                if (Math.abs(c) == u) for (int y = o.y() + 1; y < o.y() + h; y++) put(px, y, pz, "stripped_" + wood + "_log");
                if (!broken || c < 0) put(px, o.y() + h, pz, wood + "_log[axis=" + (sz != 0 ? "x" : "z") + "]");
            }
            if (!broken && r.chance(.45)) put(x, o.y() + h - 1, z, "lantern[hanging=true]");
            // telarañas en las esquinas
            for (int c : new int[]{-u + 1, u - 1}) if (r.chance(.16)) put(x + sz * c, o.y() + h - 1, z + sx * c, "cobweb");
        }
    }

    private void furnish(Room o) {
        int n = o.half(), y = o.y(), top = y + o.height();
        Rand r = new Rand(o.seed()).fork(3);
        // columnas y vigas que aguantan las salas grandes
        if (n > 6) {
            for (int dz : new int[]{-7, 7}) {
                for (int dx = -n; dx <= n; dx++) put(o.x() + dx, top, o.z() + dz, wood + "_log[axis=x]");
                for (int dx : new int[]{-n, -7, 7, n}) if (Math.abs(dx) <= n) for (int q = y + (o.zone() == Zone.FLOODED ? -1 : 1); q < top; q++) put(o.x() + dx, q, o.z() + dz, "stripped_" + wood + "_log");
                for (int dx : new int[]{-3, 4}) if (r.chance(.75)) put(o.x() + dx, top - 1, o.z() + dz, "lantern[hanging=true]");
            }
        } else if (o.zone() == Zone.JUNCTION) {
            for (int dx : new int[]{-n, n}) for (int dz : new int[]{-n, n}) for (int q = y + 1; q <= top; q++) put(o.x() + dx, q, o.z() + dz, "stripped_" + wood + "_log");
            if (r.chance(.7)) { put(o.x() - n + 1, y + 1, o.z() - n, wood + "_fence"); put(o.x() - n + 1, y + 2, o.z() - n, "lantern"); }
            if (r.chance(.5)) loot(o.x() + n - 1, y + 1, o.z() - n, "mineshaft");
        }
        switch (o.zone()) {
            case EXTRACT -> extract(o, r);
            case STORE -> store(o, r);
            case CANTEEN -> canteen(o, r);
            case BARRACKS -> barracks(o, r);
            case MACHINES -> machines(o, r);
            case COLLAPSE -> collapse(o, r);
            case FLOODED -> flooded(o, r);
            case PIT_HEAD -> pithead(o, r);
            default -> {}
        }
    }

    private void loot(int x, int y, int z, String table) { SewerGen.barrel(w, x, y, z, table, s); }

    /** Rincón q (0..3) de la sala: a hacia un lado y b hacia el otro, sin pisar los pasos del centro (menos de 3). */
    private void quad(Room o, int q, int a, int dy, int b, String block) { put(o.x() + ((q & 1) == 0 ? a : -a), o.y() + dy, o.z() + ((q & 2) == 0 ? b : -b), block); }

    private void quadLoot(Room o, int q, int a, int dy, int b, String table) { loot(o.x() + ((q & 1) == 0 ? a : -a), o.y() + dy, o.z() + ((q & 2) == 0 ? b : -b), table); }

    private void extract(Room o, Rand r) {
        String table = o.level() == 2 ? "mineshaft_deep" : "mineshaft";
        for (int q = 0; q < 4; q++) {
            // montones de mineral ya picado
            int a = r.i(4, o.half() - 3), b = r.i(9, o.half() - 1);
            String ore = r.pick("coal_block", "raw_iron_block", "raw_copper_block", "cobblestone", "cobbled_deepslate", "raw_iron_block", "coal_block");
            // como mucho un bloque de oro en bruto por montón, y casi solo donde abunda
            boolean nugget = r.chance(m.gold ? .2 : o.level() == 0 ? 0 : .06);
            for (int i = -2; i <= 2; i++) for (int j = -1; j <= 1; j++) {
                int tall = 2 - Math.abs(i) / 2 - Math.abs(j) + (r.chance(.3) ? 1 : 0);
                for (int k = 1; k <= tall; k++) quad(o, q, a + i, k, b + j, k == tall && r.chance(.6) ? ore : "cobblestone");
            }
            if (nugget) quad(o, q, a, 3, b, "raw_gold_block");
            if (r.chance(.8)) quadLoot(o, q, r.i(4, 6), 1, r.i(4, 6), table);
            if (q == 0) { // andamio contra el frente
                for (int k = 1; k <= 5; k++) for (int i : new int[]{3, 5}) quad(o, q, o.half() - 1, k, i, "scaffolding[distance=0,bottom=false]");
                for (int i = 3; i <= 5; i++) quad(o, q, o.half() - 1, 6, i, "scaffolding[distance=0,bottom=false]");
            } else if (q == 1) {
                quad(o, q, 4, 1, 5, "tnt"); quad(o, q, 4, 1, 6, "tnt"); quad(o, q, 4, 2, 5, "tnt"); quad(o, q, 5, 1, 5, "barrel[facing=up]");
            } else if (q == 2) {
                quad(o, q, 5, 1, 4, "grindstone[face=floor]"); quad(o, q, 6, 1, 4, "damaged_anvil|anvil"); quad(o, q, 7, 1, 3, "crafting_table");
            }
        }
    }

    private void store(Room o, Rand r) {
        for (int q = 0; q < 4; q++) for (int a = 4; a < o.half() - 1; a += 3) for (int b = 3; b < o.half() - 1; b++) {
            if (b == 7) continue;
            int tall = r.i(0, 3);
            String kind = r.pick("barrel[facing=up]", "create:cardboard_block|composter", "create:item_vault[axis=z]|barrel[facing=south]", "barrel[facing=north]", "hay_block");
            for (int k = 1; k <= tall; k++) quad(o, q, a, k, b, kind);
            if (r.chance(.07)) quadLoot(o, q, a + 1, 1, b, r.chance(.3) ? "mineshaft_food" : "mineshaft");
        }
    }

    private void canteen(Room o, Rand r) {
        for (int q = 0; q < 2; q++) for (int b : new int[]{4, 9}) {
            if (b > o.half() - 1) continue;
            for (int a = 3; a <= 6; a++) {
                quad(o, q, a, 1, b, wood + "_fence");
                quad(o, q, a, 2, b, wood + "_pressure_plate");
                // bancos a los dos lados
                for (int d : new int[]{-1, 1}) if (r.chance(.8)) quad(o, q, a, 1, b + d, wood + "_stairs[facing=" + ((d > 0) == ((q & 2) == 0) ? "south" : "north") + "]");
            }
            if (r.chance(.6)) quad(o, q, 3, 3, b, "lantern");
        }
        // la cocina
        String[] line = {"furnace", "smoker", "furnace", "cauldron", "crafting_table", "barrel[facing=up]", "composter"};
        for (int i = 0; i < line.length; i++) quad(o, 2, 3 + i, 1, o.half(), line[i]);
        for (int i = 0; i < 3; i++) quadLoot(o, 2, 4 + i * 2, 2, o.half(), "mineshaft_food");
        for (int a = 4; a <= 7; a++) for (int b = 4; b <= 7; b++) if (r.chance(.35)) quadLoot(o, 3, a, 1, b, "mineshaft_food");
        quad(o, 3, 8, 1, 8, "campfire[lit=false]");
    }

    private void barracks(Room o, Rand r) {
        String[] color = {"brown", "gray", "green", "red"};
        for (int q = 0; q < 4; q++) for (int a = 3; a < o.half() - 1; a += 3) {
            String head = (q & 2) == 0 ? "south" : "north", bed = color[r.i(color.length)] + "_bed";
            for (int dy : new int[]{1, 4}) {
                if (dy == 4) { if (r.chance(.25)) continue; for (int b = 4; b <= 5; b++) quad(o, q, a, 3, b, wood + "_slab[type=top]"); }
                quad(o, q, a, dy, 4, bed + "[part=foot,facing=" + head + "]");
                quad(o, q, a, dy, 5, bed + "[part=head,facing=" + head + "]");
            }
            for (int k = 1; k <= 4; k++) quad(o, q, a, k, 6, wood + "_fence");
            if (r.chance(.3)) quadLoot(o, q, a, 1, 3, "mineshaft");
            else if (r.chance(.4)) quad(o, q, a, 1, 3, "barrel[facing=up]");
        }
    }

    private void machines(Room o, Rand r) {
        int top = o.height();
        // depósitos
        for (int a = 3; a <= 5; a++) for (int b = 8; b <= 10; b++) for (int k = 1; k <= 5; k++) quad(o, 0, a, k, b, "create:fluid_tank|glass");
        // eje de transmisión con sus ruedas
        for (int a = 3; a <= 10; a++) {
            quad(o, 1, a, 3, 8, a % 3 == 0 ? "create:cogwheel[axis=x]|iron_block" : "create:shaft[axis=x]|chain[axis=x]");
            if (a % 3 == 0) for (int k = 1; k <= 2; k++) quad(o, 1, a, k, 8, "create:andesite_casing|smooth_stone");
        }
        quad(o, 1, 4, 3, 9, "create:large_cogwheel[axis=x]|iron_block");
        quad(o, 1, 8, 3, 9, "create:flywheel[axis=x]|iron_block");
        // trituradoras y prensas
        for (int a = 3; a <= 8; a += 5) {
            for (int b = 4; b <= 5; b++) { quad(o, 2, a, 1, b, "create:andesite_casing|smooth_stone"); quad(o, 2, a, 2, b, "create:crushing_wheel[axis=x]|grindstone[face=floor]"); }
            quad(o, 2, a + 2, 1, 5, "create:depot|smooth_stone_slab");
            quad(o, 2, a + 2, 3, 5, "create:mechanical_press[facing=north]|iron_block");
            for (int k = 1; k <= 3; k++) quad(o, 2, a + 2, k, 6, "create:andesite_casing|smooth_stone");
        }
        for (int a = 3; a <= 9; a++) { quad(o, 3, a, 1, 9, "create:industrial_iron_block|iron_block"); if (r.chance(.6)) quad(o, 3, a, 2, 9, r.pick("create:copper_casing|copper_block", "create:brass_casing|cut_copper", "blast_furnace", "create:gearbox[axis=y]|piston")); }
        for (int q = 0; q < 4; q++) for (int k = 1; k <= top; k++) quad(o, q, 3, k, 3, "create:metal_girder[x=false,z=false,axis=y]|iron_bars");
        quadLoot(o, 3, 4, 1, 4, "mineshaft");
        quadLoot(o, 3, 5, 1, 4, "mineshaft");
        quad(o, 3, 6, 1, 4, "create:brown_toolbox|anvil");
    }

    private void collapse(Room o, Rand r) {
        int n = o.half();
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
            int x = o.x() + dx, z = o.z() + dz;
            double q = Noise.n2(o.seed(), x / 4.0, z / 4.0);
            int tall = (int) Math.round((q - .45) * 11);
            if (Math.abs(dz) <= 1) tall = Math.min(tall, 0); // queda un paso
            else if (Math.abs(dx) <= 1) tall = Math.min(tall, 1);
            for (int k = 1; k <= tall; k++) {
                double m = Rand.at(s ^ 11, x, k, z);
                put(x, o.y() + k, z, m < .45 ? "cobblestone" : m < .75 ? "cobbled_deepslate" : m < .9 ? "tuff" : "stone");
            }
            if (tall == 0 && Rand.at(s ^ 12, x, o.y(), z) < .06) put(x, o.y() + 1, z, Rand.at(s ^ 13, x, o.y(), z) < .5 ? "cobblestone_slab" : "cobweb");
        }
        // vigas caídas
        for (int i = 0; i < 5; i++) quad(o, 0, 3 + i, 4 - i, 4, wood + "_log[axis=x]");
        for (int i = 0; i < 4; i++) quad(o, 3, 6, 1, 2 + i, wood + "_log[axis=z]");
        for (int a = n - 2; a <= n; a++) for (int b = n - 2; b <= n; b++) for (int k = 1; k <= 3; k++) quad(o, 1, a, k, b, k == 1 && a == n - 1 && b == n - 1 ? "air" : "cobweb");
        if (r.chance(FCConfig.SPAWNERS.get())) w.set(o.x() - (n - 1), o.y() + 1, o.z() + (n - 1), B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, r));
        quadLoot(o, 1, n - 2, 1, n - 3, o.level() == 2 ? "mineshaft_deep" : "mineshaft");
    }

    private void flooded(Room o, Rand r) {
        int n = o.half();
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) {
            boolean walk = Math.abs(dx) <= 2 || Math.abs(dz) <= 2;
            if (walk) put(o.x() + dx, o.y(), o.z() + dz, Math.abs(dx) <= 2 && Math.abs(dz) <= 2 ? wood + "_planks" : Rand.at(s ^ 14, o.x() + dx, o.z() + dz) < .08 ? wood + "_slab[type=bottom,waterlogged=true]" : wood + "_planks");
            else if (Rand.at(s ^ 15, o.x() + dx, o.z() + dz) < .03) put(o.x() + dx, o.y() + 1, o.z() + dz, "lily_pad");
        }
        for (int q = 0; q < 4; q++) {
            for (int k = -1; k <= 2; k++) quad(o, q, 3, k, 3, "stripped_" + wood + "_log");
            quad(o, q, 3, 3, 3, "lantern");
        }
        // lo que quedó a medio hundir
        int a = r.i(5, n - 3), b = r.i(9, n - 1);
        for (int i = 0; i < 3; i++) { quad(o, 1, a + i, -1, b, "cobblestone"); quad(o, 1, a + i, 0, b, wood + "_planks"); }
        quadLoot(o, 1, a + 1, 1, b, "mineshaft_deep");
        if (r.chance(FCConfig.SPAWNERS.get())) { quad(o, 2, n - 2, -1, n - 2, "cobblestone"); quad(o, 2, n - 2, 0, n - 2, "mossy_cobblestone"); w.set(o.x() + (n - 2), o.y() + 1, o.z() - (n - 2), B.s("spawner"), Mobs.spawner(Mobs.Kind.SEWER, r)); }
    }

    private void pithead(Room o, Rand r) {
        for (int q = 0; q < 4; q++) {
            int a = r.i(3, 5), b = r.i(3, 5);
            for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) if (r.chance(.75)) quad(o, q, a + i, 1, b + j, r.pick("barrel[facing=up]", "create:cardboard_block|composter", "coal_block", "raw_iron_block", "cobblestone"));
        }
        quadLoot(o, 0, 3, 1, 8, "mineshaft");
        quadLoot(o, 1, 3, 1, 8, "mineshaft_food");
        quad(o, 2, 3, 1, 8, "crafting_table");
        quad(o, 3, 3, 1, 8, "damaged_anvil|anvil");
    }

    /* ---------- pozos ---------- */

    /** Celda p (0..31) de la escalera: el borde de un cuadrado de radio 4. */
    private static int[] ring(int p) { return p < 8 ? new int[]{-4 + p, -4} : p < 16 ? new int[]{4, -4 + p - 8} : p < 24 ? new int[]{4 - (p - 16), 4} : new int[]{-4, 4 - (p - 24)}; }

    private void shaft(Shaft o) {
        int b = o.bottom(), n = o.top() - b, half = Shaft.HALF;
        // rellanos en cada nivel
        for (int y = b; y <= o.top(); y += 16) for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) {
            int edge = Math.max(Math.abs(dx), Math.abs(dz));
            if (edge >= 5 || y == b) put(o.x() + dx, y, o.z() + dz, wood + "_planks");
        }
        for (int dx : new int[]{-half, half}) for (int dz : new int[]{-half, half}) {
            for (int y = b + 1; y <= o.top() + 8; y++) put(o.x() + dx, y, o.z() + dz, "stripped_" + wood + "_log");
            for (int y = b; y <= o.top(); y += 16) put(o.x() + dx - Integer.signum(dx), y + 1, o.z() + dz - Integer.signum(dz), "lantern");
        }
        String[] dir = {"east", "south", "west", "north"};
        for (int k = 1; k <= n; k++) {
            int p = (k - 1) % 32, y = b + k;
            int[] c = ring(p);
            String step = wood + "_stairs[facing=" + dir[p / 8] + "]";
            put(o.x() + c[0], y, o.z() + c[1], step);
            if (p % 8 < 2 || p % 8 > 6) continue;
            int ix = Math.max(-3, Math.min(3, c[0])), iz = Math.max(-3, Math.min(3, c[1]));
            put(o.x() + ix, y, o.z() + iz, step);
            if (p % 8 == 4) for (int q = y - 1; q > b; q--) if (w.get(o.x() + ix, q, o.z() + iz).isAir()) put(o.x() + ix, q, o.z() + iz, wood + "_fence");
        }
        // castillete del montacargas
        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) for (int y = b + 1; y <= o.top() + 7; y++) put(o.x() + dx, y, o.z() + dz, "stripped_" + wood + "_log");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) { put(o.x() + dx, o.top() + 8, o.z() + dz, wood + "_planks"); put(o.x() + dx, b + 1, o.z() + dz, Math.abs(dx) + Math.abs(dz) == 2 ? "stripped_" + wood + "_log" : "smooth_stone_slab"); }
        for (int y = b + 6; y <= o.top() + 7; y++) put(o.x(), y, o.z(), "chain");
        // la jaula del montacargas, parada a medio camino
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            put(o.x() + dx, b + 9, o.z() + dz, wood + "_planks");
            put(o.x() + dx, b + 12, o.z() + dz, "create:metal_scaffolding|iron_trapdoor[half=top]");
            if (dx == 0 ^ dz == 0) for (int q = b + 10; q <= b + 11; q++) put(o.x() + dx, q, o.z() + dz, "iron_bars");
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(o.x() + dx, b + 5, o.z() + dz, "create:metal_scaffolding|iron_trapdoor[half=top]");
    }

    /* ---------- la boca ---------- */

    private Box flat(int u0, int v0, int u1, int v1, int ya, int yb) {
        int ax = m.wx(u0, v0), bx = m.wx(u1, v1), az = m.wz(u0, v0), bz = m.wz(u1, v1);
        return new Box(Math.min(ax, bx), ya, Math.min(az, bz), Math.max(ax, bx), yb, Math.max(az, bz));
    }

    private Box rampBox() { return flat(-9, -34, 9, m.start(), m.deep, m.g + 9); }

    /** Columna de la explanada o de la cuesta: suelo a y, relleno hasta el terreno y despejado por encima. */
    private void column(int x, int y, int z, int up, BlockState floor) {
        if (!w.in(x, z)) return;
        for (int q = y + 1; q <= y + up; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
        for (int q = y - 1; q > y - 16 && q > w.min + 1 && !W.ground(w.get(x, q, z)); q--) w.set(x, q, z, rock(x, q, z));
        w.set(x, y, z, floor);
        CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.NATURE);
    }

    private void entrance(WorldPlan p) {
        if (!near(rampBox())) return;
        Direction in = m.f, out = in.getOpposite();
        int g = m.g, ax = in.getAxis() == Direction.Axis.X ? 1 : 0;
        boolean cut = m.entry == Entry.LADERA, pit = m.entry == Entry.CANTERA;
        // explanada: en la pared de una mina a cielo abierto, solo un rellano
        int front = pit ? -4 : -10;
        for (int u = -(pit ? 4 : 7); u <= (pit ? 4 : 7); u++) for (int v = front; v <= 0; v++) {
            if (Math.abs(u) > 4 && Rand.at(s ^ 21, u, v) < (Math.abs(u) - 4) * .28 + (v < -7 ? .25 : 0)) continue;
            double q = Rand.at(s ^ 22, u, v);
            column(m.wx(u, v), g, m.wz(u, v), 10, B.s(q < .45 ? "coarse_dirt" : q < .7 ? "cobblestone" : q < .85 ? "andesite" : "stone"));
        }
        // las paredes del corte y el frente de la ladera, con la roca a la vista
        if (cut) for (int u = -9; u <= 9; u++) for (int v = -12; v <= 3; v++) {
            int x = m.wx(u, v), z = m.wz(u, v);
            if (!w.in(x, z)) continue;
            for (int y = g + 1; y <= g + 10; y++) {
                if (!w.get(x, y, z).is(BlockTags.DIRT) || Noise.n3(s ^ 0xC1FF, x / 3.0, y / 2.0, z / 3.0) < .42) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) if (w.in(x + d.getStepX(), z + d.getStepZ()) && w.get(x + d.getStepX(), y, z + d.getStepZ()).isAir()) { w.set(x, y, z, rock(x, y, z)); break; }
            }
        }
        // cuesta hasta el terreno de delante: cada columna se ajusta a lo que tiene de verdad, porque el plano no lo sabe
        // con exactitud. Se aparta de la boca como mucho uno por bloque, y en la costa no baja al fondo del mar
        if (!pit) for (int k = 1; k <= 24; k++) for (int u = -2; u <= 2; u++) {
            int x = m.wx(u, -10 - k), z = m.wz(u, -10 - k);
            if (!w.in(x, z)) continue;
            int top = Math.min(w.max - 2, g + 40);
            while (top > g - 41 && !W.ground(w.get(x, top, z))) top--;
            int y = Math.max(Math.min(p.t.sea, g), Math.max(g - k, Math.min(g + k, top)));
            if (y == top && k > 8) continue; // terreno a mano: se deja como está
            column(x, y, z, top > y ? Math.min(top - y + 3, 16) : 7, B.s(Rand.at(s ^ 23, u, k) < .6 ? "coarse_dirt" : "cobblestone"));
        }
        // cascotes de la voladura
        if (cut) for (int u = -7; u <= 7; u++) for (int v = -9; v <= 0; v++) {
            double q = Rand.at(s ^ 24, u, v);
            if (Math.abs(u) <= 1 || q > .17 - v * -.008) continue;
            int x = m.wx(u, v), z = m.wz(u, v);
            put(x, g + 1, z, q < .05 ? "cobblestone" : q < .09 ? "cobbled_deepslate" : q < .12 ? "andesite" : "cobblestone_slab");
            if (q < .03) put(x, g + 2, z, "cobblestone_slab");
        }
        // marco de la bocamina, medio arrancado
        for (int v : m.entry == Entry.LLANO ? new int[]{13} : new int[]{1, 4}) {
            for (int u : new int[]{-3, 3}) for (int y = g + 1; y <= g + 5; y++) put(m.wx(u, v), y, m.wz(u, v), "stripped_" + wood + "_log");
            for (int u = -3; u <= (v == 1 ? 2 : 3); u++) put(m.wx(u, v), g + 6, m.wz(u, v), wood + "_log[axis=" + (ax == 1 ? "z" : "x") + "]");
            put(m.wx(0, v), g + 5, m.wz(0, v), "lantern[hanging=true]");
        }
        // en llano, una valla alrededor de la zanja
        if (m.entry == Entry.LLANO) for (int v = 2; v <= 14; v++) for (int u : new int[]{-4, 4}) if (Rand.at(s ^ 28, u, v) < .85) {
            int x = m.wx(u, v), z = m.wz(u, v);
            if (w.get(x, g, z).blocksMotion() && w.get(x, g + 1, z).isAir()) put(x, g + 1, z, wood + "_fence");
        }
        // dinamita que no llegó a usarse, aviso y vagonetas
        int e = pit ? 3 : 5;
        for (int[] q : new int[][]{{-e, -3}, {-e, -4}, {-e - 1, -3}}) if (!pit) put(m.wx(q[0], q[1]), g + 1, m.wz(q[0], q[1]), "tnt");
        put(m.wx(-e, -2), g + 1, m.wz(-e, -2), "barrel[facing=up]");
        loot(m.wx(e, -2), g + 1, m.wz(e, -2), "mineshaft");
        put(m.wx(e, -3), g + 1, m.wz(e, -3), "barrel[facing=up]");
        sign(m.wx(3, pit ? -3 : -7), g + 1, m.wz(3, pit ? -3 : -7), out, "MINA", "CERRADA", "PELIGRO");
        // vías: llanas fuera y en la boca, y en rampa hasta el primer nivel
        String along = ax == 1 ? "east_west" : "north_south";
        for (int v = pit ? -4 : -9; v < m.start(); v++) {
            int x = m.wx(0, v), z = m.wz(0, v), f = m.floor(v);
            if (!w.in(x, z) || v != -6 && v != -4 && v != 3 && Rand.at(s ^ 25, x, z) < .03) continue;
            boolean climb = m.floor(v - 1) > f;
            put(x, f + 1, z, "rail[shape=" + (climb ? "ascending_" + out.getName() : along) + "]");
        }
        cart(m.wx(0, pit ? -2 : -6), g + 1, m.wz(0, pit ? -2 : -6), "minecraft:coal_block");
        cart(m.wx(0, -4), g + 1, m.wz(0, -4), "");
        cart(m.wx(0, 3), g + 1, m.wz(0, 3), "minecraft:raw_iron_block");
        // peldaños de la rampa a los dos lados de la vía
        for (int v = 1; v <= m.start(); v++) {
            int f = m.floor(v);
            if (m.floor(v - 1) <= f) continue;
            for (int u = -2; u <= 2; u++) if (u != 0) put(m.wx(u, v), f + 1, m.wz(u, v), wood + "_stairs[facing=" + out.getName() + "]");
        }
        for (int v = m.entry == Entry.LLANO ? 15 : 8; v < m.start() - 9; v += 5) {
            int f = m.floor(v);
            for (int u : new int[]{-3, 3}) for (int y = f + 1; y <= f + 5; y++) put(m.wx(u, v), y, m.wz(u, v), "stripped_" + wood + "_log");
            for (int u = -3; u <= 3; u++) put(m.wx(u, v), f + 6, m.wz(u, v), wood + "_log[axis=" + (ax == 1 ? "z" : "x") + "]");
            if (v % 2 == 0) put(m.wx(0, v), f + 5, m.wz(0, v), "lantern[hanging=true]");
        }
    }

    private void sign(int x, int y, int z, Direction face, String... text) {
        if (!w.in(x, z)) return;
        CompoundTag t = new CompoundTag(), front = new CompoundTag();
        t.putString("id", "minecraft:sign");
        ListTag l = new ListTag();
        for (int i = 0; i < 4; i++) l.add(StringTag.valueOf("\"" + (i < text.length ? text[i] : "") + "\""));
        front.put("messages", l);
        t.put("front_text", front);
        t.putBoolean("is_waxed", true);
        w.set(x, y, z, B.s(wood + "_sign[rotation=" + (int) face.toYRot() * 16 / 360 + "]"), t);
    }

    /** La otra salida: la gruta desemboca en la ladera, con su entibado y los restos de la voladura. */
    private void exit() {
        if (l.cave.size() < 8) return;
        // el paso de la gruta, continuo aunque cruce otras cuevas
        for (int i = 0; i < l.cave.size(); i++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            Step o = l.cave.get(i);
            int x = o.x() + dx, z = o.z() + dz;
            if (!w.in(x, z)) continue;
            // cada columna, a la altura del paso que le queda más cerca: si no, los siguientes harían escalones de dos
            boolean mine = true;
            for (int k = Math.max(0, i - 4); k <= Math.min(l.cave.size() - 1, i + 4) && mine; k++) {
                int d = (l.cave.get(k).x() - x) * (l.cave.get(k).x() - x) + (l.cave.get(k).z() - z) * (l.cave.get(k).z() - z) - dx * dx - dz * dz;
                mine = d > 0 || d == 0 && k >= i;
            }
            if (!mine) continue;
            if (!w.get(x, o.y(), z).blocksMotion()) w.set(x, o.y(), z, rock(x, o.y(), z));
            // y sin vigas a la altura de la cabeza donde cruza una galería
            for (int h = 1; h <= 3; h++) {
                BlockState b = w.get(x, o.y() + h, z);
                if (!b.isAir() && b.getFluidState().isEmpty() && !b.is(Blocks.BEDROCK)) w.set(x, o.y() + h, z, Blocks.AIR.defaultBlockState());
            }
        }
        Step e = l.cave.get(l.cave.size() - 1), a = l.cave.get(l.cave.size() - 6);
        boolean alongX = Math.abs(e.x() - a.x()) > Math.abs(e.z() - a.z());
        // una senda hasta el terreno de fuera: cada columna se ajusta a lo que tiene encima, porque el plano no lo sabe
        // con exactitud. Baja de uno en uno y sube uno cada dos hasta asomar
        int sx = alongX ? Integer.signum(e.x() - a.x()) : 0, sz = alongX ? 0 : Integer.signum(e.z() - a.z());
        for (int k = 1; k <= 40; k++) for (int c = -1; c <= 1; c++) {
            int x = e.x() + sx * k + sz * c, z = e.z() + sz * k + sx * c;
            if (!w.in(x, z)) continue;
            int top = Math.min(w.max - 2, e.y() + 40);
            while (top > e.y() - 41 && !W.ground(w.get(x, top, z))) top--;
            int y = Math.max(e.y() - k, Math.min(e.y() + k / 2, top));
            if (y == top) continue; // terreno a mano: se deja como está
            column(x, y, z, top > y ? Math.min(top - y + 3, 16) : 5, B.s(Rand.at(s ^ 27, x, z) < .6 ? "coarse_dirt" : "gravel"));
        }
        for (int c = -3; c <= 3; c++) {
            int x = a.x() + (alongX ? 0 : c), z = a.z() + (alongX ? c : 0);
            if (Math.abs(c) == 3) for (int y = a.y() + 1; y <= a.y() + 4; y++) put(x, y, z, "stripped_" + wood + "_log");
            put(x, a.y() + 5, z, wood + "_log[axis=" + (alongX ? "z" : "x") + "]");
        }
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            int x = e.x() + dx, z = e.z() + dz;
            double q = Rand.at(s ^ 26, x, z);
            if (!w.in(x, z) || q > .14 || Math.abs(dx) + Math.abs(dz) < 3) continue;
            if (w.get(x, e.y(), z).blocksMotion() && w.get(x, e.y() + 1, z).isAir()) put(x, e.y() + 1, z, q < .07 ? "cobblestone" : "cobblestone_slab");
        }
    }
}
