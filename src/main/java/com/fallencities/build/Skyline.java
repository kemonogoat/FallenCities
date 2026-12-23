package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Rascacielos del centro de las metrópolis: de 30 a 45 plantas, con planta y remate propios para que se reconozcan de lejos.
 * Cada planta es una silueta ({@link Shape}); el borde es fachada y el interior, forjado y salas alrededor del mismo núcleo que las demás torres.
 */
final class Skyline {
    private static final Direction N = Direction.NORTH;
    private static final int H = 5;

    private Skyline() {}

    /** ¿Está (x,z) dentro de la planta f? */
    private interface Shape { boolean in(int x, int z, int f); }

    /** Lo que ocupa por encima de las plantas el remate más alto. */
    static final int CROWN = 38;

    static Vox make(Rand r, int w, int d, int floors, double decay) {
        floors = Math.max(18, floors);
        Vox v = new Vox(w, H + floors * H + CROWN, d, H);
        Arch a = new Arch(v, r);
        a.broken = .22 + decay * .4;
        int kind = r.i(5), n = floors, g = v.g;
        a.style(kind == 0 ? r.pick(Arch.DECO) : kind == 3 ? r.pick(Arch.CONCRETE[0], Arch.CONCRETE[1], Arch.DECO[1]) : r.pick(Arch.GLASS), Arch.F_GLASS[0]);
        boolean stone = kind == 0 || kind == 3;
        String glass = a.p.glass().replace("_pane", "").replace("glass_pane", "glass");
        int x0 = 3, z0 = 4, x1 = w - 4, z1 = d - 4, mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, hw = (x1 - x0) / 2, hd = (z1 - z0) / 2;
        Shape s = switch (kind) {
            case 0 -> (x, z, f) -> { // escalonada, de los años treinta
                int c = f < n * .3 ? 0 : f < n * .55 ? 2 : f < n * .78 ? 4 : 6;
                return Math.abs(x - mx) <= hw - c && Math.abs(z - mz) <= hd - c;
            };
            case 1 -> (x, z, f) -> { // prisma de cristal con las esquinas cortadas
                int c = f < 2 ? 0 : 3 + f * (Math.min(hw, hd) - 9) / n;
                return Math.abs(x - mx) <= hw && Math.abs(z - mz) <= hd && hw - Math.abs(x - mx) + hd - Math.abs(z - mz) >= c;
            };
            case 2 -> (x, z, f) -> { // ovalada, más ancha a media altura
                double q = 1 - .13 * Math.pow(2.0 * f / n - .8, 2), dx = (x - mx) / (hw * q + .4), dz = (z - mz) / (hd * q + .4);
                return Math.pow(Math.abs(dx), 2.6) + Math.pow(Math.abs(dz), 2.6) <= 1;
            };
            case 3 -> (x, z, f) -> { // cruz de hormigón
                int ax = Math.abs(x - mx), az = Math.abs(z - mz), c = f < 3 ? 0 : Math.min(hw, hd) / 3;
                return ax <= hw && az <= hd && (ax <= hw - c || az <= hd - c) && (f < n * 4 / 5 || ax <= hw - 2 && az <= hd - 2);
            };
            default -> (x, z, f) -> { // dos cuerpos: uno se queda a dos tercios
                boolean low = f < n * 2 / 3;
                return x >= x0 && x <= x1 && z >= z0 && z <= z1 && (low || x >= mx - 7);
            };
        };
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*5,andesite*2,smooth_stone*4"), r.next());
        v.fill(x0, 0, z0, x1, 0, z1, B.mix("stone_bricks*3,cracked_stone_bricks,andesite"), a.seed);
        v.walls(x0, 0, z0, x1, g - 1, z1, B.mix("stone_bricks*3,cracked_stone_bricks,mossy_stone_bricks"), a.seed);
        a.air(x0 + 1, 1, z0 + 1, x1 - 1, g - 1, z1 - 1);
        int L = Arch.stairLen(H), cx = mx - 2, cz = mz - L / 2, kx0 = cx - 1, kz0 = cz - 1, kx1 = cx + 5, kz1 = cz + L;
        BlockState pane = B.s(glass);
        for (int f = 0; f < n; f++) {
            int y = g + f * H;
            boolean tech = f > 0 && f % 14 == 13, open = f % 3 != 1;
            for (int z = z0 - 1; z <= z1 + 1; z++) for (int x = x0 - 1; x <= x1 + 1; x++) {
                if (!s.in(x, z, f)) { if (f > 0 && s.in(x, z, f - 1)) ledge(v, a, r, s, x, y, z, f - 1); continue; }
                boolean ex = !s.in(x - 1, z, f) || !s.in(x + 1, z, f), ez = !s.in(x, z - 1, f) || !s.in(x, z + 1, f);
                if (!ex && !ez) { v.set(x, y, z, a.floor.at(a.seed, x, y, z)); for (int k = 1; k < H; k++) v.set(x, y + k, z, B.AIR); continue; }
                int t = ex && !ez ? z - mz : x - mx;
                boolean post = ex && ez && kind != 2 || Math.floorMod(t, stone ? 3 : 5) == 0;
                v.set(x, y, z, stone && !post ? a.trim.at(a.seed, x, y, z) : a.wall.at(a.seed, x, y, z));
                for (int k = 1; k < H; k++) {
                    if (tech) v.set(x, y + k, z, k == 1 || post ? a.wall.first() : a.trim.first());
                    else if (post || stone && k == 1 && f > 0) v.set(x, y + k, z, a.wall.at(a.seed, x, y + k, z));
                    else v.set(x, y + k, z, Rand.at(a.seed + 9, t >> 2, y + (ex ? 1 : 0)) < a.broken * .4 || Rand.at(a.seed, x, y + k, z) < a.broken * .4 ? B.AIR : pane);
                }
            }
            Urban.core(a, kx0, kz0, kx1, kz1, cx, cz, y, H, f);
            if (f == 0) lobby(a, x0, z0, x1, mx, kx0, kz0, kx1, kz1, y);
            else if (tech) { a.rooms.furnish("server", kx0, z0 + 6, kx1, kz0 - 2, y + 1, H - 1); a.rooms.furnish("storage", kx0, kz1 + 2, kx1, z1 - 6, y + 1, H - 1); }
            else rooms(a, r, s, f, open, x0, z0, x1, z1, kx0, kz0, kx1, kz1, y);
            if (f > 0 && f < n - 1 && r.chance(.14)) a.rooms.spawner(kx0 - 2, y + 1, mz, r.chance(.35) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        }
        Urban.basement(a, r, x0, z0, x1, z1, kx0, kz0, kx1, kz1, cx, cz);
        crown(v, a, r, s, kind, n, x0, z0, x1, z1, mx, mz, cx, cz);
        damage(v, r, decay, g, n, x0, z0, x1, z1);
        return v;
    }

    /** Terraza donde la planta de abajo sobresale: solado, antepecho y algo de verde. */
    private static void ledge(Vox v, Arch a, Rand r, Shape s, int x, int y, int z, int f) {
        boolean edge = !s.in(x - 1, z, f) || !s.in(x + 1, z, f) || !s.in(x, z - 1, f) || !s.in(x, z + 1, f);
        v.set(x, y, z, a.trim.at(a.seed, x, y, z));
        if (edge) v.set(x, y + 1, z, a.wall.first());
        else if (Rand.at(a.seed, x, z) < .16) { v.set(x, y, z, "grass_block"); v.set(x, y + 1, z, r.pick("azalea", "oak_leaves[persistent=true]", "fern", "short_grass")); }
    }

    private static void lobby(Arch a, int x0, int z0, int x1, int mx, int kx0, int kz0, int kx1, int kz1, int y) {
        Vox v = a.v;
        int zf = z0;
        while (zf < kz0 - 2 && v.empty(mx, y + 2, zf) && !v.solid(mx, y, zf)) zf++;
        for (int k = -1; k <= 2; k++) v.fill(mx + k, y + 1, zf, mx + k, y + 4, zf, a.trim, a.seed);
        for (int k = 0; k < 2; k++) { a.rooms.keepOpen(mx + k, zf); v.door(mx + k, y + 1, zf, "create:framed_glass_door|spruce_door", N, true, k == 1); a.air(mx + k, y + 1, zf + 1, mx + k, y + 2, zf + 2); }
        for (int x = mx - 4; x <= mx + 5; x++) for (int z = zf - 3; z < zf; z++) v.set(x, y + 5, z, B.set(B.s(a.p.slab()), "type", "top"));
        for (int x : new int[]{mx - 4, mx + 5}) v.fill(x, y + 1, zf - 3, x, y + 4, zf - 3, a.trim, a.seed);
        a.rooms.furnish("lobby", kx0 - 3, zf + 2, kx1 + 3, kz0 - 1, y + 1, H - 1);
        a.rooms.hall(kx1 + 2, kz0, x1 - 4, kz1, y + 1, H - 1);
        a.rooms.furnish("restaurant", x0 + 4, kz0, kx0 - 2, kz1, y + 1, H - 1);
    }

    /** Salas en el mayor rectángulo centrado que cabe en la planta. */
    private static void rooms(Arch a, Rand r, Shape s, int f, boolean open, int x0, int z0, int x1, int z1, int kx0, int kz0, int kx1, int kz1, int y) {
        int bx0 = x0 + 1, bx1 = x1 - 1, bz0 = z0 + 1, bz1 = z1 - 1;
        for (int k = 0; k < 14; k++) {
            if (s.in(bx0 - 1, bz0 - 1, f) && s.in(bx1 + 1, bz0 - 1, f) && s.in(bx0 - 1, bz1 + 1, f) && s.in(bx1 + 1, bz1 + 1, f)) break;
            if (k % 2 == 0) { bx0++; if (s.in(bx1 + 1, (bz0 + bz1) / 2, f) && s.in(bx1 + 1, bz0 - 1, f)) continue; bx1--; } else { bz0++; bz1--; }
        }
        if (bx0 >= kx0 - 3 || bz0 >= kz0 - 3 || bx1 <= kx1 + 3 || bz1 <= kz1 + 3) return;
        if (!open) { a.plan(bx0, bz0, bx1, bz1, kx0, kz0, kx1, kz1, y, H, Urban.OFFICE); return; }
        a.rooms.furnish(r.pick("office", "office", "meeting", "library"), bx0, bz0, bx1, kz0 - 2, y + 1, H - 1);
        if (r.chance(.5)) a.rooms.furnish(r.pick("office", "storage", "kitchen"), bx0, kz1 + 2, bx1, bz1, y + 1, H - 1);
    }

    private static void crown(Vox v, Arch a, Rand r, Shape s, int kind, int n, int x0, int z0, int x1, int z1, int mx, int mz, int cx, int cz) {
        int top = v.g + n * H;
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (s.in(x, z, n - 1)) {
            boolean edge = !s.in(x - 1, z, n - 1) || !s.in(x + 1, z, n - 1) || !s.in(x, z - 1, n - 1) || !s.in(x, z + 1, n - 1);
            v.set(x, top, z, edge ? a.trim.first() : a.floor.at(a.seed, x, top, z));
            if (edge) for (int k = 1; k <= (kind == 1 || kind == 2 ? 4 : 1); k++) v.set(x, top + k, z, k == 1 ? a.wall.first() : (x + z) % 3 == 0 ? a.wall.first() : B.s("iron_bars"));
        }
        a.stairs(cx, cz, top - H, H);
        a.stairHut(cx, cz, top, H);
        v.fill(cx, top + 1, cz - 1, cx, top + 2, cz - 1, B.AIR);
        a.rooms.loot(cx + 5, top + 1, cz, "camp");
        int bx = mx + 5 <= x1 - 4 ? mx + 6 : mx + 4, bz = mz;
        if (kind == 0) { // aguja escalonada sobre la caja de escaleras
            int q = 5;
            for (int k = 6; k < 26; k++) {
                boolean step = k == 11 || k == 15 || k == 19;
                if (step) { v.fill(mx - q, top + k, mz - q, mx + q, top + k, mz + q, a.trim, a.seed); q -= k == 19 ? 1 : 2; continue; }
                for (int z = -q; z <= q; z++) for (int x = -q; x <= q; x++) {
                    boolean rim = Math.max(Math.abs(x), Math.abs(z)) == q;
                    if (rim || k == 6) v.set(mx + x, top + k, mz + z, rim && (x + z) % 2 != 0 && k % 5 > 1 ? B.s("copper_grate|iron_bars") : a.trim.first());
                }
            }
            for (int k = 1; k < 6; k++) for (int x : new int[]{-5, 5}) for (int z : new int[]{-5, 5}) v.set(mx + x, top + k, mz + z, a.wall.first());
            for (int k = 26; k < 36; k++) v.set(mx, top + k, mz, k < 31 ? "createdeco:industrial_iron_mesh_fence|iron_bars" : "lightning_rod");
            v.fill(mx - 1, top + 26, mz - 1, mx + 1, top + 26, mz + 1, a.trim.first());
        } else if (kind == 3) { // helipuerto
            for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) if (x * x + z * z <= 28) {
                boolean h = Math.abs(x) == 2 && Math.abs(z) <= 2 || z == 0 && Math.abs(x) < 2, ring = x * x + z * z > 19;
                v.set(mx + x, top + 7, mz + z, h ? "white_concrete" : ring ? "yellow_concrete" : "gray_concrete");
            }
            for (int x : new int[]{-3, 4}) for (int z : new int[]{-4, 4}) v.fill(mx + x, top + 1, mz + z, mx + x, top + 6, mz + z, "create:metal_girder|iron_block");
        } else { // mástil de celosía
            int h = r.i(20, 32);
            for (int k = 1; k <= h; k++) {
                int q = k < h / 3 ? 1 : 0;
                for (int x = -q; x <= q; x++) for (int z = -q; z <= q; z++) if (q == 0 || x != 0 && z != 0 || k % 4 == 0) v.set(bx + x, top + k, bz + z, k > h - 5 ? "lightning_rod" : k / 4 % 2 == 0 ? "red_concrete" : "white_concrete");
            }
        }
        a.roof(x0 + 6, z0 + 6, x1 - 6, z1 - 6, top + 1);
    }

    /** Siempre algún bocado; a veces falta un trozo de la cima. */
    private static void damage(Vox v, Rand r, double decay, int g, int n, int x0, int z0, int x1, int z1) {
        int top = n * H;
        for (int k = 0, m = 2 + r.i(3) + (int) (decay * 3); k < m; k++) Finish.blast(v, r, r.chance(.5) ? x0 : x1, g + top * r.d(.12, .96), r.i(z0, z1), r.d(4, 8));
        if (r.chance(.1 + decay * .2)) {
            double q = r.d(0, Math.PI * 2);
            Finish.shear(v, r, g + top * r.d(.9, 1.02), top * r.d(.1, .22), Math.cos(q), Math.sin(q), 0, 0, v.sx - 1, v.sz - 1);
        }
        Finish.settle(v, r, .4);
        for (int k = 0; k < 3; k++) Finish.rubble(v, r, r.i(2, v.sx - 3), r.i(1, 3), r.i(3, 5), r.i(2, 4), B.mix("cobblestone*2,gravel*2,stone,andesite,light_gray_concrete,cobbled_deepslate"));
    }
}
