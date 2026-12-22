package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.block.state.BlockState;

/** Herramientas de arquitectura: fachadas por módulos, forjados, escaleras, particiones y azoteas. */
public final class Arch {
    static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    /** Materiales de un edificio. */
    public record Pal(String wall, String trim, String glass, String floor, String inner, String slab) {}

    /**
     * Fachada: filas de abajo (forjado) arriba, repetidas en horizontal.
     * W muro, T moldura, G panel fino, B vidrio en bloque, M montante, S muro con alféizar, P pilar que sobresale, A aire acondicionado, F jardinera, _ hueco.
     */
    public record Facade(int pad, String... rows) {
        int period() { return rows[0].length(); }
    }

    public static final Pal[] BRICK = {
            new Pal("bricks*6,granite", "smooth_stone", "glass_pane", "spruce_planks", "white_terracotta", "smooth_stone_slab"),
            new Pal("createdeco:dusk_bricks|deepslate_bricks", "polished_andesite", "glass_pane", "dark_oak_planks", "light_gray_terracotta", "polished_andesite_slab"),
            new Pal("createdeco:scarlet_bricks|bricks", "smooth_sandstone", "glass_pane", "oak_planks", "white_terracotta", "smooth_sandstone_slab"),
            new Pal("createdeco:umber_bricks|brown_terracotta", "calcite", "glass_pane", "spruce_planks", "terracotta", "smooth_quartz_slab"),
            new Pal("createdeco:pearl_bricks|stone_bricks", "createdeco:dusk_bricks|deepslate_bricks", "glass_pane", "birch_planks", "white_terracotta", "stone_brick_slab"),
            new Pal("createdeco:dean_bricks|mud_bricks", "polished_diorite", "glass_pane", "oak_planks", "white_terracotta", "polished_diorite_slab"),
            new Pal("mud_bricks*5,packed_mud", "stripped_spruce_wood", "glass_pane", "spruce_planks", "terracotta", "mud_brick_slab"),
            new Pal("createdeco:verdant_bricks|tuff_bricks", "smooth_stone", "glass_pane", "dark_oak_planks", "green_terracotta", "smooth_stone_slab")};
    public static final Pal[] CONCRETE = {
            new Pal("light_gray_concrete", "gray_concrete", "light_gray_stained_glass_pane", "gray_terracotta", "white_concrete", "polished_deepslate_slab"),
            new Pal("white_concrete", "light_blue_terracotta", "light_blue_stained_glass_pane", "polished_andesite", "white_concrete", "smooth_quartz_slab"),
            new Pal("smooth_stone", "stone_bricks", "gray_stained_glass_pane", "polished_andesite", "light_gray_concrete", "smooth_stone_slab"),
            new Pal("white_terracotta", "orange_terracotta", "glass_pane", "birch_planks", "white_terracotta", "smooth_sandstone_slab"),
            new Pal("polished_tuff|andesite", "tuff_bricks|stone_bricks", "cyan_stained_glass_pane", "gray_terracotta", "light_gray_terracotta", "polished_andesite_slab"),
            new Pal("terracotta", "white_concrete", "glass_pane", "spruce_planks", "white_terracotta", "smooth_quartz_slab"),
            new Pal("yellow_terracotta", "brown_terracotta", "glass_pane", "oak_planks", "white_terracotta", "smooth_sandstone_slab")};
    public static final Pal[] GLASS = {
            new Pal("gray_concrete", "polished_deepslate", "light_blue_stained_glass", "light_gray_concrete", "white_concrete", "polished_deepslate_slab"),
            new Pal("black_concrete", "polished_blackstone", "gray_stained_glass", "gray_terracotta", "light_gray_concrete", "polished_blackstone_slab"),
            new Pal("white_concrete", "smooth_quartz", "cyan_stained_glass", "polished_andesite", "white_concrete", "smooth_quartz_slab"),
            new Pal("waxed_oxidized_cut_copper", "waxed_weathered_cut_copper", "green_stained_glass", "dark_oak_planks", "white_concrete", "waxed_oxidized_cut_copper_slab"),
            new Pal("light_gray_concrete", "createdeco:industrial_iron_sheet_metal|gray_concrete", "blue_stained_glass", "light_gray_terracotta", "white_concrete", "polished_andesite_slab")};
    public static final Pal[] DECO = {
            new Pal("smooth_sandstone", "cut_sandstone", "gray_stained_glass_pane", "dark_oak_planks", "white_terracotta", "smooth_sandstone_slab"),
            new Pal("smooth_quartz", "chiseled_quartz_block", "gray_stained_glass_pane", "polished_diorite", "white_concrete", "smooth_quartz_slab"),
            new Pal("stone_bricks", "chiseled_stone_bricks", "black_stained_glass_pane", "dark_oak_planks", "light_gray_terracotta", "stone_brick_slab"),
            new Pal("createdeco:long_dusk_bricks|deepslate_tiles", "polished_blackstone", "brown_stained_glass_pane", "spruce_planks", "terracotta", "polished_blackstone_slab"),
            new Pal("cut_red_sandstone", "smooth_red_sandstone", "glass_pane", "oak_planks", "white_terracotta", "smooth_red_sandstone_slab")};

