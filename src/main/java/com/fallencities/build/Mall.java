package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.plan.Big;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Centro comercial de varias manzanas, en cruz: cuatro galerías de tres plantas (0, 6 y 12) con claraboya que salen de una plaza
 * con cúpula y pista de hielo, aparcamiento debajo y en las cuatro esquinas, y una entrada a cada calle. Al norte y al sur, tiendas
 * y vestíbulos; al este, supermercado, tecnología y cine; al oeste, grandes almacenes y zona de comidas.
 *
 * Se dibuja por brazos: k = 0 norte, 1 este, 2 sur, 3 oeste, con u a lo ancho (0 = eje, crece hacia la derecha de quien sale) y t
 * desde el centro hacia fuera. Los dos lados son simétricos: el espejo de u es -1 - u. Vale para cualquier medida par desde 124 x 108.
 */
public final class Mall {
    private static final int G = 7, H = 41;
    /** Medio ancho de un brazo contando el muro, medio hueco de galería, medio hueco de la plaza, y dónde acaban las tiendas de esquina. */
    private static final int HALF = 43, VOID = 8, PLAZA = 16, CORNER = 37;
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;
    private static final B.Mix WALL = B.mix("white_concrete*24,light_gray_concrete*3,smooth_quartz*4,diorite"), FLOOR = B.mix("smooth_stone*16,polished_diorite*5,polished_andesite*2"), BASE = B.mix("gray_concrete*9,gray_concrete_powder*3,stone,tuff"),
            IN = B.mix("light_gray_concrete*20,smooth_stone*2,white_concrete"), DECK = B.mix("smooth_stone*20,andesite*2,gravel,stone");
    private static final String STEEL = "gray_concrete", SHEET = "createdeco:industrial_iron_sheet_metal|smooth_stone";

    /** El edificio entero, de w x d. */
    public static List<Big.Piece> pieces(int w, int d) { return List.of(new Big.Piece(0, 0, w, d, 0, (r, decay, t) -> new Mall(r, w, d).make(decay, t))); }

    private final Vox v;
    private final Rand r;
    private final Arch a;
    private final long seed;
    private final String tone;
    private final int W, D, CX, CZ;
    /** Por brazo: última fila de tiendas, fachada, y primera fila de suelo tras el hueco de la galería. */
    private final int[] shops = new int[4], face = new int[4], end = new int[4];

    private Mall(Rand r, int w, int d) {
        this.r = r; W = w; D = d; CX = w / 2; CZ = d / 2;
        v = new Vox(w, H, d, G); a = new Arch(v, r); seed = r.next(); tone = r.pick("red", "blue", "orange", "cyan", "lime") + "_concrete";
        for (int k = 0; k < 4; k++) {
            int half = k % 2 == 0 ? CZ : CX;
            face[k] = half - 4;
            // detrás de las tiendas: vestíbulo con salas a los lados (norte y sur) o tienda ancla (este y oeste)
            shops[k] = CORNER + 13 * Math.max(0, (face[k] - (k % 2 == 0 ? 10 : 21) - CORNER) / 13);
            end[k] = shops[k] - (k % 2 == 0 ? 1 : 4);
        }
    }

    /* ---------- coordenadas de brazo ---------- */

    private int px(int k, int u, int t) { return CX + switch (k) { case 0 -> u; case 1 -> t; case 2 -> -1 - u; default -> -1 - t; }; }

    private int pz(int k, int u, int t) { return CZ + switch (k) { case 0 -> -1 - t; case 1 -> u; case 2 -> t; default -> -1 - u; }; }

    /** De la dirección en el brazo (norte = hacia fuera, este = u creciente) a la del volumen. */
    private static Direction dir(int k, Direction f) { for (; k > 0; k--) f = f.getClockWise(); return f; }

    private void box(int k, int u0, int y0, int t0, int u1, int y1, int t1, String b) { box(k, u0, y0, t0, u1, y1, t1, B.s(b)); }

    private void box(int k, int u0, int y0, int t0, int u1, int y1, int t1, BlockState b) {
        int x0 = px(k, u0, t0), z0 = pz(k, u0, t0), x1 = px(k, u1, t1), z1 = pz(k, u1, t1);
        v.fill(Math.min(x0, x1), G + y0, Math.min(z0, z1), Math.max(x0, x1), G + y1, Math.max(z0, z1), b);
    }

    private void box(int k, int u0, int y0, int t0, int u1, int y1, int t1, B.Mix b) {
        int x0 = px(k, u0, t0), z0 = pz(k, u0, t0), x1 = px(k, u1, t1), z1 = pz(k, u1, t1);
        v.fill(Math.min(x0, x1), G + y0, Math.min(z0, z1), Math.max(x0, x1), G + y1, Math.max(z0, z1), b, seed);
    }

    /** Lo mismo a los dos lados del eje. */
    private void both(int k, int u0, int y0, int t0, int u1, int y1, int t1, String b) { box(k, u0, y0, t0, u1, y1, t1, b); box(k, -1 - u1, y0, t0, -1 - u0, y1, t1, b); }

    private void both(int k, int u0, int y0, int t0, int u1, int y1, int t1, B.Mix b) { box(k, u0, y0, t0, u1, y1, t1, b); box(k, -1 - u1, y0, t0, -1 - u0, y1, t1, b); }

    private void set(int k, int u, int y, int t, String b) { v.set(px(k, u, t), G + y, pz(k, u, t), b); }

    /** Bloque orientado según el brazo. */
    private void set(int k, int u, int y, int t, String b, Direction f) { v.set(px(k, u, t), G + y, pz(k, u, t), B.f(b, dir(k, f))); }

    private boolean empty(int k, int u, int y, int t) { return v.empty(px(k, u, t), G + y, pz(k, u, t)); }

    private void loot(int k, int u, int y, int t, String table) { if (empty(k, u, y, t) && !empty(k, u, y - 1, t)) a.rooms.loot(px(k, u, t), G + y, pz(k, u, t), table); }

    private void loot(int k, int u, int y, int t, String table, Direction f) { a.rooms.loot(px(k, u, t), G + y, pz(k, u, t), table, dir(k, f)); }

    /** Pega un volumen cuyo frente mira hacia f, en coordenadas del brazo, con su esquina menor en (u0, t0) y la mayor en (u1, t1). */
    private void put(int k, Vox o, Direction f, int u0, int y, int t0, int u1, int t1) {
        v.paste(o.facing(dir(k, f)), Math.min(px(k, u0, t0), px(k, u1, t1)), G + y, Math.min(pz(k, u0, t0), pz(k, u1, t1)));
    }

