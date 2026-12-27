package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.TokyoGeoCitadel;
import com.fallencities.build.TokyoGeoShaft;
import com.fallencities.build.Vox;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Tokyo;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Meseta, laderas, rampas de subida y geofrente con todo lo que hay dentro. Cada chunk calcula sus columnas a partir de la
 * geometría de {@link Tokyo} y del terreno natural que tiene debajo, así que no depende de sus vecinos.
 */
public final class TokyoGround {
    /** Lo que ha costado, para las pruebas. */
    public static final LongAdder NANOS = new LongAdder(), CHUNKS = new LongAdder();
    /** Alto de la muralla y ancho del paseo de su pie. */
    private static final int WALL = 10, BERM = 4;
    /** Medio ancho de las rampas, largo de su subida y lo que se alargan más allá del pie para casar con el campo. */
    private static final int LANE = 6, RUN = Tokyo.SKIRT - 1, APRON = 30; // la subida acaba en el borde, al ras de la calle
    /** Grosor de roca bajo el suelo del geofrente. */
    private static final int BED = 10;

    private static final Map<Long, Vox> CITADELS = new ConcurrentHashMap<>(), SHAFTS = new ConcurrentHashMap<>();

    private final W w;
    private final Tokyo t;
    private final long seed;
    /** Caminos y calles que ya ha pintado este chunk. */
    private Cols cols;
    /** Centros del cuartel general y del lago. */
    private final int hx, hz, lx, lz;

    private TokyoGround(W w, Tokyo t) {
        this.w = w; this.t = t; seed = t.seed;
        hx = t.x; hz = t.z + Tokyo.HQZ;
        lx = t.x + 18; lz = t.z - 108;
    }

