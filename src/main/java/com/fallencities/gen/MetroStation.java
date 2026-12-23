package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.Arch;
import com.fallencities.build.B;
import com.fallencities.build.Finish;
import com.fallencities.build.Mobs;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.plan.Halt;
import com.fallencities.plan.Metro;
import com.fallencities.plan.Stand;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Una estación entera: andenes, vestíbulo con tornos, escaleras y bocas ({@link MetroMouth}). Se monta una vez como volumen,
 * ya orientada, y cada chunk copia su parte. Coordenadas: r = a lo largo desde el centro, o = a lo ancho, y = altura real.
 */
final class MetroStation {
    /** Medio ancho del volumen: llega hasta el fondo de las plazoletas. */
    static final int W = com.fallencities.plan.City.AVE / 2 + 17;
    private static final int H = Metro.HALF, DEEP = 4;

    interface Put { void at(int x, int y, int z, String s); }

    /** Materiales. lamp y dark = luz encendida y apagada. */
    record Look(String floor, String floor2, String wall, String low, String ceil, String rib, String col, String cap, String lamp, String dark, String fence) {}

    private static final Look[] LOOKS = {
            // bóveda de azulejo blanco
            new Look("polished_diorite*7,diorite", "polished_andesite", "smooth_quartz*5,quartz_bricks*4,calcite", "polished_andesite", "smooth_quartz*4,white_concrete*3,calcite", "polished_andesite", "quartz_pillar", "chiseled_quartz_block", "sea_lantern", "light_gray_stained_glass", "iron_bars"),
            // techo plano con vigas y columnas de piedra clara
            new Look("smooth_stone*9,stone", "polished_deepslate", "cut_sandstone*5,smooth_sandstone*4,sandstone", "polished_deepslate", "gray_concrete*6,cyan_terracotta", "polished_deepslate", "cut_sandstone", "smooth_sandstone", "sea_lantern", "redstone_lamp", "polished_deepslate_wall"),
            // ladrillo con arcos
            new Look("polished_andesite*7,andesite", "stone_bricks", "bricks*8,granite", "stone_bricks", "bricks*6,mud_bricks", "stone_bricks", "stone_bricks", "chiseled_stone_bricks", "ochre_froglight", "redstone_lamp", "stone_brick_wall"),
            // bóveda de casetones con suelo de granito
            new Look("polished_granite*7,granite", "smooth_stone", "light_gray_concrete*7,andesite", "polished_blackstone_bricks", "polished_deepslate*3,deepslate_tiles*2", "polished_deepslate", "polished_andesite", "smooth_stone", "ochre_froglight", "black_stained_glass", "createdeco:andesite_bars|iron_bars")};

    final Metro m;
    final Metro.Station s;
    final Halt h;
    final Vox v;
    final Rand r;
    final long seed;
    final Look k;
    final String line;
    final Theme theme;
    final int lo, hi, base, P, F;
    final Direction du, dv;
    /** Estropeada, con las vías cortadas. */
    private final boolean dead;
    /** Escaleras del andén: {lado, sentido, comienzo}. */
    private final List<int[]> flights = new ArrayList<>();
    private final boolean[][] busy = new boolean[2][2 * H + 3];

    static int base(Stand s) { return s.m().y - DEEP; }

    /** Se guarda mientras haya memoria: la piden varios chunks seguidos. */
    static Vox of(Stand t, Theme th) {
        Halt h = t.s().at();
        SoftReference<Vox> q = h.vox;
        Vox v = q == null ? null : q.get();
        if (v != null) return v;
        synchronized (h) {
            q = h.vox;
            v = q == null ? null : q.get();
            if (v == null) { v = new MetroStation(t, th).build(); h.vox = new SoftReference<>(v); }
        }
        return v;
    }

    private MetroStation(Stand t, Theme th) {
        m = t.m(); s = t.s(); h = s.at(); theme = th;
        lo = t.lo(); hi = t.hi(); base = base(t); P = m.y + 2; F = h.hall;
        seed = Rand.hash(m.seed, s.u(), 41); r = new Rand(seed);
        int top = F + 8;
        for (Halt.Mouth o : h.mouths) top = Math.max(top, o.n() + 10);
        int L = hi - lo + 1, D = 2 * W + 1, Y = top - base + 1;
        v = m.alongX ? new Vox(L, Y, D, 0) : new Vox(D, Y, L, 0);
        du = m.alongX ? Direction.EAST : Direction.SOUTH; dv = m.alongX ? Direction.SOUTH : Direction.EAST;
        k = LOOKS[h.style];
        line = MetroGen.COLORS[Math.floorMod(m.number + (int) (m.city.seed & 7), MetroGen.COLORS.length)];
        dead = !m.intact(s.u());
    }

    /* ---------- escritura ---------- */

    void set(int r, int o, int y, BlockState b) { if (m.alongX) v.set(r - lo, y - base, o + W, b); else v.set(o + W, y - base, r - lo, b); }

    void set(int r, int o, int y, String b) { set(r, o, y, B.s(b)); }

