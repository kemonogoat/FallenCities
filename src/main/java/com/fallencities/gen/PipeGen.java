package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Pipeline;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La tubería: un tubo de cobre de 3x3, hueco, con bridas cada 8 bloques, sobre pilotes. Donde el terreno la tapa va por una galería por la que se puede
 * andar a su lado. Cada tanto, una estación de bombeo o un tramo reventado.
 */
public final class PipeGen {
    public static final LongAdder NANOS = new LongAdder(), CHUNKS = new LongAdder();
    private static final String[] AGE = {"waxed_", "waxed_exposed_", "waxed_weathered_", "waxed_oxidized_"};

    static void run(W w, WorldPlan p) {
        int cx = w.x0 >> 4, cz = w.z0 >> 4;
        List<Pipeline.Line> lines = p.pipes.near(w.x0, w.z0);
        Outskirts.Land land = null;
        long t = System.nanoTime();
        for (Pipeline.Line l : lines) {
            int[] segs = l.segments(cx, cz);
            if (segs == null) continue;
            // los lagos se generan después: uno de lava junto a la tubería taparía la estación
            if (land == null) { land = new Outskirts.Land(w); CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER); }
            for (int s : segs) for (int i = s * Pipeline.SEG; i < Math.min(l.n, (s + 1) * Pipeline.SEG); i++) slice(w, land, l, i, false);
            for (Pipeline.Station s : l.stations) if (Math.abs(l.x[s.i()] - w.x0 - 8) < 40 && Math.abs(l.z[s.i()] - w.z0 - 8) < 40 && l.stands(s)) station(w, land, l, s);
        }
        if (land != null) { NANOS.add(System.nanoTime() - t); CHUNKS.increment(); }
    }

    /**
     * Las estructuras se dibujan después y sus taludes allanan lo que asoma a su alrededor, tubería incluida: se vuelve a poner el tubo en la parte
     * de los taludes. Dentro de un recinto no entra (el trazado pasa apartado de los ajenos), salvo el tramo recto que va hasta el depósito de su planta.
     */
    static void again(W w, WorldPlan p) {
        var near = p.landmarks.touching(w.x0 + 8, w.z0 + 8, Landmarks.APRON + 12);
        var plant = p.plants.touching(w.x0 >> 4, w.z0 >> 4);
        if (near.isEmpty() && plant == null) return;
        int cx = w.x0 >> 4, cz = w.z0 >> 4;
        Outskirts.Land land = null;
        for (Pipeline.Line l : p.pipes.near(w.x0, w.z0)) {
            int[] segs = l.segments(cx, cz);
            if (segs == null) continue;
            for (int s : segs) for (int i = s * Pipeline.SEG; i < Math.min(l.n, (s + 1) * Pipeline.SEG); i++) {
                int x = l.x[i], z = l.z[i];
                boolean slope = false, inside = false, own = i < l.in0 || i >= l.n - l.in1;
                for (var o : near) { double d = o.dist(x, z); inside |= d == 0; slope |= d > 0 && d <= o.apron() + 4; }
                if (plant != null) { double d = plant.dist(x, z); inside |= d == 0; slope |= d > 0 && d <= plant.apron() + 4; }
                if (!own && (!slope || inside)) continue;
                if (land == null) land = new Outskirts.Land(w);
                slice(w, land, l, i, true);
                if (own && (i == 0 || i == l.n - 1)) collar(w, l, i);
            }
        }
    }

    /**
     * La franja de servicio. Los árboles crecen después de construir, así que se quitan al acabar la decoración del chunk: nada de troncos ni hojas
     * a cuatro bloques de la tubería (seis en las estaciones). Lo que un chunk vecino decorado más tarde deje caer dentro se queda.
     */
    public static void after(net.minecraft.world.level.WorldGenLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk, net.minecraft.world.level.chunk.ChunkGenerator g) {
        WorldPlan p = WorldPlan.of(g);
        if (p == null) return;
        W w = null;
        long t = System.nanoTime();
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        for (Pipeline.Line l : p.pipes.near(cx << 4, cz << 4)) {
            int[] segs = l.segments(cx, cz);
            if (segs == null) continue;
            if (w == null) w = new W(level, chunk);
            for (int s : segs) for (int i = s * Pipeline.SEG; i < Math.min(l.n, (s + 1) * Pipeline.SEG); i++) {
                Cut c = new Cut(l, i, l.alongX(i));
                int wide = 4;
                for (Pipeline.Station st : l.stations) if (Math.abs(st.i() - i) <= 9 && l.stands(st)) wide = 7;
                for (int lat = -wide; lat <= wide; lat++) {
                    int x = c.x(lat), z = c.z(lat);
                    // con terreno encima es un túnel: el bosque de arriba no se toca
                    if (!w.in(x, z) || W.ground(w.get(x, l.y(i) + 3, z))) continue;
                    for (int h = l.y(i) - 12; h < l.y(i) + 28; h++) if (tree(w.get(x, h, z))) w.set(x, h, z, B.AIR);
                }
            }
        }
        if (w != null) NANOS.add(System.nanoTime() - t);
    }

    /** ¿Es terreno? Para las pruebas. */
    public static boolean soil(BlockState s) { return W.ground(s); }

    /** Del punto i, a lo largo de lat (hacia un lado) y a la altura h respecto al eje. */
    private record Cut(Pipeline.Line l, int i, boolean ax) {
        int x(int lat) { return l.x[i] + (ax ? 0 : lat); }
        int z(int lat) { return l.z[i] + (ax ? lat : 0); }
        Direction side(int s) { return ax ? s > 0 ? Direction.SOUTH : Direction.NORTH : s > 0 ? Direction.EAST : Direction.WEST; }
        boolean in(W w, int lat) { return w.in(x(lat), z(lat)); }
    }

    private static int hash(Pipeline.Line l, int a, int b) { return (int) (Rand.hash(l.seed, a, b, 0x91) >>> 33); }

    private static BlockState plate(Pipeline.Line l, int i) {
        String age = AGE[hash(l, i / 24, 1) % 7 % 4];
        return B.s(age + "cut_copper");
    }

    private static BlockState round(Pipeline.Line l, int i, Direction toCentre, boolean top) {
        String age = AGE[hash(l, i / 24, 1) % 7 % 4];
        return B.s(age + "cut_copper_stairs[facing=" + toCentre.getName() + ",half=" + (top ? "bottom" : "top") + "]");
    }

    /** Terreno o árbol que estorba: se quita. Lo construido por otros se respeta. */
    private static boolean natural(BlockState s) { return W.ground(s) || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.SNOW) || s.canBeReplaced() && !s.isAir(); }

    private static boolean tree(BlockState s) { return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(Blocks.VINE) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.BEE_NEST); }

    private static void clear(W w, int x, int y, int z) { if (natural(w.get(x, y, z))) w.set(x, y, z, B.AIR); }

    /** El punto i de la tubería. La segunda pasada ({@link #again}) no cuenta el propio tubo como terreno que la entierre. */
    private static void slice(W w, Outskirts.Land land, Pipeline.Line l, int i, boolean redo) {
        Cut c = new Cut(l, i, l.alongX(i));
        boolean corner = i > 0 && i < l.n - 1 && l.alongX(i - 1) != c.ax;
        int y = l.y(i);
        if (!c.in(w, -4) && !c.in(w, -1) && !c.in(w, 1) && !c.in(w, 4)) return;
        boolean buried = c.in(w, 0) && land.top(c.x(0), c.z(0)) >= (redo ? y + 3 : y);
        // hueco a su alrededor y, si va enterrada, una galería con sitio para andar a un lado
        for (int lat = -2; lat <= 3; lat++) {
            int x = c.x(lat), z = c.z(lat);
            if (!w.in(x, z) || !buried && land.top(x, z) < y - 2) continue;
            for (int h = -1; h <= 2; h++) clear(w, x, y + h, z);
            if (lat >= 2 && W.ground(w.get(x, y - 2, z))) w.set(x, y - 2, z, B.mix("stone_bricks*3,cracked_stone_bricks*2,cobblestone,gravel").at(l.seed, x, y - 2, z));
            else if (lat >= 2 && land.top(x, z) >= y + 2) w.set(x, y - 2, z, B.s("cobblestone"));
        }
        if (buried && i % 8 == 4) { // cuadros de la galería
            for (int h = -1; h <= 2; h++) { frame(w, c, -3, y + h); frame(w, c, 4, y + h); }
            for (int lat = -3; lat <= 4; lat++) frame(w, c, lat, y + 3);
            if (hash(l, i, 2) % 3 == 0 && c.in(w, 3) && W.ground(w.get(c.x(3), y + 3, c.z(3)))) w.set(c.x(3), y + 2, c.z(3), B.s("lantern[hanging=true]"));
        }
        if (l.broken[i]) { if (!redo) broken(w, land, l, c); return; } // los pedazos del suelo, una sola vez
        boolean flange = i % 8 == 0, lip = l.broken[Math.max(0, i - 1)] || l.broken[Math.min(l.n - 1, i + 1)];
        BlockState band = B.s("create:industrial_iron_block|polished_deepslate"), plate = plate(l, i);
        for (int lat = -1; lat <= 1; lat++) for (int h = -1; h <= 1; h++) {
            int x = c.x(lat), z = c.z(lat);
            if (!w.in(x, z)) continue;
            if (lip && hash(l, i * 31 + lat, h) % 3 == 0) continue; // el borde del reventón, a mordiscos
            if (corner) w.set(x, y + h, z, band);
            else if (lat == 0 && h == 0) w.set(x, y, z, B.AIR);
            else if (flange) w.set(x, y + h, z, band);
            else if (lat != 0 && h != 0) w.set(x, y + h, z, round(l, i, c.side(-lat), h > 0));
            else w.set(x, y + h, z, plate);
        }
        // en los codos, el resto del cubo, y un remiendo donde la tubería cambia de altura
        if (corner) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int h = -1; h <= 1; h++) w.set(l.x[i] + a, y + h, l.z[i] + b, a == 0 && b == 0 && h == 0 ? B.AIR : band);
        if (flange && !corner && c.in(w, 0)) {
            int k = hash(l, i, 3) % 11;
            if (k == 0) w.set(c.x(0), y + 2, c.z(0), B.f("create:fluid_valve|lightning_rod", Direction.UP));
            else if (k == 1) w.set(c.x(0), y + 2, c.z(0), B.s("create:fluid_tank|waxed_copper_grate|iron_bars"));
        }
        if (i % 12 == 6 && !l.road(i) && !corner) support(w, land, c, y);
    }

    private static void frame(W w, Cut c, int lat, int y) {
        Pipeline.Line l = c.l;
        int x = c.x(lat), z = c.z(lat);
        if (w.in(x, z) && W.ground(w.get(x, y, z))) w.set(x, y, z, B.mix("stone_bricks*3,cracked_stone_bricks,mossy_stone_bricks").at(l.seed, x, y, z));
    }

    /** Dos patas hasta el suelo (o el fondo del agua) con su silleta. */
    private static void support(W w, Outskirts.Land land, Cut c, int y) {
        for (int lat = -1; lat <= 1; lat++) {
            int x = c.x(lat), z = c.z(lat);
            if (!w.in(x, z)) continue;
            int top = land.top(x, z), gap = y - 2 - top;
            if (gap <= 0) continue;
            w.set(x, y - 2, z, B.s("polished_deepslate"));
            if (lat == 0) { // riostra en las patas altas
                for (int h = y - 8; h > top + 2; h -= 6) w.set(x, h, z, B.s("iron_bars"));
                continue;
            }
            for (int h = top + 1; h < y - 2; h++) w.set(x, h, z, B.s("create:industrial_iron_block|polished_deepslate_wall"));
            w.set(x, top, z, B.s("stone_bricks"));
        }
    }

    /** Tramo reventado: el tubo falta, con pedazos en el suelo y un charco de crudo. */
    private static void broken(W w, Outskirts.Land land, Pipeline.Line l, Cut c) {
        int i = c.i;
        for (int lat = -3; lat <= 3; lat++) {
            int x = c.x(lat), z = c.z(lat);
            if (!w.in(x, z)) continue;
            int top = land.top(x, z), k = hash(l, i, lat + 9) % 16;
            if (top <= w.min || top >= l.y(i) - 1) continue;
            if (Math.abs(lat) <= 2 && k < 6) w.set(x, top, z, B.s("coal_block"));
            if (k == 7) w.set(x, top + 1, z, plate(l, i));
            else if (k == 8) w.set(x, top + 1, z, round(l, i, c.side(1), true));
            else if (k == 9) w.set(x, top + 1, z, B.s("waxed_cut_copper_slab"));
        }
    }

    /** La brida contra la pared del depósito: un disco de cinco con el hueco del tubo. */
    private static void collar(W w, Pipeline.Line l, int i) {
        Cut c = new Cut(l, i, l.alongX(i));
        for (int lat = -2; lat <= 2; lat++) for (int h = -2; h <= 2; h++) {
            if (Math.abs(lat) == 2 && Math.abs(h) == 2 || lat == 0 && h == 0) continue;
            w.set(c.x(lat), l.y(i) + h, c.z(lat), Math.abs(lat) == 2 || Math.abs(h) == 2 ? B.s("waxed_weathered_cut_copper") : B.s("create:industrial_iron_block|polished_deepslate"));
        }
    }

    /**
     * Estación de bombeo: una solera alrededor de la tubería, la caseta de control a un lado, dos depósitos al otro y la bomba encima.
     * u = a lo largo (-8..8), lat = hacia los lados (-6..6). La solera va a la cota del terreno más alto de
     * debajo: el resto se apoya en un cimiento macizo, o en pilotes donde la caída es grande, y por el lado sin caseta baja una escalera hasta el suelo.
     */
    private static void station(W w, Outskirts.Land land, Pipeline.Line l, Pipeline.Station s) {
        int i = s.i(), g = s.g(), py = l.y(i);
        boolean ax = l.alongX(i);
        Rand r = new Rand(l.seed ^ i);
        long loot = r.next();
        for (int u = -8; u <= 8; u++) for (int lat = -6; lat <= 6; lat++) {
            int x = l.x[i] + (ax ? u : lat), z = l.z[i] + (ax ? lat : u);
            if (!w.in(x, z)) continue;
            int top = land.top(x, z);
            boolean edge = Math.abs(u) == 8 || Math.abs(lat) == 6;
            if (g - top <= 4) for (int y = top + 1; y < g; y++) w.set(x, y, z, B.mix("stone_bricks*4,cracked_stone_bricks,mossy_stone_bricks").at(l.seed, x, y, z));
            else { // pilotes cada cuatro y una viga por el borde
                if (u % 4 == 0 && lat % 3 == 0) for (int y = top + 1; y < g; y++) w.set(x, y, z, B.s("polished_deepslate"));
                if (edge) w.set(x, g - 1, z, B.s("stone_bricks"));
            }
            w.set(x, g, z, B.mix("smooth_stone*6,stone_bricks*2,cracked_stone_bricks,polished_andesite").at(l.seed, x, g, z));
            for (int y = g + 1; y <= Math.max(top + 2, Math.max(g + 7, py + 4)); y++) if (Math.abs(lat) > 1 || y < py - 1 || y > py + 1) w.set(x, y, z, B.AIR);
            // sillas del tubo sobre la solera
            if (Math.abs(lat) <= 1 && (Math.abs(u) == 3 || Math.abs(u) == 7) && py - 2 > g) {
                if (lat == 0) for (int y = g + 1; y < py - 2; y++) w.set(x, y, z, B.s("polished_deepslate_wall"));
                w.set(x, py - 2, z, B.s("polished_deepslate"));
            }
            if (edge && Math.abs(lat) > 2 && u != 0 && u != -1 && hash(l, x, z) % 9 != 0) w.set(x, g + 1, z, B.s("iron_bars"));
            // caseta: u -5..1, lat 2..6
            if (u >= -5 && u <= 1 && lat >= 2) {
                boolean wall = u == -5 || u == 1 || lat == 2 || lat == 6, door = u == -2 && lat == 2;
                for (int h = 1; h <= 3; h++) if (wall && !(door && h < 3)) w.set(x, g + h, z, h == 2 && (u == -4 || u == 0 || u == -2 && lat == 6) && hash(l, x, z) % 3 != 0 ? B.s("glass_pane") : B.mix("bricks*5,cracked_stone_bricks,mossy_cobblestone").at(l.seed, x, g + h, z));
                if (hash(l, x * 7, z) % 11 != 0) w.set(x, g + 4, z, B.s("smooth_stone_slab"));
            }
            // depósitos: dos de 2x2 al otro lado
            if (lat <= -3 && lat >= -4 && (u >= -5 && u <= -4 || u >= 3 && u <= 4)) for (int h = 1; h <= 4; h++) w.set(x, g + h, z, B.s("create:fluid_tank|waxed_exposed_cut_copper"));
            // tubos de los depósitos a la tubería
            if ((u == -4 || u == 3) && lat == -2) for (int y = g + 1; y <= py; y++) w.set(x, y, z, B.s("create:fluid_pipe|lightning_rod"));
        }
        Direction side = ax ? Direction.SOUTH : Direction.EAST, along = ax ? Direction.EAST : Direction.SOUTH;
        // escalera de piedra por el lado de los depósitos, hasta donde el suelo alcance
        for (int k = 1; k <= 14; k++) for (int u = -1; u <= 0; u++) {
            int x = l.x[i] + (ax ? u : -6 - k), z = l.z[i] + (ax ? -6 - k : u), y = g - k + 1;
            if (!w.in(x, z)) continue;
            int top = land.top(x, z);
            if (top >= y) continue;
            for (int h = top + 1; h < y; h++) w.set(x, h, z, B.s("stone_bricks"));
            w.set(x, y, z, B.s("stone_brick_stairs[facing=" + side.getName() + "]"));
            for (int h = y + 1; h <= y + 3; h++) clear(w, x, h, z);
        }
        BlockState pump = B.f("create:mechanical_pump|waxed_copper_block", along);
        for (int u = -1; u <= 1; u++) w.set(l.x[i] + (ax ? u : 0), py + 2, l.z[i] + (ax ? 0 : u), u == 0 ? pump : B.s("create:copper_casing|waxed_copper_block"));
        // escalera de mano por el costado de la tubería, hasta la bomba
        int ux = l.x[i] + (ax ? 3 : 2), uz = l.z[i] + (ax ? 2 : 3);
        for (int y = g + 1; y <= py + 1; y++) {
            w.set(ux, y, uz, B.f("ladder", side));
            w.set(ux - side.getStepX(), y, uz - side.getStepZ(), B.s("create:industrial_iron_block|polished_deepslate"));
        }
        // dentro de la caseta: barril, mesa de mandos y, a veces, algo vivo
        int[] bx = at(l, i, ax, -4, 5), tx = at(l, i, ax, 0, 5), mx = at(l, i, ax, -1, 4);
        if (w.in(bx[0], bx[1])) {
            CompoundTag t = null;
            if (r.chance(Math.min(1, FCConfig.LOOT.get()))) { t = new CompoundTag(); t.putString("id", "minecraft:barrel"); t.putString("LootTable", "fallencities:chests/industrial"); t.putLong("LootTableSeed", loot); }
            w.set(bx[0], g + 1, bx[1], B.s("barrel[facing=up]"), t);
        }
        w.set(tx[0], g + 1, tx[1], B.s("create:content_observer|observer"));
        if (w.in(mx[0], mx[1]) && new Rand(loot ^ 5).chance(FCConfig.SPAWNERS.get() * .5)) w.set(mx[0], g + 1, mx[1], B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(loot ^ 9)));
    }

    private static int[] at(Pipeline.Line l, int i, boolean ax, int u, int lat) { return new int[]{l.x[i] + (ax ? u : lat), l.z[i] + (ax ? lat : u)}; }
}
