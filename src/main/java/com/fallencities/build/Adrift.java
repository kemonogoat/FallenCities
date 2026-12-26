package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Edificio arrancado del suelo con el terrón que se llevó debajo: tierra y roca en punta, pilotes, tuberías rotas y raíces. Puede ir derecho, boca abajo o inclinado. */
public final class Adrift {
    public enum Pose { STRAIGHT, FLIPPED, TILTED }

    /** Qué es suelo: alrededor de lo construido, toda la planta, o toda la planta y sin tierra debajo (un puente). */
    public enum Ground { YARD, ALL, NONE }

    /** Bloques ya colocados. Su celda (0, 0, 0) está en (ox, oy, oz) contando desde la esquina del edificio y la altura de su suelo. */
    public final Vox v;
    public final int ox, oy, oz;
    /** Contorno del terrón, dos bloques por debajo del borde: de ahí tiran las cadenas. {x, y, z} contando como ox, oy, oz. */
    public final List<int[]> rim = new ArrayList<>();

    private static final int TAIL = 9;
    private static final B.Mix SOIL = B.mix("dirt*5,coarse_dirt*3,rooted_dirt*2"), ROCK = B.mix("stone*7,andesite*2,cobblestone,tuff*2"), DEEP = B.mix("deepslate*4,tuff*3,cobbled_deepslate*3"),
            PILE = B.mix("light_gray_concrete*4,stone_bricks*2,cracked_stone_bricks*2,andesite");

    /**
     * s = edificio, con su suelo en la capa g; room = cuánto puede asomar el terrón por cada lado {norte, este, sur, oeste}; tilt = radianes, si va inclinado; alongX = se vence hacia el este o el oeste.
     */
    public static Adrift make(Vox s, int[] room, long seed, Theme th, Ground on, Pose pose, double tilt, boolean alongX) { return new Adrift(s, room, seed, th, on, pose, tilt, alongX); }

