package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.*;
import com.fallencities.plan.City;
import com.fallencities.plan.Floating;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Prop;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Dibuja la ciudad desconocida ({@link Floating}): los hoyos de lo que se arrancó y lo que flota encima. */
public final class FloatGen {
    /** city puede ser null. */
    static void run(W w, WorldPlan p, City city) {
        Floating f = Floating.of(p, city);
        if (f == null) return;
        w.struct = Struct.UNKNOWN_CITY;
        for (Floating.Isle i : f.isles) {
            if (i.lot != null && i.lot.x0 <= w.x0 + 15 && i.lot.x1 >= w.x0 && i.lot.z0 <= w.z0 + 15 && i.lot.z1 >= w.z0) hole(w, i, Floating.dig(city, i.lot));
            if (i.near(w.x0, w.z0, w.x0 + 15, w.z0 + 15)) blit(w, i);
        }
        for (Floating.Bit b : f.bits) if (b.x() + 4 >= w.x0 && b.x() - 4 <= w.x0 + 15 && b.z() + 4 >= w.z0 && b.z() - 4 <= w.z0 + 15) bit(w, b);
        if (f.ring != null) ring(w, f.ring);
        for (Floating.Walk k : f.walks) walk(w, k);
        for (Floating.Climb k : f.climbs) if (k.x() + 2 >= w.x0 && k.x() - 2 <= w.x0 + 15 && k.z() + 2 >= w.z0 && k.z() - 2 <= w.z0 + 15) climb(w, k);
        for (Floating.Anchor a : f.anchors) if (a.x() + 3 >= w.x0 && a.x() - 3 <= w.x0 + 15 && a.z() + 3 >= w.z0 && a.z() - 3 <= w.z0 + 15) anchor(w, a);
        for (Floating.Chain c : f.chains) if (c.near(w.x0, w.z0, w.x0 + 15, w.z0 + 15)) Chains.draw(c.path(), c.size(), c.rust(), c.seed(), (x, y, z, s) -> w.set(x, y, z, s));
    }

    private static final B.Mix[] BITS = {B.mix("stone*4,andesite*2,cobblestone*2,tuff"), B.mix("gray_concrete*5,cyan_terracotta*2,cobbled_deepslate"), B.mix("bricks*5,cracked_stone_bricks,terracotta"), B.mix("light_gray_concrete*4,smooth_stone*2,cracked_stone_bricks"), B.mix("dirt*3,coarse_dirt*2,rooted_dirt,stone")};

    private static void bit(W w, Floating.Bit b) {
        for (int x = Math.max(w.x0, b.x() - 4); x <= Math.min(w.x0 + 15, b.x() + 4); x++) for (int z = Math.max(w.z0, b.z() - 4); z <= Math.min(w.z0 + 15, b.z() + 4); z++) for (int y = b.y() - 4; y <= b.y() + 4; y++) {
            double d = Math.hypot(Math.hypot(x - b.x(), (y - b.y()) * 1.3), z - b.z()) + (Noise.n3(b.seed(), x / 1.7, y / 1.7, z / 1.7) - .5) * 2.4;
            if (d > b.r() || !w.get(x, y, z).isAir()) continue;
            w.set(x, y, z, d < .7 && b.r() > 2 ? B.s(b.seed() % 3 == 0 ? "crying_obsidian" : "amethyst_block") : b.kind() == 4 && d > b.r() - 1 && w.get(x, y + 1, z).isAir() && y > b.y() ? B.s("grass_block") : BITS[b.kind()].at(b.seed(), x, y, z));
        }
        if (b.seed() % 4 == 0 && w.get(b.x(), b.y() - 5, b.z()).isAir()) for (int y = b.y() - 4; y < b.y(); y++) if (w.get(b.x(), y, b.z()).isAir() && !w.get(b.x(), y + 1, b.z()).isAir()) w.set(b.x(), y, b.z(), "end_rod[facing=down]");
    }

    private static final B.Mix HOOP = B.mix("polished_blackstone*5,obsidian*4,polished_blackstone_bricks*2,gilded_blackstone"), VEIN = B.mix("crying_obsidian*3,amethyst_block,obsidian");

