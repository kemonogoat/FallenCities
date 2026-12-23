package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** Casas de campo aisladas, por piezas: cada una se coloca a la altura de su trozo de terreno. Todas miran al norte. */
public final class Homestead {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    /** Pieza en la planta de la finca. must = sin ella no hay finca. */
    public record Piece(String type, int u, int v, int w, int d, boolean must) {}

    private static Piece p(String t, int u, int v, int w, int d, boolean must) { return new Piece(t, u, v, w, d, must); }

    private static final double[][] BIG = {{37, -30, 36, -8}, {36, -8, 37, 11}, {37, 11, 30, 19}, {30, 19, 29, 22}, {37, 11, 52, 11}, {30, 19, 40, 34}, {40, 34, 50, 34}};

    public enum Kind {
        /** Granja completa. */
        FARM(66, 62, 37, 17, 10, 63, 46, BIG, p("house", 22, 21, 22, 20, true), p("barn", 46, 13, 15, 20, true), p("shed", 50, 36, 8, 8, false), p("well", 22, 12, 5, 5, false), p("field", 0, 4, 15, 26, false), p("field", 14, 49, 26, 13, false)),
        /** Cabaña de cazador. */
        CABIN(42, 38, 19, 99, 99, 99, 99, new double[][]{{17, -30, 19, -6}, {19, -6, 18, 15}, {18, 12, 30, 15}}, p("cabin", 11, 14, 15, 15, true), p("shed", 29, 16, 8, 8, false), p("well", 4, 9, 5, 5, false), p("garden", 29, 27, 9, 9, false), p("graves", 2, 28, 7, 6, false)),
        /** Granja quemada. */
        BURNT(66, 62, 37, 17, 10, 63, 46, BIG, p("house", 22, 21, 22, 20, true), p("barn", 46, 13, 15, 20, true), p("graves", 20, 12, 7, 6, false), p("field", 0, 4, 15, 26, false), p("field", 14, 49, 26, 13, false)),
        /** Casa fortificada de un superviviente. */
        FORT(52, 48, 23, 3, 6, 47, 44, new double[][]{{22, -30, 23, -6}, {23, -6, 23, 12}, {23, 12, 19, 17}, {23, 12, 36, 12}}, p("house", 11, 16, 22, 20, true), p("tower", 36, 9, 7, 7, false), p("well", 6, 9, 5, 5, false), p("garden", 36, 20, 9, 9, false), p("garden", 36, 31, 9, 9, false), p("shed", 13, 37, 8, 6, false));

        /** Planta, columna de la entrada y rectángulo de la cerca. */
        public final int w, d, gate, fu0, fv0, fu1, fv1;
        public final List<Piece> pieces;
        private final double[][] path;

        Kind(int w, int d, int gate, int fu0, int fv0, int fu1, int fv1, double[][] path, Piece... p) { this.w = w; this.d = d; this.gate = gate; this.fu0 = fu0; this.fv0 = fv0; this.fu1 = fu1; this.fv1 = fv1; this.path = path; pieces = List.of(p); }

        /** Distancia al camino más cercano. */
        public double path(double u, double v) {
            double b = 99;
            for (double[] s : path) {
                double dx = s[2] - s[0], dz = s[3] - s[1], t = Math.max(0, Math.min(1, ((u - s[0]) * dx + (v - s[1]) * dz) / (dx * dx + dz * dz)));
                b = Math.min(b, Math.hypot(u - s[0] - dx * t, v - s[1] - dz * t));
            }
            return b;
        }
    }

    private Homestead() {}

    public static String wood(Theme t) { return switch (t) { case COLD -> "spruce"; case DRY -> "acacia"; case LUSH -> "jungle"; default -> "oak"; }; }

    public static Vox make(Kind k, Piece p, Theme t, long seed) {
        Rand r = new Rand(seed);
        boolean burnt = k == Kind.BURNT, fort = k == Kind.FORT;
        double decay = (burnt ? .5 : fort ? .12 : .3) * FCConfig.RUIN.get();
        Vox v = switch (p.type) {
            case "house" -> house(r, p.w, p.d, t, burnt, fort);
            case "cabin" -> cabin(r, p.w, p.d, t);
            case "barn" -> barn(r, p.w, p.d, t, burnt);
            case "shed" -> shed(r, p.w, p.d, t);
            case "well" -> well(r, p.w, p.d, t);
            case "tower" -> tower(r, p.w, p.d, t);
            case "graves" -> graves(r, p.w, p.d);
            default -> field(r, p.w, p.d, t, burnt, p.type.equals("garden"));
        };
        boolean solid = p.type.equals("house") || p.type.equals("cabin") || p.type.equals("barn");
        if (p.type.equals("field") || p.type.equals("garden") || p.type.equals("graves")) { Finish.connect(v); return v; }
        Finish.last(v, r, decay, t, solid, .4 + decay * .5, (fort ? .35 : solid ? .8 : .5) * FCConfig.GREEN.get());
        return v;
    }

