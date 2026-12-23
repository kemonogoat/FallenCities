package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Edificios del centro y de los barrios densos. */
final class Urban {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private Urban() {}

    static final String[] OFFICE = {"office", "office", "office", "meeting", "server", "storage", "bath", "kitchen"};
    static final String[] FLAT = {"living", "bedroom", "bedroom", "kitchen", "bath", "living"};
    static final String[] HOTEL = {"bedroom", "bedroom", "bedroom", "bath", "storage"};
    static final String[] HOSPITAL = {"ward", "ward", "surgery", "office", "bath", "storage", "lab"};

    /** Torre: oficinas, viviendas u hotel. ruin: 0 entera, 1 dañada, 2 partida, 3 esqueleto en obras, 4 inclinada. */
    static Vox tower(Rand r, int w, int d, int floors, String use, int ruin, double decay) {
        int H = use.equals("office") ? 5 : 4, base = H;
        int lean = ruin == 4 ? Math.min(6, floors * H / 9) : 0;
        int sx = w, sz = d;
        Vox v = new Vox(sx, base + floors * H + (floors > 5 ? 30 : 16), sz, base);
        Arch a = new Arch(v, r);
        a.broken = .2 + decay * .45;
        if (use.equals("office")) a.randomStyle(.55, .3); else if (use.equals("hotel")) a.randomStyle(.15, .5); else a.randomStyle(.05, .2);
        int g = v.g, x0 = 2, z0 = 3, x1 = w - 3 - lean, z1 = d - 3;
        // plaza de entrada
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("polished_andesite*4,andesite*2,smooth_stone*4,cobblestone"), r.next());
        // sótano
        v.fill(x0, 0, z0, x1, 0, z1, B.mix("stone_bricks*3,cracked_stone_bricks,andesite"), a.seed);
        v.walls(x0, 0, z0, x1, g - 1, z1, B.mix("stone_bricks*3,cracked_stone_bricks,mossy_stone_bricks"), a.seed);
        a.air(x0 + 1, 1, z0 + 1, x1 - 1, g - 1, z1 - 1);
        int L = Arch.stairLen(H), cx = (x0 + x1) / 2 - 2, cz = (z0 + z1) / 2 - L / 2;
        int kx0 = cx - 1, kz0 = cz - 1, kx1 = cx + 5, kz1 = cz + L; // núcleo: escalera (2) + muro + ascensor (2)
        int step1 = floors > 9 ? floors * 6 / 10 : 99, step2 = floors > 14 ? floors * 85 / 100 : 99;
        String[] rooms = switch (use) { case "office" -> OFFICE; case "hotel" -> HOTEL; default -> FLAT; };
        int top = 0;
        for (int f = 0; f < floors; f++) {
            int y = g + f * H;
            if (f == step1 && Math.min(x1 - x0, z1 - z0) > 17 || f == step2 && Math.min(x1 - x0, z1 - z0) > 15) {
                a.slab(x0, z0, x1, z1, y);
                a.parapet(x0, z0, x1, z1, y + 1);
                x0 += 2; x1 -= 2; z0 += 2; z1 -= 2;
            }
            a.slab(x0, z0, x1, z1, y);
            if (ruin == 3 && f > floors / 2) { skeleton(v, a, x0, z0, x1, z1, y, H, f == floors - 1); top = y + H; a.slab(kx0, kz0 - 2, kx1, kz0 - 1, y); core(a, kx0, kz0, kx1, kz1, cx, cz, y, H, f); continue; }
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            if (f == 0) ground(a, x0, z0, x1, z1, y, H); else a.facade(x0, z0, x1, z1, y, H);
            boolean open = r.chance(.22) || f > 0 && f == floors - 1;
            core(a, kx0, kz0, kx1, kz1, cx, cz, y, H, f);
            if (f == 0) {
                a.rooms.furnish("lobby", x0 + 1, z0 + 1, x1 - 1, kz0 - 1, y + 1, H - 1);
                a.rooms.hall(x0 + 2, z0 + 3, kx0 - 2, kz1, y + 1, H - 1);
                a.rooms.hall(kx1 + 2, z0 + 3, x1 - 2, kz1, y + 1, H - 1);
                if (z1 - kz1 > 6) a.rooms.furnish(r.pick("storage", "restaurant", "restaurant", "office"), x0 + 1, kz1 + 2, x1 - 1, z1 - 1, y + 1, H - 1);
            } else if (open) {
                if (use.equals("office")) a.rooms.furnish("office", x0 + 1, z0 + 1, x1 - 1, kz0 - 2, y + 1, H - 1);
                for (int px = x0 + 4; px < x1 - 2; px += 5) for (int pz = z0 + 4; pz < z1 - 2; pz += 5) if (v.empty(px, y + 1, pz) && (px < kx0 - 1 || px > kx1 + 1 || pz < kz0 - 1 || pz > kz1 + 1)) v.fill(px, y + 1, pz, px, y + H - 1, pz, a.wall, a.seed);
            } else a.plan(x0 + 1, z0 + 1, x1 - 1, z1 - 1, kx0, kz0, kx1, kz1, y, H, rooms);
            if (f > 0 && f < floors - 1 && r.chance(.17)) a.rooms.spawner(r.i(x0 + 2, kx0 - 1), y + 1, r.i(z0 + 2, z1 - 2), r.chance(.3) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
            if (use.equals("flat") && f > 0 && f % 1 == 0) balconies(a, x0, z0, x1, y, r);
            top = y + H;
        }
        basement(a, r, x0, z0, x1, z1, kx0, kz0, kx1, kz1, cx, cz);
        if (ruin != 3) {
            a.slab(x0, z0, x1, z1, top);
            a.parapet(x0, z0, x1, z1, top + 1);
            a.stairs(cx, cz, top - H, H);
            a.stairHut(cx, cz, top, H);
            v.fill(cx, top + 1, cz - 1, cx, top + 2, cz - 1, B.AIR);
            a.roof(x0 + 1, z0 + 1, x1 - 1, z1 - 1, top + 1);
            if (floors > 12 && r.chance(.6)) { int hx = (x0 + x1) / 2, hz = kz1 + 3; if (hz < z1 - 1) for (int k = 0; k < 11; k++) v.set(hx, top + 1 + k, hz, k < 6 ? "createdeco:industrial_iron_mesh_fence|iron_bars" : "lightning_rod"); }
            if (use.equals("office") && r.chance(.4)) for (int x = x0 + 3; x < x1 - 3; x++) v.set(x, top + 3, z0, r.pick("red_concrete", "blue_concrete", "orange_concrete"));
        } else crane(v, r, x1 + 1, z1 + 1 >= d ? d - 1 : z1 + 1, g, top + 9);
        int H0 = top - g;
        if (ruin == 1 || r.chance(decay * .35)) {
            for (int k = 0; k < 1 + r.i(3); k++) Finish.blast(v, r, r.chance(.5) ? x0 : x1, g + H0 * r.d(.25, 1), r.i(z0, z1), r.d(4, 7.5));
            Finish.settle(v, r, .4);
        }
        if (ruin == 2) {
            double ang = r.d(0, Math.PI * 2);
            Finish.shear(v, r, g + H0 * r.d(.55, .95), H0 * r.d(.35, .6), Math.cos(ang), Math.sin(ang), 0, 0, w - 1, d - 1);
            Finish.settle(v, r, .5);
            for (int k = 0; k < 4; k++) Finish.rubble(v, r, r.i(2, w - 3), r.i(1, d - 2), r.i(4, 7), r.i(3, 6), B.mix(a.p.wall() + ",cobblestone*2,gravel*2,stone,andesite,cobbled_deepslate"));
        }
        if (ruin == 4) v = lean(v, r, lean, g, H, floors, a, cx, cz);
        return v;
    }

