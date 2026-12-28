package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Central nuclear: un recinto de S x S con el frente al norte, repartido en edificios que se construyen por separado,
 * así cada chunk solo espera a los que lo tocan.
 */
public final class Nuclear {
    private Nuclear() {}

    public static final int S = 176;
    /** Puerta principal (x) y pórtico de salida de la subestación. */
    public static final int GATE = 87, OUT_X = 136, OUT_Z = 8, OUT_Y = 13, OUT_W = 25;
    static final Direction N = Direction.NORTH, S_ = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    static final String CONC = "light_gray_concrete*7,smooth_stone*2,andesite,light_gray_concrete_powder", PALE = "white_concrete*7,light_gray_concrete*2,calcite,diorite",
            RUBBLE = "light_gray_concrete*3,gravel*3,cobblestone*2,andesite*2,smooth_stone,iron_bars", GRAPHITE = "polished_basalt*3,coal_block,smooth_basalt*2,blackstone*2,cobbled_deepslate*2,gravel",
            STEEL = "createdeco:industrial_iron_sheet_metal|light_gray_concrete", HULL = "createdeco:industrial_iron_hull|iron_block", CATWALK = "createdeco:industrial_iron_catwalk[bottom=true]|iron_trapdoor",
            PIPE = "waxed_weathered_cut_copper*4,waxed_exposed_cut_copper*2,waxed_oxidized_cut_copper", GIRDER = "create:metal_girder[x=%b,z=%b]|iron_block", POLE = "create:metal_girder[x=false,z=false]|iron_block";

    public enum Kind { YARD, TOWER, REACTOR, TURBINES, CONTROL, POOL, STACK, DRUMS, TANKS, SUBSTATION, OFFICES, GATE, WORKS, ARCH, UNIT, VENT, SPINE, HALL, COOLER, SITE, JUNK }

    /** Edificio en el plano. state: torre 0 entera, 1 mordida, 2 derrumbada; reactor 0 entero, 1 reventado (+2 si las tuberías salen al oeste). */
    public record Part(Kind kind, int x, int z, int w, int d, int state) {}

    public static List<Part> parts(Rand r) {
        List<Part> l = new ArrayList<>();
        int hurt = r.i(4); // 0 y 1: revienta ese reactor; 2 y 3: accidente contenido
        l.add(new Part(Kind.YARD, 0, 0, S, S, hurt));
        l.add(new Part(Kind.OFFICES, 53, 8, 26, 26, 0));
        l.add(new Part(Kind.SUBSTATION, 104, 5, 65, 34, 0));
        l.add(new Part(Kind.REACTOR, 5, 50, 47, 47, hurt == 0 ? 1 : 0));
        l.add(new Part(Kind.REACTOR, 124, 50, 47, 47, 2 + (hurt == 1 ? 1 : 0)));
        l.add(new Part(Kind.TURBINES, 54, 46, 68, 32, 0));
        l.add(new Part(Kind.CONTROL, 57, 86, 31, 24, 0));
        l.add(new Part(Kind.POOL, 93, 85, 26, 26, 0));
        l.add(new Part(Kind.STACK, 122, 101, 11, 11, 0));
        l.add(new Part(Kind.DRUMS, 8, 100, 28, 18, 0));
        l.add(new Part(Kind.TANKS, 137, 101, 32, 16, 0));
        int cut = r.i(3), bite = r.i(3), gone = r.chance(.3) ? r.i(3) : -1;
        for (int k = 0; k < 3; k++) if (k != gone || k == cut) l.add(new Part(Kind.TOWER, 5 + k * 57, 120, 53, 53, k == cut ? r.chance(.6) ? 2 : 1 : k == bite ? 1 : 0));
        return l;
    }

    /** Zona contaminada del edificio en el plano: x, altura sobre el suelo, z, radio y radio peligroso; null si no tiene. */
    public static double[] zone(Part p) {
        double x = p.x + p.w / 2., z = p.z + p.d / 2.;
        return switch (p.kind) {
            case REACTOR -> (p.state & 1) == 1 ? new double[]{x, 0, z, 34, 15} : new double[]{x, 0, z, 16, 9.5};
            case POOL -> new double[]{x, -4, z, 11, 6};
            case DRUMS -> new double[]{x, 0, z, 9, 0};
            default -> null;
        };
    }

    public static Vox make(Part p, long seed, Theme th) {
        Rand r = new Rand(seed);
        double hurt = FCConfig.RUIN.get(), green = FCConfig.GREEN.get();
        if (p.kind == Kind.OFFICES) return Buildings.make("office", p.w, p.d, 4, seed, .45, th);
        Vox v = switch (p.kind) {
            case TOWER -> tower(r, p.state, p.w, r.i(58, 68));
            case REACTOR -> reactor(r, (p.state & 1) == 1, (p.state & 2) == 2, 24);
            case TURBINES -> turbines(r, hurt, 2);
            case CONTROL -> control(r, hurt);
            case POOL -> pool(r);
            case STACK -> stack(r);
            case DRUMS -> drums(r);
            case TANKS -> tanks(r);
            case SUBSTATION -> substation(r);
            default -> yard(r, p.state, th);
        };
        return finish(v, p, r, green, th);
    }

    /** Desgaste, maleza y uniones: lo último de cada edificio. */
    static Vox finish(Vox v, Part p, Rand r, double green, Theme th) {
        Finish.weather(v, r, p.kind == Kind.YARD ? .5 : p.kind == Kind.TOWER || p.kind == Kind.REACTOR ? .4 : .7);
        if (p.kind != Kind.REACTOR || (p.state & 1) == 0) Finish.overgrow(v, r, (p.kind == Kind.YARD ? .8 : 1) * green, th);
        else Finish.overgrow(v, r, .45 * green, th);
        Finish.connect(v);
        if (p.kind == Kind.SUBSTATION) Energy.sweep(v);
        return v;
    }

    /* ---------- piezas ---------- */

    /** Volumen con aire por encima del suelo: la hiedra solo cuelga donde hay aire puesto. */
    static Vox open(int w, int h, int d, int g) { Vox v = new Vox(w, g + h, d, g); v.fill(0, g + 1, 0, w - 1, g + h - 1, d - 1, B.AIR); return v; }

    interface At { BlockState at(int x, int y, int z); }

    /** Anillo macizo entre los radios a y b. */
    static void ring(Vox v, double cx, double cz, double a, double b, int y0, int y1, At m) {
        for (int x = (int) (cx - b) - 1; x <= cx + b + 1; x++) for (int z = (int) (cz - b) - 1; z <= cz + b + 1; z++) {
            double d = Math.hypot(x - cx, z - cz);
            if (d <= b && d >= a) for (int y = y0; y <= y1; y++) v.set(x, y, z, m.at(x, y, z));
        }
    }

    static At mix(String m, long seed) { B.Mix k = B.mix(m); return (x, y, z) -> k.at(seed, x, y, z); }

    static BlockState girder(boolean x) { return B.s(String.format(GIRDER, x, !x)); }

    /** Poste de viga metálica sobre un dado de hormigón. {@link #girder} es solo para vigas tumbadas: apiladas parecen una pila de yunques. */
    static void post(Vox v, int x, int y0, int z, int y1) { v.fill(x, y0, z, x, y1, z, POLE); v.set(x, y0, z, "polished_andesite"); }

    /** Cartel de Create Deco pegado a una cara; f = hacia dónde mira. */
    static void decal(Vox v, int x, int y, int z, String kind, Direction f) {
        if (v.empty(x, y, z) && v.solid(x - f.getStepX(), y, z - f.getStepZ())) v.set(x, y, z, B.f("createdeco:decal_" + kind + "[face=wall]|yellow_wall_banner", f));
    }

    static void rail(Vox v, int x, int y, int z, Direction side) { if (v.empty(x, y, z)) v.set(x, y, z, "createdeco:industrial_iron_catwalk_railing[" + side.getName() + "=true]|iron_bars"); }

    /** Tubería de grosor 2 entre dos puntos sobre un eje. */
    static void pipe(Vox v, int x0, int y0, int z0, int x1, int y1, int z1, long seed) { v.fill(x0, y0, z0, x1, y1, z1, B.mix(PIPE), seed); }

    /* ---------- torre de refrigeración ---------- */