    void tag(int r, int o, int y, CompoundTag t) { if (m.alongX) v.tag(r - lo, y - base, o + W, t); else v.tag(o + W, y - base, r - lo, t); }

    BlockState get(int r, int o, int y) { return m.alongX ? v.get(r - lo, y - base, o + W) : v.get(o + W, y - base, r - lo); }

    boolean empty(int r, int o, int y) { BlockState b = get(r, o, y); return b == null || b.isAir(); }

    boolean solid(int r, int o, int y) { return m.alongX ? v.solid(r - lo, y - base, o + W) : v.solid(o + W, y - base, r - lo); }

    void mix(int r, int o, int y, String b) { set(r, o, y, B.mix(b).at(seed, r, y, o)); }

    void fill(int r, int o, int y0, int y1, String b) { for (int y = y0; y <= y1; y++) mix(r, o, y, b); }

    void air(int r, int o, int y0, int y1) { for (int y = y0; y <= y1; y++) set(r, o, y, B.AIR); }

    double at(int salt, int r, int o) { return Rand.at(seed ^ salt * 0x9E37L, r, o); }

    Direction out(int side) { return side > 0 ? dv : dv.getOpposite(); }

    void sign(int r, int o, int y, Direction f, String... t) { set(r, o, y, B.f("dark_oak_wall_sign", f)); tag(r, o, y, Arch.signTag("white", true, t)); }

    void barrel(int r, int o, int y, String table) {
        if (Rand.at(seed ^ 9, r, o) >= FCConfig.LOOT.get()) return;
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:barrel"); t.putString("LootTable", "fallencities:chests/" + table); t.putLong("LootTableSeed", Rand.hash(seed, r, o, y));
        set(r, o, y, at(1, r, o) < .5 ? "barrel[facing=up]" : "barrel[facing=north]"); tag(r, o, y, t);
    }

    void spawner(int r, int o, int y, Mobs.Kind q) {
        if (at(7, r, o) >= FCConfig.SPAWNERS.get()) return;
        set(r, o, y, "spawner"); tag(r, o, y, Mobs.spawner(q, new Rand(Rand.hash(seed, r, o))));
    }

    /** Lianas que cuelgan de un techo macizo; no dependen de una pared. */
    static void hang(Put p, int x, int y, int z, int n, boolean berries) { for (int k = 0; k < n; k++) p.at(x, y - k, z, k == n - 1 ? "cave_vines[age=25,berries=" + berries + "]" : "cave_vines_plant[berries=" + (berries && k == 1) + "]"); }

    /** La luz va por zonas: donde funciona, casi todas; en las demás, algún tramo suelto. */
    private boolean lit(int r, int o) { return s.works() ? at(12, r, o) < .9 : at(13, Math.floorDiv(r, 9), o > 0 ? 1 : 0) < .14 && at(12, r, o) < .7; }

    private int side(int o) { return o > 0 ? 1 : 0; }

    private boolean busy(int r, int o) { return Math.abs(r) > H || busy[side(o)][r + H + 1]; }

    private void book(int r, int o, int n) { for (int q = r - n; q <= r + n; q++) if (Math.abs(q) <= H) busy[side(o)][q + H + 1] = true; }

    /* ---------- montaje ---------- */

    private Vox build() {
        int drop = F - P;
        if (3 + drop <= H - 2) for (int sd = -1; sd <= 1; sd += 2) for (int e = -1; e <= 1; e += 2) flights.add(new int[]{sd, e, 3});
        else for (int sd = -1; sd <= 1; sd += 2) flights.add(new int[]{sd, sd, -7});
        for (int[] f : flights) for (int q = 0; q <= drop + 1; q++) book(f[1] * (f[2] + q), f[0], 0);
        platform();
        hall();
        for (int[] f : flights) flight(f[0], f[1], f[2], drop);
        if (h.cross != 0) transfer();
        for (Halt.Mouth o : h.mouths) new MetroMouth(this, o).build();
        furnish();
        Finish.weather(v, r, s.works() ? .35 : .75);
        if (dead) wreck();
        nature();
        seal();
        Finish.connect(v);
        return v;
    }

    /** Rellena la tierra que toca cualquier hueco: sin esto, una cueva o un río entraría por las grietas del derrumbe. */
    private void seal() {
        for (int r = lo; r <= hi; r++) for (int o = -W; o <= W; o++) {
            if (h.cross != 0 && !h.hub && Math.hypot(r - h.cross, o) < 13) continue; // lo cierra la rotonda de la otra línea
            int up = F + 17;
            for (Halt.Mouth b : h.mouths) if (o * b.side() > com.fallencities.plan.City.AVE / 2 && r >= b.u0() - s.u() && r < b.u0() - s.u() + b.w()) up = b.n();
            for (int y = base; y < up; y++) {
                BlockState b = get(r, o, y);
                if (b != null && y >= F && b.is(net.minecraft.world.level.block.Blocks.STONE)) { mix(r, o, y, "cracked_stone_bricks*2,andesite"); continue; } // la piedra lisa parecería roca sin revestir
                if (b == null || b.isSolid()) continue;
                for (Direction d : Direction.values()) {
                    int a = r + (d == du ? 1 : d == du.getOpposite() ? -1 : 0), c = o + (d == dv ? 1 : d == dv.getOpposite() ? -1 : 0), q = y + d.getStepY();
                    if (a < lo || a > hi || c < -W || c > W || q < base || q >= up || get(a, c, q) != null || Math.abs(a) > H + 1 && q < m.y + 8 && Math.abs(c) < 8) continue;
                    mix(a, c, q, Math.abs(c) >= 14 && y > F ? k.wall : MetroTunnel.EARTH);
                }
            }
        }
    }