    /** Núcleo: caja de escalera y hueco de ascensor. */
    private static void core(Arch a, int kx0, int kz0, int kx1, int kz1, int cx, int cz, int y, int H, int f) {
        Vox v = a.v;
        v.walls(kx0, y + 1, kz0, kx1, y + H - 1, kz1, B.mix("smooth_stone*3,stone,andesite"), a.seed);
        v.fill(cx + 2, y + 1, kz0, cx + 2, y + H - 1, kz1, B.mix("smooth_stone*3,stone"), a.seed);
        a.air(cx, y + 1, cz, cx + 1, y + H - 1, kz1 - 1);
        if (f > 0) a.stairs(cx, cz, y - H, H); // el forjado de esta planta tapaba la escalera que sube
        a.air(cx + 3, y, cz, cx + 4, y + H - 1, kz1 - 1);
        a.stairs(cx, cz, y, H);
        a.innerDoor(cx, y + 1, kz0, N);
        a.air(cx, y + 1, kz0 - 1, cx, y + 2, kz0 - 1);
        // puertas del ascensor
        if (Rand.at(a.seed, f, 3) < .55) v.fill(cx + 3, y + 1, kz0, cx + 4, y + 2, kz0, B.AIR);
        else for (int k = 0; k < 2; k++) v.door(cx + 3 + k, y + 1, kz0, "create:andesite_door|iron_door", N, false, k == 1);
        v.set(cx + 3, y + 1, kz1 - 1, "createdeco:iron_ladder[facing=north]|ladder[facing=north]");
        for (int k = 0; k < H; k++) v.set(cx + 3, y + k, kz1 - 1, "ladder[facing=north]");
        v.set(cx + 2, y + 2, kz0 - 1, B.f("oak_wall_sign", N));
        v.tag(cx + 2, y + 2, kz0 - 1, Arch.signTag("white", false, "", "PLANTA " + f));
    }

