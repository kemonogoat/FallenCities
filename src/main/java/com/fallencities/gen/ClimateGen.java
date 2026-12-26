package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Hold;
import com.fallencities.plan.Lot;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lo que el clima ha hecho con la ciudad: arena amontonada en el desierto; hielo, picos y montículos de nieve en el frío. El grosor lo da
 * {@link ClimateField}; aquí se rellena, y el hielo lo pone {@link ClimateIce}.
 */
public final class ClimateGen {
    /** Tiempo y chunks; los leen las pruebas de src/dev, que también pueden apagarlo para comparar. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(), CHUNKS = new java.util.concurrent.atomic.LongAdder();
    public static volatile boolean on = true;

    /** Capas finas de nieve de este chunk. El juego deja luego todas en una capa: {@link #after} las repone. */
    private static final ThreadLocal<List<int[]>> LAYERS = ThreadLocal.withInitial(ArrayList::new);

    final W w;
    final City city;
    final Cols c;
    final ClimateField f;
    final ClimateMap map;
    final boolean snow;
    final long seed;

    private ClimateGen(W w, City city, Cols c, ClimateMap map, boolean snow) {
        this.w = w; this.city = city; this.c = c; this.map = map; this.snow = snow;
        f = new ClimateField(c, city, map, snow);
        seed = f.seed;
    }

    /** De ese tiempo, lo que fue construir edificios que otro chunk ya no tendrá que construir. */
    public static long building() { return LotShape.NANOS.sumThenReset(); }

    static void reset() { LAYERS.get().clear(); }

    /** city nunca es null. Va antes que las bases de supervivientes, el metro, los cráteres y las grietas. */
    static void run(W w, WorldPlan p, City city, Cols c) {
        if (!on) return;
        ClimateMap m = ClimateMap.of(p, city);
        boolean sand = m.any(w.x0, w.z0, ClimateMap.SAND), snow = m.any(w.x0, w.z0, ClimateMap.SNOW);
        if (!sand && !snow) return;
        long t = System.nanoTime();
        if (sand) new ClimateGen(w, city, c, m, false).all();
        if (snow) new ClimateGen(w, city, c, m, true).all();
        Bays.clear(w, city, p);
        NANOS.add(System.nanoTime() - t); CHUNKS.increment();
    }