    /** Altura del techo sobre la vía según la distancia al eje. */
    private int ceil(int a) {
        return m.y + switch (h.style) {
            case 0 -> 8 + (int) Math.round(5 * Math.sqrt(Math.max(0, 1 - a * a / 210.0)));
            case 1 -> 11;
            case 2 -> a < 9 ? 9 + (int) Math.round(4 * Math.sqrt(1 - a * a / 81.0)) : a == 9 || a > 13 ? 9 : 9 + (int) Math.round(2.2 * Math.sqrt(Math.max(0, 1 - (a - 11.5) * (a - 11.5) / 6.5)));
            default -> 8 + (int) Math.round(5 * (1 - Math.pow(a / 14.0, 2.6)));
        };
    }

    private boolean column(int r, int a) { return switch (h.style) { case 0 -> false; case 1 -> (a == 9 || a == 0) && Math.floorMod(r, 8) == 0; case 2 -> (a == 9 || a == 0) && Math.floorMod(r, 7) == 0; default -> a == 13 && Math.floorMod(r, 8) == 0; }; }

    private void platform() {
        int y = m.y;
        for (int r = -H - 1; r <= H + 1; r++) for (int o = -15; o <= 15; o++) {
            int a = Math.abs(o), top = ceil(Math.min(a, 14)), high = Math.max(top, ceil(Math.max(0, a - 1)));
            boolean end = Math.abs(r) == H + 1;
            if (end) {
                for (int q = y - 2; q <= high + 1; q++) if (a <= 6 && q >= y && q <= y + 6) set(r, o, q, q == y && a == 6 ? B.s("stone_brick_slab") : B.AIR); else mix(r, o, q, q == y + 7 && a <= 6 || a == 7 && q >= y && q <= y + 7 ? k.rib : q < y ? "stone_bricks" : k.wall);
                continue;
            }
            if (a == 15) { fill(r, o, y - 1, high + 1, "stone_bricks*3,stone"); continue; }
            if (a == 14) {
                for (int q = y - 1; q <= high + 1; q++) mix(r, o, q, q <= P + 1 ? k.low : q == P + 5 ? line + "_concrete" : k.wall);
                continue;
            }
            set(r, o, y - 2, "stone");
            mix(r, o, y - 1, "andesite*3,tuff*3,cobblestone");
            air(r, o, y, top - 1);
            fill(r, o, top, high + 1, k.ceil);
            if (a >= 6) {
                for (int q = y - 1; q <= y + 1; q++) set(r, o, q, a == 6 && q == y + 1 ? k.rib : "stone_bricks");
                if (a == 6) set(r, o, P, "smooth_stone"); else if (a == 7) set(r, o, P, "yellow_concrete");
                else if (a == 8 || a == 13 || Math.floorMod(r, 8) == 0 && h.style != 0 || h.style == 0 && Math.floorMod(r + o, 6) == 0) set(r, o, P, k.floor2); else mix(r, o, P, k.floor);
            }
            // costillas, vigas y luces
            int f = Math.floorMod(r, 8);
            switch (h.style) {
                case 0 -> {
                    if (f == 0) set(r, o, top, k.rib);
                    if (f == 4 && (a == 3 || a == 10) || f == 3 && a == 3) set(r, o, top, lit(r, o) ? k.lamp : k.dark);
                    if (a == 13 && f == 0) fill(r, o, P + 1, top - 1, k.rib);
                }
                case 1 -> {
                    if (f == 0) { set(r, o, top - 1, k.rib); if (a == 8 || a == 10 || a == 1) set(r, o, top - 2, "polished_deepslate_slab[type=top]"); }
                    else if (a == 9) set(r, o, top - 1, k.rib);
                    if ((a == 7 || a == 11) && f > 1 && f < 7) set(r, o, top, lit(r / 8 * 8, o) ? k.lamp : k.dark);
                    if (a == 4 && f > 2 && f < 6) set(r, o, top, lit(r / 8 * 8, o) ? k.lamp : k.dark);
                }
                case 2 -> {
                    int g = Math.floorMod(r, 7);
                    if (g == 0) set(r, o, top, k.rib);
                    if (a == 9) { // arcos entre columnas
                        int d = Math.min(g, 7 - g);
                        if (g != 0) { set(r, o, top - 1, k.rib); if (d == 1) { set(r, o, top - 2, k.rib); set(r, o, top - 3, B.set(B.f("stone_brick_stairs", g == 1 ? du.getOpposite() : du), "half", "top")); } else if (d == 2) set(r, o, top - 2, B.set(B.f("stone_brick_stairs", g == 2 ? du.getOpposite() : du), "half", "top")); }
                    }
                    if (g == 3 && (a == 11 || a == 5)) { set(r, o, top - 1, "chain"); set(r, o, top - 2, lit(r, o) ? "lantern[hanging=true]" : a == 5 ? "chain" : "redstone_lamp"); }
                }
                default -> {
                    boolean bar = a % 3 == 0 || Math.floorMod(r, 4) == 0;
                    if (bar && a < 13) set(r, o, top, k.rib); else if (a < 13) set(r, o, top, lit(Math.floorDiv(r, 4), o / 3) ? k.lamp : k.dark);
                }
            }
            if (column(r, a) && (a != 13 || !busy(r, o))) for (int q = a == 0 ? y : P + 1; q < top; q++) set(r, o, q, q == P + 1 || q == top - 1 || q == y ? k.cap : q == P + 5 ? line + "_concrete" : k.col);
        }
        // paneles de anuncios y nombre de la estación en la pared
        for (int o = -14; o <= 14; o += 28) for (int c = -32; c <= 32; c += 8) {
            if (Math.floorMod(c, 16) == 0) { String t = r.pick("orange", "light_blue", "lime", "magenta", "white", "yellow"); for (int q = c + 2; q <= c + 6; q++) for (int y0 = P + 2; y0 <= P + 4; y0++) set(q, o, y0, q == c + 2 || q == c + 6 ? k.rib : r.chance(.8) ? (y0 == P + 3 && q == c + 4 ? "white" : t) + (r.chance(.3) ? "_terracotta" : "_concrete") : "gray_concrete"); }
        }
    }