    private Adrift(Vox s, int[] room, long seed, Theme th, Ground on, Pose pose, double tilt, boolean alongX) {
        boolean whole = on != Ground.YARD, clod = on != Ground.NONE;
        int W = s.sx + room[1] + room[3], D = s.sz + room[0] + room[2], n = W * D, top = s.sy - 1;
        while (top > s.g && bare(s, top)) top--;
        // la planta: lo construido y unos pasos alrededor, con el borde mordido
        float[] far = new float[n];
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            boolean at = false;
            int a = x - room[3], b = z - room[0];
            if (whole) at = s.get(a, s.g, b) != null && !s.empty(a, s.g, b); else for (int y = s.g + 1; y < s.g + 5 && !at; y++) at = s.solid(a, y, b);
            far[z * W + x] = at ? 0 : 999;
        }
        spread(far, W, D);
        boolean[] land = new boolean[n];
        for (int k = 0; k < n; k++) land[k] = far[k] < (whole ? .5 : 1.2 + 4.5 * Noise.n2(seed ^ 1, k % W / 3.5, k / W / 3.5));
        fillHoles(land, W, D);
        boolean[] lost = whole ? new boolean[n] : scraps(land, W, D);
        float[] in = new float[n];
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) { int k = z * W + x; in[k] = !land[k] ? 0 : x == 0 || z == 0 || x == W - 1 || z == D - 1 ? 1 : 999; }
        spread(in, W, D);
        int[] deep = new int[n];
        int low = 0;
        for (int k = 0; k < n && clod; k++) if (land[k]) {
            double x = k % W, z = k / W, d = in[k];
            double tooth = Math.pow(Noise.n2(seed ^ 3, x / 3.2, z / 3.2), 3) * 11 * Math.min(1, d / 5);
            deep[k] = Math.min(36, (int) Math.round(1.6 + 1.15 * Math.pow(d, 1.06) + (Noise.fbm(seed ^ 2, x / 8, z / 8) - .5) * 9 * Math.min(1, d / 4) + tooth));
            if (deep[k] < 2) deep[k] = 2;
            low = Math.max(low, deep[k]);
        }
        int G = clod ? low + TAIL : s.g;
        Vox o = new Vox(W, G + 1 + top - s.g, D, G);
        BlockState skin = B.s(th == Theme.DRY ? "coarse_dirt" : "grass_block");
        for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            int k = z * W + x, a = x - room[3], b = z - room[0];
            for (int y = s.g + 1; y <= top; y++) {
                if (!land[k] && (y < s.g + 5 || lost[k])) continue;
                BlockState q = s.get(a, y, b);
                if (q == null || q.isAir()) continue;
                o.set(x, G + y - s.g, z, q);
                CompoundTag t = s.tagAt(a, y, b);
                if (t != null) o.tag(x, G + y - s.g, z, t);
            }
            if (!clod) for (int y = 0; y <= s.g; y++) { BlockState q = s.get(a, y, b); if (q != null && !q.isAir()) o.set(x, y, z, q); }
            if (!land[k] || !clod) continue;
            BlockState f = s.get(a, s.g, b);
            boolean bare = f == null || f.isAir();
            double fine = Rand.at(seed ^ 4, x, z);
            o.set(x, G, z, bare ? fine < .2 ? B.s("coarse_dirt") : skin : f);
            if (bare && th != Theme.DRY && fine > .55 && o.empty(x, G + 1, z)) o.set(x, G + 1, z, fine > .97 ? "fern" : "short_grass");
            for (int y = 1; y <= deep[k]; y++) {
                BlockState c = s.g - y < 0 ? null : s.get(a, s.g - y, b);
                if (c != null && c.isAir()) continue; // sótano
                if (c != null && !(c.getBlock() instanceof LiquidBlock)) { o.set(x, G - y, z, c); CompoundTag t = s.tagAt(a, s.g - y, b); if (t != null) o.tag(x, G - y, z, t); continue; }
                double m = y + (Noise.n3(seed ^ 5, x / 5., y / 5., z / 5.) - .5) * 5;
                BlockState r = m < 4 ? SOIL.at(seed, x, y, z) : m < 13 ? ROCK.at(seed, x, y, z) : DEEP.at(seed, x, y, z);
                if (y > deep[k] - 2 && deep[k] > 9 && Noise.n3(seed ^ 6, x / 4., y / 4., z / 4.) > .74) r = B.s(fine < .3 ? "crying_obsidian" : fine < .6 ? "amethyst_block" : "obsidian");
                o.set(x, G - y, z, r);
            }
            under(o, x, G - deep[k] - 1, z, seed, in[k], th);
        }
        if (clod) { piles(o, s, room, land, deep, W, G, seed); pipes(o, land, in, W, D, G, seed); }
        if (pose == Pose.STRAIGHT) {
            v = o; ox = -room[3]; oy = -G; oz = -room[0];
            for (Vox.Ent e : s.ents) if (e.y() > s.g && !e.tag().getList("Tags", 8).toString().contains("fc_vehicle")) v.ents.add(new Vox.Ent(e.x() + room[3], e.y() - s.g + G, e.z() + room[0], e.tag()));
            for (int k = 0; k < n; k++) if (in[k] == 1) rim.add(new int[]{k % W + ox, clod ? -2 : -1, k / W + oz});
            return;
        }
        // de cada celda a su sitio: tres cizallas seguidas giran sin dejar huecos ni juntar celdas
        int mx = W / 2, mz = D / 2;
        double p = Math.tan(tilt / 2), q = Math.sin(tilt);
        int[] lo = {9999, 9999, 9999}, hi = {-9999, -9999, -9999}, c = new int[3];
        for (int y = 0; y < o.sy; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) if (!o.empty(x, y, z)) {
            move(c, x - mx, y - G, z - mz, pose, p, q, alongX);
            for (int i = 0; i < 3; i++) { lo[i] = Math.min(lo[i], c[i]); hi[i] = Math.max(hi[i], c[i]); }
        }
        v = new Vox(hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1, Math.max(0, -lo[1]));
        Map<BlockState, BlockState> as = new IdentityHashMap<>();
        for (int y = 0; y < o.sy; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) if (!o.empty(x, y, z)) {
            BlockState b = as.computeIfAbsent(o.get(x, y, z), k -> loose(k) ? B.AIR : k.getBlock() instanceof FallingBlock ? B.s("cobblestone") : pose == Pose.FLIPPED ? over(k) : k);
            if (b.isAir()) continue;
            move(c, x - mx, y - G, z - mz, pose, p, q, alongX);
            v.set(c[0] - lo[0], c[1] - lo[1], c[2] - lo[2], b);
            CompoundTag t = o.tagAt(x, y, z);
            if (t != null) v.tag(c[0] - lo[0], c[1] - lo[1], c[2] - lo[2], t);
        }
        ox = lo[0] + mx - room[3]; oy = lo[1]; oz = lo[2] + mz - room[0];
        for (int k = 0; k < n; k++) if (in[k] == 1) {
            move(c, k % W - mx, -2, k / W - mz, pose, p, q, alongX);
            rim.add(new int[]{c[0] + mx - room[3], c[1], c[2] + mz - room[0]});
        }
    }

    private static void move(int[] c, int x, int y, int z, Pose pose, double p, double q, boolean alongX) {
        if (pose == Pose.FLIPPED) { c[0] = x; c[1] = -y; c[2] = -z; return; }
        int a = alongX ? x : z;
        a += (int) Math.round(p * y); y -= (int) Math.round(q * a); a += (int) Math.round(p * y);
        c[0] = alongX ? a : x; c[1] = y; c[2] = alongX ? z : a;
    }

    /** Lo que se cae al volcar un edificio. */
    private static boolean loose(BlockState s) {
        Block b = s.getBlock();
        return b instanceof BushBlock || b instanceof DoorBlock || b instanceof BedBlock || b instanceof CarpetBlock || b instanceof BaseTorchBlock || b instanceof LadderBlock || b instanceof VineBlock || b instanceof MultifaceBlock || b instanceof BaseRailBlock
                || b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof BasePressurePlateBlock || b instanceof SignBlock || b instanceof LiquidBlock || b instanceof SnowLayerBlock || b instanceof FlowerPotBlock || b instanceof GrowingPlantBlock
                || b instanceof HangingRootsBlock || b instanceof BaseFireBlock || b instanceof RedStoneWireBlock || b instanceof DiodeBlock || b instanceof ScaffoldingBlock || b instanceof BannerBlock || b instanceof WebBlock;
    }

    /** El mismo bloque boca abajo, girado sobre el eje este-oeste. */
    private static BlockState over(BlockState s) {
        for (var p : s.getProperties()) {
            String a = s.getValue(p).toString(), n = p.getName();
            String b = switch (n) {
                case "half", "type" -> a.equals("top") ? "bottom" : a.equals("bottom") ? "top" : a;
                case "facing" -> switch (a) { case "north" -> "south"; case "south" -> "north"; case "up" -> "down"; case "down" -> "up"; default -> a; };
                case "shape" -> a.endsWith("_left") ? a.replace("_left", "_right") : a.replace("_right", "_left");
                case "hanging" -> a.equals("true") ? "false" : "true";
                case "face" -> a.equals("floor") ? "ceiling" : a.equals("ceiling") ? "floor" : a;
                default -> a;
            };
            if (!a.equals(b)) s = B.set(s, n, b);
        }
        return s;
    }

    private static boolean bare(Vox s, int y) { for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) if (!s.empty(x, y, z)) return false; return true; }

    /** Distancia a la celda en 0 más cercana. */
    static void spread(float[] d, int W, int D) {
        for (int k = 0; k < d.length; k++) { int x = k % W; if (x > 0) d[k] = Math.min(d[k], d[k - 1] + 1); if (k >= W) { d[k] = Math.min(d[k], d[k - W] + 1); if (x > 0) d[k] = Math.min(d[k], d[k - W - 1] + 1.41f); if (x < W - 1) d[k] = Math.min(d[k], d[k - W + 1] + 1.41f); } }
        for (int k = d.length - 1; k >= 0; k--) { int x = k % W; if (x < W - 1) d[k] = Math.min(d[k], d[k + 1] + 1); if (k < d.length - W) { d[k] = Math.min(d[k], d[k + W] + 1); if (x > 0) d[k] = Math.min(d[k], d[k + W - 1] + 1.41f); if (x < W - 1) d[k] = Math.min(d[k], d[k + W + 1] + 1.41f); } }
    }

    /** Los patios cerrados también son suelo. */
    private static void fillHoles(boolean[] land, int W, int D) {
        boolean[] out = new boolean[land.length];
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        for (int k = 0; k < land.length; k++) if (!land[k] && (k % W == 0 || k % W == W - 1 || k < W || k >= land.length - W)) { out[k] = true; q.add(k); }
        while (!q.isEmpty()) {
            int k = q.poll(), x = k % W;
            for (int i = 0; i < 4; i++) {
                int o = i == 0 ? x > 0 ? k - 1 : -1 : i == 1 ? x < W - 1 ? k + 1 : -1 : i == 2 ? k - W : k + W;
                if (o >= 0 && o < land.length && !land[o] && !out[o]) { out[o] = true; q.add(o); }
            }
        }
        for (int k = 0; k < land.length; k++) land[k] = !out[k];
    }

    /** Deja solo el trozo de suelo mayor: un árbol suelto en una esquina no se lleva su propia isla. Devuelve lo que se queda abajo, con lo que tiene encima. */
    private static boolean[] scraps(boolean[] land, int W, int D) {
        int[] id = new int[land.length];
        int best = 0, most = 0, n = 0;
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        for (int s = 0; s < land.length; s++) if (land[s] && id[s] == 0) {
            int c = 0;
            id[s] = ++n; q.add(s);
            while (!q.isEmpty()) {
                int k = q.poll(), x = k % W;
                c++;
                for (int o : new int[]{x > 0 ? k - 1 : -1, x < W - 1 ? k + 1 : -1, k - W, k + W}) if (o >= 0 && o < land.length && land[o] && id[o] == 0) { id[o] = n; q.add(o); }
            }
            if (c > most) { most = c; best = n; }
        }
        float[] far = new float[land.length], near = new float[land.length];
        for (int k = 0; k < land.length; k++) { far[k] = land[k] && id[k] != best ? 0 : 999; near[k] = id[k] == best ? 0 : 999; if (id[k] != best) land[k] = false; }
        spread(far, W, D); spread(near, W, D);
        boolean[] lost = new boolean[land.length];
        for (int k = 0; k < lost.length; k++) lost[k] = far[k] < 5 && far[k] < near[k];
        return lost;
    }

    /** Raíces y goteras de cristal bajo el terrón. */
    private static void under(Vox o, int x, int y, int z, long seed, float in, Theme th) {
        double r = Rand.at(seed ^ 7, x, z), n = Noise.n2(seed ^ 8, x / 4., z / 4.);
        BlockState up = o.get(x, y + 1, z);
        if (up == null) return;
        String id = B.key(up);
        if (id.contains("dirt") && r < .35) o.set(x, y, z, "hanging_roots");
        else if (in < 7 && n > .6 && r < .4 && th != Theme.DRY) for (int k = 0, h = 2 + (int) (r * 16); k < h && y - k > 0; k++) o.set(x, y - k, z, k == h - 1 ? "mangrove_roots" : r < .12 ? "mangrove_roots" : "muddy_mangrove_roots");
        else if (id.equals("amethyst_block")) o.set(x, y, z, "amethyst_cluster[facing=down]");
        else if (id.equals("crying_obsidian") && r < .5) o.set(x, y, z, "end_rod[facing=down]");
    }

    /** ¿Hay un pilote ahí? El hoyo del suelo usa la misma cuenta y conserva los tocones. (x, z) = desde la esquina del edificio. */
    public static boolean pile(long seed, int x, int z) { return Math.floorMod(x, 9) == 4 && Math.floorMod(z, 9) == 4 && Rand.at(seed ^ 0x91, x, z) < .7; }

    private static void piles(Vox o, Vox s, int[] room, boolean[] land, int[] deep, int W, int G, long seed) {
        for (int z = 0; z < s.sz; z++) for (int x = 0; x < s.sx; x++) {
            int a = x + room[3], b = z + room[0], k = b * W + a;
            if (!pile(seed, x, z) || !land[k]) continue;
            int end = deep[k] + 2 + (int) (Rand.at(seed ^ 9, x, z) * 6);
            for (int y = Math.max(2, deep[k] - 3); y <= end; y++) for (int i = 0; i < 4; i++) {
                if (y == end && Rand.at(seed ^ 10, x + i, y, z) < .5) continue;
                o.set(a + i % 2, G - y, b + i / 2, PILE.at(seed, a + i, y, b));
            }
            for (int y = end + 1; y < end + 3 && y < G; y++) o.set(a, G - y, b, "createdeco:industrial_iron_bars|iron_bars");
        }
    }

    /** Tuberías partidas que asoman por los lados y cuelgan. */
    private static void pipes(Vox o, boolean[] land, float[] in, int W, int D, int G, long seed) {
        Rand r = new Rand(seed ^ 0x77);
        for (int n = Math.max(2, (W + D) / 14), k = 0; n > 0 && k < 200; k++) {
            int x = r.i(3, Math.max(3, W - 4)), z = r.i(3, Math.max(3, D - 4));
            if (!land[z * W + x] || in[z * W + x] < 3 || in[z * W + x] > 6) continue;
            n--;
            Direction d = r.pick(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
            String m = r.pick("waxed_weathered_cut_copper", "waxed_oxidized_copper", "gray_concrete", "brown_terracotta");
            int y = G - 2 - r.i(2), l = 0;
            while (l < 14 && x + d.getStepX() * l >= 0 && x + d.getStepX() * l < W && z + d.getStepZ() * l >= 0 && z + d.getStepZ() * l < D && land[(z + d.getStepZ() * l) * W + x + d.getStepX() * l]) l++;
            int e = Math.max(0, l - 2); // el codo queda justo dentro del borde: el terrón no se sale de su planta
            for (int i = 0; i <= e; i++) o.set(x + d.getStepX() * i, y, z + d.getStepZ() * i, m);
            for (int i = 1, h = r.i(3, 8); i <= h && y - i > 0; i++) o.set(x + d.getStepX() * e, y - i, z + d.getStepZ() * e, m);
        }
    }

    /* ---------- trozos de ciudad ---------- */

    /** Trozo de calle de w de ancho y l de largo (hacia el sur), con aceras y bordes partidos. */
    public static Vox street(Rand r, int w, int l) {
        Vox v = new Vox(w, 3, l, 1);
        long s = r.next();
        B.Mix road = B.mix("gray_concrete*10,cyan_terracotta*2,cobbled_deepslate*2,tuff"), pave = B.mix("smooth_stone*10,andesite*2,stone*2,cobblestone");
        for (int z = 0; z < l; z++) for (int x = 0; x < w; x++) {
            double e = Math.min(z, l - 1 - z) - 5 * Noise.n2(s, x / 3., z < l / 2 ? 0 : 9), g = Math.min(x, w - 1 - x) - 2.4 * Noise.n2(s ^ 1, x < w / 2 ? 0 : 9, z / 3.);
            if (e < 0 || g < 0) continue;
            int o = Math.abs(x - w / 2);
            boolean walk = o > w / 2 - 3;
            v.set(x, 1, z, walk ? pave.at(s, x, 0, z) : o == 0 && z % 8 < 4 ? B.s("yellow_terracotta") : road.at(s, x, 0, z));
            if (walk) v.set(x, 2, z, o == w / 2 - 2 ? "polished_andesite_slab" : "smooth_stone_slab");
        }
        return v;
    }

    /** Tramo de puente: tablero con pretil, viga y dos pilas rotas. Va de norte a sur. */
    public static Vox bridge(Rand r, int l) {
        int w = 13, g = 14;
        Vox v = new Vox(w, g + 12, l, g);
        long s = r.next();
        B.Mix con = B.mix("light_gray_concrete*5,stone*2,andesite*2,cobblestone"), road = B.mix("gray_concrete*10,cyan_terracotta*2,cobbled_deepslate*2,tuff");
        for (int z = 0; z < l; z++) for (int x = 0; x < w; x++) {
            int o = Math.abs(x - 6), e = Math.min(z, l - 1 - z);
            if (e < 6 * Noise.n2(s, x / 2.5, z < l / 2 ? 0 : 9)) { if (e > 1 && x % 3 == 1) v.set(x, g - 1, z, "createdeco:industrial_iron_bars|iron_bars"); continue; }
            v.set(x, g, z, o == 6 ? con.at(s, x, 0, z) : o == 0 && z % 8 < 4 ? B.s("yellow_terracotta") : road.at(s, x, 0, z));
            v.set(x, g - 1, z, con.at(s, x, 1, z));
            if (o == 5 || o == 4 || z % 7 == 3) v.set(x, g - 2, z, con.at(s, x, 2, z));
            if (o == 6) { v.set(x, g + 1, z, z % 8 == 0 ? "stone_bricks" : "stone_brick_wall"); if (z % 8 == 0) v.set(x, g + 2, z, "stone_brick_slab"); }
        }
        for (int k = 0; k < 2; k++) {
            int z0 = k == 0 ? l / 4 : l * 3 / 4, h = r.i(5, 11);
            for (int y = g - 3; y > g - 3 - h; y--) for (int x = 3; x < 10; x++) for (int z = z0; z < z0 + 3; z++) if (y > g - 1 - h || Rand.at(s, x, y, z) < .55) v.set(x, y, z, con.at(s, x, y, z));
            for (int x = 4; x < 10; x += 2) v.set(x, g - 3 - h, z0 + 1, "createdeco:industrial_iron_bars|iron_bars");
        }
        return v;
    }
}
