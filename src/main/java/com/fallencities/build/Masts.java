package com.fallencities.build;

import com.fallencities.cable.Link;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Torres de telecomunicaciones, su recinto y las antenas de las azoteas. Todo depende solo de la semilla que se le pasa. */
public final class Masts {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final Direction[] SIDES = {E, W, S, N};

    /** Autosoportada, mástil con vientos, monoposte, partida por la mitad y caída a lo largo. */
    public enum Kind { LATTICE, GUYED, POLE, SNAPPED, FALLEN }

    /** Recinto de la torre: medidas y centro de la torre, con el frente al norte. La caseta queda al oeste y la torre cae al este. */
    public static final int CW = 29, CD = 23, CX = 17, CZ = 11;

    private static final String RED = "red_concrete*9,red_terracotta*2", WHITE = "white_concrete*9,calcite*2,white_terracotta", GRAY = "light_gray_concrete*8,andesite,light_gray_terracotta",
            RUST = "terracotta*2,granite*3,waxed_exposed_copper*2,brown_terracotta,waxed_weathered_copper", CORE = "waxed_exposed_copper_grate", THIN_RED = "mangrove_fence", THIN_WHITE = "birch_fence", THIN_RUST = "acacia_fence",
            FLOOR = "createdeco:industrial_iron_catwalk|iron_trapdoor[half=top]", RAIL = "createdeco:industrial_iron_catwalk_railing|iron_bars", BARS = "createdeco:industrial_iron_bars|iron_bars",
            LAMP_ON = "createdeco:red_industrial_iron_lamp[facing=up,inverted=true,lit=true]|redstone_torch", LAMP_OFF = "createdeco:red_industrial_iron_lamp[facing=up]|redstone_torch[lit=false]";

    private Masts() {}

    /* ---------- torre ---------- */

    /** Sobre suelo llano. */
    public static void draw(Pen p, Kind kind, int cx, int g, int cz, int h, int fx, int fz, long seed) { draw(p, kind, cx, g, cz, h, fx, fz, seed, (x, z) -> g); }

    /**
     * Dibuja la torre con centro en (cx,cz) sobre el suelo g y h bloques de alto. (fx,fz) = hacia dónde cae.
     * stay = suelo previsto en (x,z), igual para todos los chunks: ahí van los anclajes de los vientos.
     */
    public static void draw(Pen p, Kind kind, int cx, int g, int cz, int h, int fx, int fz, long seed, java.util.function.IntBinaryOperator stay) {
        Art a = new Art(p, cx, g, cz, h, fx, fz, seed);
        switch (kind) {
            case LATTICE -> { boolean even = h < 74 && a.r.fork(9).chance(.3); a.lattice(even ? 2 : base(h), 3, true, even); }
            case GUYED -> { a.lattice(1, 3, true, false); a.guys(stay); }
            case POLE -> a.pole();
            case SNAPPED -> a.broken(base(h), .42 + a.r.d() * .16);
            case FALLEN -> a.broken(base(h), .05);
        }
    }

    /** Distancia de la torre a los anclajes lejanos de sus vientos. */
    public static int far(int h) { return Math.max(16, Math.min(30, h * 2 / 5)); }

    /** Medio ancho de la base según la altura. */
    public static int base(int h) { return h < 24 ? 1 : h < 40 ? 2 : h < 50 ? 4 : h < 62 ? 5 : h < 75 ? 6 : 7; }

    private static final class Art {
        final Pen p;
        final int cx, g, cz, h, fx, fz;
        final long seed;
        final Rand r;
        final double rust;
        final boolean light;
        /** Medio ancho a cada altura. */
        final int[] q;
        /** Rotura: altura del corte (0 = entera) y qué mitad se está dibujando. */
        double cut;
        boolean lying;
        /** En una azotea no pisa lo que ya hay. */
        boolean gentle;
        /** Alturas con plataforma. */
        final java.util.Set<Integer> decks = new java.util.HashSet<>();
        int from;

        Art(Pen p, int cx, int g, int cz, int h, int fx, int fz, long seed) {
            this.p = p; this.cx = cx; this.g = g; this.cz = cz; this.h = h; this.fx = fx; this.fz = fz; this.seed = seed;
            r = new Rand(seed);
            rust = r.d(.12, .5);
            light = r.chance(.3);
            q = new int[h + 8];
        }