    private static void basement(Arch a, Rand r, int x0, int z0, int x1, int z1, int kx0, int kz0, int kx1, int kz1, int cx, int cz) {
        Vox v = a.v;
        int H = v.g;
        v.walls(kx0, 1, kz0, kx1, H - 1, kz1, B.mix("stone_bricks*3,cracked_stone_bricks"), a.seed);
        a.air(cx, 1, cz, cx + 4, H - 1, kz1 - 1);
        v.fill(cx + 2, 1, kz0, cx + 2, H - 1, kz1, B.mix("stone_bricks"), a.seed);
        a.stairs(cx, cz, 0, H);
        a.innerDoor(cx, 1, kz0, N);
        for (int k = 1; k < H; k++) v.set(cx + 3, k, kz1 - 1, "ladder[facing=north]");
        v.fill(cx + 5, 1, kz1 - 1, cx + 5, 2, kz1 - 1, B.AIR); // salida del hueco de la escalera de mano
        // cabina caída del ascensor
        v.fill(cx + 3, 1, cz, cx + 4, 1, kz1 - 2, "create:andesite_casing|iron_block");
        v.set(cx + 4, 2, cz, "create:rope_pulley|chain");
        // caldera y almacén
        for (int px = x0 + 4; px < x1 - 2; px += 6) for (int pz = z0 + 4; pz < z1 - 2; pz += 6) if (v.empty(px, 1, pz) && v.empty(px, 2, pz) && (px < kx0 || px > kx1 || pz < kz0 || pz > kz1)) v.fill(px, 1, pz, px, H - 1, pz, "stone_bricks");
        if (x1 - kx1 > 5) boiler(v, r, x1 - 3, 1, z0 + 2);
        a.rooms.furnish("storage", x0 + 1, z0 + 1, kx0 - 2, z1 - 1, 1, H - 1);
        if (r.chance(.6)) a.rooms.spawner(x0 + 2, 1, z1 - 2, Mobs.Kind.WALKERS);
    }

    /** Caldera de vapor con motor de Create. */
    static void boiler(Vox v, Rand r, int x, int y, int z) {
        for (int k = 0; k < 3; k++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++)
            v.set(x + a, y + 1 + k, z + b, "create:fluid_tank[bottom=" + (k == 0) + ",top=" + (k == 2) + ",shape=plain]|cauldron");
        v.fill(x, y, z, x + 1, y, z + 1, "create:blaze_burner[blaze=none]|furnace");
        v.set(x, y + 2, z + 2, "create:steam_engine[face=wall,facing=south]|iron_bars");
        v.set(x, y + 2, z + 4, "create:shaft[axis=x]|iron_bars");
        v.set(x + 1, y + 2, z + 4, r.chance(.5) ? "create:flywheel[axis=x]|iron_bars" : "create:cogwheel[axis=x]|iron_bars");
        v.set(x + 1, y + 4, z, "create:steam_whistle[size=small,facing=north,wall=false]|iron_bars");
    }