    /* ---------- vestíbulo ---------- */

    private boolean arm(int d) { for (Halt.Mouth o : h.mouths) if ((o.f2() - s.u()) * d > 0) return true; return h.cross * d > 0; }

    /** Hasta dónde llega el vestíbulo en un sentido. */
    private int reach(int d) {
        int n = arm(d) ? 23 : 12;
        for (Halt.Mouth o : h.mouths) { int e = (o.f2() - s.u()) * d; if (e > 0) n = Math.max(n, Math.max(e, e + (d > 0 ? o.fw2() - 1 : 0)) + 3); }
        return h.cross * d > 0 ? Math.min(n, Math.abs(h.cross) - 16) : n;
    }

    private void hall() {
        int a0 = -reach(-1), a1 = reach(1);
        for (int r = a0 - 1; r <= a1 + 1; r++) for (int o = -15; o <= 15; o++) {
            int a = Math.abs(o);
            boolean end = r < a0 || r > a1;
            if (a >= 14 || end) { for (int q = F - 1; q <= F + 7; q++) mix(r, o, q, a == 15 ? "stone_bricks*3,stone" : q <= F + 1 ? k.low : q == F + 5 ? line + "_concrete" : k.wall); continue; }
            set(r, o, F - 1, "stone");
            if (a == 5 || a == 13 || Math.floorMod(r, 6) == 0) set(r, o, F, k.floor2); else mix(r, o, F, k.floor);
            air(r, o, F + 1, F + 5);
            int g = Math.floorMod(r, 6);
            set(r, o, F + 6, g == 0 ? B.s(k.rib) : B.mix(k.ceil).at(seed, r, F, o));
            set(r, o, F + 7, "stone_bricks");
            if (g >= 2 && g <= 4 && (a == 2 || a == 9)) set(r, o, F + 6, lit(Math.floorDiv(r, 6) * 3, o) ? k.lamp : k.dark);
            if (g == 0 && a == 5) for (int q = F + 1; q <= F + 5; q++) set(r, o, q, q == F + 1 || q == F + 5 ? k.cap : q == F + 4 ? line + "_concrete" : k.col);
        }
        for (int d = -1; d <= 1; d += 2) if (arm(d)) gates(d * 12, d);
    }

    /** Fila de tornos: máquinas con paso entre ellas. */
    private void gates(int r, int d) {
        for (int o = -13; o <= 13; o++) {
            if (!empty(r, o, F + 1) || Math.abs(o) <= 2) continue; // en el centro, el paso ancho
            if (Math.floorMod(o, 2) == 0) {
                set(r, o, F + 1, "polished_andesite");
                set(r, o, F + 2, at(21, r, o) < .85 ? "smooth_stone_slab" : "air");
                if (empty(r + d, o, F + 1)) set(r + d, o, F + 1, B.f("polished_andesite_stairs", d > 0 ? du.getOpposite() : du));
            } else if (at(22, r, o) < .8) set(r, o, F + 1, B.set(B.f("spruce_fence_gate", du), "open", String.valueOf(at(23, r, o) < .6)));
        }
        for (int o = -9; o <= 9; o += 18) if (empty(r + d, o, F + 4)) { set(r, o, F + 5, k.rib); set(r, o, F + 4, k.rib); sign(r + d, o, F + 4, d > 0 ? du : du.getOpposite(), "", "ANDENES", s.name(), ""); sign(r - d, o, F + 4, d > 0 ? du.getOpposite() : du, "", "SALIDA", "", ""); }
    }