        /** a = este-oeste, b = norte-sur, k = altura sobre el suelo. */
        void put(int a, int k, int b, BlockState s) {
            if (cut > 0) {
                double c = cut + (Rand.at(seed ^ 0xC7, a >> 1, b >> 1) - .5) * 7;
                if (lying ? k < c : k > c) return;
            }
            if (!lying) { if (gentle) p.soft(cx + a, g + k, cz + b, s); else p.set(cx + a, g + k, cz + b, s); return; }
            // tumbada: la altura pasa a ser distancia y el fondo, altura; cada columna se apoya en su suelo
            int piece = k / 21, off = (int) Math.round((Rand.at(seed ^ 0x51, piece, 1) - .5) * 4.6), d = from + k - (int) cut;
            if (k % 21 < 2 && Rand.at(seed ^ 0x52, a, k, b) < .75) return;
            int x = cx + fx * d - fz * (a + off), z = cz + fz * d + fx * (a + off);
            if (!p.in(x, z)) return;
            int t = p.top(x, z), y = t + b + q[Math.max(0, Math.min(k, q.length - 1))];
            if (y < t) return;
            for (var pr : s.getProperties()) {
                if (pr.getName().equals("facing") && s.is(net.minecraft.world.level.block.Blocks.LIGHTNING_ROD)) { s = B.f("lightning_rod", Direction.fromDelta(fx, 0, fz)); break; }
                if (pr.getName().equals("half")) return;
            }
            p.set(x, y, z, s);
        }

        void put(int a, int k, int b, String s) { put(a, k, b, B.s(s)); }

        /** Piezas que tumbadas no tienen sentido: escaleras, suelos de rejilla y barandillas. */
        void fit(int a, int k, int b, BlockState s) { if (!lying) put(a, k, b, s); else if (Rand.at(seed ^ 0x53, a, k, b) < .35) put(a, k, b, BARS); }

        /** Pintura de balizamiento: franjas rojas y blancas, comidas por el óxido. */
        BlockState paint(int a, int k, int b) {
            return B.mix(rusty(a, k, b) ? RUST : red(k) ? RED : WHITE).at(seed, a, k, b);
        }

        boolean red(int k) { return (h - k) / (gentle ? 5 : Math.max(8, Math.min(12, h / 8))) % 2 == 0; }

        boolean rusty(int a, int k, int b) { return Noise.n3(seed ^ 0x77, a * .35, k * .16, b * .35) * .75 + Rand.at(seed ^ 0x78, a, k, b) * .25 < rust * .62; }

        /** Lo mismo en piezas finas, para que la celosía deje ver el cielo. */
        BlockState thin(int a, int k, int b) { return B.s(rusty(a, k, b) ? THIN_RUST : red(k) ? THIN_RED : THIN_WHITE); }

        void ladder(int k0, int k1, int b) { if (!lying) for (int k = k0; k <= k1; k++) put(0, k, b, "ladder[facing=north]"); }

        /* ---------- celosía ---------- */

        /** Torre de medio ancho q0 en la base que se estrecha bloque a bloque hasta el mástil. even = del mismo ancho hasta arriba. */
        void lattice(int q0, int deck, boolean full, boolean even) {
            int mast = Math.max(6, h / 7), H = h - mast, T = (int) (H * .78), k = 0, last = 0;
            for (int j = 0; j < q.length; j++) q[j] = even ? q0 : j >= T ? 1 : 1 + (int) Math.round((q0 - 1) * Math.pow(1 - j / (double) T, 1.15));
            for (int j = 1; j <= H; j++) {
                int i = q[j], n = q[j + 1];
                for (int c = 0; c < 4; c++) {
                    int f = c % 2 == 0 ? -1 : 1, e = c < 2 ? -1 : 1;
                    leg(f * i, j, e * i);
                    // donde la pata se mete hacia dentro, un codo la une con el tramo siguiente
                    if (n < i && j < H) { put(f * n, j, e * i, thin(f * n, j, e * i)); put(f * n, j, e * n, thin(f * n, j, e * n)); }
                }
                put(0, j, 0, CORE);
            }
            while (k < H) {
                int i = q[k];
                if (i == 1) { if (k > 0) ring(1, k); for (int j = k + 3; j < H; j += 3) ring(1, j); break; }
                int e = Math.min(H, k + 2 * i + 1);
                while (e > k + 3 && q[e - 1] == 1) e--;
                if (H - e < 3) e = H;
                brace(k, e);
                ring(q[e], e);
                if (e - last >= 14 && H - e > 8) { deck(q[e], e, q[e] > 3 ? q[e] : q[e] + 2, q[e] <= 3); last = e; }
                k = e;
            }
            if (q[H] == 1) for (int j = last + 16; j < H - 8; j += 16) if (q[j] == 1) { ring(1, j); deck(1, j, 3, true); }
            ring(q[H], H);
            int w = Math.max(deck, q[H] + 1);
            deck(q[H], H, w, true);
            spire(H, mast);
            ladder(1, H + mast / 2, -1);
            if (q0 > 1 && !lying) for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) for (int i = 0; i < 9; i++) { // zapatas
                int x = a * q0 + i % 3 - 1, z = b * q0 + i / 3 - 1;
                if (i != 4) p.set(cx + x, g + 1, cz + z, B.mix("smooth_stone_slab*3,andesite_slab,cobblestone_slab").at(seed, x, 0, z));
            }
            if (full) { dishes(H, q0); sectors(H, w); }
        }