    static void run(W w, Tokyo t, WorldPlan p) {
        long from = System.nanoTime();
        TokyoGround g = new TokyoGround(w, t);
        g.cols = p.cols(w.x0 >> 4, w.z0 >> 4);
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) g.column(x, z, p.t.sea);
        g.woods();
        g.hanging();
        g.citadel();
        g.shaft();
        NANOS.add(System.nanoTime() - from);
        CHUNKS.increment();
    }

    /* ---------- columnas ---------- */

    private void column(int x, int z, int sea) {
        double d = Math.hypot(x - t.x, z - t.z);
        if (d >= Tokyo.R + Tokyo.SKIRT + APRON) return;
        // la carretera que llega a una compuerta ya trae su propio desmonte: no se le toca
        if (d >= Tokyo.R + Tokyo.SKIRT - 1 && cols.kind[cols.i(x, z)] != Cols.NONE) return;
        int high = Math.min(w.max - 2, Math.max(w.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), w.chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z)) + 1);
        int n = Math.min(high, w.chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z));
        while (n > w.min + 1 && !W.ground(w.get(x, n, z))) n--;
        BlockState skin = skin(w.get(x, n, z));
        boolean cavity = d < Tokyo.G + 5;
        int from = cavity ? cavity(x, z, d) + 1 : n + 1;

        int h;
        if (d <= Tokyo.R) h = t.top;
        else if (d < Tokyo.R + Tokyo.SKIRT) h = slope(x, z, d, n);
        else h = n;

        // rampas: along va del centro hacia el pie, side de lado
        int dx = x - t.x, dz = z - t.z;
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        int along = Math.abs(alongX ? dx : dz), side = Math.abs(alongX ? dz : dx);
        boolean road = false;
        int half = 0;
        if (along >= Tokyo.R - 12 && side <= LANE + 28) {
            int in = Tokyo.R + Tokyo.SKIRT - along;
            if (in >= 0) {
                double y = t.ground + (t.top - t.ground) * Math.min(1, in / (double) RUN);
                if (side <= LANE) { half = (int) Math.round(2 * y); h = Math.floorDiv(half, 2); road = true; }
                else h = clamp(h, (int) Math.floor(y - (side - LANE) * .9), (int) Math.ceil(y + (side - LANE) * .9));
            } else {
                // más allá del pie, donde llega la carretera: el campo se acerca poco a poco a su cota
                double slack = (-in + Math.max(0, side - LANE)) * .5;
                h = clamp(h, (int) Math.floor(t.ground - slack), (int) Math.ceil(t.ground + slack));
                half = 2 * h;
                road = side <= LANE && in > -14 && h != n;
            }
        }

        boolean wall = d > Tokyo.R - 2 && d <= Tokyo.R && !road;
        if (h != n || d < Tokyo.R + Tokyo.SKIRT && (road || d <= Tokyo.R + BERM)) {
            // relleno: roca maciza, sin cuevas ni agua
            for (int y = Math.max(from, Math.min(n, h) - 3); y < h; y++) {
                BlockState s = y >= h - 3 ? skin.is(BlockTags.SAND) ? B.s("sandstone") : B.s("dirt") : B.s("stone");
                if (y >= h - 3 || !W.ground(w.get(x, y, z))) w.set(x, y, z, s);
            }
            if (d <= Tokyo.R) for (int y = from; y < h - 3; y++) if (!W.ground(w.get(x, y, z))) w.set(x, y, z, B.s("stone"));
            w.set(x, h, z, h < sea - 1 ? B.s("gravel") : skin);
            // todo lo de encima, fuera (menos el mar que quede por encima de la ladera)
            for (int y = h + 1; y <= Math.min(w.max - 1, high + 12); y++) {
                BlockState s = w.get(x, y, z);
                if (s.isAir() || d > Tokyo.R && !road && y < sea && !s.getFluidState().isEmpty()) continue;
                w.set(x, y, z, B.AIR);
            }
        } else if (d <= Tokyo.R) {
            for (int y = from; y < h; y++) if (!W.ground(w.get(x, y, z))) w.set(x, y, z, B.s("stone"));
        }

        if (d > Tokyo.R + BERM + 1 && d < Tokyo.R + Tokyo.SKIRT && !road && h >= sea && !skin.is(BlockTags.SAND)) meadow(x, z, h);
        if (wall) rampart(x, z, d, n);
        else if (road) pave(x, z, half, along, side, h);
        else if (d > Tokyo.R && d < Tokyo.R + BERM + 1 && h == t.top - WALL) w.set(x, h, z, B.s(d > Tokyo.R + BERM - 1 ? "smooth_quartz" : "light_gray_concrete"));
        // barandas y farolas al borde de las rampas
        if (!road && side == LANE + 1 && along > Tokyo.R && along <= Tokyo.R + Tokyo.SKIRT) {
            double y = t.ground + (t.top - t.ground) * Math.min(1, (Tokyo.R + Tokyo.SKIRT - along) / (double) RUN);
            int ry = (int) Math.floor(y);
            for (int k = h + 1; k <= ry; k++) w.set(x, k, z, B.s("stone"));
            if (along % 12 == 0) { for (int k = 1; k <= 3; k++) w.set(x, ry + k, z, B.s("quartz_pillar")); w.set(x, ry + 4, z, B.s("sea_lantern")); }
            else w.set(x, ry + 1, z, B.s("diorite_wall"));
        }
    }

    /** La ladera no es un talud liso de tierra: praderas de musgo, hierba suelta y algún peñasco. */
    private void meadow(int x, int z, int h) {
        double m = Noise.fbm(seed ^ 0x3AD, x / 21.0, z / 21.0), u = Rand.at(seed ^ 0x3AE, x, z);
        if (m > .52) w.set(x, h, z, B.s("moss_block"));
        else if (m < .3 && u < .5) w.set(x, h, z, B.s(u < .3 ? "mossy_cobblestone" : "andesite"));
        else if (u < .14) w.set(x, h + 1, z, B.s(u < .11 ? "short_grass" : "fern"));
    }

    private static int clamp(int v, int lo, int hi) { return v < lo ? lo : Math.min(v, hi); }

    /** La ladera: parte del pie de la muralla y llega tendida al terreno natural. */
    private int slope(int x, int z, double d, int n) {
        double base = t.top - Math.max(0, Math.min(WALL, t.top - n));
        double q = Math.max(0, Math.min(1, (d - Tokyo.R - BERM) / (Tokyo.SKIRT - BERM)));
        double s = q * q * (3 - 2 * q);
        double wob = (Noise.fbm(seed ^ 0x51, x / 17.0, z / 17.0) - .5) * 8 * Math.sin(Math.PI * q);
        return (int) Math.round(base + (n - base) * s + wob);
    }

    private BlockState skin(BlockState s) {
        // el barro, al nivelar un pantano, deja una explanada negra y pelada: se cubre de hierba
        if (s.is(BlockTags.SAND) || s.is(BlockTags.DIRT) && !s.is(net.minecraft.world.level.block.Blocks.DIRT) && !s.is(net.minecraft.world.level.block.Blocks.MUD) || s.is(BlockTags.TERRACOTTA)) return s;
        return B.s("grass_block");
    }

    /** La muralla del borde: hormigón blanco, pilastras cada pocos metros y una línea de luz. */
    private void rampart(int x, int z, double d, int n) {
        int base = t.top - WALL;
        double arc = Math.atan2(z - t.z, x - t.x) * Tokyo.R;
        boolean rib = Math.floorMod((int) Math.round(arc), 12) <= 1;
        for (int y = Math.min(base, n) - 1; y <= t.top; y++) {
            String s = rib ? "smooth_quartz" : y == t.top - 2 ? "sea_lantern" : y == t.top - 4 ? "light_gray_concrete" : "white_concrete";
            w.set(x, y, z, B.s(s));
        }
        if (d > Tokyo.R - 1) w.set(x, t.top + 1, z, B.s("smooth_quartz_slab"));
    }

    /** Calzada de la rampa: h2 es la altura en medios bloques. */
    private void pave(int x, int z, int h2, int along, int side, int h) {
        boolean edge = side == LANE, mid = side == 0 && along % 6 < 3;
        String full = edge ? "smooth_quartz" : mid ? "calcite" : "polished_andesite";
        w.set(x, h, z, B.s(full));
        if ((h2 & 1) != 0) w.set(x, h + 1, z, B.s(edge ? "smooth_quartz_slab" : mid ? "diorite_slab" : "polished_andesite_slab"));
    }

    /* ---------- geofrente ---------- */

    private static boolean solid(BlockState s) { return W.ground(s) && !s.is(net.minecraft.world.level.block.Blocks.GRAVEL) && !s.is(BlockTags.SAND); }

    /** Suelo, hueco, cielo y roca de la columna. Devuelve hasta dónde llega lo que ya queda escrito. */
    private int cavity(int x, int z, double d) {
        int floor = Tokyo.FLOOR;
        int c = d < Tokyo.G ? t.ceil(x, z) : floor;
        int in = ceilAt(d - 1.5), shell = ceilAt(d - 3) + 3;
        int from = floor - BED;
        if (d < Tokyo.G) {
            double v = lake(x, z);
            int top = height(x, z, d);
            if (v < 1) {
                int bed = floor - 2 - (int) Math.min(5, (1 - v) * 9);
                for (int y = from; y < bed; y++) if (!solid(w.get(x, y, z))) w.set(x, y, z, B.s("deepslate"));
                w.set(x, bed, z, B.s(Rand.at(seed ^ 0x1A, x, z) < .7 ? "sand" : "clay"));
                for (int y = bed + 1; y < floor; y++) w.set(x, y, z, B.s("water"));
                if (Math.floorMod(x, 9) == 2 && Math.floorMod(z, 9) == 2) w.set(x, bed + 1, z, B.s("light[level=15,waterlogged=true]"));
                else if (Rand.at(seed ^ 0x1B, x, z) < .03) w.set(x, bed + 1, z, B.s("seagrass"));
                top = floor - 1;
            } else {
                for (int y = from; y < top - 3; y++) if (!solid(w.get(x, y, z))) w.set(x, y, z, B.s("deepslate"));
                for (int y = Math.max(from, top - 3); y < top; y++) w.set(x, y, z, B.s("dirt"));
                ground(x, z, d, top, v);
            }
            int clear = top + 1;
            if (v >= 1) clear = dress(x, z, d, top);
            for (int y = clear; y < c; y++) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
            // luz sin lámpara, a poca altura: el cielo queda demasiado lejos para alumbrar el suelo
            if (Math.floorMod(x, 10) == 3 && Math.floorMod(z, 10) == 3 && v >= 1 && top + 4 < c) {
                if (w.get(x, top + 3, z).isAir()) w.set(x, top + 3, z, B.s("light[level=15]"));
            }
            from = Math.max(c, top + 1);
        }
        // cielo (o muro, al borde): lo que se ve desde dentro
        int face = Math.max(c, in);
        for (int y = from; y <= face; y++) w.set(x, y, z, y < floor + 12 && d > Tokyo.G - 8 ? rim(x, y, z) : sky(x, z, d));
        for (int y = Math.max(from, face + 1); y <= shell; y++) if (!solid(w.get(x, y, z))) w.set(x, y, z, B.s(y < 0 ? "deepslate" : "stone"));
        return Math.max(shell, face);
    }

    private int ceilAt(double d) {
        double q = Math.max(0, d) / Tokyo.G;
        return q >= 1 ? Tokyo.FLOOR : Tokyo.FLOOR + (int) Math.round((t.top - Tokyo.CRUST - Tokyo.FLOOR) * Math.sqrt(1 - q * q));
    }

    private BlockState rim(int x, int y, int z) {
        int f = y - Tokyo.FLOOR;
        if (f == 4) return B.s("sea_lantern");
        if (f == 9) return B.s("cyan_concrete");
        return B.s(Math.floorMod(x + z, 9) == 0 ? "smooth_quartz" : f < 2 ? "light_gray_concrete" : "white_concrete");
    }

    /** Lámpara, fondo y junta de cada banda del cielo, del centro al borde: del ámbar al turquesa. */
    private static final String[][] SKY = {
            {"ochre_froglight", "yellow_concrete", "orange_concrete"},
            {"ochre_froglight", "orange_concrete", "orange_terracotta"},
            {"pearlescent_froglight", "pink_concrete", "pink_terracotta"},
            {"pearlescent_froglight", "magenta_terracotta", "purple_terracotta"},
            {"verdant_froglight", "cyan_concrete", "cyan_terracotta"}};

    /** Cielo artificial: paneles hexagonales con su lámpara en medio. */
    private BlockState sky(int x, int z, double d) {
        double size = 12, qx = (Math.sqrt(3) / 3 * (x - t.x) - (z - t.z) / 3.0) / size, qz = 2.0 / 3 * (z - t.z) / size;
        double rx = Math.round(qx), rz = Math.round(qz), ry = Math.round(-qx - qz);
        double ex = Math.abs(rx - qx), ez = Math.abs(rz - qz), ey = Math.abs(ry + qx + qz);
        if (ex > ey && ex > ez) rx = -ry - rz;
        else if (ez > ey) rz = -rx - ry;
        double px = x - t.x - size * Math.sqrt(3) * (rx + rz / 2), pz = z - t.z - size * 1.5 * rz;
        double dc = Math.hypot(px, pz), edge = Math.max(Math.abs(px), Math.abs(px) / 2 + Math.abs(pz) * Math.sqrt(3) / 2);
        double q = d / Tokyo.G + (Noise.n2(seed ^ 0x5C, x / 9.0, z / 9.0) - .5) * .13;
        String[] band = SKY[q < .28 ? 0 : q < .5 ? 1 : q < .68 ? 2 : q < .84 ? 3 : 4];
        boolean lamp = dc < 3.4 || Rand.at(seed ^ 0x5D, x, z) < (q < .5 ? .09 : .05);
        return B.s(lamp ? band[0] : edge > size * .866 - 1.1 ? band[2] : band[1]);
    }

    /* ---------- suelo del geofrente ---------- */

    /** Menor de 1 dentro del lago. */
    private double lake(int x, int z) {
        double a = (x - lx) / 60.0, b = (z - lz) / 42.0, v = Math.sqrt(a * a + b * b);
        if (v > 1.8) return v;
        return v + (Noise.fbm(seed ^ 9, x / 23.0, z / 23.0) - .5) * .55;
    }

    /** Lo que separa del paseo más cercano (negativo encima de él). */
    private double path(int x, int z, double d) {
        int dx = x - t.x, dz = z - t.z;
        double p = Math.abs(d - (Tokyo.G - 11)) - 2.5;
        if (d >= 8 && d < Tokyo.G - 11) p = Math.min(p, Math.abs(dz) - 3.0); // este y oeste
        if (dz > 0 && dz < Tokyo.HQZ - TokyoGeoCitadel.HALF + 2) p = Math.min(p, Math.abs(dx) - 4.0); // al cuartel
        if (dz < 0 && z > lz + 26) p = Math.min(p, Math.abs(dx - (lx - t.x) * Math.min(1, -dz / 50.0)) - 3.0); // al muelle
        p = Math.min(p, d - 17); // plaza del pie del pozo
        return p;
    }

    private double hq(int x, int z) { return Math.max(Math.abs(x - hx), Math.abs(z - hz)) - TokyoGeoCitadel.HALF - 3; }

    private boolean pier(int x, int z) {
        return Math.abs(x - lx) <= 2 && z >= lz + 4 && z <= lz + 48 || Math.abs(x - lx) <= 7 && Math.abs(z - lz) <= 6;
    }

    /** Altura del bloque de suelo: colinas suaves, llanas junto a todo lo construido. */
    private int height(int x, int z, double d) {
        int base = Tokyo.FLOOR - 1;
        double hill = Math.max(0, Noise.fbm(seed ^ 0x411, x / 46.0, z / 46.0) - .36) * 22;
        if (hill <= 0) return base;
        double m = Math.min(smooth((hq(x, z) - 2) / 18), smooth((lake(x, z) - 1.2) * 1.6));
        m = Math.min(m, smooth((Tokyo.G - 18 - d) / 18));
        m = Math.min(m, smooth(path(x, z, d) / 12));
        return base + (int) Math.round(hill * m);
    }

    private static double smooth(double q) { q = Math.max(0, Math.min(1, q)); return q * q * (3 - 2 * q); }

    private void ground(int x, int z, double d, int top, double lake) {
        String s;
        double p = path(x, z, d);
        if (p <= 0) s = p > -1 ? "light_gray_concrete" : "white_concrete";
        else if (hq(x, z) <= 0) s = Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0 ? "light_gray_concrete" : "white_concrete";
        else if (lake < 1.2) s = "sand";
        else s = Noise.n2(seed ^ 0x6, x / 8.0, z / 8.0) > .66 ? "moss_block" : "grass_block";
        w.set(x, top, z, B.s(s));
    }

    /** Muelle, faroles y hierbas. Devuelve la primera altura que hay que vaciar. */
    private int dress(int x, int z, double d, int top) {
        double p = path(x, z, d);
        // faroles junto a los paseos, cada quince pasos
        if (p > .5 && p <= 1.5 && d > 19 && Math.floorMod(x + z, 15) == 0) {
            for (int k = 1; k <= 3; k++) w.set(x, top + k, z, B.s("diorite_wall"));
            w.set(x, top + 4, z, B.s("sea_lantern"));
            return top + 5;
        }
        if (p <= 0 || hq(x, z) <= 0 || lake(x, z) < 1.2) return top + 1;
        double u = Rand.at(seed ^ 0x7, x, z);
        if (u > .16) return top + 1;
        w.set(x, top + 1, z, B.s(u < .11 ? "short_grass" : u < .13 ? "fern" : u < .145 ? "azure_bluet" : u < .152 ? "lily_of_the_valley" : "moss_carpet"));
        return top + 2;
    }

    /* ---------- árboles y muelle ---------- */

    private void woods() {
        // el muelle va sobre el agua
        for (int x = w.x0; x < w.x0 + 16; x++) for (int z = w.z0; z < w.z0 + 16; z++) if (pier(x, z) && lake(x, z) < 1.25) {
            w.set(x, Tokyo.FLOOR - 1, z, B.s("smooth_quartz"));
            w.set(x, Tokyo.FLOOR, z, B.AIR);
            boolean post = Math.abs(x - lx) == 7 && Math.abs(z - lz) == 6 || Math.abs(x - lx) == 2 && Math.floorMod(z - lz, 14) == 8;
            if (post) { w.set(x, Tokyo.FLOOR, z, B.s("diorite_wall")); w.set(x, Tokyo.FLOOR + 1, z, B.s("diorite_wall")); w.set(x, Tokyo.FLOOR + 2, z, B.s("sea_lantern")); }
        }
        int cell = 7;
        for (int i = Math.floorDiv(w.x0 - 4, cell); i <= Math.floorDiv(w.x0 + 19, cell); i++) for (int j = Math.floorDiv(w.z0 - 4, cell); j <= Math.floorDiv(w.z0 + 19, cell); j++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x72EE, i, j));
            int x = i * cell + r.i(1, 5), z = j * cell + r.i(1, 5);
            double d = Math.hypot(x - t.x, z - t.z);
            boolean dense = Noise.fbm(seed ^ 3, x / 38.0, z / 38.0) > .47;
            if (!r.chance(dense ? .9 : d > Tokyo.R ? .45 : .07)) continue;
            if (d < Tokyo.G - 4) {
                if (d < 22 || d > Tokyo.G - 17 || path(x, z, d) < 4 || hq(x, z) < 5 || lake(x, z) < 1.3) continue;
                tree(x, height(x, z, d), z, r);
            } else if (d > Tokyo.R + Tokyo.SKIRT * .34 && d < Tokyo.R + Tokyo.SKIRT - 4) {
                // en la ladera el suelo solo se sabe dentro del chunk: la copa no puede salirse
                if (Noise.fbm(seed ^ 3, x / 38.0, z / 38.0) < .4 || x < w.x0 + 2 || x > w.x0 + 13 || z < w.z0 + 2 || z > w.z0 + 13) continue;
                if (Math.min(Math.abs(x - t.x), Math.abs(z - t.z)) < 18) continue;
                int y = w.chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) + 12;
                while (y > w.min + 1 && !W.ground(w.get(x, y, z))) y--;
                if (!w.get(x, y + 1, z).getFluidState().isEmpty()) continue;
                if (w.get(x, y, z).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || w.get(x, y, z).is(net.minecraft.world.level.block.Blocks.MOSS_BLOCK)) tree(x, y, z, r);
            }
        }
    }

    private void leaf(int x, int y, int z, BlockState s) { if (w.in(x, z) && w.get(x, y, z).isAir()) w.set(x, y, z, s); }

    private void tree(int x, int y, int z, Rand r) {
        double u = r.d();
        String log, leaves;
        int h;
        if (u < .45) { log = "spruce_log"; leaves = "spruce_leaves[persistent=true]"; h = r.i(5, 9); }
        else if (u < .75) { log = "oak_log"; leaves = u < .65 ? "azalea_leaves[persistent=true]" : "flowering_azalea_leaves[persistent=true]"; h = r.i(3, 5); }
        else { log = "birch_log"; leaves = "birch_leaves[persistent=true]"; h = r.i(4, 7); }
        BlockState l = B.s(leaves);
        for (int k = 1; k <= h; k++) w.set(x, y + k, z, B.s(log));
        if (u < .45) {
            // en punta: discos que se van cerrando
            for (int k = 2; k <= h + 1; k++) {
                int q = k > h - 1 ? 1 : (h - k) % 2 == 0 ? 1 : 2;
                for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++) if (Math.abs(a) + Math.abs(b) <= q + (q >> 1)) leaf(x + a, y + k, z + b, l);
            }
            leaf(x, y + h + 2, z, l);
        } else for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int k = -1; k <= 2; k++) {
            if (a * a + b * b + k * k * 1.6 <= 6.2) leaf(x + a, y + h + k, z + b, l);
        }
    }

    /* ---------- edificios colgantes ---------- */

    /** Prismas hexagonales que cuelgan de la cúpula, con ventanas encendidas y una aguja de luz debajo. */
    private void hanging() {
        for (Tokyo.Hang q : t.hanging()) {
            int reach = q.half() + 2;
            if (q.x() + reach < w.x0 || q.x() - reach > w.x0 + 15 || q.z() + reach < w.z0 || q.z() - reach > w.z0 + 15) continue;
            int bottom = t.ceil(q.x(), q.z()) - q.drop();
            long hs = Rand.hash(seed ^ 0x4A, q.x(), q.z());
            for (int x = Math.max(w.x0, q.x() - reach); x <= Math.min(w.x0 + 15, q.x() + reach); x++) for (int z = Math.max(w.z0, q.z() - reach); z <= Math.min(w.z0 + 15, q.z() + reach); z++) {
                int dx = x - q.x(), dz = z - q.z(), c = t.ceil(x, z);
                double hex = Math.max(Math.abs(dz) * 1.1547, Math.abs(dx) + Math.abs(dz) * .577);
                for (int y = bottom; y < c; y++) {
                    double rad = q.half() - Math.max(0, bottom + 5 - y) * .8;
                    if (y >= c - 3 && hex <= q.half() + 1.5) { w.set(x, y, z, B.s(y == c - 2 ? "sea_lantern" : "smooth_quartz")); continue; }
                    if (hex > rad) continue;
                    w.set(x, y, z, hung(hs, x, y - bottom, z, dx, dz, hex > rad - 1.3, rad, hex));
                }
            }
            if (w.in(q.x(), q.z())) for (int y = bottom - 4; y < bottom; y++) w.set(q.x(), y, q.z(), B.s(y == bottom - 4 ? "sea_lantern" : "end_rod[facing=down]"));
        }
    }

    private BlockState hung(long hs, int x, int f, int z, int dx, int dz, boolean shell, double rad, double hex) {
        if (f == 0) return B.s(hex > rad - 1.3 ? "sea_lantern" : "gray_concrete");
        if (!shell) return B.s("gray_concrete");
        boolean edge = Math.abs(dz) * 1.1547 > hex - .9 && Math.abs(dx) + Math.abs(dz) * .577 > hex - .9;
        if (edge) return B.s("light_gray_concrete");
        if (f % 5 == 0) return B.s("cyan_terracotta");
        if (f % 5 == 2 || f % 5 == 3) {
            long k = Rand.hash(hs, Math.floorDiv(x, 2), Math.floorDiv(z, 2), f / 5);
            return B.s(Math.floorMod(k, 5) == 0 ? "pearlescent_froglight" : Math.floorMod(k, 5) < 3 ? "light_blue_stained_glass" : "blue_stained_glass");
        }
        return B.s("light_gray_concrete");
    }

    /* ---------- cuartel general y pozo ---------- */

    private void citadel() {
        int half = TokyoGeoCitadel.MID;
        if (hx + half < w.x0 || hx - half > w.x0 + 15 || hz + half < w.z0 || hz - half > w.z0 + 15) return;
        Vox v = CITADELS.computeIfAbsent(seed, TokyoGeoCitadel::make);
        w.blit(v, hx - half, Tokyo.FLOOR - 1 - v.g, hz - half, false);
    }

    private void shaft() {
        int mid = TokyoGeoShaft.MID;
        if (t.x + mid < w.x0 || t.x - mid > w.x0 + 15 || t.z + mid < w.z0 || t.z - mid > w.z0 + 15) return;
        Vox v = SHAFTS.computeIfAbsent(seed, k -> TokyoGeoShaft.make(Tokyo.FLOOR, t.top + 1));
        w.blit(v, t.x - mid, Tokyo.FLOOR - TokyoGeoShaft.BASE, t.z - mid, false);
    }
}