    /** El anillo y, colgado en medio, el monolito. */
    private static void ring(W w, Floating.Ring g) {
        int R = Floating.Ring.R, ax = g.alongX() ? R + 4 : 5, az = g.alongX() ? 5 : R + 4;
        for (int x = Math.max(w.x0, g.x() - ax); x <= Math.min(w.x0 + 15, g.x() + ax); x++) for (int z = Math.max(w.z0, g.z() - az); z <= Math.min(w.z0 + 15, g.z() + az); z++) {
            int u = g.alongX() ? x - g.x() : z - g.z(), n = Math.abs(g.alongX() ? z - g.z() : x - g.x());
            for (int v = -R - 4; v <= R + 4; v++) {
                double d = Math.hypot(u, v) - R, a = Math.atan2(v, u);
                int y = g.y() + v;
                if (Math.abs(d) <= 2.5 && n <= 2 && !(Math.abs(d) > 1.5 && n == 2)) {
                    // falta un arco arriba a un lado, y junto al corte los trozos están sueltos
                    double gap = Math.abs(a - .95);
                    if (gap < .2 + .06 * Noise.n3(g.seed(), x / 2., y / 2., z / 2.) || gap < .42 && Noise.n3(g.seed() ^ 1, x / 3., y / 3., z / 3.) > .56) continue;
                    boolean mark = n == 2 && Math.abs(d) < .6;
                    w.set(x, y, z, mark ? Math.floorMod((int) Math.round(a * R), 12) == 0 ? B.s("sea_lantern") : B.s("chiseled_polished_blackstone") : Noise.n3(g.seed() ^ 2, x / 4., y / 4., z / 4.) > .68 ? VEIN.at(g.seed(), x, y, z) : HOOP.at(g.seed(), x, y, z));
                }
                int au = Math.abs(u), av = Math.abs(v), taper = av > 17 ? av - 17 : 0;
                if (au <= 4 - taper && n <= 2 - (taper + 1) / 2 && av <= 20) {
                    boolean skin = au == 4 - taper || n == 2 - (taper + 1) / 2, seam = au == 0 && n == 2 && av < 15;
                    w.set(x, y, z, seam ? av % 5 == 0 ? "end_rod[facing=" + (g.alongX() ? z > g.z() ? "south" : "north" : x > g.x() ? "east" : "west") + "]" : "crying_obsidian" : skin ? "black_concrete" : "obsidian");
                }
            }
        }
    }

    private static final String[] PRIZE = {"hold_armory", "military", "lab", "bunker_armory", "medicine", "guns", "bunker_vault"};

    /** Arriba, donde casi nadie llega, parte de los barriles guarda algo mejor y de los spawners salen otras cosas. */
    private static CompoundTag better(CompoundTag t, long seed, int x, int y, int z) {
        double k = Rand.at(seed ^ 0x40, x, y, z);
        if (t.contains("LootTable") && k < .35) { t = t.copy(); t.putString("LootTable", "fallencities:chests/" + PRIZE[(int) (k / .35 * PRIZE.length)]); }
        else if (t.getString("id").equals("minecraft:mob_spawner") && k < .65) t = Mobs.spawner(Mobs.Kind.STRANGE, new Rand(Rand.hash(seed, x, z, y)));
        return t;
    }