    /** n = lado del volumen (53 en la normal), H = altura; lo demás crece con el lado. */
    static Vox tower(Rand r, int state, int n, int H) {
        double f = (n - 1) / 52.;
        int c = (n - 1) / 2, g = 3, L = (int) Math.round(8 * f), legs = (int) Math.round(20 * f) * 2;
        Vox v = open(n, H + 5, n, g);
        long s = r.next();
        double throat = H * .77, rt = 14.6 * f, b = throat / 1.3;
        java.util.function.DoubleUnaryOperator rad = y -> rt * Math.sqrt(1 + (y - throat) * (y - throat) / (b * b));
        // balsa con pretil y emparrillado
        ring(v, c, c, 0, 25.4 * f, g - 2, g - 1, mix(CONC, s));
        ring(v, c, c, 0, 24.4 * f, g, g, (x, y, z) -> B.s("water"));
        ring(v, c, c, 24.4 * f, 25.6 * f, g, g + 1, mix(CONC, s));
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
            double d = Math.hypot(x - c, z - c);
            if (d > 21 * f) continue;
            if (x % 6 == 2 && z % 6 == 2) v.fill(x, g - 1, z, x, g + L, z, B.mix(CONC), s);
            else if ((x % 6 == 2 || z % 6 == 2) && Rand.at(s, x, z) < .82) v.set(x, g + L, z, girder(z % 6 == 2));
            else if (d < 20 * f && Noise.n2(s, x * .13, z * .13) > .5) v.set(x, g + L + 1, z, "spruce_slab");
        }
        // patas en zigzag
        for (int k = 0; k < legs; k++) for (int i = 0; i < L * 3; i++) {
            int y = i / 3;
            double a = (k + (k % 2 == 0 ? i : L * 3 - i) / (L * 3.)) * Math.PI * 2 / legs, q = rad.applyAsDouble(y) - .5;
            v.set((int) Math.round(c + Math.cos(a) * q), g + 1 + y, (int) Math.round(c + Math.sin(a) * q), B.mix(CONC).at(s, k, y, 0));
            if (f > 1.2) v.set((int) Math.round(c + Math.cos(a) * (q - 1)), g + 1 + y, (int) Math.round(c + Math.sin(a) * (q - 1)), B.mix(CONC).at(s, k, y, 0));
        }
        B.Mix clean = B.mix(PALE), stain = B.mix("light_gray_concrete*4,andesite,light_gray_terracotta"), band = B.mix("light_gray_concrete*4,smooth_stone");
        for (int y = L; y <= H; y++) {
            double q = rad.applyAsDouble(y), low = Math.min(q, rad.applyAsDouble(y + 1)) - (f > 1.2 ? 1.6 : 1.15);
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
                double d = Math.hypot(x - c, z - c);
                if (d > q + .35 || d < low) continue;
                double a = Math.atan2(z - c, x - c), streak = Noise.n2(s, a * 9, y / 26.); // chorretones verticales
                v.set(x, g + 1 + y, z, (y == L || y > H - 2 ? band : y % 12 == 0 ? band : streak > .62 ? stain : clean).at(s, x, y, z));
            }
        }
        // pasarela a la tolva central y botín
        v.fill(c - 1, g + 1, 0, c + 1, g + 1, c - 4, CATWALK);
        ring(v, c, c, 0, 4.4, g - 1, g + 1, mix(CONC, s));
        v.fill(c - 1, g + 2, 0, c + 1, g + 4, (int) (6 * f), B.AIR);
        v.fill(c - 1, g + 2, c - 1, c + 1, g + L - 1, c + 1, B.mix(PIPE), s);
        Rooms m = new Rooms(v, r);
        m.loot(c - 3, g + 2, c, "nuclear"); m.loot(c + 3, g + 2, c + 1, "industrial");
        m.spawner(c, g + 2, c + 3, Mobs.Kind.WALKERS);
        if (state == 1) {
            double a = r.d(0, Math.PI * 2);
            Finish.blast(v, r, c + Math.cos(a) * 16 * f, g + H, c + Math.sin(a) * 16 * f, r.i(9, 13) * f);
            Finish.blast(v, r, c + Math.cos(a + 2.4) * 18 * f, g + r.i(20, 34) * f, c + Math.sin(a + 2.4) * 18 * f, r.i(5, 7) * f);
        } else if (state == 2) {
            double a = r.d(0, Math.PI * 2), dx = Math.cos(a), dz = Math.sin(a);
            Finish.shear(v, r, g + H * .82, H * .62, dx, dz, 0, 0, n - 1, n - 1);
            Finish.blast(v, r, c + dx * 20 * f, g + 12 * f, c + dz * 20 * f, 11 * f);
            for (int k = 0; k < 7; k++) { double q = r.d(6, 23) * f, t = a + r.d(-.8, .8); Finish.rubble(v, r, (int) (c + Math.cos(t) * q), (int) (c + Math.sin(t) * q), r.i(4, 7), r.i(3, 7), B.mix("white_concrete*4,light_gray_concrete*3,gravel*2,iron_bars")); }
        }
        if (state > 0) Finish.settle(v, r, .35);
        return v;
    }

    /* ---------- reactor ---------- */

    /** wall = altura del muro hasta la cúpula. */
    static Vox reactor(Rand r, boolean blown, boolean west, int wall) {
        int c = 23, g = 8, top = g + wall + 15;
        Vox v = open(47, wall + 20, 47, g);
        long s = r.next();
        Arch a = new Arch(v, r);
        Rooms m = a.rooms;
        At conc = mix(PALE, s), deck = mix("polished_andesite*6,smooth_stone*2,andesite", s), dark = mix("polished_deepslate*5,deepslate_tiles*2,cobbled_deepslate", s);
        ring(v, c, c, 0, 20.4, 0, g - 1, dark);
        ring(v, c, c, 0, 20.4, g, g, deck);
        ring(v, c, c, 18.4, 20.4, g + 1, g + wall, (x, y, z) -> (y - g) % 8 == 0 ? B.s("light_gray_concrete") : conc.at(x, y, z));
        for (int k = 0; k < 16; k++) { // contrafuertes
            double t = (k + .5) * Math.PI / 8;
            v.fill((int) Math.round(c + Math.cos(t) * 21), g + 1, (int) Math.round(c + Math.sin(t) * 21), (int) Math.round(c + Math.cos(t) * 21), g + wall - 1, (int) Math.round(c + Math.sin(t) * 21), B.mix(CONC), s);
        }
        ring(v, c, c, 18.4, 21.6, g + wall, g + wall, mix("gray_concrete*3,light_gray_concrete", s));
        // cúpula rebajada
        for (int y = 0; y <= 14; y++) for (int x = 0; x < 47; x++) for (int z = 0; z < 47; z++) {
            double q = Math.sqrt((x - c) * (x - c) + (z - c) * (z - c) + y * y * 2.05);
            if (q <= 20.4 && q > 18.5) v.set(x, g + wall + y, z, y > 0 && (x == c || z == c) ? B.s("light_gray_concrete") : conc.at(x, y, z));
        }
        v.fill(c - 1, top, c - 1, c + 1, top, c + 1, "light_gray_concrete");
        // esclusa al norte y salida al sur, con portones de acero a medio abrir
        for (int z : new int[]{0, 41}) {
            v.fill(c - 4, g, z, c + 4, g + 6, z + 5, B.mix(CONC), s);
            v.fill(c - 2, g + 1, z, c + 2, g + 4, z + 5, B.AIR);
            v.fill(c - 2, g + 1, z == 0 ? 3 : 43, c - 1, g + 4, z == 0 ? 3 : 43, HULL);
            Direction f = z == 0 ? N : S_;
            int face = z == 0 ? 0 : 46;
            // el hueco ocupa toda la esclusa: los carteles van dentro, junto al portón
            v.fill(c - 3, g + 7, face, c + 3, g + 7, face, "yellow_concrete");
            for (int x = c - 3; x <= c + 3; x += 2) v.set(x, g + 7, face, "black_concrete");
            decal(v, c - 1, g + 2, z == 0 ? 2 : 44, "radioactive", f);
            decal(v, c - 2, g + 2, z == 0 ? 2 : 44, "no_entry", f);
            v.set(c, g + 4, z == 0 ? 5 : 41, "verdant_froglight");
        }
        // foso del núcleo: barras bajo el agua, tapa con mecanismos y barandilla
        ring(v, c, c, 0, 7.4, 1, 1, dark);
        ring(v, c, c, 6.4, 7.4, 2, g, mix(Energy.COOLER + "*3," + Energy.SHIELD + "*2," + Energy.LEAD, s));
        ring(v, c, c, 0, 6.4, 2, g, (x, y, z) -> B.s("water"));
        ring(v, c, c, 0, 5.4, 2, 2, (x, y, z) -> B.s((x + z & 1) == 0 ? "verdant_froglight" : HULL));
        ring(v, c, c, 0, 4.6, 3, 5, (x, y, z) -> (x + z & 1) == 0 ? B.s("lightning_rod[facing=up,waterlogged=true]") : y == 3 && (x & 1) == 0 ? B.s("sea_lantern") : B.s("water"));
        // la vasija: núcleo, blindaje y anillo de refrigeración (pocos bloques con block entity)
        ring(v, c, c, 0, 2.2, 3, 4, (x, y, z) -> B.s(Energy.REACTOR_CORE));
        ring(v, c, c, 2.3, 3.2, 3, 3, (x, y, z) -> B.s(Energy.REACTOR_CASING));
        ring(v, c, c, 2.3, 3.2, 2, 2, (x, y, z) -> B.s(Energy.SHIELD));
        ring(v, c, c, 4.7, 5.5, 3, 4, (x, y, z) -> B.s(Energy.COOLER));
        for (int x = c - 6; x <= c + 6; x++) { v.set(x, g + 1, c, CATWALK); v.set(x, g + 1, c + 1, CATWALK); }
        for (int k = 0; k < 28; k++) { double t = k * Math.PI / 14; int x = (int) Math.round(c + Math.cos(t) * 7.6), z = (int) Math.round(c + Math.sin(t) * 7.6); if (Math.abs(z - c) > 1 && Math.abs(x - c) > 1) v.set(x, g + 1, z, "createdeco:industrial_iron_bars|iron_bars"); }
        for (int x = c - 3; x <= c + 3; x += 2) for (int z : new int[]{c - 3, c - 2, c + 3, c + 4}) { v.set(x, g + 1, z, "end_rod"); v.set(x, g, z, "waxed_copper_grate"); }
        // cuatro generadores de vapor con su tubería al núcleo
        int[][] sg = {{c - 11, c - 9}, {c + 11, c - 9}, {c - 11, c + 7}, {c + 11, c + 7}};
        for (int[] q : sg) {
            int dx = Integer.signum(c - q[0]);
            ring(v, q[0], q[1], 0, 2.5, g + 1, g + 5, mix(Energy.COOLER + "*12," + Energy.OLD_COPPER, s));
            ring(v, q[0], q[1], 0, 2.5, g + 3, g + 3, mix(Energy.OLD_COPPER, s));
            ring(v, q[0], q[1], 0, 3.3, g + 6, g + 12, mix("iron_block*2,light_gray_concrete*3", s));
            ring(v, q[0], q[1], 0, 2.4, g + 13, g + 13, mix(Energy.SHIELD, s));
            v.set(q[0], g + 14, q[1], B.mix(PIPE).first());
            pipe(v, q[0] + 3 * dx, g + 2, q[1], c - 6 * dx, g + 2, q[1], s); // tubo del circuito primario
            pipe(v, c - 6 * dx, g + 1, q[1], c - 6 * dx, g + 2, q[1], s);
        }
        // salida del vapor hacia la sala de turbinas, a través del muro
        int ox0 = west ? 0 : c + 8, ox1 = west ? c - 8 : 46;
        for (int z : new int[]{c - 9, c + 7}) { v.fill(ox0, g + 14, z, ox1, g + 14, z + 1, B.mix(PIPE), s); int e = west ? 1 : 45; post(v, e, g + 1, z, g + 13); }
        pipe(v, west ? 0 : 45, g + 14, c - 9, west ? 1 : 46, g + 14, c + 8, s); // los dos tubos se juntan fuera
        // pasarela perimetral, escalera y barandilla interior
        int cy = g + 9;
        for (int x = c - 19; x <= c + 19; x++) for (int z = c - 19; z <= c + 19; z++) {
            double d = Math.hypot(x - c, z - c);
            if (d < 15 || d > 18.4 || !v.empty(x, cy, z)) continue;
            v.set(x, cy, z, CATWALK);
            if (d < 15.9 && !(z > c && Math.abs(x - c - 1) < 3)) rail(v, x, cy + 1, z, Math.abs(x - c) > Math.abs(z - c) ? x < c ? E : W : z < c ? S_ : N);
        }
        for (int k = 0; k < 9; k++) for (int z = c + 12; z <= c + 13; z++) { v.set(c - 9 + k, g + 1 + k, z, B.f("polished_andesite_stairs", E)); if (k > 0) v.set(c - 9 + k, g + k, z, "polished_andesite"); v.fill(c - 9 + k, g + 2 + k, z, c - 9 + k, g + 5 + k, z, B.AIR); }
        v.fill(c, cy, c + 12, c + 2, cy, c + 15, CATWALK);
        // grúa polar: carril, dos vigas, carro y gancho sobre el núcleo
        ring(v, c, c, 17.2, 18.4, g + 20, g + 20, mix("polished_deepslate", s));
        v.fill(c - 17, g + 21, c - 2, c + 17, g + 21, c - 2, girder(true)); v.fill(c - 17, g + 21, c + 2, c + 17, g + 21, c + 2, girder(true));
        v.fill(c + 1, g + 22, c - 2, c + 4, g + 22, c + 2, "yellow_concrete"); v.fill(c + 2, g + 23, c - 1, c + 3, g + 23, c + 1, HULL);
        for (int y = g + 13; y < g + 22; y++) v.set(c + 2, y, c, "chain");
        v.set(c + 2, g + 12, c, "iron_block"); v.set(c + 2, g + 11, c, "grindstone[face=ceiling,facing=north]");
        for (int k = 0; k < 8; k++) { double t = (k + .5) * Math.PI / 4; int x = (int) Math.round(c + Math.cos(t) * 17.4), z = (int) Math.round(c + Math.sin(t) * 17.4); if (v.empty(x, cy + 3, z)) v.set(x, cy + 3, z, "createdeco:green_industrial_iron_lamp[facing=down,lit=true]|verdant_froglight"); }
        // pupitres, bidones y botín
        for (int x = c - 5; x <= c + 5; x++) if (Math.abs(x - c) > 2) { v.set(x, g + 1, c - 15, "smooth_quartz"); v.set(x, g + 2, c - 15, r.pick("lever[face=floor,facing=north]", "stone_button[face=floor,facing=south]", "heavy_weighted_pressure_plate")); }
        for (int x : new int[]{c - 4, c + 4}) Energy.device(v, x, g + 2, c - 15, "powergrid:voltage_gauge", S_, "observer");
        for (int z : new int[]{c - 2, c + 2}) v.fill(c - 14, g + 1, z, c - 13, g + 2, z, Energy.COOLER); // bombas
        for (int z : new int[]{c - 2, c + 2}) v.fill(c + 13, g + 1, z, c + 14, g + 1, z, Energy.LEAD);
        m.loot(c - 8, g + 1, c - 3, "nuclear_core"); m.loot(c + 8, g + 1, c + 3, "nuclear_core"); m.loot(c + 1, g + 1, c + 9, "nuclear_core");
        m.loot(c - 15, g + 1, c + 3, "nuclear"); m.loot(c + 16, g + 1, c - 1, "medicine"); m.loot(c + 15, cy + 1, c + 6, "nuclear"); m.loot(c - 15, cy + 1, c - 6, "nuclear");
        m.spawner(c - 14, g + 1, c - 2, Mobs.Kind.INFECTED_LAB); m.spawner(c + 14, g + 1, c + 2, Mobs.Kind.INFECTED_LAB); m.spawner(c + 5, g + 1, c - 13, Mobs.Kind.WALKERS); m.spawner(c + 16, cy + 1, c + 2, Mobs.Kind.SPECIAL);
        if (blown) blow(v, r, c, g, wall, s);
        return v;
    }

    /** El techo salta por los aires, el agua se pierde y el núcleo queda al rojo entre grafito. */
    private static void blow(Vox v, Rand r, int c, int g, int wall, long s) {
        double a = r.d(0, Math.PI * 2);
        java.util.Map<Integer, net.minecraft.nbt.CompoundTag> keep = new java.util.HashMap<>();
        for (var e : v.tags.entrySet()) if (e.getKey() / (v.sx * v.sz) < g + 4) keep.put(e.getKey(), e.getValue());
        Finish.blast(v, r, c + Math.cos(a) * 5, g + wall + 7, c + Math.sin(a) * 5, 19);
        Finish.blast(v, r, c + Math.cos(a) * 17, g + wall - 3, c + Math.sin(a) * 17, 12);
        Finish.settle(v, r, .3);
        // núcleo fundido
        for (int x = c - 6; x <= c + 6; x++) for (int z = c - 6; z <= c + 6; z++) {
            double d = Math.hypot(x - c, z - c);
            if (d > 6.4) continue;
            double n = Noise.n2(s ^ 5, x * .4, z * .4), h = 3 + n * 4 * (1 - d / 9);
            for (int y = 2; y <= g + 1; y++) v.set(x, y, z, y > h ? B.AIR : y + 1 > h && n > .42 ? B.s(Rand.at(s, x, z) < .3 ? "verdant_froglight" : "magma_block") : B.mix(GRAPHITE + "," + Energy.URANITE + "," + Energy.LEAD).at(s, x, y, z));
            if (d < 5 && Rand.at(s ^ 6, x, z) < .16) for (int y = (int) h + 1; y < h + 1 + 4 * Rand.at(s ^ 7, x, z); y++) if (y > 2) v.set(x, y, z, "lightning_rod");
        }
        // el humo se ve de lejos
        for (int[] q : new int[][]{{c - 2, c + 1}, {c + 3, c - 2}}) { v.set(q[0], 5, q[1], "hay_block"); v.fill(q[0], 7, q[1], q[0], g + 1, q[1], B.AIR); v.set(q[0], 6, q[1], "campfire[lit=true,signal_fire=true]"); }
        // tapa del reactor, volcada sobre el foso
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) { double d = Math.hypot(x, z); if (d <= 6.2) for (int k = 0; k < 2; k++) { int y = g + 5 + (int) Math.round(x * .95) + k; if (y > g - 3) v.set(c - 3 + x, y, c + z, d > 5.3 ? B.s("polished_deepslate") : B.mix(Energy.SHIELD + "*2," + Energy.LEAD + "*2,polished_andesite,waxed_weathered_copper").at(s, x, k, z)); } }
        for (int k = 0; k < 9; k++) { double t = r.d(0, Math.PI * 2), q = r.d(9, 21); Finish.rubble(v, r, (int) (c + Math.cos(t) * q), (int) (c + Math.sin(t) * q), r.i(3, 6), r.i(2, 6), B.mix(k % 2 == 0 ? GRAPHITE : RUBBLE)); }
        for (int k = 0; k < 90; k++) Finish.drop(v, r.i(2, 44), g + 6, r.i(2, 44), B.mix(GRAPHITE).get(r));
        // los barriles y generadores del suelo sobreviven a los escombros
        for (var e : keep.entrySet()) { int i = e.getKey(), y = i / (v.sx * v.sz), z = i % (v.sx * v.sz) / v.sx, x = i % v.sx; v.set(x, y, z, e.getValue().getString("id").endsWith("barrel") ? "barrel[facing=up]" : "spawner"); v.tag(x, y, z, e.getValue()); if (y + 1 < v.sy) v.set(x, y + 1, z, B.AIR); }
    }

    /* ---------- sala de turbinas ---------- */

    /** units = turbinas en línea, siempre par. Con dos, el vapor llega por los costados; con más, por el norte. */
    static Vox turbines(Rand r, double decay, int units) {
        int w = 6 + units * 31, d = 32, g = 2, h = 17;
        Vox v = open(w, h + 8, d, g);
        long s = r.next();
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[0], Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        int x0 = 1, x1 = w - 2, z0 = 1, z1 = d - 2;
        v.fill(0, g - 1, 0, w - 1, g - 1, d - 1, "stone");
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*5,smooth_stone*2"), s);
        // cerchas a la vista y muro con dos bandas de cristal
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean ex = x == x0 || x == x1, ez = z == z0 || z == z1;
            if (!ex && !ez) continue;
            int u = ez ? x : z;
            boolean post = u % 6 == 1 || ex && ez;
            for (int y = 1; y <= h; y++) {
                boolean win = !post && (y >= 5 && y <= 8 || y >= 11 && y <= 14);
                v.set(x, g + y, z, post ? B.mix(CONC).at(s, x, y, z) : win ? r.chance(.42) ? B.AIR : B.s(y == 8 || y == 14 ? "create:industrial_iron_window|gray_stained_glass" : "light_blue_stained_glass_pane") : B.mix("light_blue_terracotta*3," + (y < 4 ? "light_gray_concrete*6" : STEEL + "*5")).at(s, x, y, z));
            }
        }
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) { // cubierta a dos aguas muy tendida
            int y = g + h + 1 + Math.min(z - z0, z1 - z) / 4;
            v.set(x, y, z, Math.floorMod(x, 12) > 9 && z % 5 > 1 && z > 3 && z < d - 4 ? B.s("gray_stained_glass") : B.mix(STEEL + "*5,gray_concrete").at(s, x, y, z));
            if (x % 6 == 1 && y > g + h + 1) { v.set(x, y - 1, z, girder(false)); v.set(x, g + h, z, girder(false)); if (z % 4 == 0) for (int k = g + h + 1; k < y - 1; k++) v.set(x, k, z, "chain"); }
        }
        // portones
        for (int x = 0; x < w - 6; x += 62) { v.fill(x + 30, g + 1, z0, x + 36, g + 6, z0, B.AIR); v.fill(x + 30, g + 1, z1, x + 33, g + 4, z1, B.AIR); }
        v.fill(x0, g + 1, 8, x0, g + 4, 11, B.AIR); v.fill(x1, g + 1, 8, x1, g + 4, 11, B.AIR);
        // dos grupos: alta presión, dos de baja y alternador, en línea
        for (int n = 0; n < units; n++) {
            int ox = 5 + n * 31, cz = 14;
            turbo(v, m, ox, cz, g, (n & 1) == (int) (s & 1), s);
        }
        // tubos de vapor que llegan de los reactores
        if (units > 2) for (int x = 7; x < w; x += 31) { pipe(v, x, g + 14, 0, x + 1, g + 14, 14, s); pipe(v, x, g + 12, 14, x, g + 14, 14, s); }
        else {
            pipe(v, 0, g + 14, 18, 7, g + 14, 19, s); pipe(v, 38, g + 14, 18, w - 1, g + 14, 19, s);
            for (int x : new int[]{7, 38}) { pipe(v, x, g + 14, 14, x, g + 14, 18, s); pipe(v, x, g + 12, 14, x, g + 14, 14, s); }
        }
        // altillo al sur con escalera y puente grúa
        int my = g + 7;
        for (int x = x0 + 1; x < x1; x++) for (int z = z1 - 5; z < z1; z++) { v.set(x, my, z, CATWALK); if (z == z1 - 5 && !(x % 62 == 40 || x % 62 == 41)) rail(v, x, my + 1, z, N); }
        for (int x = x0 + 5; x < x1; x += 6) post(v, x, g + 1, z1 - 5, my - 1);
        for (int q = 40; q < w; q += 62) for (int k = 0; k < 7; k++) for (int x = q; x <= q + 1; x++) { v.set(x, g + 1 + k, z1 - 12 + k, B.f("polished_andesite_stairs", S_)); if (k > 0) v.set(x, g + k, z1 - 12 + k, "polished_andesite"); v.fill(x, g + 2 + k, z1 - 12 + k, x, g + 4 + k, z1 - 12 + k, B.AIR); }
        for (int x = x0 + 4; x < x1 - 3; x += 9) { m.loot(x, my + 1, z1 - 1, r.pick("electronics", "workshop", "nuclear")); v.fill(x + 2, my + 1, z1 - 1, x + 4, my + 2, z1 - 1, r.pick(Energy.CASING, "create:railway_casing|iron_block", Energy.WINDING)); decal(v, x + 3, my + 1, z1 - 2, "electrical", N); }
        for (int x = x0 + 12; x < w; x += 62) m.spawner(x, my + 1, z1 - 2, Mobs.Kind.SPECIAL);
        int bx = r.i(14, 54);
        v.fill(x0 + 1, g + 15, z0 + 1, x1 - 1, g + 15, z0 + 1, girder(true)); v.fill(x0 + 1, g + 15, z1 - 1, x1 - 1, g + 15, z1 - 1, girder(true));
        v.fill(bx, g + 15, z0 + 1, bx + 1, g + 15, z1 - 1, "yellow_concrete"); v.fill(bx, g + 14, 17, bx + 1, g + 14, 18, HULL); v.fill(bx, g + 10, 17, bx, g + 13, 17, "chain");
        m.workshop(x0 + 2, z0 + 1, x0 + 24, z0 + 3, g + 1);
        if (decay > 0) {
            int hx = r.i(10, 56);
            Finish.blast(v, r, hx, g + h + 4, r.i(8, 22), r.i(6, 9)); Finish.blast(v, r, x1 - r.i(6), g + h, z0 + 2, 5);
            for (int x = 62; x < w - 6; x += 62) Finish.blast(v, r, x + r.i(10, 56), g + h + 4, r.i(8, 22), r.i(6, 9));
            Finish.settle(v, r, .5);
            Finish.rubble(v, r, hx, 24, 4, 2, B.mix(RUBBLE));
        }
        return v;
    }

    /** Un grupo de 27 de largo desde ox, con el eje en cz: alta presión, dos de baja y alternador. bare = sin carcasa. */
    static void turbo(Vox v, Rooms m, int ox, int cz, int g, boolean bare, long s) {
        int y = g + 5;
        v.fill(ox - 1, g + 1, cz - 4, ox + 27, g + 1, cz + 4, B.mix(CONC), s);
        v.fill(ox, g + 2, cz - 2, ox + 26, g + 2, cz + 2, B.mix("yellow_terracotta,polished_andesite*4"), s);
        for (int x = 0; x <= 26; x++) {
            double q = x < 5 ? 1.7 + x * .25 : x == 5 || x == 12 || x == 19 ? 1 : x < 12 ? 2.4 + .22 * (3 - Math.abs(x - 8.5)) * 1.7 : x < 19 ? 2.4 + .22 * (3 - Math.abs(x - 15.5)) * 1.7 : x < 26 ? 3.1 : 1.5;
            boolean gen = x > 19;
            for (int dy = -4; dy <= 4; dy++) for (int dz = -4; dz <= 4; dz++) {
                double t = Math.hypot(dy, dz);
                if (t > q + .3) continue;
                if (bare && x > 5 && x < 19 && x != 12 && dy >= 0) continue; // carcasa quitada: se ven los rotores
                v.set(ox + x, y + dy, cz + dz, gen ? B.s(x == 20 || x == 25 ? Energy.CASING : t < q - .9 ? Energy.WINDING : dy != 0 && dz != 0 ? Energy.stator(dz > 0 ? S_ : N, dy > 0) : Energy.COPPER) : B.mix(x % 7 == 6 || x == 4 ? "iron_block" : "light_gray_concrete*3,waxed_exposed_copper," + STEEL + "*3").at(s, x, dy, dz));
            }
            if (bare && x > 5 && x < 19 && x != 12) v.set(ox + x, y, cz, x % 3 == 1 ? "create:flywheel[axis=x]|iron_block" : "create:shaft[axis=x]|iron_bars");
        }
        for (int x : new int[]{8, 15}) { pipe(v, ox + x, g + 9, cz, ox + x, g + 12, cz, s); }
        pipe(v, ox + 8, g + 12, cz - 1, ox + 15, g + 12, cz, s); pipe(v, ox + 2, g + 7, cz, ox + 2, g + 12, cz, s); pipe(v, ox + 2, g + 12, cz, ox + 8, g + 12, cz, s);
        for (int x = ox + 7; x <= ox + 17; x += 3) { v.set(x, g + 1, cz + 5, "waxed_copper_grate"); v.set(x, g + 1, cz - 5, Energy.CASING); }
        m.loot(ox + 22, g + 1, cz + 6, "nuclear"); m.loot(ox + 3, g + 1, cz - 6, "industrial");
        m.spawner(ox + 13, g + 1, cz + 7, Mobs.Kind.WALKERS);
    }

    /* ---------- sala de control ---------- */

    private static final String PANEL = "light_blue_terracotta*6,light_gray_concrete*5,redstone_lamp*2,observer[facing=north],lime_concrete,red_concrete,yellow_concrete,black_concrete*2," + Energy.CASING + "," + Energy.SHIELD;

    static Vox control(Rand r, double decay) {
        int w = 31, d = 24, g = 2, h = 7;
        Vox v = open(w, h + 14, d, g);
        long s = r.next();
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[1], Arch.F_CONCRETE[0]);
        Rooms m = a.rooms;
        int x0 = 1, x1 = w - 2, z0 = 1, z1 = d - 2, y = g + 1;
        v.fill(0, g - 1, 0, w - 1, g - 1, d - 1, "stone");
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*4,smooth_stone"), s);
        a.facade(x0, z0, x1, z1, g, h);
        v.walls(x0, g, z0, x1, g + h, z1, B.mix(CONC), s);
        v.fill(x0, g + h, z0, x1, g + h, z1, B.mix("smooth_stone*3,stone"), s);
        for (int x = x0 + 3; x < x1 - 2; x += 5) for (int z : new int[]{z0, z1}) if (Math.abs(x - 15) > 3) v.fill(x, y + 2, z, x + 1, y + 3, z, r.chance(.4) ? B.AIR : B.s("light_blue_stained_glass_pane"));
        a.parapet(x0, z0, x1, z1, g + h + 1);
        // entrada y salas de servicio al norte; la sala de control ocupa el fondo
        v.fill(14, y, z0, 16, y + 2, z0, B.AIR);
        v.fill(13, y + 3, 0, 17, y + 3, 0, "polished_andesite_slab");
        v.fill(x0 + 1, g, 8, x1 - 1, g, z1 - 1, B.mix("white_concrete*5,light_gray_concrete*4"), s);
        v.fill(x0 + 1, y, 7, x1 - 1, g + h - 1, 7, "white_concrete");
        for (int x : new int[]{12, 18}) v.fill(x, y, z0 + 1, x, g + h - 1, 6, "white_concrete");
        for (int x : new int[]{4, 8, 21, 25}) v.fill(x, y + 1, 7, x + 2, y + 2, 7, r.chance(.4) ? B.AIR : B.s(Energy.GLASS)); // cristalera de los supervisores
        a.innerDoor(12, y, 4, W); a.innerDoor(18, y, 4, E);
        v.fill(14, y, 7, 16, y + 2, 7, B.AIR);
        m.furnish("server", x0 + 1, z0 + 1, 11, 6, y, h - 1); m.furnish("office", 19, z0 + 1, x1 - 1, 6, y, h - 1);
        // panel mural con el mapa del reactor
        int pz = z1 - 1;
        for (int x = x0 + 1; x < x1; x++) for (int k = 0; k < 5; k++) {
            double t = Math.hypot(x - 15, k - 2.2);
            v.set(x, y + k, pz, t < 2.9 ? B.s(t > 2.3 ? "gray_concrete" : r.pick("lime_concrete", "yellow_concrete", "red_concrete", "orange_concrete", "white_concrete", "light_gray_concrete")) : k == 0 || k == 4 ? B.s("light_gray_concrete") : B.mix(PANEL).get(r));
            if (k > 0 && k < 4 && t >= 2.9 && r.chance(.4)) v.set(x, y + k, pz - 1, r.pick("lever[face=wall,facing=north]", "stone_button[face=wall,facing=north]", "polished_blackstone_button[face=wall,facing=north]", "lever[face=wall,facing=north,powered=true]"));
        }
        for (int z = 11; z < pz - 1; z++) for (int x : new int[]{x0 + 1, x1 - 1}) for (int k = 0; k < 3; k++) v.set(x, y + k, z, B.mix(PANEL).get(r));
        v.fill(x0 + 1, g, 8, x1 - 1, g, 8, Energy.URANITE_CUT);
        // mando del reactor, apagado, con sus instrumentos y alarmas
        v.set(15, y, pz - 1, "createnuclear:reactor_controller[facing=north,active=false,assembled=false]|observer[facing=north]");
        for (int x : new int[]{5, 25}) v.set(x, y + 3, pz - 1, "createnuclear:reactor_alarm|redstone_lamp");
        for (int x : new int[]{4, 7, 10, 20, 23, 26}) Energy.device(v, x, y + 2, pz - 1, x % 2 == 0 ? "powergrid:voltage_gauge" : "powergrid:current_gauge", N, "observer");
        // pupitres en arco y sillas
        for (int q = 0; q < 2; q++) {
            double rad = 9 + q * 4.2;
            for (int x = x0 + 4; x <= x1 - 4; x++) {
                int z = (int) Math.round(pz - 1 - Math.sqrt(Math.max(0, rad * rad - (x - 15) * (x - 15) * .55)) * (q == 0 ? .55 : .72));
                if (Math.abs(x - 15) == 0 && q == 1 || (x - 15) * (x - 15) * .55 > rad * rad * .8 || z < 9) continue;
                v.set(x, y, z, B.mix("smooth_quartz*3,light_gray_concrete").get(r));
                if (r.chance(.8)) v.set(x, y + 1, z, r.pick("lever[face=floor,facing=north]", "stone_button[face=floor,facing=north]", "black_stained_glass_pane", "light_weighted_pressure_plate", "polished_blackstone_button[face=floor]", "redstone_torch[lit=false]"));
                if ((x == 11 || x == 19) && v.solid(x, y, z)) Energy.device(v, x, y + 1, z, "powergrid:crt", N, "black_stained_glass_pane");
                if (x % 3 == 0 && v.empty(x, y, z - 1) && r.chance(.85)) m.chair(x, y, z - 1, r.chance(.8) ? S_ : r.pick(E, W));
            }
        }
        for (int x = 6; x <= 24; x += 6) v.set(x, g + h - 1, 13, "createdeco:" + (r.chance(.3) ? "red" : "yellow") + "_industrial_iron_lamp[facing=down,lit=" + r.chance(.35) + "]|lantern[hanging=true]");
        m.loot(x0 + 1, y, 9, "nuclear"); m.loot(x1 - 1, y, 9, "nuclear"); m.loot(x1 - 1, y, 10, "electronics");
        m.spawner(x0 + 2, y, 10, Mobs.Kind.INFECTED_LAB);
        decal(v, 13, y + 1, 0, "radioactive", N); decal(v, 17, y + 1, 0, "electrical", N);
        for (int k = 0; k < 12; k++) { int x = r.i(3, 27), z = r.i(9, 18); if (v.empty(x, y, z)) v.set(x, y, z, r.pick("white_carpet", "light_gray_carpet", "cobweb", "stone_button[face=floor]")); }
        a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, g + h + 1);
        if (decay > 0) { Finish.blast(v, r, r.pick(4, 26), g + h + 1, r.i(9, 14), 3.6); Finish.settle(v, r, .5); }
        return v;
    }

    /* ---------- piscina de combustible ---------- */

    static Vox pool(Rand r) {
        int w = 26, g = 9, h = 11;
        Vox v = open(w, h + 6, w, g);
        long s = r.next();
        Rooms m = new Rooms(v, r);
        v.fill(0, g, 0, w - 1, g, w - 1, B.mix("smooth_stone*3,polished_andesite*2"), s);
        v.fill(5, 0, 5, 20, g, 20, B.mix("polished_deepslate*2,deepslate_tiles," + Energy.LEAD), s);
        v.fill(6, 1, 6, 19, g, 19, "white_concrete");
        v.fill(7, 2, 7, 18, g, 18, "water");
        for (int x = 7; x <= 18; x++) for (int z = 7; z <= 18; z++) { // bastidores
            if (x % 4 == 2 || z % 4 == 2) continue;
            boolean rod = (x + z & 1) == 0;
            v.set(x, 2, z, rod ? "sea_lantern" : Energy.COOLER);
            if (rod && Rand.at(s, x, z) < .4) v.set(x, 3, z, Energy.URANITE_PILLAR); // combustible gastado
            else v.set(x, 3, z, rod ? "lightning_rod[facing=up,waterlogged=true]" : Energy.SHIELD);
        }
        v.set(10, 2, 14, "barrel[facing=up]"); m.loot(10, 2, 14, "nuclear_core", Direction.UP); m.loot(14, 2, 10, "nuclear_core", Direction.UP); // al fondo, para quien se atreva
        for (int k = 6; k <= 19; k++) { if (k < 11 || k > 14) { v.set(k, g + 1, 6, "iron_bars"); v.set(k, g + 1, 19, "iron_bars"); } v.set(6, g + 1, k, "iron_bars"); v.set(19, g + 1, k, "iron_bars"); }
        v.walls(1, g + 1, 1, w - 2, g + h, w - 2, B.mix("light_gray_concrete*4,light_blue_terracotta*3," + STEEL + "*2"), s);
        for (int k = 4; k < w - 5; k += 4) for (int q : new int[]{1, w - 2}) { v.fill(k, g + 7, q, k + 2, g + 9, q, r.chance(.5) ? B.AIR : B.s("light_blue_stained_glass_pane")); v.fill(q, g + 7, k, q, g + 9, k + 2, r.chance(.5) ? B.AIR : B.s("light_blue_stained_glass_pane")); }
        v.fill(1, g + h + 1, 1, w - 2, g + h + 1, w - 2, B.mix("gray_concrete*3," + STEEL + "*3"), s);
        for (int x = 5; x < w - 2; x += 5) v.fill(x, g + h, 2, x, g + h, w - 3, girder(false));
        v.fill(11, g + 1, 1, 14, g + 4, 1, B.AIR); v.fill(11, g + 1, w - 2, 14, g + 4, w - 2, B.AIR);
        // puente de recarga sobre el agua
        int bz = r.i(9, 15);
        v.fill(3, g + 2, bz, 22, g + 2, bz + 1, CATWALK); for (int x = 3; x <= 22; x++) { rail(v, x, g + 3, bz - 1, S_); }
        for (int x : new int[]{4, 21}) for (int z = bz; z <= bz + 1; z++) v.set(x, g + 1, z, "yellow_concrete");
        for (int z = bz; z <= bz + 1; z++) { v.set(2, g + 1, z, B.f("polished_andesite_stairs", E)); v.set(23, g + 1, z, B.f("polished_andesite_stairs", W)); }
        v.fill(12, g + 3, bz, 12, g + 5, bz, "yellow_concrete"); for (int y = g - 3; y < g + 2; y++) v.set(12, y, bz + 1, "chain[waterlogged=" + (y <= g) + "]");
        for (int[] q : new int[][]{{3, 3}, {22, 3}, {3, 22}, {22, 22}}) v.set(q[0], g + 6, q[1], "verdant_froglight");
        for (int[] q : new int[][]{{3, 3}, {22, 3}, {3, 22}, {22, 22}}) v.fill(q[0], g + 1, q[1], q[0], g + 5, q[1], "polished_deepslate_wall");
        m.loot(2, g + 1, 5, "nuclear"); m.loot(23, g + 1, 20, "nuclear"); m.loot(23, g + 1, 4, "lab");
        m.spawner(4, g + 1, 21, Mobs.Kind.INFECTED_LAB); m.spawner(20, g + 1, 3, Mobs.Kind.SPECIAL);
        for (int x : new int[]{9, 16}) { decal(v, x, g + 2, 0, "radioactive", N); decal(v, x, g + 2, w - 1, "radioactive", S_); }
        Finish.blast(v, r, r.i(5, 20), g + h + 2, r.i(5, 20), 4); Finish.settle(v, r, 0);
        return v;
    }

    /* ---------- lo demás ---------- */

    static Vox stack(Rand r) {
        int H = 78, c = 5, g = 2;
        Vox v = open(11, H + 4, 11, g);
        long s = r.next();
        boolean cut = r.chance(.3);
        int top = cut ? r.i(48, 62) : H;
        ring(v, c, c, 0, 5.3, g - 1, g + 1, mix(CONC, s));
        for (int y = 2; y <= top; y++) {
            int k = y;
            ring(v, c, c, 1.6, 3.2, g + y, g + y, (x, q, z) -> cut && k > top - 5 && Rand.at(s, x, q, z) < (k - top + 5) * .19 ? B.AIR : B.mix(k > 24 ? (k / 8 & 1) == 0 ? "red_concrete*4,red_terracotta" : PALE : CONC).at(s, x, q, z));
            v.set(c, g + y, c - 4, "create:andesite_ladder[facing=north]|ladder[facing=north]");
        }
        Rooms m = new Rooms(v, r);
        for (int y : new int[]{32, top - 6}) {
            ring(v, c, c, 3.3, 5.3, g + y, g + y, (x, q, z) -> x == c && z == c - 4 ? B.s("create:andesite_ladder[facing=north]|ladder[facing=north]") : B.s(CATWALK));
            for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) { double t = Math.hypot(x - c, z - c); if (t > 4.4 && t <= 5.3) rail(v, x, g + y + 1, z, Math.abs(x - c) > Math.abs(z - c) ? x < c ? W : E : z < c ? N : S_); }
            m.loot(c + 4, g + y + 1, c, y == 32 ? "industrial" : "nuclear");
        }
        if (!cut) v.set(c, g + H + 1, c - 3, "redstone_torch");
        v.fill(c - 1, g + 2, c - 5, c + 1, g + 2, c - 5, B.AIR); v.set(c, g + 1, c - 5, B.f("stone_brick_stairs", S_));
        return v;
    }

    static Vox drums(Rand r) {
        int w = 28, d = 18, g = 1, h = 7;
        Vox v = open(w, h + 4, d, g);
        long s = r.next();
        Rooms m = new Rooms(v, r);
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix(CONC), s);
        for (int x = 1; x < w; x += 5) { for (int z : new int[]{2, d - 2}) post(v, x, g + 1, z, g + h - 1); v.fill(x, g + h, 2, x, g + h, d - 2, girder(false)); }
        v.fill(1, g + 1, d - 1, w - 2, g + h - 1, d - 1, B.mix(STEEL + "*5,waxed_weathered_copper"), s);
        for (int x = 0; x < w; x++) for (int z = 1; z < d; z++) if (Noise.n2(s, x * .2, z * .2) < .72) v.set(x, g + h + 1, z, B.mix(STEEL + "*4,waxed_exposed_copper,waxed_weathered_copper*2").at(s, x, 0, z));
        for (int x = 3; x < w - 3; x += 4) for (int z = 4; z < d - 2; z++) for (int q = 0; q < 2; q++) for (int k = 0; k < 2; k++) { // bidones en filas de dos
            if (z % 6 == 3 || r.chance(.14 + k * .25) || v.empty(x + q, g + k, z)) continue;
            if (r.chance(.035)) { m.loot(x + q, g + 1 + k, z, "nuclear", Direction.UP); continue; }
            v.set(x + q, g + 1 + k, z, r.chance(.12) ? "waxed_exposed_copper" : Rand.at(s ^ 9, x + q, k, z) < .14 ? Energy.LEAD : "yellow_concrete");
            if (q == 1 && r.chance(.35)) decal(v, x + 2, g + 1 + k, z, "radioactive", E);
        }
        for (int k = 0; k < 4; k++) { int x = r.i(3, w - 4), z = r.i(3, d - 4); for (int q = 0; q < 9; q++) { int a = x + r.i(-2, 2), b = z + r.i(-2, 2); v.set(a, g, b, r.pick("verdant_froglight", "lime_concrete", "moss_block", Energy.URANITE)); } } // derrames
        m.loot(2, g + 1, 3, "nuclear"); m.spawner(w - 3, g + 1, 3, Mobs.Kind.WALKERS);
        return v;
    }

    static Vox tanks(Rand r) {
        Vox v = open(32, 14, 16, 1);
        long s = r.next();
        v.fill(0, 1, 0, 31, 1, 15, B.mix("gravel*4," + CONC), s);
        for (int k = 0; k < 2; k++) {
            int cx = 7 + k * 17, h = k == 0 ? 10 : 8;
            ring(v, cx, 8, 0, 6.4, 2, 1 + h, (x, y, z) -> Math.hypot(x - cx, z - 8) > 5.3 || y == 1 + h ? B.mix(y % 4 == 1 ? "iron_block*2," + STEEL : "white_concrete*4,light_gray_concrete*2,waxed_exposed_copper").at(s, x, y, z) : y < 5 ? B.s("water") : B.AIR);
            for (int y = 2; y <= 2 + h; y++) v.set(cx, y, 1, y > 1 + h ? "air" : "create:andesite_ladder[facing=north]|ladder[facing=north]");
            decal(v, cx + 2, 4, 1, "fluid", N);
        }
        pipe(v, 13, 3, 7, 18, 4, 8, s);
        v.fill(14, 2, 11, 17, 3, 13, Energy.COOLER); v.fill(14, 4, 12, 17, 4, 12, Energy.COPPER); // intercambiador
        new Rooms(v, r).loot(15, 2, 3, "industrial");
        if (r.chance(.6)) Finish.blast(v, r, 3, 8, 5, 4); // nunca el segundo tanque: ahí entra la tubería larga (plan.Pipeline)
        return v;
    }

    /** Transformadores, pórticos y barras. La línea sale del pórtico delantero (OUT_*), hacia el norte. */
    static Vox substation(Rand r) {
        int w = 65, d = 34, g = 1;
        Vox v = open(w, 20, d, g);
        long s = r.next();
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("gravel*6,andesite*2,coarse_dirt,light_gray_concrete_powder"), s);
        int c = OUT_X - 104, half = OUT_W / 2, top = g + OUT_Y;
        for (int z : new int[]{OUT_Z - 5, 17}) for (int k : z == 17 ? new int[]{c - 25, c - half, c + half, c + 25} : new int[]{c - half, c, c + half}) { // pórticos de celosía
            for (int x = k; x <= k + 1; x++) for (int y = g + 1; y <= top + 1; y++) v.set(x, y, z, y < g + 3 ? B.mix(CONC).at(s, x, y, z) : (y - g) % 4 == 3 ? B.s("create:industrial_iron_block|iron_block") : B.s(POLE));
            v.set(k, top + 2, z, "lightning_rod");
        }
        v.fill(c - half, top, OUT_Z - 5, c + half + 1, top, OUT_Z - 5, girder(true)); v.fill(c - 25, top, 17, c + 26, top, 17, girder(true));
        for (int x = c - half + 3; x <= c + half - 2; x += 3) { v.set(x, top - 1, OUT_Z - 5, "chain"); v.set(x, top - 2, OUT_Z - 5, "end_rod[facing=down]"); }
        for (int x = c - 22; x <= c + 22; x += 4) { v.set(x, top - 1, 17, "chain"); v.set(x, top - 2, 17, "end_rod[facing=down]"); }
        Rooms m = new Rooms(v, r);
        for (int k = 0; k < 4; k++) { // transformadores entre muros cortafuegos
            int x = 4 + k * 15, z = 21;
            boolean burnt = r.chance(.3);
            v.fill(x - 1, g, z - 1, x + 9, g, z + 7, B.mix(CONC), s);
            v.fill(x + 1, g + 1, z + 1, x + 7, g + 5, z + 5, burnt ? B.mix("polished_basalt,blackstone*2,create:weathered_iron_block|iron_block") : B.mix(Energy.WINDING + "*3," + Energy.CASING + "*2,create:weathered_iron_block|gray_concrete"), s);
            for (int q = x + 1; q <= x + 7; q += 2) { v.fill(q, g + 1, z, q, g + 4, z, "createdeco:industrial_iron_bars|iron_bars"); v.fill(q, g + 1, z + 6, q, g + 4, z + 6, "createdeco:industrial_iron_bars|iron_bars"); }
            for (int q = x + 2; q <= x + 6; q += 2) { v.set(q, g + 6, z + 2, Energy.COPPER); v.set(q, g + 7, z + 2, "quartz_pillar"); Energy.insulator(v, q, g + 8, z + 2); }
            v.fill(x + 3, g + 6, z + 5, x + 6, g + 7, z + 5, HULL);
            v.fill(x + 11, g + 1, z - 1, x + 11, g + 7, z + 8, B.mix(CONC), s);
            decal(v, x + 2, g + 3, z, "electrical", N); decal(v, x + 4, g + 2, z, "warning", N);
            if (k % 2 == 0) m.loot(x + 9, g + 1, z + 4, "electronics");
        }
        for (int k = 0; k < 9; k++) { // interruptores y seccionadores
            int x = 5 + k * 7;
            for (int z : new int[]{9, 13}) { v.set(x, g + 1, z, "polished_andesite"); v.set(x, g + 2, z, "quartz_pillar"); v.set(x, g + 3, z, Energy.WINDING); v.set(x, g + 4, z, "lightning_rod"); }
            v.fill(x, g + 5, 9, x, g + 5, 13, girder(false));
        }
        for (int x : new int[]{13, 49}) Energy.transformer(v, x, g + 1, 15, Direction.Axis.X, 2);
        v.fill(28, g + 1, 29, 36, g + 4, 33, B.mix(CONC), s); v.fill(29, g + 1, 30, 35, g + 3, 32, B.AIR); v.fill(32, g + 1, 29, 32, g + 2, 29, B.AIR);
        m.loot(29, g + 1, 32, "electronics"); m.loot(35, g + 1, 32, "nuclear"); m.spawner(34, g + 1, 30, Mobs.Kind.WALKERS);
        if (r.chance(.5)) { Finish.blast(v, r, c + 26, top, 17, 4); Finish.settle(v, r, .3); }
        return v;
    }

    /* ---------- recinto ---------- */

    private static boolean road(int x, int z) {
        return x >= 84 && x <= 91 && z < 45 || z >= 39 && z <= 45 && x >= 6 && x <= 169 || z >= 79 && z <= 84 && x >= 50 && x <= 125 || z >= 112 && z <= 118 && x >= 6 && x <= 169
                || x >= 88 && x <= 92 && z >= 79 && z <= 118 || x >= 2 && x <= 4 && z >= 39 && z <= 118 || x >= 171 && x <= 173 && z >= 39 && z <= 118;
    }

    private static Vox yard(Rand r, int hurt, Theme th) {
        int g = 1, e = S - 1;
        Vox v = open(S, 18, S, g);
        long s = r.next();
        B.Mix asphalt = B.mix("gray_concrete*10,gray_concrete_powder*3,cyan_terracotta*2"), torn = B.mix("gravel*3,coarse_dirt*3,gray_concrete_powder,cobbled_deepslate"), slab = B.mix(CONC), wild = B.mix(th == Theme.DRY ? "coarse_dirt*3,sand*3,gravel" : "grass_block*8,coarse_dirt*2,moss_block");
        for (int x = 0; x <= e; x++) for (int z = 0; z <= e; z++) {
            double n = Noise.fbm(s, x * .07, z * .07), k = Rand.at(s, x, z);
            boolean lot = x >= 8 && x <= 49 && z >= 6 && z <= 36, pave = road(x, z) || lot || x > 50 && x < 82 && z > 4 && z < 38;
            v.set(x, 0, z, "dirt");
            v.set(x, g, z, pave ? n > .66 && k < (n - .6) * 4 ? torn.at(s, x, 0, z) : (road(x, z) || lot ? asphalt : slab).at(s, x, 0, z) : n > .5 ? wild.at(s, x, 0, z) : z > 44 && z < 119 && k > (n - .3) * 3 ? slab.at(s, x, 0, z) : wild.at(s, x, 0, z));
            if (lot && (z == 6 || z == 14 || z == 22 || z == 29)) continue;
            if (lot && x % 4 == 0 && (z < 12 || z > 19 && z < 26 || z > 31) && k < .85) v.set(x, g, z, "white_concrete");
            if (x == 87 && z < 38 && z % 5 < 3 || z == 42 && x % 5 < 3 && x > 8 && x < 167 || z == 115 && x % 5 < 3 && x > 8 && x < 167) if (k < .8) v.set(x, g, z, "yellow_concrete");
            if (hurt < 2) { // grafito y ceniza despedidos por el reactor reventado
                double d = Math.hypot(x - (hurt == 0 ? 28.5 : 147.5), z - 73.5);
                if (d < 48 && k < .13 * (1 - d / 48)) { v.set(x, g + 1, z, B.mix(GRAPHITE).at(s, x, 1, z)); if (k < .02) v.set(x, g, z, "magma_block"); }
                else if (d < 40 && n > .45 && k > .55) v.set(x, g, z, B.mix("coarse_dirt*2,cobbled_deepslate,tuff,gravel").at(s, x, 2, z));
            }
        }
        // valla con postes, alambre y carteles
        for (int k = 0; k <= e; k++) for (int side = 0; side < 4; side++) {
            int x = side < 2 ? k : side == 2 ? 0 : e, z = side == 0 ? 0 : side == 1 ? e : k;
            if (side == 0 && k >= 83 && k <= 92) continue;
            boolean post = k % 11 == 0 || k == e;
            double n = Noise.n2(s + side, k / 7., 0);
            if (post) v.fill(x, g + 1, z, x, g + 4, z, B.mix(CONC), s);
            else if (n < .8) { v.fill(x, g + 1, z, x, g + (n > .68 ? 1 : 3), z, "createdeco:industrial_iron_mesh_fence|iron_bars"); if (n < .6) v.set(x, g + 4, z, "iron_bars"); }
        }
        for (int k = 11; k < e; k += 22) { // miran hacia dentro: fuera del recinto no se escribe
            if (k != 88) decal(v, k, g + 2, 1, r.pick("radioactive", "warning", "no_entry"), S_);
            decal(v, k, g + 2, e - 1, "radioactive", N); decal(v, 1, g + 2, k, "radioactive", E); decal(v, e - 1, g + 2, k, r.pick("radioactive", "skull"), W);
        }
        // entrada: pilares con rótulo, barreras y garita
        for (int x : new int[]{82, 93}) { v.fill(x, g + 1, 2, x, g + 5, 2, B.mix(CONC), s); v.set(x, g + 6, 2, "sea_lantern"); decal(v, x, g + 3, 1, "radioactive", N); decal(v, x, g + 4, 1, "no_entry", N); }
        v.fill(82, g + 7, 2, 93, g + 7, 2, "yellow_concrete"); for (int x = 83; x < 93; x += 2) v.set(x, g + 7, 2, "black_concrete");
        v.fill(82, g + 1, 5, 82, g + 2, 5, "polished_andesite"); v.fill(83, g + 2, 5, 86, g + 2, 5, "red_concrete"); v.set(84, g + 2, 5, "white_concrete"); v.set(86, g + 2, 5, "white_concrete");
        Rooms m = new Rooms(v, r);
        v.fill(94, g + 1, 4, 100, g + 4, 10, B.mix(CONC), s); v.fill(95, g + 1, 5, 99, g + 3, 9, B.AIR); v.fill(94, g + 2, 6, 94, g + 3, 8, "glass_pane"); v.fill(96, g + 2, 4, 98, g + 3, 4, r.chance(.5) ? "air" : "glass_pane");
        v.fill(97, g + 1, 10, 97, g + 2, 10, B.AIR); v.fill(93, g + 5, 3, 101, g + 5, 11, "polished_andesite_slab");
        m.table(95, g + 1, 7); m.chair(96, g + 1, 7, W); m.loot(99, g + 1, 5, "military"); m.loot(95, g + 1, 9, "medicine");
        // tuberías de vapor de los reactores a las turbinas y de agua a las torres
        for (int x : new int[]{52, 122}) pipe(v, x, g + 14, 64, x + 1, g + 14, 65, s);
        for (int x : new int[]{53, 119}) { pipe(v, x, g + 1, 87, x + 1, g + 2, 111, s); pipe(v, x, g + 1, 119, x + 1, g + 2, 123, s); pipe(v, x, g, 112, x + 1, g, 118, s); for (int z = 88; z < 111; z += 6) v.fill(x - 1, g + 1, z, x + 2, g + 1, z, B.mix(CONC), s); }
        // coches abandonados
        for (int row : new int[]{6, 20, 31}) for (int x = 10; x < 46; x += 4) if (r.chance(.3)) Wrecks.park(v, r, Wrecks.anyCar(r), x, row == 31 ? 30 : row, r.chance(.5) ? N : S_);
        Wrecks.park(v, r, Wrecks.truck(r, 1), 86, 24, N); Wrecks.park(v, r, Wrecks.truck(r, 0), 100, 40, E); Wrecks.park(v, r, Wrecks.anyCar(r), 40, 41, E);
        for (int k = 0; k < 10; k++) { // farolas
            int x = k < 5 ? 14 + k * 36 : 14 + (k - 5) * 36, z = k < 5 ? 38 : 111;
            if (road(x, z) || !v.empty(x, g + 1, z)) continue;
            v.fill(x, g + 1, z, x, g + 7, z, "polished_deepslate_wall"); v.set(x, g + 8, z, "createdeco:yellow_industrial_iron_lamp[facing=up,lit=false]|lantern");
        }
        // árboles que han crecido entre el hormigón
        if (th != Theme.DRY) for (int k = 0; k < 70; k++) { int x = r.i(4, e - 4), z = r.i(4, e - 4); BlockState b = v.get(x, g, z); if (b.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && v.empty(x, g + 1, z)) tree(v, r, x, g, z, th); }
        m.spawner(45, g + 1, 38, Mobs.Kind.WALKERS); m.spawner(108, g + 1, 80, Mobs.Kind.WALKERS); m.spawner(66, g + 1, 119, Mobs.Kind.WALKERS); m.spawner(120, g + 1, 47, Mobs.Kind.SPECIAL);
        m.loot(47, g + 1, 38, "camp"); m.loot(119, g + 1, 98, "storage");
        return v;
    }

    static void tree(Vox v, Rand r, int x, int g, int z, Theme th) {
        String w = th == Theme.COLD ? "spruce" : th == Theme.LUSH ? "jungle" : r.pick("oak", "birch");
        int h = r.i(3, 6);
        for (int y = h - 2; y <= h + 1; y++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (Math.abs(a) + Math.abs(b) <= (y > h ? 1 : y == h ? 2 : 3) && !r.chance(.12) && v.empty(x + a, g + 1 + y, z + b)) v.set(x + a, g + 1 + y, z + b, w + "_leaves[persistent=true]");
        v.fill(x, g + 1, z, x, g + h, z, w + "_log");
    }
}