    private static void balconies(Arch a, int x0, int z0, int x1, int y, Rand r) {
        for (int x = x0 + 2; x + 3 < x1; x += 7) {
            a.v.fill(x, y, z0 - 1, x + 3, y, z0 - 1, a.trim, a.seed);
            a.v.fill(x, y + 1, z0 - 1, x + 3, y + 1, z0 - 1, "iron_bars");
            a.v.fill(x + 1, y + 1, z0, x + 1, y + 2, z0, B.AIR);
            if (r.chance(.25)) a.v.set(x + 2, y + 1, z0 - 1, r.pick("oak_leaves[persistent=true]", "azalea", "barrel"));
        }
    }

    /** Planta baja con escaparates y entrada doble. */
    static void ground(Arch a, int x0, int z0, int x1, int z1, int y, int H) {
        Vox v = a.v;
        v.walls(x0, y, z0, x1, y + H - 1, z1, a.wall, a.seed);
        for (int x = x0 + 1; x < x1; x++) {
            boolean pier = (x - x0) % 4 == 0;
            for (int k = 1; k < H - 1; k++) if (!pier) v.set(x, y + k, z0, a.r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
        }
        for (int z = z0 + 2; z < z1 - 1; z++) if ((z - z0) % 4 != 0) for (int k = 2; k < H - 1; k++) {
            v.set(x0, y + k, z, a.r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
            v.set(x1, y + k, z, a.r.chance(a.broken) ? B.AIR : B.s(a.p.glass()));
        }
        int m = (x0 + x1) / 2;
        v.fill(m - 1, y + 1, z0, m + 2, y + 3, z0, a.trim, a.seed);
        for (int k = 0; k < 2; k++) {
            a.rooms.keepOpen(m + k, z0);
            v.door(m + k, y + 1, z0, "create:framed_glass_door|spruce_door", N, a.r.chance(.6), k == 1);
        }
        // marquesina
        for (int x = m - 2; x <= m + 3; x++) v.set(x, y + H - 1, z0 - 1, B.set(B.s(a.p.slab()), "type", "top"));
        v.fill(x0, y + H - 1, z0, x1, y + H - 1, z0, a.trim, a.seed);
    }

    private static void skeleton(Vox v, Arch a, int x0, int z0, int x1, int z1, int y, int H, boolean last) {
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            boolean px = (x - x0) % 5 == 0 || x == x1, pz = (z - z0) % 5 == 0 || z == z1;
            BlockState gi = B.s("create:metal_girder|iron_block");
            if (px && pz) for (int k = 1; k < H; k++) v.set(x, y + k, z, B.set(B.set(gi, "x", "false"), "z", "false"));
            else a.air(x, y + 1, z, x, y + H - 1, z);
            if (last) v.set(x, y + H, z, px || pz ? "light_gray_concrete" : "air");
            else if (Rand.at(a.seed, x, y, z) < .2 && !px && !pz) v.set(x, y, z, B.AIR);
        }
        for (int i = 0; i < 5; i++) v.set(a.r.i(x0 + 1, x1 - 1), y + 1, a.r.i(z0 + 1, z1 - 1), a.r.pick("scaffolding", "bricks", "createdeco:industrial_iron_sheet_metal|iron_block", "barrel", "gravel"));
    }

    /** Grúa torre. */
    static void crane(Vox v, Rand r, int x, int z, int y0, int y1) {
        y1 = Math.min(y1, v.sy - 4);
        x = Math.min(x, v.sx - 1);
        String m = "createdeco:industrial_iron_mesh_fence|yellow_concrete";
        for (int y = y0 + 1; y <= y1; y++) { v.set(x, y, z, y % 4 == 0 ? "yellow_concrete" : "yellow_terracotta"); if (v.empty(x - 1, y, z)) v.set(x - 1, y, z, "ladder[facing=west]"); }
        for (int k = 1; k < v.sx; k++) { v.set(x - k, y1, z, k % 3 == 0 ? "yellow_concrete" : "yellow_terracotta"); if (k % 2 == 0) v.set(x - k, y1 + 1, z, m); }
        int hx = x - v.sx * 2 / 3, len = r.i(6, 14);
        for (int k = 1; k < len; k++) v.set(hx, y1 - k, z, "chain");
        v.fill(hx - 1, y1 - len, z, hx + 1, y1 - len, z, "createdeco:industrial_iron_sheet_metal|iron_block");
        v.set(x, y1 + 1, z, "yellow_concrete");
        v.set(x, y1 + 2, z, "redstone_lamp");
    }

    /** Desplaza cada capa hacia un lado: el edificio queda vencido. */
    private static Vox lean(Vox v, Rand r, int max, int g, int H, int floors, Arch a, int cx, int cz) {
        Vox o = new Vox(v.sx, v.sy, v.sz, g);
        // cada planta se desplaza entera respecto a la de abajo, así se puede seguir subiendo
        int[] off = new int[floors + 8];
        for (int f = 1; f < off.length; f++) off[f] = Math.min(max, Math.min(off[f - 1] + 1, (int) Math.round(max * Math.pow(f / (double) floors, 1.25))));
        for (int y = 0; y < v.sy; y++) {
            int s = y <= g ? 0 : off[Math.min(off.length - 1, (y - g) / H)];
            for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                BlockState b = v.get(x, y, z);
                if (b == null) continue;
                o.set(x + s, y, z, b);
                var t = v.tagAt(x, y, z);
                if (t != null) o.tag(x + s, y, z, t);
            }
        }
        Arch q = new Arch(o, r);
        q.style(a.p, a.f);
        for (int f = 0; f < floors; f++) q.stairs(cx + off[f], cz, g + f * H, H);
        for (int k = 0; k < 3; k++) Finish.rubble(o, r, r.i(2, v.sx - 3), r.i(0, 1), 3, 3, B.mix("cobblestone*3,gravel*2,stone,andesite,cobbled_deepslate"));
        return o;
    }