    public static final Facade[] F_BRICK = {
            new Facade(1, "TTTTT", "WSSSW", "WGGGW", "WGGGW"),
            new Facade(1, "WWWW", "WSSW", "WGGW", "WGGW"),
            new Facade(1, "TTTTTTT", "WSSWSSW", "WGGWGGW", "WTTWTTW"),
            new Facade(1, "WWWWWW", "WFFWAW", "WGGWGW", "WGGWGW"),
            new Facade(1, "PWWW", "PSSW", "PGGW", "PGGW")};
    public static final Facade[] F_CONCRETE = {
            new Facade(1, "TTTTTTTT", "WWWWWWWW", "WGGGGGGG", "WGGGGGGG"),
            new Facade(1, "WWWWW", "PWWWW", "PGGGG", "PGGGG"),
            new Facade(1, "WWWWWW", "TSSTWW", "TGGTWW", "TGGTWW"),
            new Facade(1, "TTTTTT", "WSSWAW", "WGGWGW", "WGGWGW")};
    public static final Facade[] F_GLASS = {
            new Facade(0, "TTTT", "MBBB", "MBBB", "MBBB"),
            new Facade(0, "TTTTTT", "MBBBBB", "MBBBBB", "MBBBBB"),
            new Facade(0, "BBBBB", "PBBBB", "PBBBB", "PTTTT")};
    public static final Facade[] F_DECO = {
            new Facade(1, "PWWW", "PGGW", "PGGW", "PGGW"),
            new Facade(1, "PTTPWW", "PGGPWW", "PGGPGG", "PGGPGG"),
            new Facade(1, "PWWWW", "PWGWW", "PWGWW", "PWGWW")};

    final Vox v;
    final Rand r;
    final Rooms rooms;
    final long seed;
    Pal p;
    Facade f;
    /** Probabilidad de que un vidrio falte. */
    double broken = .35;
    B.Mix wall, trim, floor, inner;

    public Arch(Vox v, Rand r) {
        this.v = v; this.r = r;
        seed = r.next();
        rooms = new Rooms(v, r);
    }

    void style(Pal p, Facade f) {
        this.p = p; this.f = f;
        wall = B.mix(p.wall); trim = B.mix(p.trim); floor = B.mix(p.floor); inner = B.mix(p.inner);
    }

    void randomStyle(double glass, double deco) {
        double k = r.d();
        if (k < glass) style(r.pick(GLASS), r.pick(F_GLASS));
        else if (k < glass + deco) style(r.pick(DECO), r.pick(F_DECO));
        else if (r.chance(.5)) style(r.pick(CONCRETE), r.pick(F_CONCRETE));
        else style(r.pick(BRICK), r.pick(F_BRICK));
    }

    /* ---------- fachada ---------- */

    /** Levanta las cuatro fachadas de una planta de altura h (h incluye el forjado). */
    void facade(int x0, int z0, int x1, int z1, int y, int h) {
        side(x0, z0, x1, z0, y, h, N, 0);
        side(x0, z1, x1, z1, y, h, S, 1);
        side(x0, z0, x0, z1, y, h, W, 2);
        side(x1, z0, x1, z1, y, h, E, 3);
    }

