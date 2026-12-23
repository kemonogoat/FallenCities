package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Estación de tren de cuatro andenes. Se dibuja con las vías a lo largo de X, la fachada en x = 0 y abierta por x = 53, y se
 * gira al final. Usa el modelo de config/fallencities/stations si está; si no, una nave propia con las mismas medidas.
 */
public final class Depot {
    public static final int L = 54, W = 44;
    /** Capa del suelo; las vías van en la siguiente. */
    private static final int G = 6;
    /** Centro (z) de cada vía, y x del bloque de vía junto al que para la cabeza de un tren. */
    private static final int[] TRACK = {9, 17, 25, 33};
    public static final int STOP = 17;
    /** Vía del tren que funciona. */
    public static final int MAIN = 2;

    /** Los bloques de estación de Create van bajo el andén, donde los pone el modelo. */
    private static int[] block(int bay, boolean model) { return model ? new int[][]{{30, 5, 11}, {30, 5, 15}, {30, 5, 27}, {17, 5, 31}}[bay] : new int[]{STOP, G + 3, TRACK[bay] + 3}; }

    /** Posición en el mundo del bloque de estación de una vía. (ox, oz) = esquina x = 0, z = 0 del dibujo. */
    public static BlockPos station(int bay, Direction out, int ox, int level, int oz) {
        int[] p = block(bay, Models.depot() != null);
        int a = out.getStepX(), b = out.getStepZ();
        return new BlockPos(ox + p[0] * a - p[2] * b, level + p[1] - G, oz + p[0] * b + p[2] * a);
    }

    public static Vox make(Direction out, long seed, double decay, Theme th) {
        Rand r = new Rand(seed);
        Vox src = Models.depot(), v;
        if (src != null) {
            v = new Vox(L, src.sy, W, G);
            v.paste(src, 0, 0, 0);
            hollow(v);
            for (int y = 0; y < v.sy; y++) for (int z = 0; z < W; z++) for (int x = 0; x < L; x++) {
                BlockState s = v.get(x, y, z);
                if (s != null && s.is(net.minecraft.world.level.block.Blocks.BARREL)) v.tag(x, y, z, loot(r.next()));
                // un tren se monta mientras la vía sea toda del mismo bloque: en la que circula, hasta la calle de vías
                if (s != null && z == TRACK[MAIN] && y == G + 1 && id(s).equals("railways:track_tieless")) v.set(x, y, z, "create:track[shape=xo]");
                if (s != null && id(s).equals("create:track_station")) v.set(x, y, z, "create:industrial_iron_block");
            }
        } else v = own(r, decay);
        entrance(v, r.fork(3));
        ruin(v, seed, decay * FCConfig.RUIN.get(), th, src != null);
        for (int k = 0; k < 4; k++) { int[] p = block(k, src != null); v.set(p[0], p[1], p[2], "create:track_station|polished_andesite"); }
        Vox o = Models.turn(v, switch (out) { case SOUTH -> Rotation.CLOCKWISE_90; case WEST -> Rotation.CLOCKWISE_180; case NORTH -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; });
        // los datos de cada estación dependen de hacia dónde mira
        int a = out.getStepX(), b = out.getStepZ();
        for (int k = 0; k < 4; k++) {
            int[] p = block(k, src != null);
            int dx = STOP - p[0], dz = TRACK[k] - p[2];
            CompoundTag t = new CompoundTag();
            t.putString("id", "create:track_station");
            t.putUUID("Id", new java.util.UUID(Rand.hash(seed, k, 11), Rand.hash(seed, k, 12)));
            t.put("TargetTrack", new IntArrayTag(new int[]{dx * a - dz * b, G + 1 - p[1], dx * b + dz * a}));
            t.putBoolean("TargetDirection", a + b > 0);
            t.putBoolean("Ortho", false);
            int x = switch (out) { case SOUTH -> W - 1 - p[2]; case WEST -> L - 1 - p[0]; case NORTH -> p[2]; default -> p[0]; };
            int z = switch (out) { case SOUTH -> p[0]; case WEST -> W - 1 - p[2]; case NORTH -> L - 1 - p[0]; default -> p[2]; };
            o.tag(x, p[1], z, t);
        }
        return o;
    }