    /** Escalera del vestíbulo al andén, pegada a la pared. */
    private void flight(int side, int e, int from, int drop) {
        Direction up = e > 0 ? du.getOpposite() : du;
        for (int n = 0; n < drop; n++) {
            int r = e * (from + n), q = F - n;
            for (int a = 9; a <= 14; a++) {
                int o = a * side;
                if (a == 9 || a == 14) {
                    for (int y = Math.max(P + 1, q - 2); y <= Math.min(F - 1, q + 7); y++) if (y >= ceil(a) || a == 14 && y > P) mix(r, o, y, k.wall);
                    if (a == 14) { for (int y = q - 1; y <= Math.min(F, q + 6); y++) if (y >= ceil(14)) mix(r, 15 * side, y, "stone_bricks"); continue; }
                    if (q < ceil(9)) { for (int y = Math.max(P + 1, q - 1); y <= q; y++) set(r, o, y, k.rib); if (empty(r, o, q + 1)) set(r, o, q + 1, k.fence); }
                    if (n <= 5) set(r, o, F + 1, k.fence);
                    continue;
                }
                for (int y = q - 1; y >= (q - P <= 4 ? P + 1 : q - 2); y--) if (y > P) set(r, o, y, "stone_bricks");
                set(r, o, q, B.f("stone_brick_stairs", up));
                for (int y = q + 1; y <= Math.min(F + 5, q + 5); y++) set(r, o, y, B.AIR);
                if (q + 6 < F) for (int y = q + 6; y <= q + 7; y++) if (y >= ceil(a) && y < F) mix(r, o, y, k.ceil);
                if (n % 6 == 5 && a == 11 && q + 6 < F && q + 5 >= ceil(a)) set(r, o, q + 6, lit(r, o) ? k.lamp : k.dark);
            }
        }
        for (int a = 9; a <= 13; a++) set(e * (from + 6), a * side, F + 1, k.fence); // cierre del hueco
        // apoyo bajo la parte alta
        for (int n = 4; n < drop - 5; n += 6) { int r = e * (from + n), q = F - n - 3; if (q <= ceil(10)) for (int a = 10; a <= 13; a += 3) for (int y = P + 1; y <= q; y++) if (empty(r, a * side, y)) set(r, a * side, y, k.col); }
    }

    /** Pasillo hasta la rotonda bajo el cruce, donde se encuentran las dos líneas. */
    private void transfer() {
        int d = Integer.signum(h.cross), from = d * (reach(d) + 1), R = 10;
        if (h.hub) for (int r = h.cross - R - 1; r <= h.cross + R + 1; r++) for (int o = -R - 1; o <= R + 1; o++) {
            double c = Math.hypot(r - h.cross, o);
            if (c > R + 1.3) continue;
            if (c > R + .2) { for (int q = F - 1; q <= F + 7; q++) mix(r, o, q, q == F + 5 ? line + "_concrete" : k.wall); continue; }
            set(r, o, F - 1, "stone");
            if ((int) (c + .5) % 4 == 0) set(r, o, F, k.floor2); else mix(r, o, F, k.floor);
            air(r, o, F + 1, F + 5);
            mix(r, o, F + 6, k.ceil); set(r, o, F + 7, "stone_bricks");
            int g = (int) Math.round(c);
            if (g == 6 && Math.floorMod(r + o, 2) == 0) set(r, o, F + 6, lit(r, o) ? k.lamp : k.dark);
            if (c > 2.4 && c < 3.4) { set(r, o, F + 1, k.rib); set(r, o, F + 2, theme == Theme.DRY ? "dead_bush" : at(30, r, o) < .5 ? "azalea_leaves[persistent=true]" : "fern"); if (theme != Theme.DRY) set(r, o, F + 1, "moss_block"); else set(r, o, F + 1, "coarse_dirt"); }
            else if (c <= 2.4) for (int q = F + 1; q <= F + 5; q++) set(r, o, q, q == F + 4 ? line + "_concrete" : k.col);
        }
        if (h.hub) for (int q = 0; q < 4; q++) { int a = q % 2 == 0 ? 0 : q == 1 ? 3 : -3, b = q % 2 == 1 ? 0 : q == 0 ? 3 : -3; sign(h.cross + a, b, F + 4, q == 0 ? dv : q == 2 ? dv.getOpposite() : q == 1 ? du : du.getOpposite(), "TRANSBORDO", s.name(), "Lineas 1 y 2", ""); }
        for (int r = from; r != h.cross - d * (R - 1); r += d) for (int o = -5; o <= 5; o++) {
            int a = Math.abs(o);
            boolean ring = Math.abs(r - h.cross) <= R + 1;
            if (a == 5) { if (!ring || Math.hypot(r - h.cross, o) > R + .2) for (int q = F - 1; q <= F + 7; q++) mix(r, o, q, q == F + 5 ? line + "_concrete" : q <= F + 1 ? k.low : k.wall); continue; }
            set(r, o, F - 1, "stone"); mix(r, o, F, a == 0 ? k.floor2 : k.floor);
            air(r, o, F + 1, F + 5);
            set(r, o, F + 6, Math.floorMod(r, 6) == 3 && a <= 1 ? B.s(lit(r, o) ? k.lamp : k.dark) : B.mix(k.ceil).at(seed, r, F, o));
            set(r, o, F + 7, "stone_bricks");
        }
    }