    /** Al acabar la decoración natural, que ha igualado la nieve de encima. */
    public static void after(ChunkAccess ch) {
        List<int[]> l = LAYERS.get();
        if (l.isEmpty()) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int[] q : l) {
            if (q[0] >> 4 != ch.getPos().x || q[2] >> 4 != ch.getPos().z || !ch.getBlockState(p.set(q[0], q[1], q[2])).is(Blocks.SNOW)) continue;
            // un pico de hielo ha podido ocupar lo de debajo, y ahí la nieve se caería
            boolean ice = ch.getBlockState(p.setY(q[1] - 1)).is(net.minecraft.tags.BlockTags.ICE);
            ch.setBlockState(p.setY(q[1]), ice ? B.AIR : layer(q[3]), false);
        }
        l.clear();
    }

    /** Puerta de un edificio en el mundo, para las pruebas. */
    public static int[] door(Lot q) { LotShape s = LotShape.of(q); return new int[]{q.x0 + s.doorX, q.level + 1, q.z0 + s.doorZ}; }

    /** Clima de un bioma, para las pruebas: 0 arena, 1 arena roja, 2 nieve, -1 nada. */
    public static int climate(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> b, BlockPos at) { return ClimateMap.kind(b, at); }

    /** ¿Lo ha enterrado la duna o la nieve hasta el tejado? Para las pruebas. */
    public static boolean buried(WorldPlan p, City city, Lot q) { return new ClimateField(p.cols(q.x0 >> 4, q.z0 >> 4), city, ClimateMap.of(p, city), ClimateMap.of(p, city).any(q.x0, q.z0, ClimateMap.SNOW)).buried(q); }

    private void all() {
        Set<Lot> camps = new HashSet<>();
        for (Hold h : Hold.roofs(city)) camps.add(h.lot);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int k = c.i(x, z);
            if (f.weight[k] <= 0) continue;
            if (f.state[k] == ClimateField.VOID) { if (c.kind[k] == Cols.LOT && ((Lot) c.ref[k]).big != null) wide(x, z, k); continue; }
            boolean red = !snow && map.at(x, z, ClimateMap.RED) > map.at(x, z, ClimateMap.SAND) + (Rand.at(seed ^ 0x3E, x, z) - .5) * .4;
            if (f.state[k] != ClimateField.WALL && f.t[k] > .1) {
                int h2 = c.kind[k] == Cols.NONE ? natural(x, z) * 2 : c.h2[k];
                if (h2 != Integer.MIN_VALUE) fill(x, z, h2, f.t[k], f.state[k] == ClimateField.IN, red, c.kind[k] == Cols.WALK || (h2 & 1) != 0);
            }
            Lot q = f.lot(k);
            if (q == null || f.top[k] < -999) continue;
            if (!camps.contains(q)) roof(x, z, k, q, red);
            ledges(x, z, k, q, red);
        }
        if (snow) new ClimateIce(this, camps).run();
    }

    /** Encima de las construcciones singulares, que no tienen planta conocida: un manto fino sobre lo más alto de cada columna. */
    private void wide(int x, int z, int k) {
        double t = (Noise.fbm(seed ^ 9, x / 11., z / 11.) - (snow ? .15 : .42)) * (snow ? 2.6 : 5) * f.weight[k];
        if (t < .1) return;
        int y0 = Math.floorDiv(c.h2[k], 2), y = y0 + 90;
        while (y > y0 - 12 && soft(w.get(x, y, z))) y--;
        BlockState b = w.get(x, y, z);
        if (b.getFluidState().isEmpty() && holds(b) && !(b.getBlock() instanceof net.minecraft.world.level.block.RailBlock)) pile(x, y, z, Math.min(t, 1.5), !snow && map.at(x, z, ClimateMap.RED) > map.at(x, z, ClimateMap.SAND));
    }

    /** Suelo natural de una columna sin nada planeado, o medio MIN si hay agua. */
    private int natural(int x, int z) {
        int y = w.chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) + 1;
        for (int n = 0; n < 40; n++, y--) { BlockState b = w.get(x, y, z); if (!b.getFluidState().isEmpty()) break; if (W.ground(b)) return y; }
        return Integer.MIN_VALUE / 2;
    }

    static BlockState layer(int n) { return Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, n); }

    /** También el barro, que se hunde un poco. Losas y capas de nieve, no. */
    static boolean holds(BlockState s) { return s.getFluidState().isEmpty() && LotShape.height(s) > .85f; }

    /** Se quita sin más al llegar la arena. */
    private static boolean soft(BlockState b) { return b.isAir() || b.is(Blocks.SNOW) || b.getBlock() instanceof BushBlock || b.getBlock() instanceof CarpetBlock || b.getFluidState().isEmpty() && b.canBeReplaced(); }

    /**
     * Rellena la columna sobre un suelo que está a h2 medios bloques. Cada bloque descansa en otro entero: la arena no puede caer al activarse. Lo que
     * hay plantado (coches, farolas, muebles) se queda, con la arena alrededor. low = encima del suelo hay una losa que se puede cambiar.
     */
    private void fill(int x, int z, int h2, double t, boolean roofed, boolean red, boolean low) {
        int y0 = Math.floorDiv(h2, 2), top = h2 * 4 + 8 + (snow ? (int) Math.round(t * 8) : (int) Math.round(t * 2) * 4), n = 0;
        // solares con el suelo algo más bajo que su cota: se rellena desde el fondo, que si no queda un hoyo de paredes rectas
        if (!roofed) for (int d = 1; d <= 3 && soft(w.get(x, y0, z)); d++) if (holds(w.get(x, y0 - d, z))) y0 -= d;
        BlockState under = w.get(x, y0, z);
        for (int y = y0 + 1; y * 8 < top; y++) {
            BlockState b = w.get(x, y, z);
            if (!b.getFluidState().isEmpty()) break;
            boolean slab = b.getBlock() instanceof SlabBlock && b.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM;
            if (soft(b) || slab && (low && y == y0 + 1 || !roofed && y < y0 + 4)) {
                int a = Math.min(8, top - y * 8);
                if (slab && a <= (low ? 4 : 7)) break;
                if (!put(x, y, z, a, red, under)) break;
                if (b.getBlock() instanceof DoublePlantBlock && w.get(x, y + 1, z).getBlock() instanceof DoublePlantBlock) w.set(x, y + 1, z, B.AIR);
                n++;
            } else if (n > 0 && y > y0 + (roofed ? 2 : 4)) break;
            under = w.get(x, y, z);
        }
        if (n > 0 && snow && w.get(x, y0, z).hasProperty(BlockStateProperties.SNOWY)) w.set(x, y0, z, w.get(x, y0, z).setValue(BlockStateProperties.SNOWY, true));
    }

    /** Un bloque, entero o a medias (a = octavos), si lo de abajo lo aguanta. */
    boolean put(int x, int y, int z, int a, boolean red, BlockState under) {
        if (!holds(under)) return false;
        if (a >= 8) { w.set(x, y, z, snow ? Blocks.SNOW_BLOCK.defaultBlockState() : red ? Blocks.RED_SAND.defaultBlockState() : Blocks.SAND.defaultBlockState()); return true; }
        if (!snow) { if (a < 4) return false; w.set(x, y, z, red ? "smooth_red_sandstone_slab" : "smooth_sandstone_slab"); return true; }
        if (a < 1 || under.is(net.minecraft.tags.BlockTags.ICE) || !under.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)) return false;
        w.set(x, y, z, layer(a));
        LAYERS.get().add(new int[]{x, y, z, a});
        return true;
    }

    /** Pone un grosor encima de un bloque concreto, solo donde hay aire. */
    void pile(int x, int y, int z, double t, boolean red) {
        int e = snow ? (int) Math.round(t * 8) : (int) Math.round(t * 2) * 4;
        BlockState under = w.get(x, y, z);
        if (under.hasBlockEntity()) return;
        for (int q = y + 1; e > 0; q++, e -= 8) {
            if (!soft(w.get(x, q, z)) || !put(x, q, z, Math.min(8, e), red, under)) return;
            under = w.get(x, q, z);
        }
    }

    /** Remate de la columna vecina a s bloques en esa dirección. Fuera de la ventana, nada. */
    private int top(int k, double dx, double dz) {
        int x = k % Cols.N + (int) Math.round(dx), z = k / Cols.N + (int) Math.round(dz);
        return x < 0 || z < 0 || x >= Cols.N || z >= Cols.N ? -9999 : f.top[z * Cols.N + x];
    }

    /** Azotea o tejado: un manto con ondas que se levanta contra petos, casetas y paredes más altas. */
    private void roof(int x, int z, int k, Lot q, boolean red) {
        int y = f.top[k];
        if (!f.firm[k] || y <= q.level) return;
        double t = Math.max(0, Noise.fbm(seed ^ 7, x / 9., z / 9.) - (snow ? .2 : .4)) * (snow ? 3.6 : 3.4);
        for (int s = 1; s < 7; s++) {
            int up = top(k, f.wx * s, f.wz * s) - y, back = top(k, -f.wx * s, -f.wz * s) - y;
            if (up > 0) t = Math.max(t, Math.min(up + .3, 3.6) * (1 - (s - 1) / 6.5));
            if (back > 0) t = Math.max(t, Math.min(back, 2.2) * (1 - (s - 1) / 4.));
        }
        // en los faldones y en los bordes apenas se sostiene
        int slope = Math.abs(top(k, 1, 0) - top(k, -1, 0)) + Math.abs(top(k, 0, 1) - top(k, 0, -1));
        int edge = Math.min(Math.min(top(k, 1, 0), top(k, -1, 0)), Math.min(top(k, 0, 1), top(k, 0, -1)));
        if (edge < y) t = Math.min(t, edge < y - 2 ? .5 : 1);
        else if (slope > 1) t = Math.min(t, 1.5);
        t *= f.weight[k];
        if (f.buried(q)) t = Math.max(t, (f.crest(q, x, z) - (y - q.level)) * f.weight[k]);
        pile(x, y, z, t, red);
    }

    /** Balcones, cornisas, alféizares y forjados abiertos de la fachada: donde al lado ya no hay edificio. */
    private void ledges(int x, int z, int k, Lot q, boolean red) {
        int side = Math.min(Math.min(top(k, 1, 0), top(k, -1, 0)), Math.min(top(k, 0, 1), top(k, 0, -1))), y0 = Math.max(q.level + 2, side + 1);
        if (y0 >= f.top[k]) return;
        BlockState under = w.get(x, y0 - 1, z);
        for (int y = y0; y < f.top[k]; y++) {
            BlockState b = w.get(x, y, z);
            if (b.isAir() && !under.isAir() && holds(under) && !under.hasBlockEntity() && w.get(x, y + 1, z).isAir()) {
                double n = Noise.n3(seed ^ 8, x / 5., y / 3., z / 5.);
                if (n > .35) pile(x, y - 1, z, n > .68 ? 1 : snow ? n - .1 : .5, red);
            }
            under = b;
        }
    }
}
