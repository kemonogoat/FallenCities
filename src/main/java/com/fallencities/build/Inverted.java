package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La ciudad de cabeza: un trozo de ciudad arrancado del suelo que flota boca abajo. Las calles quedan a la cota {@link #ceiling} mirando hacia abajo,
 * encima va la losa de tierra con los sótanos y debajo cuelgan los edificios, que son los de ciudad vistos en un espejo horizontal.
 * El volumen está centrado en el sitio: x y z van de -M a M, y la capa {@link #y0} es la de la calle.
 */
public final class Inverted {
    /** Radio del trozo arrancado (y del hoyo), y medio lado del recinto. */
    public static final int R = 72, M = 88;
    /** Avenidas: centro a esa distancia del eje y medio ancho. */
    public static final int AVE = 22, HALF = 5;

    /** Escalera de mano que cruza un edificio y la losa: celda, capas primera y última, y hacia dónde mira. */
    public record Shaft(int dx, int dz, int low, int top, Direction face) {}

    public final Vox v;
    /** Capa del volumen que cae en la cota de la calle. */
    public final int y0;
    /** La primera es la del rascacielos del centro. */
    public final List<Shaft> shafts = new ArrayList<>();
    /** Lo que cuelga más, en bloques por debajo de la calle, y lo más que sube la losa. */
    public final int hang, rise;

    private static final B.Mix SOIL = B.mix("dirt*4,coarse_dirt*2,stone,rooted_dirt"), ROCK = B.mix("stone*5,andesite*2,cobblestone,tuff"), DEEP = B.mix("deepslate*5,cobbled_deepslate*2,tuff"),
            ROAD = B.mix("gray_concrete*10,cyan_terracotta*2,cobbled_deepslate*2,tuff"), PAVE = B.mix("smooth_stone*10,andesite*2,stone*2,cobblestone");
    private static final String PIPE = "waxed_weathered_cut_copper", BARS = "createdeco:industrial_iron_bars|iron_bars", METAL = "createdeco:industrial_iron_sheet_metal|iron_block";

    /** Cota de la calle colgada: alta, sin que la losa toque el límite del mundo. */
    public static int ceiling(int maxY, int g) { return Math.min(maxY - 30, g + 232); }

    /** Hondura del hoyo en su centro. */
    public static int dig(int minY, int g) { return Math.max(12, Math.min(52, g - (minY + 24))); }

    /** Distancia al centro con el borde mordido: dentro de {@link #R} es el trozo arrancado. La misma cuenta vale para el hoyo y para lo que flota. */
    public static double reach(long seed, int dx, int dz) { return Math.hypot(dx, dz) + (Noise.n2(seed ^ 0x51, dx / 9., dz / 9.) - .5) * 12 + (Noise.n2(seed ^ 0x52, dx / 3., dz / 3.) - .5) * 3; }

    /** Hondura del hoyo en esa columna (reach &lt; R), con el fondo llano en el centro. */
    public static int depth(long seed, int dx, int dz, int most) {
        double r = reach(seed, dx, dz), k = Math.min(1, (1 - r / R) * 4 + .2);
        double wob = Math.hypot(dx, dz) < 16 ? 0 : (Noise.n2(seed ^ 0x53, dx / 7., dz / 7.) - .5) * 7;
        return (int) Math.round(Math.max(3, Math.min(most, most * k + wob)));
    }

    /** Lo que hay a ras de calle: 0 manzana, 1 calzada, 2 acera, 3 línea central. */
    public static int street(int dx, int dz) {
        int a = Math.abs(Math.abs(dx) - AVE), b = Math.abs(Math.abs(dz) - AVE);
        if (a > HALF && b > HALF) return 0;
        if (a <= HALF - 2 || b <= HALF - 2) return a == 0 && b > HALF && Math.floorMod(dz, 7) < 4 || b == 0 && a > HALF && Math.floorMod(dx, 7) < 4 ? 3 : 1;
        return 2;
    }

    private static int thick(long seed, int dx, int dz) {
        double r = Math.min(1, reach(seed, dx, dz) / R);
        return (int) Math.max(6, Math.round(7 + (1 - r * r) * 13 + (Noise.n2(seed ^ 0x54, dx / 11., dz / 11.) - .5) * 9 + (Noise.n2(seed ^ 0x55, dx / 4., dz / 4.) - .5) * 4));
    }

    private record Piece(Vox b, int x0, int z0) {}

    /** limit = lo que puede colgar como mucho un edificio por debajo de la calle. */
    public Inverted(long seed, Theme th, int limit) {
        Rand r = new Rand(seed ^ 0x1C1E10);
        List<Piece> pieces = new ArrayList<>();
        List<int[]> wells = new ArrayList<>();
        // el rascacielos del centro
        int floors = Math.min(r.i(23, 30), (limit - 46) / 5);
        pieces.add(new Piece(Buildings.make("skyscraper", 32, 32, floors, r.next(), .3, th), -16, -16));
        wells.add(new int[]{5, 0});
        // una torre en cada manzana del medio, con la puerta hacia el centro
        for (Direction d : Direction.Plane.HORIZONTAL) {
            String type = r.pick("office", "flats", "hotel");
            int n = Math.min(type.equals("office") ? r.i(11, 19) : r.i(13, 23), (limit - 20) / 5);
            Vox b = Buildings.make(type, 31, 27, n, r.next(), .35, th).facing(d.getOpposite());
            int cx = d.getStepX() * 41, cz = d.getStepZ() * 41;
            pieces.add(new Piece(b, cx - b.sx / 2, cz - b.sz / 2));
            wells.add(new int[]{cx + 5, cz});
        }
        // en las esquinas, dos torres bajas, un parque y dos tiendas
        int turn = r.i(4);
        int[] park = null;
        for (int k = 0; k < 4; k++) {
            int sx = (k + turn & 3) < 2 ? 1 : -1, sz = (k + turn + 1 & 3) < 2 ? 1 : -1;
            if (k == 2) { park = new int[]{sx, sz}; continue; }
            if (k == 3) {
                for (int i = 0; i < 2; i++) {
                    Vox b = Buildings.make("shop", 9, 16, r.i(2, 3), r.next(), .4, th).facing(sz > 0 ? Direction.NORTH : Direction.SOUTH);
                    int x = sx > 0 ? 29 + i * 10 : -37 - i * 10, z = sz > 0 ? 29 : -44;
                    pieces.add(new Piece(b, x, z));
                    wells.add(new int[]{x + 4, z + 8});
                }
                continue;
            }
            String type = r.pick("flats", "office");
            Vox b = Buildings.make(type, 19, 21, r.i(6, 10), r.next(), .4, th).facing(sz > 0 ? Direction.NORTH : Direction.SOUTH);
            int x = sx > 0 ? 28 : -46, z = sz > 0 ? 28 : -48;
            pieces.add(new Piece(b, x, z));
            wells.add(new int[]{x + 14, z + 10});
        }
        int deepest = 0;
        for (Piece p : pieces) deepest = Math.max(deepest, tall(p.b()));
        hang = deepest;
        rise = 36;
        int S = 2 * M + 1;
        y0 = Math.max(hang, 90) + 2;
        v = new Vox(S, y0 + rise + 2, S, y0);

        ground(seed, r, park, th);
        for (Piece p : pieces) paste(p.b(), p.x0() + M, p.z0() + M);
        for (Piece p : pieces) footings(seed, p);
        lamps(seed);
        edges(seed, r);
        settle(r);
        for (int[] w : wells) shaft(w[0], w[1]);
        refuge(r);
    }

    /** Bloques que sobresalen por encima de la planta baja. */
    private static int tall(Vox b) {
        for (int y = b.sy - 1; y > b.g; y--) for (int z = 0; z < b.sz; z++) for (int x = 0; x < b.sx; x++) if (!b.empty(x, y, z)) return y - b.g;
        return 0;
    }

    /** La losa de tierra y, por debajo, las calles. */
    private void ground(long seed, Rand r, int[] park, Theme th) {
        for (int dz = -M; dz <= M; dz++) for (int dx = -M; dx <= M; dx++) {
            double d = reach(seed, dx, dz);
            if (d >= R) continue;
            int x = dx + M, z = dz + M, t = thick(seed, dx, dz), s = street(dx, dz);
            for (int y = 1; y <= t; y++) v.set(x, y0 + y, z, (y < 3 + 2 * Rand.at(seed, dx, dz) ? SOIL : y < t * .65 ? ROCK : DEEP).at(seed, dx, y, dz));
            double n = Rand.at(seed ^ 2, dx, dz);
            boolean torn = d > R - 4 && n < .45;
            boolean green = park != null && dx * park[0] > 27 && dz * park[1] > 27;
            BlockState f = s == 1 ? ROAD.at(seed, dx, 0, dz) : s == 3 ? B.s("yellow_terracotta") : s == 2 ? PAVE.at(seed, dx, 0, dz) : green ? B.s(n < .2 ? "coarse_dirt" : "grass_block") : B.mix("stone*3,cobblestone*2,andesite,coarse_dirt").at(seed, dx, 0, dz);
            if (torn) { if (n < .12) for (int k = 0, h = 1 + (int) (n * 30); k < h; k++) v.set(x, y0 - k, z, BARS); continue; }
            v.set(x, y0, z, f);
            if (s == 2) v.set(x, y0 - 1, z, "smooth_stone_slab[type=top]");
            else if (green && n > .93) v.set(x, y0 - 1, z, "hanging_roots");
        }
        if (park == null) return;
        // árboles colgando del parque
        for (int k = 0; k < 9; k++) {
            int dx = park[0] * (31 + k % 3 * 7 + r.i(3)), dz = park[1] * (31 + k / 3 * 7 + r.i(3));
            if (reach(seed, dx, dz) > R - 5) continue;
            int x = dx + M, z = dz + M, h = r.i(4, 7);
            boolean bare = r.chance(.25);
            for (int i = 1; i <= h; i++) v.set(x, y0 - i, z, "oak_log");
            if (!bare) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int c = -1; c <= 2; c++)
                if (a * a + b * b + c * c * 1.6 < 5.5 + r.d() * 2 && v.empty(x + a, y0 - h - c, z + b)) v.set(x + a, y0 - h - c, z + b, th == Theme.COLD ? "spruce_leaves[persistent=true]" : "oak_leaves[persistent=true]");
        }
    }

    /** Encima de la losa asoman los pilotes arrancados de cada edificio. */
    private void footings(long seed, Piece p) {
        for (int z = 1; z < p.b().sz; z += 7) for (int x = 1; x < p.b().sx; x += 7) {
            int dx = p.x0() + x, dz = p.z0() + z;
            double n = Rand.at(seed ^ 4, dx, dz);
            if (n < .25 || reach(seed, dx, dz) > R - 3) continue;
            int top = y0 + thick(seed, dx, dz), h = 2 + (int) (n * 7);
            for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                for (int y = -1; y <= h - (a + b) % 2; y++) v.set(dx + a + M, top + y, dz + b + M, "light_gray_concrete");
                if ((a + b) % 2 == 0) v.set(dx + a + M, top + h + 1, dz + b + M, BARS);
            }
        }
    }

    private void lamps(long seed) {
        for (int dz = -R; dz <= R; dz++) for (int dx = -R; dx <= R; dx++) {
            int a = Math.abs(Math.abs(dx) - AVE), b = Math.abs(Math.abs(dz) - AVE);
            boolean post = a == HALF - 1 && b > HALF && Math.floorMod(dz, 17) == 6 || b == HALF - 1 && a > HALF && Math.floorMod(dx, 17) == 6;
            if (!post || reach(seed, dx, dz) > R - 5) continue;
            int x = dx + M, z = dz + M, h = 4 + (int) (Rand.at(seed ^ 3, dx, dz) * 2);
            if (v.empty(x, y0, z) || !v.empty(x, y0 - 2, z)) continue;
            for (int k = 1; k <= h; k++) v.set(x, y0 - k, z, "andesite_wall");
            v.set(x, y0 - h - 1, z, "createdeco:yellow_iron_lamp[facing=down,lit=false]|lantern[hanging=true]");
        }
    }

    /** El borde arrancado: tuberías partidas que asoman de la losa y terrones sueltos flotando alrededor. */
    private void edges(long seed, Rand r) {
        for (int k = 0; k < 26; k++) {
            double a = r.d(0, Math.PI * 2), c = Math.cos(a), s = Math.sin(a);
            int e = R + 8;
            while (e > 30 && reach(seed, (int) Math.round(c * e), (int) Math.round(s * e)) >= R) e--;
            int y = y0 + r.i(1, 6), out = r.i(2, 6);
            String m = k % 3 == 0 ? BARS : k % 3 == 1 ? PIPE : "waxed_oxidized_copper";
            for (int i = -3; i <= out; i++) v.set((int) Math.round(c * (e + i)) + M, y, (int) Math.round(s * (e + i)) + M, m);
            for (int i = 1, h = r.i(0, 6); i <= h; i++) v.set((int) Math.round(c * (e + out)) + M, y - i, (int) Math.round(s * (e + out)) + M, i == h && k % 3 == 1 ? BARS : m);
        }
        for (int k = 0; k < 34; k++) {
            double a = r.d(0, Math.PI * 2), e = r.d(R + 4, M - 5), rad = r.d(1.2, k < 6 ? 4.5 : 2.6);
            int cx = (int) Math.round(Math.cos(a) * e) + M, cz = (int) Math.round(Math.sin(a) * e) + M, cy = y0 + r.i(-70, 14);
            for (int y = -5; y <= 5; y++) for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) {
                double q = Math.sqrt(x * x + z * z + y * y * (y > 0 ? .6 : 1.8));
                if (q > rad + (Rand.at(seed ^ k, x, y, z) - .5) * 1.4) continue;
                v.set(cx + x, cy + y, cz + z, y < 0 && rad > 2.5 && y <= -(int) (rad * .5) ? ROAD.at(seed, x, y, z) : (y < 2 ? SOIL : ROCK).at(seed, cx + x, cy + y, cz + z));
            }
        }
    }

    /* ---------- del derecho al revés ---------- */

    /** El edificio en un espejo horizontal: la calle queda arriba y el tejado abajo. */
    private void paste(Vox b, int px, int pz) {
        for (int y = 0; y < b.sy; y++) {
            int to = y0 - (y - b.g);
            for (int z = 0; z < b.sz; z++) for (int x = 0; x < b.sx; x++) {
                BlockState s = b.get(x, y, z);
                if (s == null) continue;
                BlockState f = flip(s);
                v.set(px + x, to, pz + z, f);
                CompoundTag t = b.tagAt(x, y, z);
                if (t != null && f.hasBlockEntity()) v.tag(px + x, to, pz + z, t);
            }
        }
    }

    /** Lo que no se sostiene boca abajo. */
    private static boolean loose(Block b) {
        return b instanceof BushBlock || b instanceof BedBlock || b instanceof CarpetBlock || b instanceof TorchBlock && !(b instanceof WallTorchBlock) || b instanceof SignBlock || b instanceof AbstractBannerBlock
                || b instanceof FlowerPotBlock || b instanceof SnowLayerBlock || b instanceof BaseRailBlock || b instanceof RedStoneWireBlock || b instanceof DiodeBlock || b instanceof BasePressurePlateBlock || b instanceof LiquidBlock
                || b instanceof BaseFireBlock || b instanceof VineBlock || b instanceof MultifaceBlock || b instanceof GrowingPlantBlock || b instanceof HangingRootsBlock || b instanceof ScaffoldingBlock || b instanceof AbstractCandleBlock
                || b instanceof CakeBlock || b instanceof PointedDripstoneBlock || b instanceof TurtleEggBlock || b instanceof SeaPickleBlock || b instanceof SkullBlock || b instanceof SugarCaneBlock;
    }

    /** El mismo bloque visto en un espejo horizontal: se cambian arriba y abajo, no los lados. */
    public static BlockState flip(BlockState s) {
        if (s.isAir()) return s;
        if (loose(s.getBlock())) return B.AIR;
        s = Finish.firm(s);
        BlockState o = s;
        boolean up = false, down = false, upv = false, downv = false, top = false, bottom = false, topv = false, bottomv = false;
        for (var p : s.getProperties()) {
            String n = p.getName(), a = s.getValue(p).toString().toLowerCase(java.util.Locale.ROOT);
            boolean bool = a.equals("true") || a.equals("false");
            if (n.equals("up") && bool) { up = true; upv = a.equals("true"); }
            if (n.equals("down") && bool) { down = true; downv = a.equals("true"); }
            if (n.equals("top") && bool) { top = true; topv = a.equals("true"); }
            if (n.equals("bottom") && bool) { bottom = true; bottomv = a.equals("true"); }
            String q = switch (n) {
                case "half" -> switch (a) { case "top" -> "bottom"; case "bottom" -> "top"; case "upper" -> "lower"; case "lower" -> "upper"; default -> a; };
                case "type" -> a.equals("top") ? "bottom" : a.equals("bottom") ? "top" : a;
                case "facing", "vertical_direction", "direction" -> a.equals("up") ? "down" : a.equals("down") ? "up" : a;
                case "face", "attachment" -> a.equals("floor") ? "ceiling" : a.equals("ceiling") ? "floor" : a;
                case "hanging" -> a.equals("true") ? "false" : "true";
                default -> a;
            };
            if (!a.equals(q)) o = B.set(o, n, q);
        }
        if (up && down) o = B.set(B.set(o, "up", String.valueOf(downv)), "down", String.valueOf(upv));
        if (top && bottom) o = B.set(B.set(o, "top", String.valueOf(bottomv)), "bottom", String.valueOf(topv));
        return o;
    }

    /** Puertas sin suelo fuera, y los barriles caídos a lo que ahora es el piso. */
    private void settle(Rand r) {
        for (int y = 1; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            BlockState s = v.get(x, y, z);
            if (s == null || s.isAir()) continue;
            if (s.getBlock() instanceof DoorBlock && B.set(s, "half", "lower") == s) {
                if (v.empty(x, y - 1, z)) { v.set(x, y, z, B.AIR); v.set(x, y + 1, z, B.AIR); }
                continue;
            }
            CompoundTag t = v.tagAt(x, y, z);
            if (!(s.getBlock() instanceof BarrelBlock)) continue;
            int to = y;
            while (to > 1 && y - to < 12 && v.empty(x, to - 1, z)) to--;
            if (to == y) continue;
            v.set(x, y, z, B.AIR);
            if (v.empty(x, to - 1, z)) continue; // se cayó de la ciudad
            v.set(x, to, z, B.s("barrel[facing=" + (r.chance(.6) ? "up" : r.pick("north", "south", "east", "west")) + "]"));
            if (t != null) v.tag(x, to, z, t);
        }
    }

    /** Escalera de mano de abajo arriba: atraviesa los pisos y la losa y sale encima. */
    private void shaft(int dx, int dz) {
        int x = dx + M, z = dz + M, low = 0, top = v.sy - 3;
        while (low < y0 && v.empty(x, low, z)) low++;
        while (top > y0 && v.empty(x, top, z)) top--;
        if (low >= y0 || top <= y0) return;
        Direction face = Direction.EAST;
        int most = -1;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int n = 0;
            for (int y = low; y < y0; y++) if (v.empty(x + d.getStepX(), y, z + d.getStepZ())) n++;
            if (n > most) { most = n; face = d; }
        }
        BlockState ladder = B.s("createdeco:industrial_iron_ladder[facing=" + face.getName() + "]|ladder[facing=" + face.getName() + "]");
        for (int y = low; y <= top + 1; y++) {
            v.set(x - face.getStepX(), y, z - face.getStepZ(), METAL);
            v.set(x, y, z, ladder);
        }
        v.set(x, top + 2, z, B.AIR);
        shafts.add(new Shaft(dx, dz, low, top + 1, face));
    }

    /** Encima de la losa, junto a la salida del centro, lo que dejó quien subió a vivir. */
    private void refuge(Rand r) {
        if (shafts.isEmpty()) return;
        Shaft s = shafts.get(0);
        Rooms m = new Rooms(v, r);
        String[] loot = {"survivor", "tools", "food", "medicine", "bunker_vault"};
        int cx = s.dx() + M + 4, cz = s.dz() + M + 4, floor = s.top() - 1;
        for (int z = -4; z <= 4; z++) for (int x = -7; x <= 4; x++) {
            v.set(cx + x, floor, cz + z, Math.abs(x) == 4 && Math.abs(z) == 4 ? B.s("cobblestone") : B.s("spruce_planks"));
            for (int y = 1; y < 6; y++) if (x != -4 || z != -4 || y > 3) v.set(cx + x, floor + y, cz + z, B.AIR);
        }
        // la escalera asoma un bloque sobre las tablas, para salir de ella
        BlockState ladder = v.get(s.dx() + M, s.low(), s.dz() + M);
        for (int y = floor - 1; y <= floor + 1; y++) { v.set(s.dx() + M, y, s.dz() + M, ladder); v.set(s.dx() + M - s.face().getStepX(), y, s.dz() + M - s.face().getStepZ(), B.s(METAL)); }
        for (int k = 0; k < loot.length; k++) m.loot(cx + 2, floor + 1, cz - 3 + k, loot[k], Direction.UP);
        // un cobertizo sobre los barriles
        for (int z = -4; z <= 2; z += 6) for (int x = 1; x <= 4; x += 3) for (int y = 1; y < 4; y++) v.set(cx + x, floor + y, cz + z, "spruce_fence");
        for (int z = -5; z <= 3; z++) for (int x = 0; x <= 5; x++) v.set(cx + x, floor + 4, cz + z, r.chance(.12) ? B.AIR : B.s("spruce_slab"));
        v.set(cx - 1, floor + 1, cz + 1, "campfire[lit=false]");
        v.set(cx + 4, floor + 1, cz + 4, "lantern");
        v.set(cx + 3, floor + 1, cz - 4, "lantern");
    }

    /* ---------- la subida ---------- */

    /** El anillo de la torre rota: las 24 celdas a 3 del eje. */
    private static int[] ring(int k) {
        k = Math.floorMod(k, 24);
        int side = k / 6, i = k % 6 - 3;
        return side == 0 ? new int[]{i, -3} : side == 1 ? new int[]{3, i} : side == 2 ? new int[]{-i, 3} : new int[]{-3, -i};
    }

    /**
     * La torre rota que sube desde el fondo del hoyo hasta la escalera del rascacielos: peldaños sueltos en espiral, con saltos, y descansos.
     * Ancho y fondo 11 con la escalera en el centro; la capa 0 es la del suelo del hoyo y la última, la base de la escalera del edificio.
     * face = hacia dónde mira esa escalera; platform queda en la capa len - 4.
     */
    public static Vox mast(long seed, int len, Direction face) {
        Rand r = new Rand(seed ^ 0x3A57);
        Vox o = new Vox(11, len + 1, 11, 0);
        int c = 5, top = len - 4, bx = c - face.getStepX(), bz = c - face.getStepZ();
        for (int y = 1; y <= top + 3; y++) for (int z = 0; z < 11; z++) for (int x = 0; x < 11; x++) if ((x - c) * (x - c) + (z - c) * (z - c) <= 24) o.set(x, y, z, B.AIR);
        for (int y = 0; y <= len; y++) o.set(bx, y, bz, y % 9 == 8 ? B.s(METAL) : B.s("create:metal_girder|iron_block"));
        int k = r.i(24);
        for (int y = 0; y < top; y++) {
            int[] q = ring(k);
            boolean rest = y % 24 == 23 && y < top - 4;
            o.set(c + q[0], y, c + q[1], rest || r.chance(.6) ? METAL : "createdeco:industrial_iron_block|iron_block");
            // el brazo que lo sujeta al mástil, por debajo
            if (y > 0) for (int x = c + q[0], z = c + q[1]; x != bx || z != bz; ) {
                if (o.empty(x, y - 1, z)) o.set(x, y - 1, z, BARS);
                if (Math.abs(x - bx) >= Math.abs(z - bz)) x -= Integer.signum(x - bx); else z -= Integer.signum(z - bz);
            }
            if (rest) {
                int[] a = ring(k + 1);
                o.set(c + a[0], y, c + a[1], METAL);
                int ox = c + q[0] + Integer.signum(q[0]) * (Math.abs(q[0]) == 3 ? 1 : 0), oz = c + q[1] + Integer.signum(q[1]) * (Math.abs(q[1]) == 3 && Math.abs(q[0]) < 3 ? 1 : 0);
                o.set(ox, y, oz, METAL);
                new Rooms(o, r).loot(ox, y + 1, oz, r.pick("tools", "food", "medicine", "survivor"), Direction.UP);
                k++;
            }
            k += y % 7 == 4 ? 3 : 2;
        }
        // el rellano y el último tramo, de escalera
        BlockState ladder = B.s("createdeco:industrial_iron_ladder[facing=" + face.getName() + "]|ladder[facing=" + face.getName() + "]");
        for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) if (c + x != bx || c + z != bz) o.set(c + x, top, c + z, METAL);
        for (int y = top + 1; y <= len; y++) { o.set(c, y, c, ladder); o.set(bx, y, bz, METAL); }
        Finish.connect(o);
        return o;
    }
}