    /** Torre derribada: tocón con la planta baja y el cuerpo tumbado a lo largo de la parcela. */
    static Vox fallen(Rand r, int w, int d, double decay) {
        int tw = Math.min(w - 4, 15), th = Math.min(16, 12 + r.i(4)), H = 4;
        Vox v = new Vox(w, 5 + 26, d, 5);
        Arch a = new Arch(v, r);
        a.broken = .55;
        a.randomStyle(.2, .3);
        int g = v.g, x0 = (w - tw) / 2, x1 = x0 + tw - 1, z1 = d - 2, z0 = z1 - 12;
        v.fill(0, g, 0, w - 1, g, d - 1, B.mix("andesite*3,gravel*3,smooth_stone*3,cobblestone*2,coarse_dirt"), r.next());
        // tocón
        for (int f = 0; f < 3; f++) {
            int y = g + f * H;
            a.slab(x0, z0, x1, z1, y);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            a.facade(x0, z0, x1, z1, y, H);
            a.stairs(x1 - 3, z0 + 3, y, H);
            a.rooms.furnish(r.pick("office", "living", "storage"), x0 + 1, z0 + 1, x1 - 5, z1 - 1, y + 1, H - 1);
        }
        v.door((x0 + x1) / 2 - 2, g + 1, z0, "iron_door", N, true, false);
        Finish.shear(v, r, g + 3 * H + 1, 7, 0, -1, x0 - 1, z0 - 1, x1 + 1, z1 + 1);
        // cuerpo tumbado: los forjados quedan de pie cada H bloques
        int len = z0 - 1, my = Math.min(th, 14);
        for (int z = 0; z < len; z++) {
            int t = len - 1 - z, m = t % H;
            double sink = 1.5 * Noise.n2(a.seed, z * .2, 3);
            for (int x = x0; x <= x1; x++) for (int k = 0; k < my; k++) {
                int y = g + 1 + k - (int) sink;
                if (y < g) continue;
                boolean edge = x == x0 || x == x1 || k == 0 || k == my - 1;
                BlockState s = B.AIR;
                if (edge) {
                    int per = Math.floorMod((x == x0 || x == x1 ? k : x - x0), 4);
                    boolean win = m >= 2 && per != 0;
                    s = win ? (r.chance(.6) ? B.AIR : B.s(a.p.glass())) : (m == 0 ? a.trim : a.wall).at(a.seed, x, y, z);
                } else if (m == 0) s = r.chance(.12) ? B.AIR : a.floor.at(a.seed, x, y, z);
                v.set(x, y, z, s);
            }
            // paso por el interior
            if (m == 0) { int px = x0 + 3 + (t / H % 2) * (tw - 8); a.air(px, g + 1, z, px + 1, g + 4, z); }
            else if (m == 2 && r.chance(.6)) { int bx = r.i(x0 + 1, x1 - 1); if (v.empty(bx, g + 1, z)) a.rooms.loot(bx, g + 1, z, r.pick("office", "home", "storage")); }
        }
        for (int k = 0; k < 3 + d / 10; k++) Finish.blast(v, r, r.chance(.5) ? x0 : x1, g + my * r.d(.4, 1.1), r.i(0, len), r.d(2.5, 5));
        Finish.settle(v, r, .5);
        for (int k = 0; k < 6; k++) Finish.rubble(v, r, r.i(1, w - 2), r.i(1, len + 3), r.i(3, 5), r.i(2, 4), B.mix(a.p.wall() + "*2,cobblestone*2,gravel*2,stone,andesite"));
        a.rooms.spawner((x0 + x1) / 2, g + 1, len / 2, Mobs.Kind.SPECIAL);
        return v;
    }