    private static String id(BlockState s) { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(); }

    private static CompoundTag loot(long seed) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:barrel");
        t.putString("LootTable", "fallencities:chests/metro");
        t.putLong("LootTableSeed", seed);
        return t;
    }

    /** El modelo no guarda el aire: se vacían los fosos de debajo del suelo, que si no quedarían llenos de tierra. */
    private static void hollow(Vox v) {
        for (int y = G; y >= 3; y--) for (int z = 2; z < W - 2; z++) for (int x = 3; x < 45; x++) {
            if (v.get(x, y, z) != null) continue;
            boolean open = v.empty(x, y + 1, z) && (y == G || v.get(x, y + 1, z) != null);
            for (int k = 0; k < 9 && !open; k++) { BlockState s = v.get(x + k % 3 - 1, y, z + k / 3 - 1); open = s != null && s.getBlock() instanceof EntityBlock && id(s).startsWith("create"); }
            if (open) v.set(x, y, z, B.AIR);
        }
    }

    /** Entrada principal, en el centro de la fachada y frente a la calle: tres huecos con puertas, vidriera encima y panel para el nombre. */
    private static void entrance(Vox v, Rand r) {
        BlockState steel = B.s("create:industrial_iron_block"), glass = B.s("create:framed_glass|glass"), dark = B.s("gray_concrete");
        for (int z = 15; z <= 27; z++) {
            boolean post = z % 4 == 3;
            for (int y = G + 1; y <= G + 7; y++) v.set(2, y, z, post || y == G + 4 || y == G + 7 ? steel : y > G + 4 ? glass : B.AIR);
            v.set(2, G, z, "polished_andesite");
            for (int x = 1; x < 6; x++) if (x != 2) for (int y = G + 1; y <= G + 4; y++) if (!v.empty(x, y, z)) v.set(x, y, z, B.AIR);
        }
        for (int c = 17; c <= 25; c += 4) for (int s = -1; s <= 1; s += 2) {
            boolean open = r.chance(.4);
            if (r.chance(.85)) for (int h = 0; h < 2; h++) v.set(2, G + 1 + h, c + s, B.s("create:framed_glass_door[facing=east,half=" + (h == 0 ? "lower" : "upper") + ",hinge=" + (s < 0 ? "left" : "right") + ",open=" + open + "]|spruce_door[facing=east,half=" + (h == 0 ? "lower" : "upper") + ",hinge=" + (s < 0 ? "left" : "right") + ",open=" + open + "]"));
            v.set(2, G + 3, c + s, glass);
        }
        for (int c = 17; c <= 25; c += 4) if (v.empty(2, G + 3, c)) v.set(2, G + 3, c, B.AIR);
        for (int z = 10; z <= 32; z++) for (int y = G + 9; y <= G + 13; y++) v.set(1, y, z, y == G + 9 || y == G + 13 || z == 10 || z == 32 ? steel : dark);
    }

    /** Años de abandono: cristales rotos, agujeros en la cubierta, escombros, musgo y telarañas. */
    private static void ruin(Vox v, long seed, double decay, Theme th, boolean model) {
        double green = th.green * FCConfig.GREEN.get();
        for (int z = 1; z < W - 1; z++) for (int x = 1; x < L; x++) {
            int top = 0;
            for (int y = v.sy - 1; y > G + 6 && top == 0; y--) if (!v.empty(x, y, z)) top = y;
            double hole = Noise.n2(seed ^ 0x31, x / 5.0, z / 5.0);
            boolean open = top > G + 7 && hole > .9 - decay * .16;
            if (open) for (int y = top; y > top - 4; y--) { BlockState s = v.get(x, y, z); if (s != null && !id(s).contains("girder")) v.set(x, y, z, B.AIR); }
            if (open && v.empty(x, G + 1, z) && !v.empty(x, G, z) && Rand.at(seed, x, z) < .45 && Math.floorMod(z - 1, 8) != 0) v.set(x, G + 1, z, Rand.at(seed ^ 1, x, z) < .5 ? "cobblestone_slab" : Rand.at(seed ^ 2, x, z) < .5 ? "gravel" : "andesite_slab");
            for (int y = G + 1; y < v.sy; y++) {
                BlockState s = v.get(x, y, z);
                double k = Rand.at(seed ^ 0x52, x, y, z);
                if (s == null) { if (k < .012 && y > G + 3 && x > 3 && x < 44 && v.solid(x, y + 1, z)) v.set(x, y, z, "cobweb"); continue; }
                if (id(s).contains("glass") && k < .1 + decay * .4) v.set(x, y, z, B.AIR);
            }
            // el suelo de cemento se agrieta y la hierba entra por la boca
            BlockState f = v.get(x, G, z);
            double w = Noise.fbm(seed ^ 0x44, x * .11, z * .11) + Math.max(0, x - 40) * .012;
            if (f != null && !(f.getBlock() instanceof EntityBlock) && v.solid(x, G, z) && w > .66) {
                double k = Rand.at(seed ^ 0x45, x, z);
                v.set(x, G, z, k < .4 * green + .1 ? "moss_block" : k < .7 ? "cobblestone" : "coarse_dirt");
                if (v.empty(x, G + 1, z) && k < .3 * green && Math.floorMod(z - 1, 8) != 0) v.set(x, G + 1, z, k < .15 ? "short_grass" : "moss_carpet");
            }
        }
        Rand r = new Rand(seed ^ 0x99);
        for (int i = 0, n = 0; i < 80 && n < 6; i++) {
            int x = r.i(4, 42), z = r.i(3, W - 4);
            if (Math.abs(Math.floorMod(z - 1, 8) - 0) < 3 && z > 5 && z < 37 && x > 11 || !v.empty(x, G + 1, z) || !v.solid(x, G, z)) continue;
            if (n < 4) { if (r.d() < FCConfig.LOOT.get()) { v.set(x, G + 1, z, "barrel[facing=up]"); v.tag(x, G + 1, z, loot(r.next())); } }
            else if (r.d() < FCConfig.SPAWNERS.get()) { v.set(x, G + 1, z, "spawner"); v.tag(x, G + 1, z, Mobs.spawner(Mobs.Kind.WALKERS, r.fork(i))); }
            n++;
        }
    }

    /** Nave propia: cuatro vías entre andenes altos, cubierta de hierro y cristal en arco, y vestíbulo con taquillas. */
    private static Vox own(Rand r, double decay) {
        long seed = r.next();
        Vox v = new Vox(L, 26, W, G);
        B.Mix brick = B.mix("bricks*6,granite,terracotta"), pave = B.mix("smooth_stone*7,polished_andesite*4,andesite*2,stone");
        BlockState steel = B.s("create:industrial_iron_block"), glass = B.s("create:framed_glass|glass"), post = B.s("create:metal_girder|polished_deepslate");
        for (int x = 0; x < L; x++) for (int z = 0; z < W; z++) {
            int t = 9;
            for (int k : TRACK) t = Math.min(t, Math.abs(z - k));
            boolean in = x >= 2 && x < 46 && z > 0 && z < W - 1;
            v.set(x, G - 1, z, "stone");
            if (!in) { v.set(x, G, z, t <= 2 && x >= 46 ? B.mix("andesite*3,cobblestone,tuff").at(seed, x, G, z) : B.s("grass_block")); continue; }
            v.set(x, G, z, x > 11 && t <= 2 ? B.mix("andesite*3,cobblestone,tuff").at(seed, x, G, z) : pave.at(seed, x, G, z));
            // andenes a la altura del suelo de los vagones
            if (x >= 15 && x < 44 && t >= 3) {
                for (int y = G + 1; y < G + 3; y++) v.set(x, y, z, "stone_bricks");
                v.set(x, G + 3, z, t == 3 ? B.s("yellow_concrete") : pave.at(seed, x, 9, z));
            } else if (x >= 12 && x < 15 && t >= 3 && z > 3 && z < W - 4) {
                int h = G + x - 11;
                for (int y = G + 1; y < h; y++) v.set(x, y, z, "stone_bricks");
                v.set(x, h, z, B.f("stone_brick_stairs", Direction.EAST));
            }
        }
        // cubierta en arco
        for (int z = 1; z < W - 1; z++) {
            int h = G + 9 + (int) Math.round(6 * Math.sin(Math.PI * z / (W - 1.0))), next = G + 9 + (int) Math.round(6 * Math.sin(Math.PI * Math.min(z + 1, W - 1 - z + 1 > W / 2 ? z + 1 : z - 1) / (W - 1.0)));
            for (int x = 2; x < 47; x++) {
                boolean rib = (x - 2) % 7 == 0;
                v.set(x, h, z, rib ? steel : z % 8 >= 3 && z % 8 <= 5 ? glass : B.s("create:industrial_iron_block"));
                for (int y = h + 1; y < next; y++) v.set(x, y, z, rib ? steel : glass);
                if (rib && x > 3) v.set(x, h - 1, z, post);
            }
        }
        // paredes largas con ventanales
        for (int x = 2; x < 46; x++) for (int z : new int[]{1, W - 2}) for (int y = G + 1; y <= G + 9; y++) {
            boolean win = (x - 2) % 7 > 1 && y > G + 4 && y < G + 9;
            v.set(x, y, z, win ? glass : brick.at(seed, x, y, z));
        }
        // fachada: dos puertas anchas, reloj y ventanal en arco
        for (int z = 1; z < W - 1; z++) {
            int h = G + 9 + (int) Math.round(6 * Math.sin(Math.PI * z / (W - 1.0)));
            boolean door = z >= 16 && z <= 26;
            for (int y = G + 1; y <= h; y++) {
                boolean win = y > G + 7 && y < h - 1 && z % 6 != 3 && z > 4 && z < W - 5 || y > G + 2 && y < G + 6 && !door && z % 6 > 3 && z > 3 && z < W - 4;
                if (door && y < G + 5) { v.set(2, y, z, B.AIR); continue; }
                v.set(2, y, z, y == G + 6 ? B.s("polished_andesite") : win ? glass : brick.at(seed, 2, y, z));
            }
        }
        for (int d = 0; d < 9; d++) v.set(2, G + 11 + d / 3, 5 + d % 3, d == 4 ? "ochre_froglight" : "white_concrete");
        // pilares, bancos y luces de los andenes
        for (int x = 16; x < 44; x += 7) for (int z : new int[]{5, 13, 21, 29, 37}) {
            for (int y = G + 4; y < v.sy && v.empty(x, y, z); y++) v.set(x, y, z, post);
            if (x + 3 < 44 && r.chance(.8)) v.set(x + 3, G + 4, z, B.f("another_furniture:spruce_bench|spruce_stairs", r.pick(Direction.NORTH, Direction.SOUTH)));
            v.set(x, G + 7, z + 1, "createdeco:yellow_iron_lamp[facing=south,lit=" + r.chance(.25) + "]|lantern");
        }
        // taquillas y topes
        for (int z = 18; z <= 25; z++) { v.set(7, G + 1, z, "spruce_planks"); v.set(7, G + 2, z, z % 3 == 0 ? B.s("spruce_planks") : glass); v.set(7, G + 3, z, "spruce_slab[type=bottom]"); }
        for (int k : TRACK) {
            for (int x = 12; x < L; x++) v.set(x, G + 1, k, x == 12 ? B.s("polished_deepslate") : B.s("create:track[shape=xo]|rail"));
            v.set(12, G + 2, k, "red_concrete");
        }
        return v;
    }

    private Depot() {}
}