    void side(int x0, int z0, int x1, int z1, int y, int h, Direction out, int salt) {
        int len = Math.max(x1 - x0, z1 - z0), per = f.period();
        int inner = len + 1 - 2 * f.pad, off = Math.floorMod(-(inner % per) / 2, per);
        for (int t = 0; t <= len; t++) {
            int x = x0 + (x1 > x0 ? t : 0), z = z0 + (z1 > z0 ? t : 0);
            boolean corner = t < f.pad || t > len - f.pad;
            int m = Math.floorMod(t - f.pad + off, per), group = Math.floorDiv(t - f.pad + off, per);
            for (int k = 0; k < h; k++) {
                char c = f.rows[Math.min(k, f.rows.length - 1)].charAt(m);
                if (corner && c != 'T') c = f.pad == 0 ? 'M' : 'W';
                cell(x, y + k, z, c, out, group, salt);
            }
        }
    }

    private void cell(int x, int y, int z, char c, Direction out, int group, int salt) {
        int ox = x + out.getStepX(), oz = z + out.getStepZ();
        switch (c) {
            case 'T' -> v.set(x, y, z, trim.at(seed, x, y, z));
            case 'M' -> v.set(x, y, z, wall.first());
            case 'P' -> { v.set(x, y, z, wall.at(seed, x, y, z)); if (v.empty(ox, y, oz)) v.set(ox, y, oz, trim.first()); }
            case 'S' -> { v.set(x, y, z, wall.at(seed, x, y, z)); if (v.empty(ox, y, oz)) v.set(ox, y, oz, B.set(B.s(p.slab), "type", "top")); }
            case 'A' -> { v.set(x, y, z, wall.at(seed, x, y, z)); if (v.empty(ox, y, oz) && Rand.at(seed + salt, x + z, y) < .4) v.set(ox, y, oz, B.f("create:encased_fan|iron_trapdoor[open=true]", out)); }
            case 'F' -> { v.set(x, y, z, wall.at(seed, x, y, z)); if (v.empty(ox, y, oz) && Rand.at(seed + salt, x + z, y) < .5) v.set(ox, y, oz, B.f("another_furniture:spruce_flower_box|spruce_trapdoor[open=true]", out)); }
            case 'G', 'B' -> {
                double w = Rand.at(seed + 31 + salt, group, y >> 2), k = Rand.at(seed + 5 + salt, x + z * 7, y);
                boolean gone = w < broken * .5 || k < broken * .55;
                if (gone && w > .02 && w < .02 + broken * .12) v.set(x, y, z, "spruce_planks");
                else v.set(x, y, z, gone ? B.AIR : B.s(p.glass));
            }
            case '_' -> v.set(x, y, z, B.AIR);
            default -> v.set(x, y, z, wall.at(seed, x, y, z));
        }
    }

    /* ---------- estructura ---------- */

    void slab(int x0, int z0, int x1, int z1, int y) { v.fill(x0, y, z0, x1, y, z1, floor, seed); }

    void air(int x0, int y0, int z0, int x1, int y1, int z1) { v.fill(x0, y0, z0, x1, y1, z1, B.AIR); }

    /** Escalera a juego con una losa (la piedra lisa no tiene). */
    static String stairId(String slab) { return slab.equals("smooth_stone_slab") ? "stone_brick_stairs" : slab.replace("_slab", "_stairs"); }

    /** Largo interior (en z) que ocupa una escalera de altura h. */
    static int stairLen(int h) { return (h + 1) / 2 + 2; }

    /**
     * Escalera de ida y vuelta en un hueco interior de 2 x stairLen(h), con el descansillo de cada planta en z.
     * Sube desde el forjado y hasta el forjado y+h y abre el hueco en él.
     */
    void stairs(int x, int z, int y, int h) {
        int a = (h + 1) / 2, b = h - a, zl = z + a + 1;
        String st = stairId(p.slab);
        air(x, y + 1, z, x + 1, y + h, zl);
        v.fill(x, y + h, z, x + 1, y + h, z, floor, seed);
        for (int i = 0; i < a; i++) {
            v.set(x, y + 1 + i, z + 1 + i, B.f(st, S));
            for (int k = y + 1; k < y + 1 + i; k++) if (k > y + i - 1) v.set(x, k, z + 1 + i, wall.first());
        }
        v.set(x, y + a, zl, trim.first());
        v.set(x + 1, y + a, zl, trim.first());
        for (int i = 0; i < b; i++) v.set(x + 1, y + a + 1 + i, zl - 1 - i, B.f(st, N));
        if (b < a) v.set(x + 1, y + h, z + 1, floor.first());
    }