    private static void climb(W w, Floating.Climb k) {
        Direction in = k.in(), out = in.getOpposite(), side = in.getClockWise();
        int x = k.x(), z = k.z(), a = k.y0(), b = k.y1(), ix = in.getStepX(), iz = in.getStepZ(), sx = side.getStepX(), sz = side.getStepZ();
        switch (k.kind()) {
            case SCAFFOLD -> { for (int y = a; y <= b; y++) for (int q = 0; q < 2; q++) if (w.get(x + sx * q, y, z + sz * q).canBeReplaced() || y < a + 2) w.set(x + sx * q, y, z + sz * q, "scaffolding[distance=0,bottom=false]"); }
            case CHAIN -> { // eslabones con el alma maciza, y la escala soldada delante
                BlockState l = B.f("createdeco:industrial_iron_ladder|ladder", out);
                for (int y = a - 1; y <= b; y++) {
                    w.set(x + ix, y, z + iz, Chains.iron(k.seed(), 0, .35, x, y, z));
                    if (Math.floorMod(b - y, 8) < 5 && y >= a) for (int q = -1; q < 2; q += 2) w.set(x + ix + sx * q, y, z + iz + sz * q, Chains.iron(k.seed(), 1, .35, x + q, y, z));
                    if (y >= a) w.set(x, y, z, l);
                }
            }
            case VINES -> { // lianas luminosas que cuelgan de una viga
                for (int y = b - 1; y < b + 4; y++) w.set(x + ix * 2 + sx, y, z + iz * 2 + sz, "stripped_dark_oak_log"); // el poste, a un lado: de la liana se sale de frente
                for (int q = 0; q < 3; q++) w.set(x + ix * q, b + 3, z + iz * q, "stripped_dark_oak_log[axis=" + in.getAxis().getName() + "]");
                for (int y = b + 2; y >= a; y--) w.set(x, y, z, y == a ? "cave_vines[age=25,berries=true]" : Rand.at(k.seed(), x, y, z) < .3 ? "cave_vines_plant[berries=true]" : "cave_vines_plant");
            }
            case BUBBLES -> { // tubo de cristal con agua que empuja hacia arriba; se entra por la puerta
                for (int u = -1; u < 2; u++) for (int v = -1; v < 2; v++) {
                    boolean mid = u == 0 && v == 0, edge = u != 0 && v != 0;
                    w.set(x + u, a - 1, z + v, mid ? "soul_sand" : "polished_deepslate");
                    for (int y = a; y <= b; y++) w.set(x + u, y, z + v, mid ? "bubble_column[drag=false]" : edge || (b - y) % 9 == 0 ? "createdeco:industrial_iron_sheet_metal|polished_deepslate" : "light_blue_stained_glass");
                }
                for (int h = 0; h < 2; h++) w.set(x - ix, a + h, z - iz, B.set(B.f("spruce_door", in), "half", h == 0 ? "lower" : "upper"));
            }
        }
    }

    /** Pasarela de losas con barandilla, colgada de su cadena. La pendiente va de medio en medio bloque. */
    private static void walk(W w, Floating.Walk k) {
        double dx = k.x1() - k.x0(), dz = k.z1() - k.z0(), l = Math.hypot(dx, dz);
        dx /= l; dz /= l;
        for (int x = Math.max(w.x0, Math.min(k.x0(), k.x1()) - 3); x <= Math.min(w.x0 + 15, Math.max(k.x0(), k.x1()) + 3); x++) for (int z = Math.max(w.z0, Math.min(k.z0(), k.z1()) - 3); z <= Math.min(w.z0 + 15, Math.max(k.z0(), k.z1()) + 3); z++) {
            double u = (x - k.x0()) * dx + (z - k.z0()) * dz, o = Math.abs((x - k.x0()) * dz - (z - k.z0()) * dx);
            if (u < 0 || u > l || o > 2.5) continue;
            int s = (int) Math.round(2 * (k.y0() + 1 + (k.y1() - k.y0()) * u / l)), y = Math.floorDiv(s - 1, 2);
            BlockState at = w.get(x, y, z);
            if (!at.isAir() && !at.canBeReplaced()) continue;
            boolean half = (s & 1) != 0;
            if (o > 1.5) { w.set(x, y, z, "polished_blackstone_brick_slab[type=" + (half ? "bottom" : "double") + "]"); if (u > 1 && u < l - 1) w.set(x, y + 1, z, "createdeco:industrial_iron_bars|iron_bars"); continue; }
            if (Rand.at(k.seed(), x, z) < .06 && o > .9) continue; // alguna tabla perdida
            w.set(x, y, z, B.set(B.mix("spruce_slab*5,dark_oak_slab*2,polished_blackstone_brick_slab").at(k.seed(), x, y, z), "type", half ? "bottom" : "top"));
        }
    }