        /** Aspa entre dos alturas en las cuatro caras, siguiendo la inclinación de las patas. */
        void brace(int k0, int k1) {
            for (int k = Math.max(1, k0); k < k1; k++) {
                int i = q[k];
                if (i < 2) continue;
                int o0 = (int) Math.round(i * (2.0 * (k - k0) / (k1 - k0) - 1)), o1 = (int) Math.round(q[k + 1] * (2.0 * (k + 1 - k0) / (k1 - k0) - 1));
                // cada fila llega hasta donde empieza la siguiente: el aspa queda unida, sin postes sueltos
                for (int o = Math.max(Math.min(o0, o1), 1 - i); o <= Math.min(Math.max(o0, o1), i - 1); o++) for (int f = 0; f < 4; f++) for (int m = -1; m <= 1; m += 2) {
                    if (o == 0 && m > 0 || Rand.at(seed ^ 0x62, f * 7 + m, k0) < .05) continue;
                    int u = o * m;
                    if (k < 4 && f == 3 && Math.abs(u) < 2) continue; // paso hacia la escalera
                    for (int j = q[k + 1]; j <= i; j++) { int x = f == 0 ? j : f == 1 ? -j : u, z = f == 2 ? j : f == 3 ? -j : u; if (x != 0 || z != -1) put(x, k, z, thin(x, k, z)); }
                }
            }
        }

        /** Patas macizas mientras la torre es ancha; en la parte estrecha, finas para que se vea el cielo. */
        private void leg(int a, int k, int b) { put(a, k, b, q[k] == 1 ? thin(a, k, b) : paint(a, k, b)); }

        /** Aro de barras finas; en el tramo estrecho deja libre la cara de la escalera. */
        void ring(int i, int k) {
            for (int o = -i; o <= i; o++) for (int f = 0; f < 4; f++) {
                int x = f == 0 ? i : f == 1 ? -i : o, z = f == 2 ? i : f == 3 ? -i : o;
                if (i == 1 && x == 0 && z == -1) continue;
                if (Math.abs(o) < i) put(x, k, z, thin(x, k, z));
            }
        }

        /** Plataforma de rejilla que la escalera atraviesa: dentro de la torre y, si w > i, volada con barandilla. */
        void deck(int i, int k, int w, boolean rail) {
            BlockState fl = B.s(FLOOR);
            if (w > i) decks.add(k);
            for (int a = -w; a <= w; a++) for (int b = -w; b <= w; b++) {
                int m = Math.max(Math.abs(a), Math.abs(b));
                boolean step = Math.abs(a) < 2 && b < 1 && b > -4; // junto a la escalera nunca falta suelo
                if (a == 0 && (b == 0 || b == -1) || m == i && (i > 1 || a != 0) || !step && Rand.at(seed ^ 0x63, a, k, b) < .06) continue;
                if (i > 3 && Math.abs(a) > 1 && Math.abs(b) > 1) continue; // en lo ancho solo hay pasarelas en cruz
                fit(a, k, b, fl);
                if (rail && w > i && m == w && !(a == 0 && b == -2) && Rand.at(seed ^ 0x64, a, k, b) > .1) {
                    BlockState s = B.s(RAIL);
                    if (!s.is(net.minecraft.world.level.block.Blocks.IRON_BARS)) { if (a == w) s = B.set(s, "east", "true"); if (a == -w) s = B.set(s, "west", "true"); if (b == w) s = B.set(s, "south", "true"); if (b == -w) s = B.set(s, "north", "true"); }
                    fit(a, k + 1, b, s);
                }
            }
            if (!lying) for (int c = -1; c <= 1; c += 2) if (rail && w > i) put(c * w, k + 1, c * w, light && Rand.at(seed, k, c) < .7 ? LAMP_ON : LAMP_OFF);
        }