    /** Vestíbulo amueblado en un rectángulo del brazo. */
    private void lounge(int k, int u0, int t0, int u1, int t1, int y) {
        int x0 = px(k, u0, t0), z0 = pz(k, u0, t0), x1 = px(k, u1, t1), z1 = pz(k, u1, t1);
        a.rooms.hall(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1), G + y, 5);
    }

    /** Hueco de paso de tres de alto. */
    private void pass(int k, int u0, int y, int t0, int u1, int t1) { box(k, u0, y + 1, t0, u1, y + 3, t1, B.AIR); }

    /** ¿Está abierto el forjado de la planta f (1 o 2; 3 = cubierta) en esa columna? */
    private boolean open(int x, int z, int f) {
        int k = z < CZ ? 0 : 2, dx = x - CX, dz = z - CZ, u = dx < 0 ? -1 - dx : dx, t = dz < 0 ? -1 - dz : dz;
        if (u < PLAZA && t < PLAZA) return true;
        if (t < VOID) { int q = u; u = t; t = q; k = dx < 0 ? 3 : 1; }
        if (u >= VOID || t >= end[k]) return false;
        if (f == 3) return true;
        return t > PLAZA + 4 && !(f == 2 && bridge(k, t));
    }

    /** Puente de la última planta, donde desembarca la segunda escalera mecánica de cada brazo. */
    private boolean bridge(int k, int t) { int b = end[k] - 11; return t >= (b < PLAZA + 8 ? PLAZA : b) && t <= b + 4; }

    private Vox make(double decay, Theme th) {
        shell();
        shops();
        west();
        east();
        halls();
        for (int k = 0; k < 4; k++) { front(k); tower(k); }
        climbs();
        plaza();
        garage();
        ramp();
        for (int k = 0; k < 4; k++) lot(k);
        roof();
        for (int k = 0; k < 4; k++) lining(k);
        Finish.pillars(v, r.pick("quartz_pillar", "polished_andesite", "light_gray_concrete"));
        mobs();
        ruin(decay);
        Finish.last(v, r, decay, th, true, .4 + decay * .5, (.35 + decay * .55) * FCConfig.GREEN.get());
        // el deterioro no deja cascotes en las escaleras mecánicas ni cristales sueltos en vez de barandillas
        climbs(); rails(); Finish.connect(v);
        return v;
    }

    /* ---------- obra ---------- */

    private void shell() {
        int x0 = CX - HALF - 1, x1 = CX + HALF, z0 = CZ - HALF - 1, z1 = CZ + HALF, n = CZ - 1 - face[0], s = CZ + face[2], w = CX - 1 - face[3], e = CX + face[1];
        int[][] arm = {{x0, n, x1, s}, {w, z0, e, z1}};
        for (int[] q : arm) v.fill(q[0], 0, q[1], q[2], 0, q[3], "stone");
        for (int k = 0; k < 4; k++) {
            int[] q = arm[k % 2];
            if (k < 2) { v.walls(q[0], 1, q[1], q[2], G, q[3], B.mix("stone_bricks*6,light_gray_concrete*3,cracked_stone_bricks"), seed); v.walls(q[0], G + 1, q[1], q[2], G + 18, q[3], WALL, seed); v.walls(q[0], G + 19, q[1], q[2], G + 19, q[3], B.mix(tone), seed); }
            // cada brazo vacía el interior del otro: queda una sola sala en cruz
            int[] o = arm[1 - k % 2];
            if (k > 0 && k < 3) v.fill(o[0] + 1, 1, o[1] + 1, o[2] - 1, G + 19, o[3] - 1, B.AIR);
        }
        v.fill(w + 1, 1, z0 + 1, e - 1, G + 19, z1 - 1, B.AIR);
        for (int[] q : arm) {
            v.fill(q[0] + 1, 1, q[1] + 1, q[2] - 1, 1, q[3] - 1, BASE, seed);
            for (int f = 0; f < 4; f++) v.fill(q[0] + 1, G + 6 * f, q[1] + 1, q[2] - 1, G + 6 * f, q[3] - 1, f == 3 ? DECK : FLOOR, seed);
        }
        for (int z = n; z <= s; z++) for (int x = w; x <= e; x++) for (int f = 1; f < 4; f++) if (open(x, z, f)) v.set(x, G + 6 * f, z, B.AIR);
        // fachadas de los costados: pilastras, banda de color y ventanas altas
        for (int k = 0; k < 4; k++) for (int t = HALF + 1; t < face[k]; t++) for (int f = 0; f < 3; f++) {
            if (t % 8 == 6) both(k, HALF, f * 6 + 1, t, HALF, f * 6 + 5, t, "polished_andesite");
            else if (t % 8 != 5 && t % 8 != 7) both(k, HALF, f * 6 + 3, t, HALF, f * 6 + 4, t, "light_gray_stained_glass");
            both(k, HALF, f * 6 + 6, t, HALF, f * 6 + 6, t, tone);
        }
    }

    /** Tiendas de los cuatro brazos y de las esquinas de la plaza, en las tres plantas. */
    private void shops() {
        List<MallShops.Shop> l = MallShops.deck(r);
        int n = 0;
        for (int f = 0; f < 3; f++) for (int k = 0; k < 4; k++) {
            int y = f * 6;
            for (int t = CORNER; t < shops[k]; t += 13) for (int s = 0; s < 2; s++) {
                MallShops.Shop o = l.get(n++ % l.size());
                Vox q = MallShops.unit(r, o, 14, 25, false, true, IN, seed);
                put(k, q, s == 0 ? E : WE, s == 0 ? -38 : 13, y, t, s == 0 ? -14 : 37, t + 13);
                sign(k, s, y, s == 0 ? t + 7 : t + 6, o);
            }
            MallShops.Shop o = l.get(n++ % l.size());
            put(k, MallShops.unit(r, o, 17, 17, true, false, IN, seed), WE, PLAZA + 5, y, PLAZA + 5, CORNER, CORNER);
            v.set(px(k, PLAZA + 4, 27), G + y + 4, pz(k, PLAZA + 4, 27), B.f("oak_wall_sign", dir(k, WE)));
            v.tag(px(k, PLAZA + 4, 27), G + y + 4, pz(k, PLAZA + 4, 27), Arch.signTag("white", true, "", o.name()));
            // trozo de pasillo de servicio, y puertas a las salas del final
            if (shops[k] > CORNER) {
                both(k, 38, y + 1, shops[k], 42, y + 5, shops[k], IN);
                for (int q = 0; q < 3; q++) for (int s = 0; s < 2; s++) { int u = s == 0 ? 42 : -39, t = r.i(CORNER + 2, shops[k] - 2); if (r.chance(.6)) loot(k, u, y + 1, t, r.pick("storage", "trash", "storage")); else if (empty(k, u, y + 1, t)) set(k, u, y + 1, t, r.pick("create:cardboard_block|composter", "hay_block", "cauldron", "spruce_planks")); }
            }
        }
    }

    /** Rótulo colgado sobre la puerta de una tienda de brazo. */
    private void sign(int k, int s, int y, int t, MallShops.Shop o) {
        int u = s == 0 ? -13 : 12, x = px(k, u, t), z = pz(k, u, t);
        v.set(x, G + y + 4, z, B.f("oak_wall_sign", dir(k, s == 0 ? E : WE)));
        v.tag(x, G + y + 4, z, Arch.signTag("white", true, "", o.name()));
    }

    /** Pared que separa la galería de una tienda ancla: abierta en el centro y con paso a los pasillos de servicio. */
    private void anchor(int k, int f, String color, String name) {
        int t = shops[k] + 1, y = f * 6;
        box(k, -HALF, y + 1, t, HALF - 1, y + 5, t, IN);
        box(k, -13, y + 1, t, 12, y + 3, t, "glass"); box(k, -13, y + 4, t, 12, y + 5, t, color);
        pass(k, -7, y, t, 6, t);
        for (int u : new int[]{-8, 7}) box(k, u, y + 1, t, u, y + 5, t, STEEL);
        if (shops[k] > CORNER) for (int s = 0; s < 2; s++) pass(k, s == 0 ? 39 : -42, y, shops[k], s == 0 ? 41 : -40, t + 2);
        for (int u = -6; u < 7; u += 6) { int x = px(k, u, t - 1), z = pz(k, u, t - 1); v.set(x, G + y + 4, z, B.f("oak_wall_sign", dir(k, S))); v.tag(x, G + y + 4, z, Arch.signTag("white", true, "", name)); }
    }

    /** Oeste: grandes almacenes en dos plantas y zona de comidas arriba. */
    private void west() {
        int k = 3, t0 = shops[k] + 1, t1 = face[k] - 1;
        String[][] sold = {{"shop_clothes", "perfume", "shop_clothes"}, {"home", "toys", "sport"}};
        for (int f = 0; f < 2; f++) {
            put(k, MallShops.hall(r, 2 * HALF, t1 - t0 + 1, FLOOR, seed, sold[f]), S, -HALF, f * 6, t0, HALF - 1, t1);
            anchor(k, f, "magenta_concrete", "GALERIAS");
        }
        anchor(k, 2, "orange_concrete", "COMIDAS"); pass(k, -13, 12, t0, 12, t0);
        // cocinas contra la fachada, cada una con su color, y mesas delante
        int b = t1 - 4; // mostrador
        String[] names = {"BURGER DON", "PIZZERIA", "TACOS", "WOK", "KEBAB", "POLLO REY", "CREPES", "HELADOS", "BOCATAS"}, color = {"red", "yellow", "green", "orange", "blue", "purple"};
        for (int n = 0; n < 8; n++) {
            int u = -HALF + 1 + n * 10 + (n > 3 ? 4 : 0);
            String c = color[(n + W) % 6] + "_concrete";
            box(k, u - 1, 13, b, u - 1, 17, t1, IN); box(k, u + 9, 13, b, u + 9, 17, t1, IN);
            box(k, u, 13, b, u + 7, 13, b, "smooth_quartz"); box(k, u, 16, b, u + 8, 17, b, c); pass(k, u + 8, 12, b, u + 8, b);
            for (int q = 0; q < 8; q += 2) set(k, u + q, 13, t1, r.pick("smoker", "furnace", "smooth_quartz", "water_cauldron[level=1]", "create:basin|cauldron"), S);
            loot(k, u + 1, 13, t1, "kitchen", S); loot(k, u + 7, 13, t1 - 1, "food", WE);
            int x = px(k, u + 4, b - 1), z = pz(k, u + 4, b - 1);
            v.set(x, G + 16, z, B.f("oak_wall_sign", dir(k, S))); v.tag(x, G + 16, z, Arch.signTag("white", true, "", names[n]));
        }
        for (int t = t0 + 2; t < b - 2; t += 4) for (int u = -40; u < 41; u += 4) {
            if (r.chance(.15) || Math.abs(u) < 3) continue;
            int x = px(k, u, t), z = pz(k, u, t);
            a.rooms.table(x, G + 13, z); a.rooms.onTable(x, G + 14, z);
            if (r.chance(.75)) a.rooms.chair(px(k, u - 1, t), G + 13, pz(k, u - 1, t), dir(k, E));
            if (r.chance(.75)) a.rooms.chair(px(k, u + 1, t), G + 13, pz(k, u + 1, t), dir(k, WE));
        }
        for (int t = t0 + 4; t < b - 2; t += 9) for (int u = -34; u < 40; u += 12) set(k, u, 17, t, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.1) + "]|lantern[hanging=true]");
        for (int u : new int[]{-42, -18, 18, 41}) loot(k, u, 13, t0 + 3, "trash");
    }

    /** Este: supermercado con almacén y muelle, electrónica y bricolaje encima, y dos salas de cine arriba. */
    private void east() {
        int k = 1, t0 = shops[k] + 1, t1 = face[k] - 1;
        put(k, MallShops.market(r, 2 * HALF, t1 - t0 + 1, IN, seed), S, -HALF, 0, t0, HALF - 1, t1);
        anchor(k, 0, "lime_concrete", "SUPER KIKO");
        put(k, MallShops.hall(r, 2 * HALF, t1 - t0 + 1, FLOOR, seed, "shop_tools", "workshop", "shop_electronics"), S, -HALF, 6, t0, HALF - 1, t1);
        anchor(k, 1, "blue_concrete", "TODO HOGAR");
        // cine: caja más alta que el resto; el vestíbulo, en el centro, y las salas a los lados con la pantalla junto a él
        box(k, -HALF - 1, 13, t0, HALF, 25, face[k], "gray_concrete"); box(k, -HALF, 13, t0 + 1, HALF - 1, 24, t1, B.AIR); box(k, -HALF, 25, t0 + 1, HALF - 1, 25, t1, "smooth_stone");
        box(k, -HALF - 1, 26, t0, HALF, 26, face[k], tone); box(k, -HALF, 26, t0 + 1, HALF - 1, 26, t1, B.AIR);
        box(k, -HALF, 12, t0 + 1, HALF - 1, 12, t1, "red_wool");
        both(k, 7, 13, t0, 7, 24, t1, "gray_concrete");
        box(k, -6, 13, t0, 5, 16, t0, B.AIR); box(k, -7, 17, t0, 6, 18, t0, "red_concrete");
        int mid = (t0 + 1 + t1) / 2;
        for (int s = 0; s < 2; s++) {
            int sign = s == 0 ? 1 : -1, off = s == 0 ? 0 : -1; // u = off + sign * i
            for (int t = t0 + 1; t <= t1; t += t1 - t0 - 1) for (int i = 8; i < HALF; i++) if (i % 4 != 0) box(k, off + sign * i, 14, t, off + sign * i, 22, t, i % 8 < 4 ? "red_wool" : "black_wool");
            box(k, off + sign * 8, 15, t0 + 5, off + sign * 8, 22, t1 - 2, "white_concrete");
            for (int q = 0; q < 14; q++) set(k, off + sign * 8, r.i(15, 22), r.i(t0 + 5, t1 - 2), r.pick("light_gray_concrete", "black_concrete", "light_gray_concrete")); // pantalla rajada
            for (int i = 15; i < HALF; i++) {
                int q = (i - 15) / 4 + 1;
                box(k, off + sign * i, 13, t0 + 1, off + sign * i, 12 + q, t1, "gray_wool");
                if ((i - 15) % 4 == 0) for (int t = mid - 1; t <= mid + 1; t++) set(k, off + sign * i, 12 + q, t, "polished_blackstone_stairs", s == 0 ? E : WE);
                else if (i % 2 == 0) for (int t = t0 + 2; t < t1; t++) if (Math.abs(t - mid) > 1 && r.chance(.9)) set(k, off + sign * i, 13 + q, t, "another_furniture:red_sofa[type=middle]|red_nether_brick_stairs", s == 0 ? WE : E);
            }
            pass(k, off + sign * 7, 12, t0 + 2, off + sign * 8, t0 + 3); // también el panel de lana de dentro
            box(k, off + sign * 6, 16, t0 + 2, off + sign * 6, 17, t0 + 4, s == 0 ? "red_concrete" : "blue_concrete");
            loot(k, off + sign * 10, 13, t1 - 1, "trash"); loot(k, off + sign * 12, 13, t0 + 5, "food"); loot(k, off + sign * 42, 20, t1 - 1, "survivor"); loot(k, off + sign * 42, 20, t0 + 2, "camp");
            spawner(k, off + sign * 12, 13, mid, Mobs.Kind.WALKERS); spawner(k, off + sign * 42, 20, mid, Mobs.Kind.SPECIAL);
        }
        // palomitas, taquilla y carteles
        box(k, -5, 13, t1 - 3, 3, 13, t1 - 3, "smooth_quartz"); box(k, -5, 13, t1, 4, 14, t1, "smooth_quartz");
        for (int u = -4; u < 4; u += 3) loot(k, u, 13, t1 - 1, "food");
        for (int t = t0 + 7; t < t1 - 4; t += 4) for (int u : new int[]{-7, 6}) box(k, u, 14, t, u, 16, t + 1, r.pick("yellow_wool", "light_blue_wool", "orange_wool", "lime_wool", "magenta_wool"));
        lounge(k, -5, t0 + 5, 4, t1 - 5, 13);
        for (int t = t0 + 4; t < t1; t += 8) set(k, 0, 24, t, "createdeco:red_iron_lamp[facing=down,lit=false]|lantern[hanging=true]");
    }

    /** Vestíbulos del norte y del sur, con un local grande a cada lado. */
    private void halls() {
        MallShops.Shop[] big = {new MallShops.Shop("bank", "BANCO", "blue", "polished_diorite*8,smooth_stone*4"), new MallShops.Shop("restaurant", "LA PAELLA", "yellow", "spruce_planks*8,stripped_spruce_wood"),
                new MallShops.Shop("bookshop", "BIBLIOTECA", "brown", "oak_planks*8,stripped_oak_wood"), new MallShops.Shop("arcade", "RECREATIVOS", "purple", "black_concrete*6,purple_concrete*2"), new MallShops.Shop("office", "OFICINAS", "gray", "gray_wool*7,light_gray_wool"),
                new MallShops.Shop("ward", "CLINICA", "lime", "white_concrete*7,light_gray_concrete"), new MallShops.Shop("gym", "GIMNASIO", "red", "polished_deepslate*7,deepslate_tiles"), new MallShops.Shop("armory", "SEGURIDAD", "black", "smooth_stone*7,andesite"),
                new MallShops.Shop("diner", "CAFETERIA", "orange", "polished_diorite*8,smooth_stone*4"), new MallShops.Shop("bowl", "BOLERA", "purple", "gray_concrete*7,black_concrete"), new MallShops.Shop("workshop", "TALLER", "orange", "smooth_stone*7,andesite*3")};
        int n = 0;
        for (int k = 0; k < 4; k += 2) for (int f = 0; f < 3; f++) for (int s = 0; s < 2; s++) {
            int y = f * 6, t0 = shops[k], t1 = face[k];
            boolean car = k == 2 && f == 0 && s == 0; // el de la rampa es más corto
            MallShops.Shop o = car ? big[10] : big[n++ % 10];
            int deep = car ? 23 : 31;
            put(k, MallShops.unit(r, o, t1 - t0 + 1, deep, false, false, IN, seed), s == 0 ? WE : E, s == 0 ? 13 : -13 - deep, y, t0, s == 0 ? 12 + deep : -14, t1);
            sign(k, 1 - s, y, (t0 + t1) / 2, o);
            if (shops[k] > CORNER && !car) pass(k, s == 0 ? 39 : -42, y, t0 - 1, s == 0 ? 41 : -40, t0 + 2);
        }
        for (int k = 0; k < 4; k += 2) for (int f = 0; f < 3; f++) { lounge(k, -12, shops[k] + 1, 11, face[k] - 2, f * 6 + 1); if (f == 0) pass(k, -3, 0, shops[k], 2, face[k] - 1); }
    }

    /** Fachada de un brazo: cristal, tres puertas con marquesina y rótulo de letras de bloque. */
    private void front(int k) {
        int t = face[k];
        box(k, -HALF, 1, t, HALF - 1, 17, t, WALL);
        for (int s = 0; s < 2; s++) { int u0 = s == 0 ? 14 : -HALF, u1 = s == 0 ? HALF - 1 : -15; box(k, u0, 1, t, u1, 4, t, "light_gray_stained_glass"); box(k, u0, 6, t, u1, 6, t, tone); }
        box(k, -13, 1, t, 12, 11, t, "light_blue_stained_glass"); box(k, -13, 12, t, 12, 12, t, tone);
        for (int u = 17; u < HALF - 3; u += 6) both(k, u, 8, t, u + 3, 10, t, "light_gray_stained_glass");
        for (int u = 13; u <= HALF; u += 6) both(k, u, 1, t, u, 17, t, "polished_andesite");
        both(k, HALF, 1, t, HALF, 17, t, "polished_andesite");
        for (int u : new int[]{-10, -3, 4}) { pass(k, u, 0, t, u + 5, t); box(k, u, 4, t, u + 5, 4, t, B.AIR); }
        for (int u : new int[]{-11, -4, 3, 10}) box(k, u, 1, t, u, 5, t, STEEL);
        box(k, -HALF - 1, 0, t + 1, HALF, 0, t + 3, B.mix("polished_andesite*8,smooth_stone*4,andesite*2,cracked_stone_bricks"));
        box(k, -15, 6, t + 1, 14, 6, t + 3, SHEET + "_slab"); for (int u : new int[]{-15, -5, 4, 14}) box(k, u, 1, t + 3, u, 5, t + 3, "polished_andesite");
        for (int u = 18; u < HALF; u += 7) { both(k, u, 1, t + 2, u + 1, 1, t + 2, r.pick("polished_andesite", "moss_block")); both(k, u, 2, t + 2, u + 1, 2, t + 2, "azalea"); }
        String[] text = {"CENTRO COMERCIAL", "SUPERMERCADO", "CENTRO COMERCIAL", "MODA"};
        int w = Glyphs.width(text[k]), h = w / 2 + 3;
        box(k, -h, 13, t, h, 19, t, STEEL);
        Glyphs.put(v, r, px(k, w / 2, t), G + 14, pz(k, w / 2, t), dir(k, N), text[k], "white_concrete", .02);
        if (k == 1) { box(k, -11, 20, t, 11, 26, t, "black_concrete"); Glyphs.put(v, r, px(k, 7, t), G + 21, pz(k, 7, t), dir(k, N), "CINE", "red_concrete", .02); }
    }

    /** Trasdosado del rótulo, para que sus letras no se vean del revés desde dentro. */
    private void lining(int k) {
        int t = face[k] - 1;
        for (int u = -HALF; u < HALF; u++) for (int y = 13; y < (k == 1 ? 25 : 18); y++) if (empty(k, u, y, t)) set(k, u, y, t, k == 1 ? "gray_concrete" : "light_gray_concrete");
    }

    /** Torre de escaleras en un rincón exterior de la cruz: del aparcamiento a la azotea, con salida a la calle. En coordenadas del brazo k, a su derecha. */
    private void tower(int k) {
        box(k, HALF, -7, HALF, 52, -7, 52, "stone"); box(k, HALF, -6, HALF, 51, 22, 51, "gray_concrete"); box(k, HALF + 1, -5, HALF + 1, 50, 21, 50, B.AIR);
        for (int f = 0; f < 4; f++) box(k, 44, f * 6, 44, 50, f * 6, 50, "smooth_stone");
        for (int f = -1; f < 3; f++) flight(k, (f & 1) == 0 ? 44 : 49, f * 6, (f & 1) == 0 ? 45 : 49, (f & 1) == 0 ? 1 : -1);
        for (int y = 2; y < 18; y += 6) { box(k, 51, y, 46, 51, y + 2, 48, "light_gray_stained_glass"); if (y > 6) box(k, 46, y, 51, 48, y + 2, 51, "light_gray_stained_glass"); }
        // un mismo rincón toca dos brazos: puerta a cada uno
        for (int f = -1; f < 4; f++) {
            if (!(k == 2 && f == 0)) pass(k, 42, f * 6, 44, 43, 44); // al sur, en la planta baja, está la rampa
            pass(k, 46, f * 6, 42, 47, 43);
            if (f == 3) { box(k, 43, 22, 44, 43, 22, 44, "gray_concrete"); }
        }
        pass(k, 46, 0, 51, 48, 51); box(k, 45, 4, 51, 49, 4, 51, "lime_concrete");
        for (int f = 0; f < 3; f++) set(k, 47, f * 6 + 5, 47, "createdeco:green_iron_lamp[facing=down,lit=" + r.chance(.3) + "]|lantern[hanging=true]");
        loot(k, 47, 1, 49, "trash");
    }

    /** Tramo recto de dos de ancho que sube seis hacia dt, con su hueco. */
    private void flight(int k, int u, int y, int t, int dt) {
        for (int q = 0; q < 6; q++) {
            box(k, u, y + q + 2, t + dt * q, u + 1, y + Math.max(6, q + 4), t + dt * q, B.AIR);
            box(k, u, y + 1, t + dt * q, u + 1, y + q + 1, t + dt * q, "polished_andesite");
            for (int e = 0; e < 2; e++) set(k, u + e, y + q + 1, t + dt * q, "polished_andesite_stairs", dt > 0 ? N : S);
        }
    }

    /** Dos escaleras mecánicas por brazo: de la calle a la primera planta, y de esta al puente de la última. */
    private void climbs() {
        for (int k = 0; k < 4; k++) { escalator(k, -6, 0, end[k] - 6, 1); escalator(k, 3, 6, end[k] - 1, -1); }
    }

    /**
     * Escalera mecánica de tres de ancho: peldaños oscuros, zócalo liso a los lados y antepecho de cristal de dos de alto con pasamanos negro.
     * Los cristales de columnas vecinas comparten una altura, así que se unen en diagonal, y siguen un bloque más allá de cada extremo.
     * Se embarca y se desembarca a ras de suelo, sobre una placa metálica.
     */
    private void escalator(int k, int u, int y, int t, int dt) {
        for (int q = -2; q < 8; q++) { // paso libre, también delante y detrás
            int f = Math.max(0, Math.min(q + 1, 6)), c = t + dt * q;
            box(k, u, y + f + 1, c, u + 2, y + f + 3, c, B.AIR);
            if (q == -1 || q == 6) box(k, u, y + f, c, u + 2, y + f, c, SHEET);
            else if (q >= 0 && q < 6) for (int e = 0; e < 3; e++) {
                set(k, u + e, y + q + 1, c, "polished_deepslate_stairs", dt > 0 ? N : S);
                if (q > 0) set(k, u + e, y + q, c, "polished_deepslate");
            }
            if (q < -1 || q > 6) continue;
            for (int e = -1; e <= 3; e += 4) {
                int b = q < 0 ? 1 : q == 6 ? 7 : q + 2;
                if (q >= 0 && q < 6) box(k, u + e, y + Math.max(1, q), c, u + e, y + q + 1, c, "smooth_quartz");
                set(k, u + e, y + b, c, "glass_pane"); set(k, u + e, y + b + 1, c, "black_stained_glass_pane");
            }
        }
    }

    private boolean step(int x, int y, int z) { var q = v.get(x, y, z); return q != null && q.getBlock() instanceof net.minecraft.world.level.block.StairBlock; }

    /** Antepecho de cristal alrededor de todos los huecos, abierto solo donde embarca una escalera mecánica. */
    private void rails() {
        for (int f = 1; f < 3; f++) for (int z = 1; z < D - 1; z++) for (int x = 1; x < W - 1; x++) {
            int y = G + f * 6 + 1;
            if (open(x, z, f) || !v.solid(x, y - 1, z) || v.solid(x, y, z) || v.tagAt(x, y, z) != null) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int p = x + d.getStepX(), q = z + d.getStepZ();
                if (open(p, q, f) && !v.solid(p, y - 1, q) && !step(p, y, q) && !step(p, y - 1, q)) { v.set(x, y, z, "glass_pane"); break; }
            }
        }
    }

    /* ---------- plaza y galerías ---------- */

    private void plaza() {
        rails();
        // pista de hielo con su valla, abierta por los cuatro lados
        for (int x = -14; x < 14; x++) for (int z = -14; z < 14; z++) {
            double d = Math.pow(Math.pow(Math.abs(x + .5), 4) + Math.pow(Math.abs(z + .5), 4), .25);
            if (d >= 13.6) continue;
            int px = CX + x, pz = CZ + z;
            v.set(px, G, pz, Noise.fbm(seed ^ 5, px * .12, pz * .12) > .62 ? "light_blue_concrete" : r.pick("packed_ice", "packed_ice", "packed_ice", "packed_ice", "blue_ice", "snow_block"));
            if (d >= 12.5 && x != 0 && x != -1 && z != 0 && z != -1) { v.set(px, G + 1, pz, "white_concrete"); v.set(px, G + 2, pz, "glass_pane"); }
        }
        // marcador de cuatro caras: cuelga de la cúpula o se ha estrellado contra el hielo
        boolean fell = r.chance(.5);
        int cy = fell ? 1 : 14, cx = CX + (fell ? r.i(-4, 1) : -2), cz = CZ + (fell ? r.i(-4, 1) : -2);
        v.fill(cx, G + cy, cz, cx + 3, G + cy + 3, cz + 3, "black_concrete");
        for (int q = 0; q < 14; q++) { boolean ns = r.chance(.5); int e = r.i(0, 3), o = r.chance(.5) ? 0 : 3; v.set(cx + (ns ? e : o), G + cy + r.i(1, 2), cz + (ns ? o : e), r.pick("redstone_lamp", "red_concrete", "yellow_concrete", "blue_concrete")); }
        if (fell) for (int q = 0; q < 40; q++) { int x = cx + r.i(-4, 7), z = cz + r.i(-4, 7); if (v.empty(x, G + 1, z) && v.solid(x, G, z)) v.set(x, G + 1, z, r.pick("iron_bars", "black_concrete", "cobblestone_slab", "gravel", "light_gray_carpet")); }
        for (int x : new int[]{-2, 1}) for (int z : new int[]{-2, 1}) for (int y = fell ? 26 : 18; y < 30; y++) v.set(CX + x, G + y, CZ + z, "chain");
        dome();
        for (int k = 0; k < 4; k++) {
            skylight(k);
            // descansillos entre las tiendas de esquina y las galerías
            for (int f = 0; f < 3; f++) for (int s = 0; s < 2; s++) lounge(k, s == 0 ? 10 : -19, 22, s == 0 ? 18 : -11, 35, f * 6 + 1);
            for (int s = 0; s < 2; s++) { // alquiler de patines y quioscos, en la planta baja de la plaza
                int u = s == 0 ? 9 : -12;
                box(k, u, 1, 17, u + 2, 1, 17, "smooth_quartz"); box(k, u, 1, 19, u + 2, 1, 19, "smooth_quartz"); box(k, u, 4, 17, u + 2, 4, 19, r.pick("yellow_wool", "red_wool", "light_blue_wool"));
                for (int c = 0; c < 4; c++) box(k, u + c % 2 * 2, 2, 17 + c / 2 * 2, u + c % 2 * 2, 3, 17 + c / 2 * 2, "oak_fence");
                loot(k, u + 1, 2, 19, r.pick("shop_mix", "food", "trash"));
            }
            // jardinera con un árbol que ha crecido hacia la luz, o fuente, donde la galería es larga
            int c = PLAZA + 5 + (end[k] - 6 - PLAZA - 5) / 2;
            if (end[k] - 6 - PLAZA < 14) c = PLAZA + 7;
            boolean pool = k == 0 && end[k] > 50;
            for (int u = -4; u < 4; u++) for (int t = c - 4; t < c + 4; t++) {
                double d = Math.hypot(u + .5, t + .5 - c);
                if (pool ? d < 4.3 : t < end[k] - 9) {
                    boolean rim = pool ? d > 3.2 : u == -4 || u == 3 || t == c - 4 || t == Math.min(c + 3, end[k] - 10);
                    set(k, u, 1, t, rim ? pool ? "smooth_quartz" : "polished_andesite" : pool && d > 1.3 ? "water" : "grass_block");
                    if (!rim && !pool && r.chance(.7)) set(k, u, 2, t, r.pick("short_grass", "fern", "azalea", "flowering_azalea", "oak_leaves[persistent=true]"));
                }
            }
            int top = r.i(8, 13), x = px(k, 0, c - 1), z = pz(k, 0, c - 1);
            if (pool) { v.fill(x, G + 1, z, x, G + 3, z, "chiseled_quartz_block"); v.set(x, G + 4, z, "water"); }
            else {
            v.fill(x, G + 2, z, x, G + top, z, "oak_log");
            for (int dx = -3; dx <= 3; dx++) for (int y = -3; y <= 2; y++) for (int dz = -3; dz <= 3; dz++) if (dx * dx + y * y * 1.6 + dz * dz < 9.5 + r.i(4) && v.empty(x + dx, G + top + y, z + dz) && r.chance(.9)) v.set(x + dx, G + top + y, z + dz, "oak_leaves[persistent=true]");
            }
            for (int t = CORNER + 3; t < end[k] - 2; t += 9) for (int s = 0; s < 2; s++) { int u = s == 0 ? 9 : -10; if (!empty(k, u, 1, t)) continue; set(k, u, 1, t, "another_furniture:oak_bench|oak_stairs", s == 0 ? WE : E); set(k, u, 1, t + 1, "composter"); if (r.chance(.6)) loot(k, u, 1, t + 2, "trash"); }
        }
    }

    private static int vault(int u) { return 21 - (int) (Math.abs(u + .5) / 3.2); }

    /** Claraboya de un brazo: lucernario a dos aguas sobre un zócalo. */
    private void skylight(int k) {
        for (int t = PLAZA; t <= end[k]; t++) for (int u = -VOID - 1; u <= VOID; u++) {
            int y = vault(u);
            boolean edge = u == -VOID - 1 || u == VOID;
            if (t == PLAZA) { if (!edge) box(k, u, 18, t, u, y - 1, t, B.AIR); continue; }
            if (edge) { box(k, u, 18, t, u, 19, t, STEEL); continue; }
            if (t == end[k]) { box(k, u, 18, t, u, y, t, "smooth_stone"); continue; }
            int l = vault(u < 0 ? u - 1 : u + 1);
            if (t % 6 == 0 || u == 0 || u == -1) box(k, u, Math.min(l, y), t, u, y, t, STEEL);
            else if (Noise.fbm(seed ^ 8, px(k, u, t) * .13, pz(k, u, t) * .13) < .52 && r.chance(.88)) set(k, u, y, t, "white_stained_glass");
        }
    }

    /** Cúpula de cristal sobre la plaza, con nervios de acero y paneles que faltan. */
    private void dome() {
        for (int x = -17; x < 17; x++) for (int z = -17; z < 17; z++) {
            int y = shape(x, z), px = CX + x, pz = CZ + z;
            if (Math.max(Math.abs(x + .5), Math.abs(z + .5)) > 16) { v.fill(px, G + 18, pz, px, G + 19, pz, STEEL); continue; }
            if (y < 19) { v.set(px, G + 18, pz, STEEL); continue; }
            int lo = Math.min(Math.min(shape(x - 1, z), shape(x + 1, z)), Math.min(shape(x, z - 1), shape(x, z + 1)));
            boolean rib = x == 0 || x == -1 || z == 0 || z == -1 || Math.abs(Math.abs(x + .5) - Math.abs(z + .5)) < .6 || y == 24 && lo < 24;
            if (!rib && (Noise.fbm(seed ^ 9, px * .11, pz * .11) > .56 || r.chance(.08))) continue;
            v.fill(px, G + Math.min(y, lo + 1), pz, px, G + y, pz, rib ? STEEL : y > 27 ? "light_blue_stained_glass" : "white_stained_glass");
        }
    }

    private static int shape(int x, int z) {
        double d = Math.pow(Math.pow(Math.abs(x + .5), 2.8) + Math.pow(Math.abs(z + .5), 2.8), 1 / 2.8) / 17.2;
        return d >= 1 ? 18 : 18 + (int) (12 * Math.sqrt(1 - d * d));
    }

    /* ---------- aparcamientos ---------- */

    private boolean inside(int x, int z) {
        int dx = x - CX, dz = z - CZ, u = dx < 0 ? -1 - dx : dx, t = dz < 0 ? -1 - dz : dz;
        return u < HALF && t < face[0] || t < HALF && u < face[1];
    }

    /** Aparcamiento subterráneo: plazas a los dos lados de calles que cruzan todo el edificio. */
    private void garage() {
        for (int z = 6; z < D - 14; z += 20) {
            for (int x = 6; x < W - 6; x++) for (int q = 0; q < 13; q++) if (x % 4 == 0 && q != 6 && inside(x, z + q) && r.chance(.8)) v.set(x, G - 6, z + q, "white_concrete");
            for (int k = 0; k < 2; k++) for (int x = 7; x < W - 9; x += 4) {
                int c = z + k * 7 + (k == 0 ? 0 : 1);
                if (r.chance(.17) && x % 12 != 11 && inside(x - 1, c - 1) && inside(x + 3, c - 1) && inside(x - 1, c + 6) && inside(x + 3, c + 6)) Wrecks.parkAt(v, r, r.chance(.05) ? Wrecks.car(r, 4) : Wrecks.anyCar(r), x, G - 6, c, r.pick(N, S));
            }
            for (int x = 12; x < W - 6; x += 12) if (inside(x, z + 6) && v.empty(x, G - 5, z + 6) && v.empty(x, G - 4, z + 6)) { v.fill(x, G - 5, z + 6, x, G - 1, z + 6, "light_gray_concrete"); v.set(x, G - 4, z + 6, tone); }
            for (int x = 14; x < W - 6; x += 14) if (inside(x, z + 15)) v.set(x, G - 1, z + 15, "createdeco:yellow_iron_lamp[facing=down,lit=" + r.chance(.15) + "]|lantern[hanging=true]");
        }
        for (int q = 0; q < 14; q++) { int k = q % 4, u = r.i(-40, 39), t = q < 8 ? face[k] - 1 : r.i(HALF + 1, face[k] - 1); if (q >= 8) u = r.chance(.5) ? HALF - 1 : -HALF; loot(k, u, -5, t, q % 3 == 0 ? "tools" : q % 3 == 1 ? "garage" : "vehicle"); }
    }

    /** Rampa del aparcamiento, junto a la entrada sur: baja medio bloque por paso desde la calle hacia el centro. */
    private void ramp() {
        int k = 2, t1 = face[k];
        box(k, 36, -5, t1 - 12, 36, 5, t1 - 1, IN); box(k, 42, -5, t1 - 12, 42, 5, t1 - 1, IN);
        box(k, 37, -5, t1 - 12, 41, 5, t1 - 1, B.AIR);
        for (int q = 0; q < 12; q++) {
            int h2 = -(q + 1), y = Math.floorDiv(h2 + 1, 2), t = t1 - 1 - q; // medios bloques
            if (y - 1 >= -6) box(k, 37, -6, t, 41, y - 1, t, "stone_bricks");
            box(k, 37, y, t, 41, y, t, (h2 & 1) != 0 ? "smooth_stone_slab" : "gray_concrete");
            if (q > 7) box(k, 37, 0, t, 41, 0, t, FLOOR);
        }
        box(k, 37, 1, t1 - 9, 41, 5, t1 - 9, IN);
        box(k, 36, 1, t1 - 12, 42, 5, t1 - 10, B.AIR); // lo que sobra detrás queda para el pasillo de servicio
        // boca en la fachada
        box(k, 36, 1, t1, 42, 5, t1, "yellow_concrete"); box(k, 37, 1, t1, 41, 4, t1, B.AIR); box(k, 37, 0, t1, 41, 0, t1 + 3, "gray_concrete");
        box(k, 36, 1, t1 + 1, 42, 3, t1 + 3, B.AIR);
        box(k, 42, 1, t1 + 2, 42, 2, t1 + 2, "yellow_concrete"); if (r.chance(.5)) set(k, 41, 2, t1 + 2, "lightning_rod[facing=west]");
    }

    /** Esquina exterior entre el brazo k y el siguiente: aparcamiento en superficie; la del sudeste lleva además el muelle del supermercado. */
    private void lot(int k) {
        int u1 = (k % 2 == 0 ? CX : CZ) - 1, t1 = (k % 2 == 0 ? CZ : CX) - 1;
        for (int u = HALF + 1; u <= u1; u++) for (int t = HALF + 1; t <= t1; t++) if (u > 51 || t > 51) {
            // en paralelo al lado largo: calle, plazas, calle...
            boolean wide = u1 > t1;
            int p = wide ? u : t, q = (wide ? t1 - t : u1 - u) % 17;
            box(k, u, 0, t, u, 0, t, p % 4 == 0 && (q < 6 || q > 10) && r.chance(.85) ? B.s("white_concrete") : BASE.at(seed, px(k, u, t), 0, pz(k, u, t)));
        }
        if (k == 1) dock();
        boolean wide = u1 > t1;
        int far = wide ? t1 : u1, len = wide ? u1 : t1;
        for (int row = 0; far - row * 17 > 50; row++) for (int half = 0; half < 2; half++) {
            int c = far - row * 17 - (half == 0 ? 5 : 16);
            if (c < 52) continue;
            for (int p = 53; p + 3 < len; p += 4) if (r.chance(.4)) {
                int ua = wide ? p : c, ta = wide ? c : p, ub = wide ? p + 2 : c + 4, tb = wide ? c + 4 : p + 2;
                Direction f = wide ? r.pick(N, S) : r.pick(E, WE);
                Wrecks.parkAt(v, r, r.chance(.12) ? Wrecks.car(r, 4) : Wrecks.anyCar(r), Math.min(px(k, ua, ta), px(k, ub, tb)), G, Math.min(pz(k, ua, ta), pz(k, ub, tb)), dir(k, f));
            }
        }
        for (int u = 55; u < u1; u += 14) for (int t = 55; t < t1; t += 14) if (empty(k, u, 1, t) && empty(k, u, 2, t)) { box(k, u, 1, t, u, 5, t, "andesite_wall"); set(k, u, 6, t, "createdeco:yellow_iron_lamp[facing=up,lit=" + r.chance(.2) + "]|sea_lantern"); }
        // tótem junto a la calle
        if (u1 > 60 && t1 > 60 && empty(k, u1 - 2, 1, t1 - 2) && empty(k, u1 - 4, 1, t1 - 2)) {
            box(k, u1 - 4, 1, t1 - 2, u1 - 2, 14, t1 - 2, STEEL);
            for (int q = 0; q < 5; q++) box(k, u1 - 4, 4 + q * 2, t1 - 2, u1 - 2, 4 + q * 2, t1 - 2, r.pick("lime_concrete", "magenta_concrete", "yellow_concrete", "light_blue_concrete", "red_concrete", tone));
        }
        for (int q = 0; q < 5; q++) { int u = r.i(53, Math.max(53, u1 - 1)), t = r.i(53, Math.max(53, t1 - 1)); if (u <= u1 && t <= t1) { if (q < 1) loot(k, u, 1, t, "trash"); else if (empty(k, u, 1, t)) set(k, u, 1, t, r.pick("cauldron", "iron_bars", "composter")); } }
    }

    /** Muelle de carga del supermercado, en el costado sur del brazo este. */
    private void dock() {
        int k = 1;
        for (int t = 54, n = 0; t + 5 < face[k]; t += 8, n++) {
            box(k, HALF, 5, t - 1, HALF, 5, t + 5, "yellow_concrete");
            box(k, HALF, 1, t, HALF, 4, t + 4, n % 2 == 0 || r.chance(.5) ? "air" : SHEET); pass(k, HALF - 1, 0, t + 1, HALF, t + 2);
            box(k, HALF + 1, 6, t - 1, HALF + 3, 6, t + 5, SHEET + "_slab");
            int far = HALF + 13;
            if (n % 2 == 1 && far < CZ) { Vox car = Wrecks.truck(r, r.i(3)); Wrecks.parkAt(v, r, car, Math.min(px(k, HALF + 2, t + 1), px(k, far, t + 3)), G, Math.min(pz(k, HALF + 2, t + 1), pz(k, far, t + 3)), dir(k, E)); }
        }
        for (int q = 0; q < 8; q++) { int t = r.i(54, face[k] - 1), u = r.i(HALF + 2, HALF + 8); if (q < 3) loot(k, u, 1, t, "storage"); else if (empty(k, u, 1, t)) set(k, u, 1, t, r.pick("create:cardboard_block|composter", "spruce_planks", "hay_block")); }
    }

    /** Máquinas de la azotea: climatización, ventiladores y un depósito. */
    private void roof() {
        for (int n = 0; n < 26; n++) {
            int k = r.i(4), s = r.i(2), u = s == 0 ? r.i(12, 38) : -r.i(16, 41), t = r.i(20, face[k] - 5);
            boolean clear = true;
            for (int p = -1; p < 5 && clear; p++) for (int q = -1; q < 4 && clear; q++) clear = empty(k, u + p, 19, t + q) && !empty(k, u + p, 18, t + q);
            if (!clear) continue;
            if (n % 5 == 4) { box(k, u, 19, t, u + 2, 21, t + 2, "create:industrial_iron_block|iron_block"); box(k, u, 22, t, u + 2, 22, t + 2, "smooth_stone_slab"); continue; }
            box(k, u, 19, t, u + 3, 20, t + 2, SHEET); box(k, u + 1, 21, t + 1, u + 2, 21, t + 1, "iron_bars"); set(k, u, 20, t + 1, "create:encased_fan[axis_along_first=false]|iron_block", WE);
        }
    }

    private void spawner(int k, int u, int y, int t, Mobs.Kind kind) {
        for (int n = 0; n < 6; n++) {
            int p = u + (n == 0 ? 0 : r.i(-2, 2)), q = t + (n == 0 ? 0 : r.i(-2, 2));
            if (empty(k, p, y, q) && v.solid(px(k, p, q), G + y - 1, pz(k, p, q))) { a.rooms.spawner(px(k, p, q), G + y, pz(k, p, q), kind); return; }
        }
    }

    private void mobs() {
        for (int k = 0; k < 4; k++) {
            int far = face[k] - 7;
            for (int f = 0; f < 3; f++) spawner(k, f % 2 == 0 ? 11 : -12, f * 6 + 1, f == 1 ? 30 : end[k] - 3, f == 2 && k % 2 == 0 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
            spawner(k, 24, -5, 20, Mobs.Kind.WALKERS); spawner(k, -20, -5, far, k == 1 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS);
            if (k % 2 == 1) for (int f = 0; f < (k == 1 ? 2 : 3); f++) { spawner(k, 28, f * 6 + 1, far, Mobs.Kind.WALKERS); spawner(k, -30, f * 6 + 1, far, f == 1 ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS); }
        }
    }

    /** Derrumbes: un trozo de cubierta cayó sobre la zona de comidas y atravesó el suelo, y una esquina de la fachada se vino abajo. */
    private void ruin(double decay) {
        int k = 3, t = (shops[k] + face[k]) / 2, u = r.pick(-24, 22), x = px(k, u, t), z = pz(k, u, t);
        Finish.blast(v, r, x, G + 13, z, 5 + 2 * decay);
        Finish.blast(v, r, x, G + 18, z, 6);
        debris(x, z, 7, G + 11, 80);
        k = r.pick(0, 2); u = r.pick(-HALF + 3, HALF - 4); t = face[k] - 2;
        Finish.blast(v, r, px(k, u, t), G + 16, pz(k, u, t), 4 + 4 * decay);
        if (u < 0 || k != 2) debris(px(k, u, t), pz(k, u, t), 7, G + 11, 50);
    }

    private void debris(int cx, int cz, int rad, int top, int n) {
        for (int q = 0; q < n; q++) {
            int x = cx + r.i(-rad, rad), z = cz + r.i(-rad, rad), y = top;
            while (y > G + 1 && v.empty(x, y - 1, z)) y--;
            if (v.in(x, y, z) && v.empty(x, y, z) && !v.empty(x, y - 1, z)) v.set(x, y, z, r.pick("cobblestone", "light_gray_concrete", "andesite", "gravel", "cobblestone_slab"));
        }
    }
}