    private static Arch arch(Vox v, Rand r, Theme t) {
        Arch a = new Arch(v, r);
        String[] k = switch (t) { // muro, viga, suelo
            case COLD -> new String[]{"spruce_planks*4,stripped_spruce_log", "spruce_log", "spruce_planks"};
            case DRY -> new String[]{"smooth_sandstone*3,sandstone", "stripped_acacia_log", "acacia_planks"};
            case LUSH -> new String[]{"stripped_jungle_wood*4,jungle_planks", "jungle_log", "jungle_planks"};
            default -> new String[]{"white_terracotta*4,calcite*2,smooth_sandstone", "stripped_oak_log", "oak_planks"};
        };
        a.style(new Arch.Pal(k[0], k[1], "glass_pane", k[2], "stripped_birch_wood", "spruce_slab"), Arch.F_BRICK[1]);
        a.rooms.wood = wood(t);
        return a;
    }

    private static String roof(Theme t) { return switch (t) { case COLD -> "dark_oak"; case DRY -> "mangrove"; case LUSH -> "mangrove"; default -> "spruce"; }; }

    private static void box(Arch a, int x0, int z0, int x1, int z1, int y, int h, boolean ground) {
        Vox v = a.v;
        v.fill(x0, y, z0, x1, y, z1, a.floor, a.seed);
        a.air(x0 + 1, y + 1, z0 + 1, x1 - 1, y + h - 1, z1 - 1);
        v.walls(x0, y, z0, x1, y + h - 1, z1, a.wall, a.seed);
        v.walls(x0, y, z0, x1, y, z1, ground ? B.mix("cobblestone*3,stone_bricks,mossy_cobblestone") : a.trim, a.seed);
        for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) v.fill(x, y, z, x, y + h - 1, z, a.trim, a.seed);
    }

    /** Ventana de dos de alto con postigos; cegada con tablas en la casa fortificada. */
    private static void window(Arch a, int x, int y, int z, Direction f, boolean board) {
        Vox v = a.v;
        Direction s = f.getClockWise();
        for (int k = 2; k <= 3; k++) {
            v.set(x, y + k, z, board ? k == 2 || a.r.chance(.6) ? B.s("spruce_planks") : B.s("iron_bars") : B.s("glass_pane"));
            for (int q : new int[]{-1, 1}) { int ox = x + f.getStepX() + s.getStepX() * q, oz = z + f.getStepZ() + s.getStepZ() * q; if (v.empty(ox, y + k, oz) && a.r.chance(.85)) v.set(ox, y + k, oz, B.f("spruce_trapdoor[open=true]", f)); }
        }
    }

    private static void chimney(Arch a, int x, int z, int top) {
        a.v.fill(x, a.v.g, z, x, top, z, B.mix("cobblestone*3,stone_bricks*2,andesite"), a.seed);
        a.v.set(x, top + 1, z, "cobblestone_wall");
    }

    /** Dos plantas en L con porche, dos chimeneas, desván y bodega. */
    private static Vox house(Rand r, int w, int d, Theme t, boolean burnt, boolean fort) {
        int g = 4, H = 4;
        Vox v = new Vox(w, g + 24, d, g);
        Arch a = arch(v, r, t);
        String best = fort ? "survivor" : "homestead", rf = roof(t);
        // brazo oeste (2..10, 5..17) con la fachada; brazo este (8..19, 10..17) detrás
        for (int f = 0; f < 2; f++) {
            int y = g + f * H;
            box(a, 8, 10, 19, 17, y, H, f == 0);
            box(a, 2, 5, 10, 17, y, H, f == 0);
            for (int z : new int[]{8, 14}) window(a, 2, y, z, W, fort);
            for (int x : f == 0 ? new int[]{4, 8} : new int[]{4, 6, 8}) window(a, x, y, 5, N, fort);
            for (int x : new int[]{13, 17}) { window(a, x, y, 10, N, fort); if (x != 13) window(a, x, y, 17, S, fort); }
            window(a, 5, y, 17, S, fort); window(a, 19, y, 12, E, fort);
            v.fill(3, y + 1, 11, 9, y + H - 1, 11, a.inner, a.seed);
            v.fill(15, y + 1, 11, 15, y + H - 1, 16, a.inner, a.seed);
            a.innerDoor(7, y + 1, 11, N);
            a.innerDoor(10, y + 1, 12, W);
            a.innerDoor(15, y + 1, 12, W);
        }
        a.stairs(12, 13, g, H);
        a.air(12, g + H + 1, 13, 13, g + 2 * H - 1, 16);
        for (int q = 14; q <= 16; q++) v.set(14, g + H + 1, q, a.rooms.wood + "_fence");
        a.rooms.keepOpen(6, 5);
        v.door(6, g + 1, 5, a.rooms.wood + "_door", N, !fort, false);
        a.innerDoor(17, g + 1, 17, S);
        a.rooms.furnish("living", 3, 6, 9, 10, g + 1, H - 1);
        a.rooms.furnish("kitchen", 3, 12, 9, 16, g + 1, H - 1);
        a.rooms.furnish("storage", 16, 11, 18, 16, g + 1, H - 1);
        a.rooms.furnish("bedroom", 3, 6, 9, 10, g + H + 1, H - 1);
        a.rooms.furnish("bedroom", 3, 12, 9, 16, g + H + 1, H - 1);
        a.rooms.furnish("bath", 16, 11, 18, 16, g + H + 1, H - 1);
        int top = g + 2 * H;
        Homes.gable(a, r, 8, 10, 19, 17, top, rf, true);
        Homes.gable(a, r, 2, 5, 10, 17, top, rf, false);
        // desván: trampilla y escalera de mano en el dormitorio de atrás
        for (int y = g + H + 1; y <= top; y++) v.set(9, y, 16, "ladder[facing=north]");
        v.set(9, g + H + 1, 15, B.AIR); v.set(9, g + H + 2, 15, B.AIR);
        a.rooms.loot(5, top + 1, 13, best); a.rooms.loot(7, top + 1, 9, "home");
        // porche
        v.fill(2, g, 2, 10, g, 4, a.floor, a.seed);
        for (int x : new int[]{2, 5, 7, 10}) v.fill(x, g + 1, 2, x, g + 3, 2, a.rooms.wood + "_fence");
        for (int x : new int[]{3, 4, 8, 9}) v.set(x, g + 1, 2, a.rooms.wood + "_fence");
        for (int x = 1; x <= 11; x++) { v.set(x, g + 4, 1, rf + "_slab"); v.set(x, g + 4, 2, rf + "_slab[type=top]"); v.set(x, g + 5, 3, rf + "_slab"); v.set(x, g + 5, 4, rf + "_slab"); if (x > 1 && x < 11) { v.set(x, g + 4, 3, rf + "_planks"); v.set(x, g + 4, 4, rf + "_planks"); } }
        a.rooms.chair(9, g + 1, 4, N);
        chimney(a, 1, 10, top + 6); chimney(a, 20, 14, top + 6);
        v.set(2, g + 1, 10, "campfire[lit=false]");
        // bodega
        v.fill(2, 0, 5, 10, 0, 17, "cobblestone");
        v.walls(2, 0, 5, 10, g - 1, 17, B.mix("cobblestone*3,stone_bricks,mossy_cobblestone"), a.seed);
        a.air(3, 1, 6, 9, g - 1, 16);
        a.air(3, g + 1, 15, 4, g + 2, 16);
        for (int y = 1; y <= g; y++) v.set(3, y, 16, "ladder[facing=north]");
        v.set(3, g + 1, 16, "spruce_trapdoor[half=bottom,facing=north]");
        a.rooms.keepOpen(3, 16);
        a.rooms.loot(8, 1, 7, best); a.rooms.loot(9, 1, 9, best); a.rooms.loot(8, 1, 15, "food");
        if (fort) { a.rooms.loot(9, 1, 12, "survivor"); a.rooms.loot(4, 1, 7, "guns"); a.rooms.loot(4, 1, 9, "medicine"); }
        else a.rooms.furnish("storage", 5, 8, 7, 14, 1, g - 1);
        if (burnt) Homes.burn(v, r, 2, 5, 19, 17, g, top);
        if (!fort && r.chance(burnt ? .8 : .35)) a.rooms.spawner(17, g + H + 1, 14, Mobs.Kind.WALKERS);
        a.graffiti(7, g + 2, 4, N);
        return v;
    }

    /** Una planta con altillo, porche y chimenea. */
    private static Vox cabin(Rand r, int w, int d, Theme t) {
        int g = 1, H = 4;
        Vox v = new Vox(w, 20, d, g);
        Arch a = arch(v, r, t);
        String wd = wood(t), rf = roof(t);
        a.style(new Arch.Pal("stripped_" + wd + "_log[axis=x]*4," + wd + "_planks", wd + "_log", "glass_pane", wd + "_planks", wd + "_planks", "spruce_slab"), Arch.F_BRICK[1]);
        box(a, 2, 4, 12, 12, g, H, true);
        for (int x : new int[]{4, 10}) { window(a, x, g, 4, N, false); window(a, x, g, 12, S, false); }
        window(a, 2, g, 8, W, false);
        a.rooms.keepOpen(7, 4);
        v.door(7, g + 1, 4, wd + "_door", N, true, false);
        v.fill(9, g + 1, 5, 9, g + 3, 11, a.inner, a.seed);
        a.innerDoor(9, g + 1, 7, W);
        a.rooms.furnish("living", 3, 5, 8, 11, g + 1, H - 1);
        a.rooms.furnish("bedroom", 10, 5, 11, 11, g + 1, H - 1);
        Homes.gable(a, r, 2, 4, 12, 12, g + H, rf, true);
        for (int y = g + 1; y <= g + H; y++) v.set(3, y, 11, "ladder[facing=north]");
        v.set(3, g + 1, 10, B.AIR); v.set(3, g + 2, 10, B.AIR);
        a.rooms.loot(6, g + H + 1, 8, "homestead"); a.rooms.loot(9, g + H + 1, 8, "camp");
        v.set(3, g + 1, 5, B.AIR); a.rooms.loot(3, g + 1, 5, "homestead");
        v.fill(3, g, 2, 11, g, 3, a.floor, a.seed);
        for (int x : new int[]{3, 11}) v.fill(x, g + 1, 2, x, g + 3, 2, wd + "_fence");
        for (int x = 2; x <= 12; x++) { v.set(x, g + 4, 2, rf + "_slab"); if (v.empty(x, g + 4, 3)) v.set(x, g + 4, 3, rf + "_slab"); }
        chimney(a, 13, 9, g + 11);
        for (int z = 5; z <= 7; z++) for (int y = 1; y <= (z == 7 ? 1 : 2); y++) v.set(1, g + y, z, wd + "_log[axis=x]"); // leña
        if (r.chance(.3)) a.rooms.spawner(5, g + H + 1, 9, Mobs.Kind.WALKERS);
        return v;
    }

    /** Granero rojo de tejado quebrado, con establos y pajar. */
    private static Vox barn(Rand r, int w, int d, Theme t, boolean burnt) {
        int g = 1, x0 = 1, x1 = w - 2, z0 = 1, z1 = d - 2, m = w / 2;
        Vox v = new Vox(w, 20, d, g);
        Arch a = arch(v, r, t);
        B.Mix red = B.mix("mangrove_planks*5,red_terracotta*2");
        v.fill(x0, g, z0, x1, g, z1, B.mix("coarse_dirt*3,packed_mud,rooted_dirt"), a.seed);
        int[] rise = {5, 7, 9, 10, 11, 11, 12, 12};
        for (int z = z0; z <= z1; z++) for (int x = 0; x < w; x++) {
            int i = Math.min(x, w - 1 - x), h = rise[Math.min(i, 7)], low = i == 0 ? h : rise[i - 1];
            boolean end = z == z0 || z == z1;
            for (int y = 1; y < h; y++) {
                boolean wall = i == 1 && y <= 5 || end && i > 0;
                boolean beam = wall && (end ? i == 1 || y == 5 || i == 6 && y < 5 : z % 6 == 1);
                if (wall) v.set(x, g + y, z, beam ? B.s("stripped_birch_log") : red.at(a.seed, x, y, z)); else if (i > 0) v.set(x, g + y, z, B.AIR);
            }
            for (int y = Math.min(low + 1, h); y <= h; y++) v.set(x, g + y, z, y == h && i > 0 && h == low ? B.s("dark_oak_planks") : y == h ? B.f("dark_oak_stairs", x < m ? E : W) : B.s("dark_oak_planks"));
        }
        for (int z : new int[]{z0, z1}) { a.air(m - 1, g + 1, z, m + 1, g + 4, z); if (z == z1) v.fill(m - 1, g + 1, z, m + 1, g + 4, z, "dark_oak_planks"); v.set(m, g + 8, z, "glass_pane"); }
        for (int z = z0 + 4; z < z1 - 1; z += 4) for (int s = 0; s < 2; s++) { // establos
            int a0 = s == 0 ? x0 + 1 : x1 - 3;
            v.fill(a0, g + 1, z, a0 + 2, g + 1, z, "dark_oak_fence");
            if (r.chance(.6)) v.set(s == 0 ? x0 + 1 : x1 - 1, g + 1, z + 1, r.chance(.5) ? "hay_block" : "cauldron");
        }
        int lz = z0 + (z1 - z0) / 2; // pajar en la mitad del fondo
        v.fill(x0 + 1, g + 5, lz, x1 - 1, g + 5, z1 - 1, "spruce_planks");
        for (int y = 1; y <= 5; y++) v.set(m, g + y, z1 - 1, "ladder[facing=north]");
        for (int k = 0; k < 14; k++) { int x = r.i(x0 + 2, x1 - 2), z = r.i(lz + 1, z1 - 2); if (v.empty(x, g + 6, z)) v.set(x, g + 6, z, "hay_block"); }
        v.set(m - 2, g + 6, z1 - 1, B.AIR); a.rooms.loot(m - 2, g + 6, z1 - 1, "homestead");
        for (int[] q : new int[][]{{x0 + 1, z0 + 2}, {x1 - 1, z0 + 2}, {x1 - 1, z1 - 2}}) { v.set(q[0], g + 1, q[1], B.AIR); a.rooms.loot(q[0], g + 1, q[1], r.pick("farm", "farm", "tools")); }
        if (r.chance(.6)) a.rooms.spawner(m, g + 1, lz + 1, Mobs.Kind.WALKERS);
        else if (!burnt) for (int k = 0; k < 2; k++) { CompoundTag e = new CompoundTag(); e.putString("id", r.pick("minecraft:cow", "minecraft:pig", "minecraft:chicken", "minecraft:sheep")); v.ents.add(new Vox.Ent(x0 + 2.5 + k, g + 1, z0 + 6.5, e)); }
        if (burnt) Homes.burn(v, r, x0, z0, x1, z1, g, g + 9);
        return v;
    }

    private static Vox shed(Rand r, int w, int d, Theme t) {
        Vox v = new Vox(w, 12, d, 1);
        Arch a = arch(v, r, t);
        int x1 = w - 2, z1 = d - 2;
        box(a, 1, 1, x1, z1, 1, 3, true);
        v.door(w / 2, 2, 1, "spruce_door", N, true, false);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) v.set(x, 4, z, B.s(z == 0 || z == d - 1 ? roof(t) + "_slab" : roof(t) + "_slab[type=double]"));
        for (int x = 0; x < w; x++) for (int z = 2; z < d - 2; z++) v.set(x, 5, z, roof(t) + "_slab");
        a.rooms.loot(2, 2, z1 - 1, "tools"); a.rooms.loot(x1 - 1, 2, z1 - 1, r.pick("farm", "garage", "tools"));
        v.set(x1 - 1, 2, 2, "crafting_table");
        return v;
    }

    private static Vox well(Rand r, int w, int d, Theme t) {
        Vox v = new Vox(w, 10, d, 4);
        B.Mix m = B.mix("cobblestone*3,mossy_cobblestone*2,stone_bricks");
        v.fill(1, 0, 1, 3, 4, 3, m, r.next());
        v.walls(1, 5, 1, 3, 5, 3, m, 3);
        v.fill(2, 1, 2, 2, 3, 2, "water");
        v.fill(2, 4, 2, 2, 5, 2, B.AIR);
        for (int x : new int[]{1, 3}) v.fill(x, 6, 2, x, 7, 2, wood(t) + "_fence");
        for (int x = 0; x < 5; x++) { v.set(x, 8, 2, roof(t) + "_planks"); v.set(x, 8, 1, roof(t) + "_slab"); v.set(x, 8, 3, roof(t) + "_slab"); }
        v.set(2, 7, 2, "chain");
        return v;
    }

    /** Torre de vigía con escalera de mano. */
    private static Vox tower(Rand r, int w, int d, Theme t) {
        Vox v = new Vox(w, 18, d, 1);
        Arch a = arch(v, r, t);
        String wd = wood(t);
        for (int x : new int[]{1, 5}) for (int z : new int[]{1, 5}) v.fill(x, 1, z, x, 9, z, wd + "_log");
        for (int y : new int[]{4, 7}) v.walls(2, y, 1, 4, y, 5, B.mix(wd + "_fence"), 1);
        a.air(2, 2, 2, 4, 8, 4);
        v.fill(0, 10, 0, 6, 10, 6, "spruce_planks");
        v.walls(0, 11, 0, 6, 11, 6, B.mix("spruce_planks*2,spruce_fence"), a.seed);
        for (int x : new int[]{0, 6}) for (int z : new int[]{0, 6}) v.fill(x, 11, z, x, 13, z, wd + "_fence");
        v.fill(0, 14, 0, 6, 14, 6, "spruce_slab");
        v.fill(3, 1, 5, 3, 10, 5, wd + "_log");
        for (int y = 2; y <= 10; y++) v.set(3, y, 4, "ladder[facing=north]");
        a.rooms.loot(1, 11, 1, "survivor"); a.rooms.loot(5, 11, 1, "lookout");
        v.set(5, 11, 5, "campfire[lit=false]");
        return v;
    }

    private static Vox graves(Rand r, int w, int d) {
        Vox v = new Vox(w, 5, d, 1);
        for (int x = 1; x < w - 1; x += 2) {
            v.fill(x, 1, 2, x, 1, 3, "coarse_dirt");
            v.set(x, 2, 1, r.pick("cobblestone_wall", "mossy_cobblestone_wall", "spruce_fence"));
            if (r.chance(.5)) v.set(x, 2, 2, r.pick("poppy", "dead_bush", "oxeye_daisy"));
        }
        return v;
    }

    private static final String[] CROPS = {"wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]", "farmersdelight:cabbages[age=7]|wheat[age=7]", "farmersdelight:onions[age=7]|potatoes[age=7]", "legendarysurvivaloverhaul:sun_fern_crop|carrots[age=7]"};

    /** Huerto crecido y sin segar, con acequia, malas hierbas y espantapájaros. */
    private static Vox field(Rand r, int w, int d, Theme t, boolean dead, boolean tidy) {
        Vox v = new Vox(w, 7, d, 2);
        int g = 2;
        long s = r.next();
        String[] c = {r.pick(CROPS), r.pick(CROPS), r.pick(CROPS)};
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            double n = com.fallencities.util.Noise.fbm(s, x * .2, z * .2), k = Rand.at(s, x, z);
            if (x == 0 || z == 0 || x == w - 1 || z == d - 1) { if (tidy) v.set(x, g, z, "spruce_log[axis=" + (z == 0 || z == d - 1 ? "x" : "z") + "]"); else if (k < .6) v.set(x, g, z, "coarse_dirt"); continue; }
            v.set(x, g - 1, z, "dirt");
            if (x % 8 == 4 && z > 1 && z < d - 2) { v.set(x, g, z, dead ? B.s("coarse_dirt") : B.s("water")); continue; }
            if (dead) { v.set(x, g, z, k < .7 ? "coarse_dirt" : "gravel"); if (k < .16) v.set(x, g + 1, z, "dead_bush"); continue; }
            boolean wild = !tidy && n > .62;
            v.set(x, g, z, wild ? "grass_block" : "farmland[moisture=7]");
            if (wild) { if (k < .5) v.set(x, g + 1, z, k < .4 ? "short_grass" : "fern"); }
            else if (k < .82) v.set(x, g + 1, z, c[x * 3 / w]);
        }
        if (!tidy) {
            int x = w / 2 % 8 == 4 ? w / 2 + 1 : w / 2, z = d / 2;
            v.set(x, g, z, "dirt"); v.set(x, g + 1, z, "oak_fence"); v.set(x, g + 2, z, "hay_block"); v.set(x, g + 3, z, "carved_pumpkin[facing=north]");
        }
        return v;
    }
}