        /** Mástil fino de la punta, con travesaño y varillas. */
        void spire(int H, int mast) {
            int m = H + mast / 2;
            for (int k = H + 1; k <= m; k++) put(0, k, 0, paint(0, k, 0));
            for (int k = m + 1; k <= h; k++) put(0, k, 0, k > h - 3 ? "lightning_rod" : BARS);
            for (int o = -3; o <= 3; o++) if (o != 0) put(o, m + 1, 0, BARS);
            for (int s = -3; s <= 3; s += 6) for (int k = m + 2; k <= m + 5; k++) put(s, k, 0, "lightning_rod");
        }

        /* ---------- antenas ---------- */

        /** Paneles de sector alrededor de la plataforma alta. */
        void sectors(int H, int w) {
            for (Direction d : SIDES) for (int o = -w + 1; o < w; o += 2) {
                if (r.chance(.25)) continue;
                int x = d.getStepX() * (w + 1) + (d.getAxis() == Direction.Axis.X ? 0 : o), z = d.getStepZ() * (w + 1) + (d.getAxis() == Direction.Axis.X ? o : 0);
                int bx = x - d.getStepX(), bz = z - d.getStepZ(); // su soporte, aunque ahí falte rejilla o barandilla
                fit(bx, H, bz, B.s(FLOOR)); fit(bx, H + 1, bz, B.s(BARS));
                for (int k = 1; k <= 3; k++) fit(x, H + k, z, B.f("iron_trapdoor[open=true]", d));
            }
        }

        /** Parábolas en brazos por las caras, sin tocarse entre ellas ni con las plataformas. */
        void dishes(int H, int q0) {
            int[] last = {-9, -9, -9, -9};
            int side = r.i(3);
            for (int k = (int) (H * .3), left = Math.max(4, H / 9); k < H - 4 && left > 0; k++) {
                int f = r.chance(.6) ? side : r.i(q[k] > 1 ? 4 : 3);
                for (int rad = q0 > 2 && k < H * .85 && r.chance(.65) ? 3 : 2; rad > 1; rad--) {
                    boolean busy = k - rad <= last[f] + 1 || k + rad > H - 2;
                    for (int j = k - rad; j <= k + rad; j++) busy |= decks.contains(j);
                    if (busy) continue;
                    last[f] = k + rad;
                    ring(q[k], k);
                    dish(SIDES[f], k, q[k], rad, r.chance(.1));
                    left--; k += r.i(0, 4);
                    break;
                }
            }
        }

        /** Parábola con tambor en la punta de un brazo: disco blanco con la cara gris hacia fuera. lost = solo queda el brazo. */
        void dish(Direction d, int k, int i, int rad, boolean lost) {
            int dx = d.getStepX(), dz = d.getStepZ(), n = rad == 1 ? 1 : 2, near = i + n + 1, far = near + (rad == 1 ? 0 : 1);
            for (int o = i + 1; o <= i + n; o++) put(dx * o, k, dz * o, thin(dx * o, k, dz * o));
            if (rad > 1) put(dx * (i + n), k - 1, dz * (i + n), thin(dx * (i + n), k - 1, dz * (i + n)));
            if (lost) return;
            double lim = rad == 1 ? 2 : rad == 2 ? 5.5 : 10.5, in = rad == 1 ? .5 : rad == 2 ? 2.5 : 5.5;
            for (int u = -rad; u <= rad; u++) for (int v = -rad; v <= rad; v++) {
                double q2 = u * u + v * v;
                if (q2 > lim) continue;
                boolean dirty = Rand.at(seed ^ k, u, v) < rust * .3;
                for (int o = near; o <= far; o++) put(dx * o + dz * u, k + v, dz * o + dx * u, o == far && q2 <= in ? dirty ? "light_gray_terracotta" : "light_gray_concrete" : dirty ? "white_terracotta" : "white_concrete");
            }
        }

        /* ---------- vientos ---------- */

