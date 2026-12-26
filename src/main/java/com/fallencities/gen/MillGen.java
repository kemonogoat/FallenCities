package com.fallencities.gen;

import com.fallencities.Blueprints;
import com.fallencities.FCConfig;
import com.fallencities.Rotors;
import com.fallencities.build.*;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Terrain;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Molino dentro de una montaña: un túnel de lado a lado con ocho rotores. El modelo trae su propia montaña, y de ella solo se dibuja lo que
 * al terreno le falta para cubrir el túnel, con faldas que bajan hasta el suelo. Lo demás es la montaña del mundo, de la que solo se vacían
 * los huecos del modelo. No pasa por LandmarkGen.level: nada se allana salvo la entrada.
 */
final class MillGen {
    static final String MODEL = "mountain_windmill";
    /** Esquina del modelo en el plano (el eje del túnel queda en u = 62, frente a la entrada) y su capa del suelo. */
    private static final int MU = 10, MV = 3, G = 7, AXIS = 62;
    /** Dónde empieza el túnel, y altura de su techo sobre la capa 0: por encima, la montaña del modelo se puede rebajar. */
    private static final int MOUTH = MV + 41, ROOF = 52;
    /** Hasta dónde llegan las faldas fuera del recinto. */
    private static final int OUT = 64;

    /** Qué es cada bloque del modelo. */
    private static final byte NONE = 0, ROCK = 1, SOFT = 2, WORK = 3;

    /** Relieve que pone el modelo, en su plano: igual para todos los chunks del sitio. */
    private static final class Shape {
        final int w, d;
        /** Altura en el mundo de la montaña del modelo y sus faldas. */
        final float[] m;
        /** Cuánto se conserva de lo que sobresale de ROOF. */
        final double q;
        final byte[] kind;
        final Vox truck;

        Shape(Landmarks.Spot s, Blueprints.Print p, Terrain t) {
            w = s.W + 2 * OUT; d = s.D + 2 * OUT; m = new float[w * d];
            java.util.Arrays.fill(m, -999);
            Blueprints.View v = p.view(net.minecraft.world.level.block.Rotation.NONE);
            kind = new byte[v.kinds()];
            for (int i = 1; i < kind.length; i++) kind[i] = kind(v.state(i));
            int peak = 0;
            for (int j = 0; j <= 6; j++) for (int i = 0; i <= 6; i++) { int[] a = s.world(i * (s.W - 1) / 6, j * (s.D - 1) / 6); peak = Math.max(peak, t.near(a[0], a[1])); }
            q = Math.max(.12, Math.min(1, (peak + 5 - (s.g - G + ROOF)) / 50.));
            short[] c = new short[p.sy];
            for (int z = 0; z < p.sz; z++) for (int x = 0; x < p.sx; x++) {
                int u = x + MU, b = z + MV;
                if (u >= s.W + OUT || !v.column(x, z, c)) continue;
                int y = p.sy - 1;
                while (y >= 0 && kind[c[y]] != ROCK) y--;
                if (y >= 0) m[at(u, b)] = (float) (s.g - G + low(y));
            }
            for (int b = -OUT; b < MOUTH; b++) for (int u = AXIS - 6; u <= AXIS + 6; u++) m[at(u, b)] = b < -4 ? -999 : s.g;
            // faldas: cada punto es, como poco, lo que baja la ladera desde sus vecinos
            float a = 1.05f, e = 1.48f;
            for (int k = 0; k < 2; k++) {
                for (int j = 1; j < d; j++) for (int i = 1; i < w - 1; i++) { int o = j * w + i; m[o] = Math.max(m[o], Math.max(Math.max(m[o - 1], m[o - w]) - a, Math.max(m[o - w - 1], m[o - w + 1]) - e)); }
                for (int j = d - 2; j >= 0; j--) for (int i = w - 2; i > 0; i--) { int o = j * w + i; m[o] = Math.max(m[o], Math.max(Math.max(m[o + 1], m[o + w]) - a, Math.max(m[o + w - 1], m[o + w + 1]) - e)); }
            }
            truck = Wrecks.truck(new Rand(s.seed ^ 0x7), 0);
        }