    /* ---------- muebles ---------- */

    private void furnish() {
        // andenes: bancos, papeleras, máquinas, carteles y restos
        for (int sd = -1; sd <= 1; sd += 2) {
            for (int r = -H + 2; r <= H - 2; r++) {
                int o = 13 * sd, g = Math.floorMod(r, 8);
                if (busy(r, o)) continue;
                boolean gap = empty(r, o, P + 1);
                if ((g == 3 || g == 4 || g == 5) && gap && Math.floorMod(r, 16) < 8) set(r, o, P + 1, B.f("another_furniture:spruce_bench|spruce_stairs", another() ? out(-sd) : out(sd)));
                else if (g == 6 && gap && Math.floorMod(r, 16) < 8) set(r, o, P + 1, "cauldron");
                else if (g == 4 && gap) vending(r, o, P + 1, out(-sd));
            }
            for (int r = -28; r <= 28; r += 14) if (!busy(r, sd) && empty(r, 13 * sd, P + 4)) sign(r, 13 * sd, P + 4, out(-sd), "", s.name(), r == 0 && s.works() ? "Tren en servicio" : "", "");
            for (int r = -24; r <= 24; r += 16) { // letrero colgado sobre el andén
                int c = ceil(7);
                for (int q = P + 6; q < c; q++) set(r, 7 * sd, q, "chain");
                for (int q = -1; q <= 1; q++) set(r + q, 7 * sd, P + 5, q == 0 ? line + "_concrete" : "black_concrete");
                if (empty(r, 8 * sd, P + 5)) sign(r, 8 * sd, P + 5, out(sd), s.name(), "Linea " + (m.number + 1), "", "");
            }
            for (int t = 0; t < 5; t++) { int r = this.r.i(-H + 3, H - 3), o = sd * this.r.i(9, 12); if (!busy(r, o) && empty(r, o, P + 1) && solid(r, o, P)) barrel(r, o, P + 1, "metro"); }
            if (!s.works()) for (int t = 0; t < 2; t++) { int r = this.r.i(-H + 4, H - 4), o = sd * this.r.i(10, 12); if (!busy(r, o) && empty(r, o, P + 1) && this.r.chance(.7)) spawner(r, o, P + 1, this.r.chance(.4) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); }
        }
        if (s.works()) camp();
        // vestíbulo: taquilla, quiosco, planos y máquinas junto a las paredes
        for (int d = -1; d <= 1; d += 2) if (arm(d) && reach(d) >= 25) booth(d * 21, d, d > 0);
        int a0 = -reach(-1), a1 = reach(1);
        for (int sd = -1; sd <= 1; sd += 2) for (int r = a0 + 1; r < a1; r++) {
            int g = Math.floorMod(r, 12);
            if (near(r, sd)) continue;
            if (g == 3) vending(r, 13 * sd, F + 1, out(-sd));
            else if (g >= 6 && g <= 10 && Math.abs(r) > 10) for (int q = F + 2; q <= F + 4; q++) set(r, 14 * sd, q, g == 6 || g == 10 ? k.rib : q == F + 3 ? MetroGen.COLORS[Math.floorMod(m.number + (int) (m.city.seed & 7), 6)] + "_concrete" : g == 8 ? "light_blue_concrete" : "white_concrete");
            else if ((g == 0 || g == 1) && Math.abs(r) > 13) set(r, 13 * sd, F + 1, B.f("another_furniture:spruce_bench|spruce_stairs", another() ? out(-sd) : out(sd)));
        }
        for (int t = 0; t < 4; t++) { int r = this.r.i(a0 + 1, a1 - 1), o = this.r.pick(-1, 1) * 13; if (Math.abs(r) > 13 && empty(r, o, F + 1) && solid(r, o, F) && !near(r, o)) barrel(r, o, F + 1, "metro"); }
        if (!s.works() && this.r.chance(.7)) { int r = this.r.pick(-1, 1) * this.r.i(5, 8); if (empty(r, 0, F + 1)) spawner(r, 0, F + 1, Mobs.Kind.WALKERS); }
    }

    private static boolean another() { return B.exists("another_furniture:spruce_bench"); }

    /** ¿Hay una escalera o una boca en esa pared del vestíbulo? */
    private boolean near(int r, int sd) {
        for (int[] f : flights) if (f[0] == Integer.signum(sd)) for (int n = -2; n <= 7; n++) if (f[1] * (f[2] + n) == r) return true;
        for (Halt.Mouth o : h.mouths) if (o.side() == Integer.signum(sd) && r >= o.f2() - s.u() - 2 && r <= o.f2() - s.u() + o.fw2() + 1) return true;
        return false;
    }