        /** Cables de acero en cruz, de conectores en la torre a anclajes de hormigón; alguno se ha soltado y cuelga. */
        void guys(java.util.function.IntBinaryOperator stay) {
            int H = h - Math.max(6, h / 7), far = far(h), near = far * 3 / 5;
            for (Direction d : SIDES) {
                int dx = d.getStepX(), dz = d.getStepZ(), from = d == N ? 3 : 2;
                for (int R : new int[]{near, far}) {
                    int ax = cx + dx * R, az = cz + dz * R, ay = stay.applyAsInt(ax, az) + 2;
                    java.util.List<Link> in = new java.util.ArrayList<>();
                    for (int l = R == near ? 0 : 1; l < (R == near ? 1 : 3); l++) {
                        int k = (int) (H * (l == 0 ? .36 : l == 1 ? .66 : .95)), tx = cx + dx * from, tz = cz + dz * from;
                        ring(1, k);
                        if (d == N) for (int o = -1; o <= 1; o++) put(o, k, -2, thin(o, k, -2)); // por esa cara sube la escalera
                        Link c = r.chance(.16) ? new Link(0, -r.i(5, k - 4), 0, 0, Link.PLUMB) : new Link(ax - tx, ay - g - k, az - tz, (int) (Math.hypot(R - from, k) * 2.2), Link.WHOLE);
                        if (c.kind() == Link.WHOLE) in.add(c.back());
                        p.set(tx, g + k, tz, B.f("fallencities:cable_connector", d), Link.tag(java.util.List.of(c)));
                    }
                    // la altura prevista puede no ser la del terreno: el dado de hormigón baja hasta él
                    for (int u = -1; u <= 1; u++) for (int o = -1; o <= 1; o++) {
                        int x = ax + u, z = az + o;
                        if (!p.in(x, z)) continue;
                        int t = p.top(x, z);
                        boolean mid = u == 0 && o == 0;
                        for (int y = Math.min(t, ay - 2); y <= ay - 2; y++) p.set(x, y, z, B.s("smooth_stone"));
                        if (mid) p.set(x, ay - 1, z, B.s("polished_andesite"));
                        for (int y = mid ? ay : ay - 1; y <= t; y++) p.set(x, y, z, B.AIR);
                    }
                    if (!in.isEmpty()) p.set(ax, ay, az, B.s("fallencities:cable_connector"), Link.tag(in));
                }
            }
        }

        /* ---------- otras formas ---------- */

        void pole() {
            int mast = Math.max(6, h / 6), H = h - mast;
            for (int k = 1; k <= H; k++) {
                q[k] = 1;
                for (int i = 0; i < 5; i++) { int a = i == 1 ? 1 : i == 2 ? -1 : 0, b = i == 3 ? 1 : i == 4 ? -1 : 0; put(a, k, b, k > H * .55 ? paint(a, k, b) : B.mix(Noise.n3(seed ^ 0x77, a * .4, k * .15, b * .4) < rust * .6 ? RUST : GRAY).at(seed, a, k, b)); }
            }
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (Math.max(Math.abs(a), Math.abs(b)) > 1 && Math.abs(a) + Math.abs(b) < 6 && !(a == 0 && b == -2)) fit(a, H, b, B.s(FLOOR));
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (Math.max(Math.abs(a), Math.abs(b)) == 3 && Math.abs(a) + Math.abs(b) < 6 && Rand.at(seed ^ 0x64, a, b) > .12) {
                BlockState s = B.s(RAIL);
                if (!s.is(net.minecraft.world.level.block.Blocks.IRON_BARS)) { if (a == 3) s = B.set(s, "east", "true"); if (a == -3) s = B.set(s, "west", "true"); if (b == 3) s = B.set(s, "south", "true"); if (b == -3) s = B.set(s, "north", "true"); }
                fit(a, H + 1, b, s);
            }
            put(1, H + 1, 0, light ? LAMP_ON : LAMP_OFF);
            spire(H, mast);
            ladder(1, H, -2);
            sectors(H, 3);
            for (int k = (int) (H * .5), f = r.i(3); k < H - 4; k += r.i(4, 7), f = (f + 1 + r.i(2)) % 3) dish(SIDES[f], k, 1, 2, r.chance(.15));
        }