        int at(int u, int v) { return (v + OUT) * w + u + OUT; }

        boolean in(int u, int v) { return u > -OUT && v > -OUT && u < w - OUT - 1 && v < d - OUT - 1; }

        /** Altura rebajada de una capa del modelo. */
        double low(int y) { return y <= ROOF ? y : ROOF + (y - ROOF) * q; }

        double steep(int u, int v) { int o = at(u, v); return Math.hypot(m[o + 1] - m[o - 1], m[o + w] - m[o - w]) / 2; }
    }

    private static byte kind(BlockState s) {
        String id = B.key(s);
        if (id.matches("water|snow|powder_snow")) return NONE;
        if (id.matches("stone|andesite|diorite|granite|gravel|.*_ore|ice|snow_block|dirt|grass_block")) return ROCK;
        if (id.matches("moss_.*|clay|rooted_dirt|.*azalea|.*dripleaf.*|cave_vines.*|glow_lichen|hanging_roots|spore_blossom|short_grass")) return SOFT;
        return WORK;
    }

    private static double top(double a, double b, double k) { double h = Math.max(0, k - Math.abs(a - b)) / k; return Math.max(a, b) + h * h * k * .25; }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l, WorldPlan p) {
        Blueprints.Print print = Blueprints.get(MODEL);
        if (print == null) return;
        Shape sh;
        synchronized (s) { if (!(s.cache instanceof Shape)) s.cache = new Shape(s, print, p.t); sh = (Shape) s.cache; }
        Blueprints.View v = print.view(s.front);
        int[] a = s.world(MU, MV), b = s.world(MU + print.sx - 1, MV + print.sz - 1);
        int ox = Math.min(a[0], b[0]), oz = Math.min(a[1], b[1]);
        short[] c = new short[v.sy];
        com.fallencities.plan.Road way = p.access.road(s);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int[] q = s.local(x, z);
            if (!sh.in(q[0], q[1]) || way != null && s.dist(x, z) > 0 && way.covers(x, z)) continue; // su carretera ya tiene la cota buena
            boolean has = v.column(x - ox, z - oz, c);
            column(w, s, l, sh, v, has ? c : null, x, z, q[0], q[1], p.t.sea);
        }
        int[] t = s.world(AXIS + 9, 24), e = s.world(AXIS + 9 + 2, 24 + 11);
        Vox car = sh.truck.facing(s.front);
        LandmarkGen.blit(w, car, Math.min(t[0], e[0]), s.g, Math.min(t[1], e[1]));
    }

    private static void column(W w, Landmarks.Spot s, Outskirts.Land l, Shape sh, Blueprints.View v, short[] c, int x, int z, int u, int d, int sea) {
        int t = l.top(x, z), side = Math.abs(u - AXIS), y0 = s.g - G;
        double m = sh.m[sh.at(u, d)], out = Math.max(Math.max(-u, u - s.W), Math.max(-d, d - s.D));
        if (m < -900) m = -999; else m += (Noise.fbm(s.seed ^ 3, x * .06, z * .06) - .5) * 12 * Math.max(0, Math.min(1, (out + 12) / 24));
        // delante se abre un desmonte que se ensancha hacia la boca; sobre ella, la ladera no baja a pico
        int face = MOUTH + (int) Math.round((Noise.fbm(s.seed ^ 9, u * .09, 3) - .5) * 26 * Math.max(0, Math.min(1, (side - 23) / 12.))); // la pared se quiebra lejos de la boca
        double half = d < 0 ? 7 : 7 + Math.min(14, d * .45), roof = 999;
        if (d < face) roof = s.g + 1.1 * Math.max(0, side - half) + Math.max(0, -4 - d) * .5 + Math.max(0, d - face + 14) * Math.max(0, Math.min(1, (side - 21) / 8.)) * (1.2 + Noise.fbm(s.seed ^ 10, x * .15, z * .15)); else if (side < 30) roof = s.g + 46 + (d - face) * 2.2 + side * .5;
        double own = -999;
        if (c != null) for (int y = v.sy - 1; y >= 0; y--) if (sh.kind[c[y]] == ROCK) { own = y0 + sh.low(y); break; }
        if (own > -900) roof = Math.max(roof, own);
        if (own > -900 && own < s.g + 9 && side < 22 && d >= MOUTH - 4 && d < MOUTH + 12) roof = Math.max(s.g, own); // delante del arco del modelo no hay techo: la boca queda abierta
        int h = (int) Math.round(Math.min(roof, m < -900 ? t : top(t, m, 8)));
        boolean lane = side <= 6 && d < MOUTH && d >= -4;
        if (lane) h = s.g;
        BlockState skin = w.get(x, t, z), rock = w.get(x, Math.max(w.min + 1, t - 7), z);
        if (!rock.is(BlockTags.BASE_STONE_OVERWORLD) && !rock.is(BlockTags.TERRACOTTA) && !B.key(rock).contains("sandstone") && !rock.is(Blocks.PACKED_ICE) || rock.is(Blocks.DEEPSLATE) || rock.is(Blocks.TUFF)) rock = Blocks.STONE.defaultBlockState();
        boolean plain = rock.is(Blocks.STONE), bare = skin.is(Blocks.WATER) || skin.is(BlockTags.ICE) || t < sea;
        if (bare) skin = Blocks.STONE.defaultBlockState();
        if (h < t) MastGen.level(w, l, x, z, h, true, sea);
        else if (h > t) {
            boolean cliff = sh.steep(u, d) + (Noise.fbm(s.seed ^ 4, x * .13, z * .13) - .5) * 1.6 > 1.2;
            boolean grass = skin.is(Blocks.GRASS_BLOCK) || skin.is(Blocks.PODZOL) || skin.is(Blocks.MYCELIUM);
            for (int y = h > t + 5 ? t - 5 : t; y <= h; y++) { // el suelo que queda enterrado pasa a ser roca
                BlockState r = y == h && !cliff ? skin : y > h - 4 && !cliff ? grass ? Blocks.DIRT.defaultBlockState() : skin : plain ? vein(s.seed, x, y, z) : rock;
                w.set(x, y, z, r);
            }
            l.top[(z & 15) << 4 | x & 15] = h;
        }
        if (c != null) model(w, s, sh, v, c, x, z, u, d, h, own, y0, rock, plain);
        if (lane && d >= 0) {
            double k = Noise.fbm(s.seed ^ 5, x * .2, z * .2);
            if (side <= 2) w.set(x, s.g, z, B.mix(k > .66 ? "coarse_dirt*2,gravel*2" : "gravel*3,cobblestone*2,andesite").at(s.seed, x, 0, z));
            else if (side == 4 && d % 9 == 4) post(w, s, x, z);
        }
    }

    /** Poste de madera con su farol, los que siguen en pie. */
    private static void post(W w, Landmarks.Spot s, int x, int z) {
        double k = Rand.at(s.seed ^ 6, x, z);
        if (k < .3) return;
        w.set(x, s.g + 1, z, "spruce_fence"); w.set(x, s.g + 2, z, "spruce_fence");
        w.set(x, s.g + 3, z, k > .75 ? "lantern" : "spruce_slab");
    }

    /** Vetas de la roca que se añade, como en cualquier montaña. */
    private static BlockState vein(long seed, int x, int y, int z) {
        double n = Noise.n3(seed ^ 21, x * .12, y * .12, z * .12);
        return n > .8 ? Blocks.ANDESITE.defaultBlockState() : n < .17 ? Blocks.DIORITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
    }

    private static void model(W w, Landmarks.Spot s, Shape sh, Blueprints.View v, short[] c, int x, int z, int u, int d, int h, double own, int y0, BlockState rock, boolean plain) {
        for (int y = 0; y < v.sy; y++) {
            int k = c[y], at = y0 + y;
            byte q = sh.kind[k];
            if (at > h && q != WORK) continue;
            if (q == NONE) {
                if (at > own || y < 2) continue; // por encima de la montaña del modelo no hay hueco suyo que abrir
                BlockState old = w.get(x, at, z);
                if (!old.isAir()) w.set(x, at, z, B.AIR);
                if (y == G + 1 && d > MOUTH + 2 && d < MOUTH + 82 && Math.abs(u - AXIS) < 17) loose(w, s, x, at, z);
                continue;
            }
            if (q == ROCK) {
                BlockState old = w.get(x, at, z), b = v.state(k);
                boolean fill = !W.ground(old);
                if (fill || plain && old.is(Blocks.STONE)) w.set(x, at, z, plain && !b.is(BlockTags.ICE) && !b.is(Blocks.SNOW_BLOCK) ? b : fill ? rock : old);
                continue;
            }
            boolean sail = q == WORK && rotor(u, y, d);
            if (q == WORK && !sail && gone(s, v.state(k), x, at, z)) { if (!w.get(x, at, z).isAir()) w.set(x, at, z, B.AIR); continue; }
            BlockState b = v.state(k);
            CompoundTag t = v.tag(k);
            if (b.is(Blocks.BARREL)) t = Blueprints.loot(Rand.at(s.seed ^ 31, x, at, z) < .5 ? "workshop" : "industrial", Rand.hash(s.seed, x, z, at));
            if (b.is(net.minecraft.tags.BlockTags.CAVE_VINES)) b = B.set(b, "berries", "false");
            if (B.key(b).equals("windmill_bearing")) t = Rotors.tag(t, 18, 1, 0); // comparten ejes: todos como venían
            if (sail) { w.set(x, at, z, B.key(b).endsWith("sail") && gone(s, b, x, at, z) ? Rotors.torn(b) : b, t); continue; }
            Rust.put(w, x, at, z, b, t, s.seed);
        }
    }

    /** Los ocho rotores, delante de su eje: giran, así que no se les quita ninguna pieza que deje suelto el resto. */
    private static boolean rotor(int u, int y, int d) { int z = d - MV - 42; return z >= 0 && z <= 70 && z % 10 == 0 && Math.hypot(u - AXIS, y - 27) < 18.9; }

    /** Lo que se ha perdido con los años: velas rasgadas, tablas caídas y faroles. */
    private static boolean gone(Landmarks.Spot s, BlockState b, int x, int y, int z) {
        String id = B.key(b);
        double k = Rand.at(s.seed ^ 32, x, y, z);
        if (id.endsWith("sail")) return Noise.n3(s.seed ^ 33, x * .3, y * .3, z * .3) > .68 || k < .03;
        if (id.startsWith("spruce") || id.endsWith("table_cloth")) return Noise.n3(s.seed ^ 34, x * .2, y * .2, z * .2) > .76 || k < .04;
        return id.equals("lantern") && k < .65;
    }

    /** Barriles y nidos sueltos por el suelo del túnel. */
    private static void loose(W w, Landmarks.Spot s, int x, int y, int z) {
        double k = Rand.at(s.seed ^ 35, x, z);
        if (k > .006 || !W.ground(w.get(x, y - 1, z))) return;
        if (k < .003) w.set(x, y, z, B.s("barrel[facing=up]"), Blueprints.loot("tools", Rand.hash(s.seed, x, z)));
        else if (Rand.at(s.seed ^ 36, x, z) < FCConfig.SPAWNERS.get()) w.set(x, y, z, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(s.seed ^ 37, x, z))));
    }

    private MillGen() {}
}