    private void vending(int r, int o, int y, Direction f) {
        String c = this.r.pick("red", "blue", "light_blue", "green", "yellow");
        set(r, o, y, c + "_concrete");
        set(r, o, y + 1, this.r.chance(.6) ? c + "_stained_glass" : "gray_stained_glass");
        set(r, o, y + 2, c + "_concrete");
        if (this.r.chance(.35)) barrel(r, o, y, "metro");
    }

    /** Taquilla o quiosco en medio del vestíbulo. */
    private void booth(int c, int d, boolean tickets) {
        for (int r = c - 2; r <= c + 2; r++) for (int o = -3; o <= 3; o++) {
            boolean edge = Math.abs(r - c) == 2 || Math.abs(o) == 3, corner = Math.abs(r - c) == 2 && Math.abs(o) == 3, door = o == 3 && r == c;
            for (int q = F + 1; q <= F + 5; q++) {
                String b = q >= F + 4 ? (q == F + 4 && edge ? line + "_concrete" : q == F + 5 ? k.rib : "air") : !edge ? "air" : corner ? k.rib : door && q < F + 3 ? "air" : q == F + 1 ? "spruce_planks" : at(33, r * 7 + q, o) < .7 ? "glass" : "air";
                set(r, o, q, b);
            }
        }
        set(c, -2, F + 1, "spruce_stairs[half=top]"); set(c - 1, -2, F + 1, "spruce_stairs[half=top]"); set(c + 1, -2, F + 1, "spruce_stairs[half=top]");
        barrel(c - 1, 2, F + 1, tickets ? "metro" : "camp"); if (r.chance(.6)) barrel(c + 1, 2, F + 1, "metro");
        set(c, 0, F + 4, lit(c, 0) ? k.lamp : k.dark);
        sign(c, -4, F + 4, out(-1), "", tickets ? "BILLETES" : "PRENSA", "", ""); sign(c, 4, F + 4, out(1), "", tickets ? "BILLETES" : "PRENSA", "", "");
    }

    /** Refugio de supervivientes en la estación que funciona. */
    private void camp() {
        int c = 99, sd = 1;
        for (int q = 0; q < 2 && c == 99; q++) for (int a = H - 6; a >= 8 && c == 99; a--) for (int e = 1; e >= -1; e -= 2) { boolean ok = true; for (int t = -5; t <= 5; t++) ok &= !busy(e * a + t, q == 0 ? 1 : -1); if (ok) { c = e * a; sd = q == 0 ? 1 : -1; break; } }
        if (c == 99) return;
        for (int t = -5; t <= 5; t++) for (int a = 9; a <= 13; a++) if (!column(c + t, a)) air(c + t, a * sd, P + 1, P + 4);
        book(c, sd, 5);
        for (int t = -5; t <= 5; t++) if (at(41, t, 0) < .8 && t != 0) { set(c + t, 9 * sd, P + 1, at(42, t, 0) < .5 ? "spruce_planks" : "barrel[facing=up]"); if (at(43, t, 0) < .5) set(c + t, 9 * sd, P + 2, "spruce_fence"); }
        set(c, 11 * sd, P + 1, "campfire[lit=true]");
        String[] w = {"white", "light_gray", "brown"};
        for (int e = -1; e <= 1; e += 2) { // dos tiendas de lona
            int b = c + e * 3;
            for (int a = 12; a <= 13; a++) { set(b, a * sd, P + 1, B.set(B.f("red_bed", out(sd)), "part", a == 12 ? "foot" : "head")); set(b - 1, a * sd, P + 1, w[e + 1] + "_wool"); set(b + 1, a * sd, P + 1, w[e + 1] + "_wool"); set(b, a * sd, P + 2, w[e + 1] + "_wool"); }
        }
        barrel(c - 1, 13 * sd, P + 1, "camp"); barrel(c, 13 * sd, P + 1, "medicine"); set(c + 1, 13 * sd, P + 1, "crafting_table"); set(c, 13 * sd, P + 2, "lantern");
    }

    /* ---------- ruina y naturaleza ---------- */