        /** Partida: lo de abajo queda en pie y lo de arriba, tendido en el suelo hacia (fx,fz). */
        void broken(int q0, double at) {
            cut = Math.max(4, h * at);
            Rand keep = r.fork(1);
            Art top = new Art(p, cx, g, cz, h, fx, fz, seed);
            lattice(q0, 3, true, false);
            top.cut = cut; top.lying = true;
            top.from = at < .1 ? q0 - 1 : q0 + keep.i(3, 6);
            top.lattice(q0, 3, true, false);
            // hierros retorcidos en el corte
            for (int a = -q0; a <= q0; a++) for (int b = -q0; b <= q0; b++) if (Math.max(Math.abs(a), Math.abs(b)) == q[(int) cut] && keep.chance(.3)) p.soft(cx + a, g + (int) cut + keep.i(1, 3), cz + b, B.s(BARS));
        }
    }

    /* ---------- recinto ---------- */

    /** Recinto vallado con caseta de equipos y generador. El hueco de la torre queda libre. */
    public static Vox compound(Rand r, Theme th, double decay) {
        Vox v = new Vox(CW, 9, CD, 1);
        Arch a = new Arch(v, r);
        a.style(r.pick(Arch.CONCRETE), Arch.F_CONCRETE[0]);
        long s = a.seed;
        for (int z = 0; z < CD; z++) for (int x = 0; x < CW; x++) {
            boolean slab = Math.max(Math.abs(x - CX), Math.abs(z - CZ)) <= 8;
            double n = Noise.fbm(s, x * .17, z * .17);
            v.set(x, 1, z, n > .62 && Rand.at(s, x, z) < .8 ? th == Theme.DRY ? B.s("coarse_dirt") : B.s("grass_block") : slab ? B.mix("smooth_stone*7,stone*2,andesite*2,cobblestone").at(s, x, 1, z) : B.mix("gravel*6,coarse_dirt*3,andesite,cobblestone").at(s, x, 1, z));
        }
        // valla: paños que faltan y paños vencidos
        String mesh = "createdeco:industrial_iron_mesh_fence|iron_bars";
        for (int x = 0; x < CW; x++) for (int z = 0; z < CD; z++) {
            if (x > 0 && z > 0 && x < CW - 1 && z < CD - 1 || z == 0 && x >= 9 && x <= 11) continue;
            double n = Noise.n2(s ^ 5, (x + z) * .22, x > z ? 1 : 7);
            if (n > .8) continue;
            boolean post = (x + z) % 6 == 0 || (x == 0 || x == CW - 1) && (z == 0 || z == CD - 1);
            v.set(x, 2, z, post ? "polished_deepslate_wall" : mesh);
            if (n < .66) v.set(x, 3, z, post ? "polished_deepslate_wall" : mesh);
            if (n < .5 && Rand.at(s, x, z) < .7) v.set(x, 4, z, "createdeco:industrial_iron_bars|iron_bars");
        }
        v.set(8, 3, 0, "polished_deepslate_wall"); v.set(12, 3, 0, "polished_deepslate_wall"); v.set(8, 2, 0, "polished_deepslate_wall"); v.set(12, 2, 0, "polished_deepslate_wall");
        // caseta de equipos
        v.walls(2, 1, 3, 7, 5, 9, a.wall, s); a.air(3, 2, 4, 6, 4, 8); v.fill(3, 1, 4, 6, 1, 8, "smooth_stone");
        v.fill(2, 5, 3, 7, 5, 9, a.trim, s);
        for (int x = 1; x <= 8; x++) for (int z = 2; z <= 10; z++) if (x == 1 || x == 8 || z == 2 || z == 10) v.set(x, 5, z, B.set(B.s(a.p.slab()), "type", "top"));
        v.door(7, 2, 6, "iron_door", E, true, false); a.rooms.keepOpen(7, 6);
        v.set(4, 3, 3, "iron_bars"); v.set(5, 3, 3, "iron_bars");
        a.rooms.furnish("server", 3, 4, 6, 8, 2, 3);
        if (v.empty(6, 2, 8)) a.rooms.loot(6, 2, 8, "electronics");
        if (r.chance(.6)) a.rooms.spawner(5, 2, 6, r.chance(.35) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        v.set(3, 6, 5, "createdeco:industrial_iron_hull|iron_block"); v.set(3, 7, 5, B.f("create:encased_fan|iron_trapdoor", Direction.UP)); v.set(6, 6, 8, "lightning_rod"); v.set(6, 7, 8, "lightning_rod");
        a.sign(8, 3, 7, E, "red", false, "PELIGRO", "ALTA TENSION", "NO PASAR");
        // bandeja de cables hasta la torre
        for (int x = 8; x < CX; x++) if (r.chance(.85)) v.set(x, 2, CZ - 2, "polished_deepslate_slab");
        v.set(8, 2, 9, "polished_deepslate_slab");
        // generador y bidones
        v.fill(2, 1, 13, 6, 1, 17, "smooth_stone");
        v.fill(3, 2, 14, 3, 3, 16, "createdeco:industrial_iron_hull|iron_block"); v.fill(4, 2, 14, 4, 2, 16, Energy.WINDING); v.fill(4, 3, 14, 4, 3, 16, "smooth_stone_slab");
        v.set(5, 2, 15, B.f("create:encased_fan|iron_trapdoor[open=true]", E)); v.set(3, 4, 16, BARS); v.set(3, 5, 16, BARS); v.set(4, 3, 14, r.chance(.5) ? "redstone_lamp" : "lever[face=floor]"); v.set(4, 3, 15, Energy.CASING); Energy.insulator(v, 4, 4, 15);
        a.rooms.loot(2, 2, 19, "industrial", Direction.UP);
        if (r.chance(.6)) a.rooms.loot(3, 2, 19, "trash", Direction.UP);
        v.set(2, 2, 20, "barrel[facing=up]"); if (r.chance(.5)) v.set(2, 3, 19, "barrel[facing=up]");
        if (r.chance(.45)) { v.set(8, 2, 18, "campfire[lit=false]"); a.rooms.bed(6, 2, 20, W); a.rooms.loot(8, 2, 20, r.chance(.4) ? "military" : "camp"); }
        Finish.weather(v, r, .45 + decay * .6);
        Finish.overgrow(v, r, (.6 + decay * .7) * com.fallencities.FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    /** Solar de la ciudad con su torre. */
    static Vox telecom(Rand r, int w, int d, double decay, Theme th) {
        int h = r.i(44, 68);
        Vox v = new Vox(w, h + 6, d, 1);
        v.fill(0, 1, 0, w - 1, 1, d - 1, B.mix("gravel*3,coarse_dirt*3,andesite,smooth_stone*2,grass_block*2"), r.next());
        int x = (w - CW) / 2, z = (d - CD) / 2;
        v.paste(compound(r, th, decay), x, 0, z);
        draw(Pen.of(v), r.chance(.72) ? Kind.LATTICE : Kind.POLE, x + CX, 1, z + CZ, h, 1, 0, r.next());
        return v;
    }

    /* ---------- azoteas ---------- */

    /** Antenas sobre una azotea llana. y = primera capa libre; más y mayores cuanto más alto es el edificio. */
    static void roof(Vox v, Rand r, int x0, int z0, int x1, int z1, int y) {
        int H = y - v.g;
        if (H < 11 || x1 - x0 < 5 || z1 - z0 < 5) return;
        if (H >= 30 && r.chance(.62)) {
            int[] o = spot(v, r, x0, z0, x1, z1, y, 3);
            int h = Math.min(r.i(15, 25), v.sy - y - 1);
            if (o != null && h > 12) tower(v, r, o[0] + 1, y, o[1] + 1, h);
        }
        for (int n = H >= 44 ? r.i(2, 4) : H >= 24 ? r.i(1, 3) : r.i(0, 1); n > 0; n--) {
            int[] o = spot(v, r, x0, z0, x1, z1, y, 3);
            if (o != null) gear(v, r, o[0] + 1, y, o[1] + 1, H >= 24);
        }
    }

    /** Las mismas antenas en un edificio importado: busca lo más alto que sea llano y macizo. Puede devolver un volumen más alto. */
    static Vox roofs(Vox v, Rand r) {
        int[] top = new int[v.sx * v.sz];
        int max = 0;
        for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) { int y = v.sy - 1; while (y > v.g && v.empty(x, y, z)) y--; top[z * v.sx + x] = y; max = Math.max(max, y); }
        int H = max - v.g;
        if (H < 20) return v;
        Vox o = null;
        int want = Math.min(6, 1 + H / 26 + v.sx * v.sz / 2600), mast = H >= 34 && r.chance(.65) ? 1 : 0;
        for (int k = 0; k < 90 && want > 0; k++) {
            int x = r.i(1, v.sx - 4), z = r.i(1, v.sz - 4), y = top[z * v.sx + x];
            boolean ok = y - v.g > H * .72;
            for (int i = 0; i < 9 && ok; i++) ok = top[(z + i / 3) * v.sx + x + i % 3] == y && v.solid(x + i % 3, y, z + i / 3);
            if (!ok) continue;
            if (o == null) o = v.taller(26);
            if (mast > 0) { tower(o, r, x + 1, y + 1, z + 1, r.i(14, 22)); mast = 0; } else gear(o, r, x + 1, y + 1, z + 1, true);
            for (int i = 0; i < 49; i++) { int a = x - 2 + i % 7, b = z - 2 + i / 7; if (a >= 0 && b >= 0 && a < v.sx && b < v.sz) top[b * v.sx + a] = -1; }
            want--;
        }
        return o == null ? v : o;
    }

    /** Hueco de n x n libre y con suelo macizo. */
    private static int[] spot(Vox v, Rand r, int x0, int z0, int x1, int z1, int y, int n) {
        for (int k = 0; k < 24; k++) {
            int x = r.i(x0 + 1, x1 - n), z = r.i(z0 + 1, z1 - n);
            boolean ok = true;
            for (int a = 0; a < n && ok; a++) for (int b = 0; b < n && ok; b++) { ok = v.solid(x + a, y - 1, z + b); for (int q = 0; q < 6 && ok; q++) ok = v.empty(x + a, y + q, z + b); }
            if (ok) return new int[]{x, z};
        }
        return null;
    }

    private static void tower(Vox v, Rand r, int x, int y, int z, int h) {
        Art a = new Art(Pen.of(v), x, y - 1, z, h, 1, 0, r.next());
        a.gentle = true;
        a.lattice(1, 2, false, false);
        int H = h - Math.max(6, h / 7);
        for (int k = 3, f = r.i(3); k < H - 2; k += 4, f = (f + 1 + r.i(2)) % 3) { a.ring(1, k); a.dish(SIDES[f], k, 1, r.chance(.4) ? 2 : 1, false); }
        a.sectors(H, 2);
    }

    /** Pieza suelta de 3 x 3 apoyada en el tejado, centrada en (x,z). */
    private static void gear(Vox v, Rand r, int x, int y, int z, boolean high) {
        Art a = new Art(Pen.of(v), x, y - 1, z, 12, 1, 0, r.next());
        a.gentle = true;
        int k = r.i(high ? 5 : 3);
        switch (k) {
            case 0 -> { // varillas a distintas alturas con travesaños
                int n = r.i(4, high ? 9 : 6);
                for (int q = 1; q <= n; q++) a.put(0, q, 0, q > n - 2 ? "lightning_rod" : BARS);
                for (int o = -1; o <= 1; o += 2) { a.put(o, n - 2, 0, BARS); a.put(o, n - 1, 0, "lightning_rod"); if (r.chance(.6)) a.put(o, n, 0, "lightning_rod"); }
            }
            case 1 -> { // antena de televisión
                int n = r.i(3, 5);
                for (int q = 1; q <= n; q++) a.put(0, q, 0, BARS);
                for (int o = -1; o <= 1; o++) { a.put(o, n, 0, BARS); a.put(0, n - 2, o, BARS); }
                a.put(0, n + 1, 0, "lightning_rod");
            }
            case 2 -> { // parábola pequeña sobre peana
                a.put(0, 1, 0, "polished_andesite"); a.put(0, 2, 0, "createdeco:industrial_iron_hull|iron_block");
                Direction d = r.pick(SIDES);
                for (int q = 1; q <= 3; q++) for (int o = -1; o <= 1; o++) a.put(d.getStepX() + d.getStepZ() * o, q + 1, d.getStepZ() + d.getStepX() * o, q == 2 && o == 0 ? "light_gray_concrete" : "white_concrete");
                a.put(d.getStepX(), 1, d.getStepZ(), "polished_andesite_slab");
            }
            case 3 -> { // repetidor de telefonía: paneles alrededor de un poste
                int n = r.i(5, 8);
                for (int q = 1; q <= n; q++) a.put(0, q, 0, q <= n - 3 ? "light_gray_concrete" : "white_concrete");
                for (Direction d : SIDES) if (r.chance(.85)) for (int q = n - 2; q <= n; q++) a.put(d.getStepX(), q, d.getStepZ(), B.f("iron_trapdoor[open=true]", d));
                a.put(0, n + 1, 0, r.chance(.35) ? LAMP_ON : LAMP_OFF);
                a.put(1, 1, 1, "createdeco:industrial_iron_hull|iron_block"); a.put(1, 1, 0, "polished_deepslate_slab");
            }
            default -> { // parábola grande
                a.put(0, 1, 0, "polished_andesite"); for (int q = 2; q <= 4; q++) a.put(0, q, 0, "light_gray_concrete");
                Direction d = r.pick(SIDES);
                for (int u = -2; u <= 2; u++) for (int w = -2; w <= 2; w++) if (u * u + w * w < 6) a.put(d.getStepX() + d.getStepZ() * u, 4 + w, d.getStepZ() + d.getStepX() * u, u * u + w * w < 3 ? "light_gray_concrete" : "white_concrete");
                a.put(-d.getStepX(), 1, -d.getStepZ(), "createdeco:industrial_iron_hull|iron_block");
            }
        }
    }
}