    static final String[][] SHOPS = {{"shop_food", "SUPER KIKO", "green"}, {"pharmacy", "FARMACIA", "lime"}, {"gunshop", "ARMERIA", "red"}, {"diner", "BURGER DON", "orange"},
            {"restaurant", "LA PAELLA", "yellow"}, {"shop_clothes", "MODA 90", "magenta"}, {"shop_tools", "FERRETERIA", "yellow"}, {"bookshop", "LIBRERIA", "brown"},
            {"shop_electronics", "ELECTRO", "light_blue"}, {"bank", "BANCO", "blue"}, {"diner", "CAFE LUNA", "brown"}, {"workshop", "TALLER", "orange"}, {"shop_food", "PANADERIA", "yellow"}};

    /** Edificio entre medianeras: comercio abajo y viviendas encima. */
    static Vox shop(Rand r, int w, int d, int floors, double decay, String[] shop) {
        int H = 4, H0 = 5, back = d > 17 ? d - 4 : d - 2, base = r.chance(.45) ? 4 : 1;
        Vox v = new Vox(w, base + H0 + floors * H + 10, d, base);
        Arch a = new Arch(v, r);
        a.broken = .25 + decay * .4;
        if (r.chance(.62)) a.style(r.pick(Arch.BRICK), r.pick(Arch.F_BRICK)); else if (r.chance(.6)) a.style(r.pick(Arch.CONCRETE), r.pick(Arch.F_CONCRETE)); else a.style(r.pick(Arch.DECO), r.pick(Arch.F_DECO));
        int g = v.g, x0 = 0, x1 = w - 1, z0 = 2, z1 = back, L = Arch.stairLen(H0), sx = x1 - 2, sz = z1 - 1 - L;
        v.fill(0, g, 0, w - 1, g, z0 - 1, B.mix("smooth_stone*4,andesite*2,stone"), r.next());
        v.fill(0, g, z1 + 1, w - 1, g, d - 1, B.mix("gravel*2,coarse_dirt,andesite*3,cobblestone"), r.next());
        a.slab(x0, z0, x1, z1, g);
        a.air(x0 + 1, g + 1, z0 + 1, x1 - 1, g + H0 - 1, z1 - 1);
        v.walls(x0, g, z0, x1, g + H0 - 1, z1, a.wall, a.seed);
        // escaparate
        int door = r.i(x0 + 2, x1 - 3);
        for (int x = x0 + 1; x < x1; x++) for (int k = 1; k <= 3; k++) {
            if (k == 1 && r.chance(.0)) continue;
            v.set(x, g + k, z0, r.chance(a.broken * 1.2) ? B.AIR : B.s("glass_pane"));
        }
        v.fill(door - 1, g + 1, z0, door + 1, g + 3, z0, a.trim, a.seed);
        a.rooms.keepOpen(door, z0);
        v.door(door, g + 1, z0, r.pick("create:framed_glass_door|spruce_door", "spruce_door", "createdeco:industrial_iron_door|iron_door"), N, r.chance(.6), false);
        if (r.chance(.18)) for (int x = x0 + 1; x < x1; x++) if (x != door) v.fill(x, g + 1, z0, x, g + 3, z0, r.chance(.8) ? B.s("spruce_planks") : B.AIR); // tapiado
        // toldo y rótulo
        String c = shop[2];
        v.fill(x0, g + 4, z0, x1, g + 4, z0, c + "_concrete");
        for (int x = x0; x <= x1; x++) if (r.chance(.85)) v.set(x, g + 4, z0 - 1, (x & 1) == 0 ? c + "_wool" : "white_wool");
        a.sign(door, g + 4, z0 - 2 < 0 ? 0 : z0 - 2, N, "white", true, "", shop[1]);
        if (w > 9) a.sign(door > w / 2 ? 2 : w - 3, g + 2, z0 - 1, N, "black", false, r.pick("CERRADO", "LIQUIDACION", "NO HAY PAN", "VUELVO EN 5", "SOLO EFECTIVO"));
        // escalera al fondo
        if (floors > 0) {
            v.fill(sx - 1, g + 1, sz - 1, sx - 1, g + H0 - 1, z1 - 1, a.inner, a.seed);
            v.fill(sx - 1, g + 1, sz - 1, x1 - 1, g + H0 - 1, sz - 1, a.inner, a.seed);
            a.stairs(sx, sz, g, H0);
            a.innerDoor(sx, g + 1, sz - 1, N);
        }
        int shopEnd = sz - 2 > z0 + 5 ? sz - 2 : z1 - 1;
        a.rooms.furnish(shop[0], x0 + 1, z0 + 1, floors > 0 && shopEnd >= sz - 1 ? sx - 2 : x1 - 1, shopEnd, g + 1, H0 - 1);
        if (shopEnd < z1 - 2) {
            v.fill(x0 + 1, g + 1, shopEnd + 1, sx - 2, g + H0 - 1, shopEnd + 1, a.inner, a.seed);
            a.innerDoor(x0 + 2, g + 1, shopEnd + 1, S);
            a.rooms.furnish("storage", x0 + 1, shopEnd + 2, sx - 2, z1 - 1, g + 1, H0 - 1);
        }
        if (floors > 0) a.air(sx, g + 1, sz - 2, sx, g + 2, sz - 2);
        a.innerDoor(x0 + 3, g + 1, z1, S);
        if (base > 1) cellar(a, r, x0, z0, x1, z1, g);
        int y = g + H0;
        for (int f = 0; f < floors; f++, y += H) {
            a.slab(x0, z0, x1, z1, y);
            a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + H - 1, z1 - 1);
            a.side(x0, z0, x1, z0, y, H, N, 0);
            a.side(x0, z1, x1, z1, y, H, S, 1);
            v.fill(x0, y, z0, x0, y + H - 1, z1, a.wall, a.seed);
            v.fill(x1, y, z0, x1, y + H - 1, z1, a.wall, a.seed);
            a.stairs(sx, sz, y - (f == 0 ? H0 : H), f == 0 ? H0 : H);
            a.air(sx, y + 1, sz, sx + 1, y + H - 1, z1 - 1);
            if (f < floors - 1 || true) a.stairs(sx, sz, y, H);
            // rellano, muro de la escalera y dos viviendas
            v.fill(sx - 1, y + 1, sz + 1, sx - 1, y + H - 1, z1 - 1, a.inner, a.seed);
            int mid = z0 + Math.max(4, (z1 - z0) / 2);
            if (mid < sz - 1) {
                v.fill(x0 + 1, y + 1, mid, x1 - 1, y + H - 1, mid, a.inner, a.seed);
                a.innerDoor(r.i(x0 + 2, x1 - 2), y + 1, mid, N);
                split(a, r, x0 + 1, z0 + 1, x1 - 1, mid - 1, y, H, FLAT);
                a.rooms.furnish(r.pick("kitchen", "living"), x0 + 1, mid + 1, sx - 2, z1 - 1, y + 1, H - 1);
            } else a.rooms.furnish("living", x0 + 1, z0 + 1, x1 - 1, sz - 2, y + 1, H - 1);
            if (r.chance(.12)) a.rooms.spawner(x0 + 2, y + 1, z0 + 2, r.chance(.2) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
        }
        a.slab(x0, z0, x1, z1, y);
        a.parapet(x0, z0, x1, z1, y + 1);
        // cornisa
        for (int x = x0; x <= x1; x++) v.set(x, y + 1, z0 - 1, B.set(B.f(Arch.stairId(a.p.slab()), S), "half", "top"));
        if (floors > 0) { a.air(sx, y + 1, sz, sx + 1, y + 2, z1 - 1); a.stairs(sx, sz, y - H, H); if (sz > z0 + 4) a.stairHut(sx, sz, y, H); }
        a.roof(x0 + 1, z0 + 1, sx - 2, z1 - 1, y + 1);
        // escalera de incendios
        if (floors > 1 && r.chance(.55)) for (int f = 0; f < floors; f++) {
            int fy = g + H0 + f * H, fx = Math.max(1, w / 2 - 2);
            v.fill(fx, fy, z0 - 1, fx + 3, fy, z0 - 1, "createdeco:industrial_iron_catwalk[bottom=true]|iron_trapdoor");
            for (int x = fx; x <= fx + 3; x++) if (z0 - 2 >= 0) v.set(x, fy + 1, z0 - 1, "createdeco:industrial_iron_catwalk_railing[north=true]|iron_bars");
            if (f > 0) for (int k = 1; k <= H; k++) v.set(fx + (f % 2 == 0 ? 0 : 3), fy - k + (k == H ? 0 : 0), z0 - 1, "ladder[facing=north]");
        }
        // basura del callejón
        for (int k = 0; k < 3; k++) { int x = r.i(1, w - 2); if (z1 + 2 < d && v.empty(x, g + 1, z1 + 2)) { if (r.chance(.4)) a.rooms.loot(x, g + 1, z1 + 2, "trash"); else v.set(x, g + 1, z1 + 2, r.pick("green_concrete", "composter", "barrel", "cobweb")); } }
        if (r.chance(decay * .55)) {
            int top = y - g;
            if (r.chance(.5)) Finish.shear(v, r, g + top * r.d(.7, 1.05), top * r.d(.4, .8), r.d(-1, 1), r.d(-1, 1) + .01, 0, 0, w - 1, d - 1);
            else for (int k = 0; k < 2; k++) Finish.blast(v, r, r.i(0, w - 1), g + top * r.d(.4, 1), r.chance(.6) ? z0 : z1, r.d(3, 5.5));
            Finish.settle(v, r, .5);
            Finish.rubble(v, r, r.i(2, w - 3), r.chance(.5) ? 1 : d - 2, 4, 3, B.mix(a.p.wall() + "*2,cobblestone*2,gravel,stone"));
        }
        return v;
    }