    private static final B.Mix CONCRETE = B.mix("light_gray_concrete*5,gray_concrete*2,stone*2,andesite,cracked_stone_bricks"), PLATE = B.mix("create:industrial_iron_block|polished_deepslate*3,polished_deepslate*2,createdeco:industrial_iron_sheet_metal|gray_concrete");

    /** A lo que se agarra una cadena. */
    private static void anchor(W w, Floating.Anchor a) {
        int X = a.x(), Y = a.y(), Z = a.z();
        for (int x = Math.max(w.x0, X - 3); x <= Math.min(w.x0 + 15, X + 3); x++) for (int z = Math.max(w.z0, Z - 3); z <= Math.min(w.z0 + 15, Z + 3); z++) {
            int dx = Math.abs(x - X), dz = Math.abs(z - Z), d = Math.max(dx, dz);
            double fine = Rand.at(a.seed(), x, z);
            switch (a.kind()) {
                case GROUND -> { // el suelo de alrededor, levantado y agrietado
                    if (d == 3) { if (fine < .3) w.set(x, Y + 1, z, fine < .15 ? "cobblestone_slab" : "stone_slab"); continue; }
                    for (int y = Y - 4; y <= Y + (d == 2 ? 2 : 3); y++) if (!(d == 2 && y == Y + 2 && fine < .25)) w.set(x, y, z, d == 0 && y > Y ? PLATE.at(a.seed(), x, y, z) : CONCRETE.at(a.seed(), x, y, z));
                    if (d == 2 && dx == dz && fine > .3) { w.set(x, Y + 3, z, "polished_deepslate_wall"); if (fine > .85) w.set(x, Y + 4, z, "soul_lantern"); }
                }
                case ROOF -> {
                    if (d > 2) continue;
                    w.set(x, Y + 1, z, dx == 2 || dz == 2 ? PLATE.at(a.seed(), x, Y, z) : CONCRETE.at(a.seed(), x, Y, z));
                    if (d < 2) w.set(x, Y + 2, z, CONCRETE.at(a.seed(), x, Y + 1, z));
                    if (d == 0) w.set(x, Y + 3, z, PLATE.first());
                }
                case CLAW -> { if (dx + dz < 3 && d < 3) for (int y = Y - 1; y <= Y + 1; y++) if (d < 2 && (dx + dz < 2 || y == Y)) w.set(x, y, z, PLATE.at(a.seed(), x, y, z)); }
                case CLAMP -> { if (d < 3 && dx + dz < 4) for (int y = Y - 2; y <= Y + 2; y++) if (d < 2 || Math.abs(y - Y) < 2) w.set(x, y, z, PLATE.at(a.seed(), x, y, z)); }
            }
        }
    }