    void innerDoor(int x, int y, int z, Direction f) {
        rooms.keepOpen(x, z);
        v.set(x, y, z, B.AIR);
        v.set(x, y + 1, z, B.AIR);
        if (r.chance(.6)) v.door(x, y, z, rooms.wood + "_door", f, r.chance(.6), r.chance(.5));
    }

    /**
     * Reparte una planta en salas alrededor de un núcleo (cx0..cz1, muros incluidos) con pasillo de 2.
     * Si no cabe, deja planta diáfana.
     */
    void plan(int x0, int z0, int x1, int z1, int cx0, int cz0, int cx1, int cz1, int y, int h, String[] types) {
        int nz = cz0 - 3, sz = cz1 + 3, wx = cx0 - 3, ex = cx1 + 3;
        if (nz - z0 >= 3) row(x0, z0, x1, nz - 1, nz, y, h, S, types);
        if (z1 - sz >= 3) row(x0, sz + 1, x1, z1, sz, y, h, N, types);
        int a = nz - z0 >= 3 ? nz + 1 : z0, b = z1 - sz >= 3 ? sz - 1 : z1;
        if (wx - x0 >= 3) col(x0, a, wx - 1, b, wx, y, h, E, types);
        if (x1 - ex >= 3) col(ex + 1, a, x1, b, ex, y, h, W, types);
    }

    /** Fila de salas; wz es la pared del pasillo. */
    void row(int x0, int z0, int x1, int z1, int wz, int y, int h, Direction toHall, String[] types) {
        v.fill(x0, y + 1, wz, x1, y + h - 1, wz, inner, seed);
        int x = x0;
        while (x <= x1) {
            int w = r.i(4, 8), e = x + w - 1;
            if (x1 - e < 4) e = x1;
            if (e < x1) v.fill(e, y + 1, z0, e, y + h - 1, z1, inner, seed);
            int xe = e < x1 ? e - 1 : e, dx = r.i(x, xe);
            innerDoor(dx, y + 1, wz, toHall);
            rooms.furnish(r.pick(types), x, z0, xe, z1, y + 1, h - 1);
            x = e + 1;
        }
    }

    void col(int x0, int z0, int x1, int z1, int wx, int y, int h, Direction toHall, String[] types) {
        if (z1 - z0 < 2) return;
        v.fill(wx, y + 1, z0, wx, y + h - 1, z1, inner, seed);
        int z = z0;
        while (z <= z1) {
            int w = r.i(4, 8), e = z + w - 1;
            if (z1 - e < 4) e = z1;
            if (e < z1) v.fill(x0, y + 1, e, x1, y + h - 1, e, inner, seed);
            int ze = e < z1 ? e - 1 : e, dz = r.i(z, ze);
            innerDoor(wx, y + 1, dz, toHall);
            rooms.furnish(r.pick(types), x0, z, x1, ze, y + 1, h - 1);
            z = e + 1;
        }
    }

    /* ---------- azotea ---------- */

    void parapet(int x0, int z0, int x1, int z1, int y) {
        v.walls(x0, y, z0, x1, y, z1, trim, seed);
        BlockState cap = B.s(p.slab);
        for (int x = x0; x <= x1; x++) { v.set(x, y + 1, z0, cap); v.set(x, y + 1, z1, cap); }
        for (int z = z0; z <= z1; z++) { v.set(x0, y + 1, z, cap); v.set(x1, y + 1, z, cap); }
    }

    /** Remate de la escalera en la azotea. */
    void stairHut(int x, int z, int y, int h) {
        int zl = z + stairLen(h) - 1;
        v.walls(x - 1, y + 1, z - 1, x + 2, y + 3, zl + 1, wall, seed);
        v.fill(x - 1, y + 4, z - 1, x + 2, y + 4, zl + 1, trim, seed);
        v.door(x, y + 1, z - 1, "iron_door", N, true, false);
    }