    static void cellar(Arch a, Rand r, int x0, int z0, int x1, int z1, int g) {
        Vox v = a.v;
        v.fill(x0, 0, z0, x1, 0, z1, B.mix("cobblestone*2,stone_bricks,andesite"), a.seed);
        v.walls(x0, 0, z0, x1, g - 1, z1, B.mix("cobblestone*2,stone_bricks,mossy_cobblestone"), a.seed);
        a.air(x0 + 1, 1, z0 + 1, x1 - 1, g - 1, z1 - 1);
        int lx = x0 + 2, lz = z1 - 2;
        for (int k = 1; k <= g; k++) { v.set(lx, k, lz + 1, "cobblestone"); v.set(lx, k, lz, "ladder[facing=north]"); }
        v.set(lx, g + 1, lz, "spruce_trapdoor[half=bottom,facing=north]");
        v.set(lx, g + 1, lz + 1, B.AIR);
        a.rooms.keepOpen(lx, lz);
        a.rooms.furnish(r.pick("storage", "storage", "workshop"), x0 + 1, z0 + 1, x1 - 1, z1 - 3, 1, g - 1);
        if (r.chance(.4)) a.rooms.spawner((x0 + x1) / 2, 1, z0 + 2, Mobs.Kind.WALKERS);
    }

    /** Divide un rectángulo en salas a lo ancho comunicadas entre sí. */
    static void split(Arch a, Rand r, int x0, int z0, int x1, int z1, int y, int H, String[] types) {
        int x = x0;
        while (x <= x1) {
            int e = x + r.i(4, 7) - 1;
            if (x1 - e < 4) e = x1;
            int xe = e < x1 ? e - 1 : e;
            if (e < x1) { a.v.fill(e, y + 1, z0, e, y + H - 1, z1, a.inner, a.seed); a.innerDoor(e, y + 1, r.i(z0, z1), W); }
            a.rooms.furnish(r.pick(types), x, z0, xe, z1, y + 1, H - 1);
            x = e + 1;
        }
    }
}