    private static void blit(W w, Floating.Isle i) {
        Adrift a = i.art();
        Vox v = a.v;
        int ox = i.x + a.ox, oy = i.y + a.oy, oz = i.z + a.oz;
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++)
            if (!v.empty(x - ox, y, z - oz)) { CompoundTag t = v.tagAt(x - ox, y, z - oz); w.set(x, oy + y, z, firm(v.get(x - ox, y, z - oz)), t == null ? null : better(t, i.seed, x, y, z)); }
        for (Vox.Ent e : v.ents) w.entity(ox + e.x(), oy + e.y(), oz + e.z(), e.tag());
    }

    /** Aquí no hay suelo debajo: lo que se caería al tocarlo pasa a su versión maciza. */
    private static BlockState firm(BlockState s) {
        if (!(s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) || s.getBlock() instanceof net.minecraft.world.level.block.AnvilBlock) return s;
        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return B.s(n.endsWith("_concrete_powder") ? n.substring(0, n.length() - 7) : n.equals("red_sand") ? "red_sandstone" : n.contains("sand") ? "sandstone" : "tuff");
    }

    private static final B.Mix WALL = B.mix("dirt*3,coarse_dirt*3,stone*3,rooted_dirt,cobblestone,tuff"), BED = B.mix("gravel*2,cobblestone*3,coarse_dirt*3,cobbled_deepslate*2,stone_bricks,tuff"), PILE = B.mix("light_gray_concrete*4,stone_bricks*2,cracked_stone_bricks*2,andesite");

    /** El hoyo que quedó en la parcela: un cuenco al que se baja andando, con los tocones de los pilotes que se quedaron abajo. */
    private static void hole(W w, Floating.Isle i, int most) {
        Lot l = i.lot;
        for (int x = Math.max(w.x0, l.x0); x <= Math.min(w.x0 + 15, l.x1); x++) for (int z = Math.max(w.z0, l.z0); z <= Math.min(w.z0 + 15, l.z1); z++) {
            double d = Math.min(Math.min(x - l.x0, l.x1 - x), Math.min(z - l.z0, l.z1 - z)), n = Noise.fbm(i.seed ^ 0x31, x / 7., z / 7.);
            int h = Floating.hole(i, most, x, z);
            double fine = Rand.at(i.seed ^ 0x32, x, z);
            for (int y = l.level + 3; y > l.level - h; y--) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
            int y = l.level - h;
            if (h > 0) {
                w.set(x, y, z, h > most * .7 ? BED.at(i.seed, x, y, z) : WALL.at(i.seed, x, y, z));
                for (int k = 1; k < 4; k++) w.set(x, y - k, z, "stone"); // fondo macizo: ni agua ni cuevas
                if (n > .62 && fine < .12) {
                    w.set(x, y, z, fine < .05 ? "crying_obsidian" : fine < .09 ? "obsidian" : "amethyst_block");
                    if (fine > .09) w.set(x, y + 1, z, "amethyst_cluster");
                } else if (h > most - 4 && fine > .988) { w.set(x, y, z, "soul_soil"); w.set(x, y + 1, z, "soul_fire"); }
            } else if (d < 1.5 && fine < .4) w.set(x, y + 1, z, fine < .2 ? "cobblestone_slab" : "stone_brick_slab");
            int px = x - l.x0, pz = z - l.z0;
            for (int q = 0; q < 4 && h > 2; q++) if (Adrift.pile(i.seed, px - q % 2, pz - q / 2)) {
                int t = y + 1 + (int) (Rand.at(i.seed ^ 9, px - q % 2, pz - q / 2) * Math.min(5, h));
                for (int k = y; k <= t; k++) if (k < t || fine < .6) w.set(x, k, z, PILE.at(i.seed, x, k, z));
                if (q == 0) w.set(x, t + 1, z, "createdeco:industrial_iron_bars|iron_bars");
            }
        }
    }

    /** Trozo de calle con sus farolas y un coche, para plan/Floating. */
    public static Vox street(Rand r, Theme th) {
        int w = 17, l = r.i(22, 32);
        Vox s = Adrift.street(r, w, l), v = new Vox(w, 16, l, 1);
        v.paste(s, 0, 0, 0);
        for (int k = 0; k < 3; k++) {
            boolean west = k % 2 == 0;
            int z = 6 + k * (l - 12) / 2, x = west ? 1 : w - 2;
            if (v.empty(x, 1, z)) continue;
            boolean tree = r.chance(.3);
            Vox o = PropArt.make(new Prop(tree ? "tree" : "lamp", 0, 0, 1, 1, west ? Direction.EAST : Direction.WEST, 0, r.next()), th);
            for (int y = 0; y < o.sy; y++) for (int c = 0; c < o.sz; c++) for (int b = 0; b < o.sx; b++) { BlockState q = o.get(b, y, c); if (q != null && !q.isAir() && (y > 0 || b == o.sx / 2 && c == o.sz / 2)) v.set(x + b - o.sx / 2, 1 + y, z + c - o.sz / 2, q); }
        }
        v.paste(PropArt.make(new Prop(r.pick("car", "burnt", "car", "police"), 0, 0, 3, 7, Direction.SOUTH, 0, r.next()), th), w / 2 + r.pick(-5, 2), 1, l / 2 - 4);
        new Rooms(v, r).loot(w / 2 + r.pick(-6, 6), 2, l / 2 + r.i(-3, 3), r.pick("military", "medicine", "guns"));
        return v;
    }

    private FloatGen() {}
}