    /** Techo hundido y escombros en una esquina del andén, y vías inundadas. Nunca tapa las escaleras ni el hueco del tren. */
    private void wreck() {
        double k = FCConfig.RUIN.get();
        boolean open = !m.crossed(s.u(), H + 12);
        for (int t = 0; t < 2; t++) {
            if (!r.chance(.75 * k)) continue;
            int c = 99, sd = r.pick(-1, 1);
            for (int n = 0; n < 12 && c == 99; n++) { int q = r.i(-H + 7, H - 7); boolean ok = true; for (int a = -6; a <= 6; a++) ok &= !busy(q + a, sd); if (ok) c = q; }
            if (c == 99) continue;
            int oc = sd * r.i(7, 11);
            for (int r = c - 8; r <= c + 8; r++) for (int o = -13; o <= 13; o++) {
                double e = Math.hypot((r - c) / 7.0, (o - oc) / 6.0) + (Noise.n2(seed ^ 0x61, r / 3.0, o / 3.0) - .5) * .5;
                if (e > 1 || Math.abs(r) > H) continue;
                int a = Math.abs(o), y = a >= 6 ? P + 1 : m.y, top = ceil(a), n = a < 7 ? 0 : Math.min(a - 6, (int) Math.round((1 - e * e) * 4)); // baja hacia el borde y no llega a las vías
                for (int q = 0; q < n; q++) if (y + q < top - 2) mix(r, o, y + q, MetroTunnel.RUBBLE);
                if (n > 0 && empty(r, o, y + n) && at(51, r, o) < .5) mix(r, o, y + n, MetroTunnel.RUBBLE_SLAB);
                if (e < .75 && open) { int up = (int) Math.round((.75 - e) * 4); for (int q = top - 2; q <= Math.max(top, ceil(Math.max(0, a - 1))) + 1; q++) if (q <= top + up - 1) { if (q < m.y + 13) set(r, o, q, B.AIR); } else mix(r, o, q, MetroTunnel.EARTH); }
                else if (e < .9 && at(52, r, o) < .3) set(r, o, top, "createdeco:industrial_iron_bars|iron_bars");
            }
        }
        if (r.chance(.4 * k)) for (int q = -H; q <= H; q++) for (int o = -5; o <= 5; o++) { // vías inundadas
            if (Noise.n2(seed ^ 0x62, q / 14.0, 1) < .35 || !empty(q, o, m.y) && !column(q, Math.abs(o))) continue;
            set(q, o, m.y - 1, "water"); set(q, o, m.y - 2, at(53, q, o) < .5 ? "mud" : "gravel"); set(q, o, m.y - 3, "stone");
        }
    }

    /** Hierba, flores, musgo y enredaderas por zonas; también algo en la estación que funciona. */
    private void nature() {
        double g = Math.min(1.3, Math.max(.35, theme.green)) * FCConfig.GREEN.get() * (s.works() ? .35 : dead ? 1.05 : .75);
        for (int lvl = 0; lvl < 2; lvl++) for (int r = lo; r <= hi; r++) for (int o = -14; o <= 14; o++) {
            int a = Math.abs(o), y = lvl == 0 ? P : F;
            if (lvl == 0 && (a < 7 || Math.abs(r) > H)) continue; // ni en el borde: caería sobre los trenes
            double n = Noise.fbm(seed ^ 0x71 + lvl, r * .11, o * .13), e = at(61 + lvl, r, o);
            boolean wild = n > .78 - .26 * g;
            if (solid(r, o, y) && empty(r, o, y + 1) && get(r, o, y + 1) != null && a > 7 - lvl * 7) {
                if (wild) {
                    set(r, o, y, e < .7 ? "grass_block" : e < .9 ? "moss_block" : "rooted_dirt");
                    if (e < .42) set(r, o, y + 1, "short_grass");
                    else if (e < .5) set(r, o, y + 1, "fern");
                    else if (e < .56) { if (empty(r, o, y + 2)) { set(r, o, y + 1, "tall_grass[half=lower]"); set(r, o, y + 2, "tall_grass[half=upper]"); } }
                    else if (e < .62) set(r, o, y + 1, this.r.pick("poppy", "dandelion", "oxeye_daisy", "azure_bluet", "cornflower"));
                    else if (e < .67 && (lvl == 0 ? a == 13 && !busy(r, o) : a == 13 && Math.abs(r) > 13 && !near(r, o))) set(r, o, y + 1, theme == Theme.COLD ? "spruce_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
                } else if (n > .7 - .26 * g && e < .3) set(r, o, y + 1, "moss_carpet");
                else if (e > .994 && !s.works()) set(r, o, y + 1, "brown_mushroom");
            }
            // enredaderas: por las paredes y colgando del techo
            if (theme != Theme.DRY && n > .66 - .24 * g) {
                int top = y + 1;
                while (top < y + 16 && get(r, o, top) != null && !solid(r, o, top)) top++;
                if (solid(r, o, top) && top - y > 4 && empty(r, o, top - 1) && get(r, o, top - 1) != null && e > .9) hang((x, q, z, b) -> { if (empty(x, z, q) && q > y + 2) set(x, z, q, b); }, r, top - 1, o, 1 + (int) (at(64, r, o) * 5), at(65, r, o) < .25);
                for (Direction d : new Direction[]{du, du.getOpposite(), dv, dv.getOpposite()}) {
                    int x = r + (d == du ? 1 : d == du.getOpposite() ? -1 : 0), z = o + (d == dv ? 1 : d == dv.getOpposite() ? -1 : 0);
                    if (at(66 + d.ordinal(), r, o) > .55) continue;
                    for (int q = y + 2 + (int) (e * 2); q < y + 9; q++) if (get(r, o, q) != null && empty(r, o, q) && solid(x, z, q)) set(r, o, q, "vine[" + d.getName() + "=true]");
                }
            }
        }
        // agua que gotea
        if (dead) for (int t = 0; t < 14; t++) { int q = r.i(-H, H), o = r.i(-12, 12), c = ceil(Math.abs(o)); if (solid(q, o, c) && empty(q, o, c - 1)) { set(q, o, c, "dripstone_block"); set(q, o, c - 1, "pointed_dripstone[vertical_direction=down,thickness=tip]"); } }
    }
}