    void roof(int x0, int z0, int x1, int z1, int y) {
        int w = x1 - x0, d = z1 - z0;
        if (w < 5 || d < 5) return;
        int n = 2 + w * d / 70;
        for (int i = 0; i < n; i++) {
            int x = r.i(x0 + 1, x1 - 3), z = r.i(z0 + 1, z1 - 3);
            boolean ok = true;
            for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) ok &= v.empty(x + a, y, z + b) && !v.empty(x + a, y - 1, z + b);
            if (!ok) continue;
            switch (r.i(6)) {
                case 0 -> { // climatización
                    v.fill(x, y, z, x + 1, y, z + 1, "createdeco:industrial_iron_hull|iron_block");
                    v.set(x, y + 1, z, B.f("create:encased_fan|iron_trapdoor", Direction.UP));
                    v.set(x + 1, y + 1, z + 1, "iron_trapdoor");
                    v.set(x + 2, y, z, "create:fluid_pipe[east=true,west=true]|iron_bars");
                }
                case 1 -> tank(x, y, z);
                case 2 -> { v.fill(x, y, z, x + 2, y, z, "daylight_detector"); v.fill(x, y, z + 2, x + 2, y, z + 2, "daylight_detector"); }
                case 3 -> { for (int k = 0; k < r.i(4, 8); k++) v.set(x + 1, y + k, z + 1, k < 3 ? "createdeco:industrial_iron_mesh_fence|iron_bars" : "lightning_rod"); }
                case 4 -> { // campamento de azotea
                    v.set(x, y, z, "campfire[lit=false]");
                    rooms.bed(x + 2, y, z + 1, S);
                    rooms.loot(x + 1, y, z + 2, "camp");
                }
                default -> { v.fill(x, y, z, x + 2, y, z + 1, "createdeco:andesite_catwalk[bottom=true]|smooth_stone_slab"); v.set(x, y, z + 2, "create:steam_whistle[size=medium,facing=north,wall=false]|iron_bars"); }
            }
        }
    }

    /** Depósito de agua de madera sobre patas. */
    void tank(int x, int y, int z) {
        for (int a = 0; a <= 2; a += 2) for (int b = 0; b <= 2; b += 2) v.fill(x + a, y, z + b, x + a, y + 1, z + b, "spruce_fence");
        v.fill(x, y + 2, z, x + 2, y + 5, z + 2, "spruce_planks");
        v.fill(x + 1, y + 3, z + 1, x + 1, y + 4, z + 1, "water");
        v.fill(x, y + 6, z, x + 2, y + 6, z + 2, "spruce_slab");
        v.set(x + 1, y + 6, z + 1, "spruce_planks");
    }

    /* ---------- rótulos ---------- */

    void sign(int x, int y, int z, Direction f, String color, boolean glow, String... lines) {
        if (!v.empty(x, y, z)) return;
        v.set(x, y, z, B.f(rooms.wood + "_wall_sign", f));
        v.tag(x, y, z, signTag(color, glow, lines));
    }

    public static CompoundTag signTag(String color, boolean glow, String... lines) {
        CompoundTag t = new CompoundTag(), ft = new CompoundTag();
        t.putString("id", "minecraft:sign");
        ListTag m = new ListTag();
        for (int i = 0; i < 4; i++) m.add(StringTag.valueOf("\"" + (i < lines.length ? lines[i] : "") + "\""));
        ft.put("messages", m);
        ft.putString("color", color);
        ft.putBoolean("has_glowing_text", glow);
        t.put("front_text", ft);
        t.putBoolean("is_waxed", true);
        return t;
    }

    private static final String[][] GRAFFITI = {{"MUERTOS", "DENTRO"}, {"NO ABRIR"}, {"SALIDA", "AL NORTE", "-->"}, {"AQUI YA", "NO QUEDA", "NADA"}, {"AYUDA", "3 VIVOS"},
            {"NO CONFIES", "EN EL METRO"}, {"DIA 41", "sin agua"}, {"PERDONAME", "MARTA"}, {"ELLOS OYEN"}, {"BUSCA EN", "LA FARMACIA"}, {"DIOS NOS", "OLVIDO"}, {"TREN A LAS 6"},
            {"REFUGIO", "EN LA AZOTEA"}, {"SE FUERON", "TODOS"}, {"ZONA", "INFECTADA"}, {"LA CIUDAD", "ES NUESTRA"}};

    void graffiti(int x, int y, int z, Direction f) { sign(x, y, z, f, r.pick("red", "black", "white"), false, GRAFFITI[r.i(GRAFFITI.length)]); }
}
