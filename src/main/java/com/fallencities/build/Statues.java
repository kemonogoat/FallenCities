package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Monumentos y fuentes para plazas, parques y rotondas. */
public final class Statues {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;

    private Statues() {}

    /** Monumento redondo de n bloques de lado (impar, 9 o más) sobre césped; g = capa del suelo. */
    public static Vox make(Rand r, int n) {
        n = Math.max(9, n - (n % 2 == 0 ? 1 : 0));
        Vox v = new Vox(n, 30, n, 2);
        int c = n / 2, g = 2;
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) {
            double q = Math.hypot(x - c, z - c);
            if (q > c + .3) continue;
            v.set(x, g, z, "grass_block");
            if (q > c - .7) v.set(x, g + 1, z, "stone_brick_wall");
            else if (q > c - 2 && n > 11) v.set(x, g + 1, z, r.chance(.5) ? r.pick("azalea", "red_tulip", "oxeye_daisy", "cornflower", "short_grass") : "air");
        }
        boolean basin = n >= 13 && r.chance(.55);
        if (basin) basin(v, c, g, Math.min(5, c - 3));
        else for (int z = -3; z <= 3; z++) for (int x = -3; x <= 3; x++) if (Math.abs(x) + Math.abs(z) < 6) v.set(c + x, g, c + z, "polished_andesite");
        put(v, r, c, g + 1, c);
        Finish.connect(v);
        return v;
    }

    static void basin(Vox v, int c, int g, int q) {
        for (int z = -q; z <= q; z++) for (int x = -q; x <= q; x++) {
            double d = Math.hypot(x, z);
            if (d > q + .3) continue;
            v.set(c + x, g - 1, c + z, "stone_bricks");
            v.set(c + x, g, c + z, d > q - .8 ? "polished_andesite" : "water");
            v.set(c + x, g + 1, c + z, d > q - .8 ? "smooth_stone_slab" : "air");
        }
    }

    /** Una estatua con su pedestal, centrada en (x,z), con el pie en y. */
    static void put(Vox v, Rand r, int x, int y, int z) {
        String m = r.pick("waxed_oxidized_copper", "waxed_weathered_copper", "stone", "smooth_quartz", "polished_deepslate"), st = switch (m) {
            case "stone" -> "stone_stairs"; case "smooth_quartz" -> "smooth_quartz_stairs"; case "polished_deepslate" -> "polished_deepslate_stairs"; default -> m.replace("copper", "cut_copper_stairs");
        };
        v.fill(x - 2, y - 1, z - 2, x + 2, y - 1, z + 2, "polished_andesite");
        v.fill(x - 1, y, z - 1, x + 1, y + 2, z + 1, "stone_bricks");
        v.fill(x - 1, y + 2, z - 1, x + 1, y + 2, z + 1, "chiseled_stone_bricks");
        for (Direction d : new Direction[]{N, S, E, W}) for (int k = -1; k <= 1; k++) v.set(x + d.getStepX() * 2 + d.getStepZ() * k, y, z + d.getStepZ() * 2 + d.getStepX() * k, B.f("stone_brick_stairs", d.getOpposite()));
        int b = y + 3;
        String[] who = switch (r.i(8)) {
            case 0 -> { person(v, x, b, z, m, st, 0); yield new String[]{"A LOS QUE", "SE QUEDARON"}; }
            case 1 -> { person(v, x, b, z, m, st, 1); yield new String[]{"EL MAQUINISTA", "1891"}; }
            case 2 -> { horse(v, x, b, z, m, st); yield new String[]{"GENERAL", "ARANDA", "1812 - 1870"}; }
            case 3 -> { // obelisco
                v.fill(x - 1, b, z - 1, x + 1, b + 9, z + 1, "smooth_sandstone");
                for (int k = 0; k < 8; k += 3) v.set(x, b + k + 1, z - 1, "chiseled_sandstone");
                v.fill(x, b + 10, z, x, b + 13, z, "cut_sandstone"); v.set(x, b + 14, z, "lightning_rod");
                yield new String[]{"FUNDADA EN", "1784"};
            }
            case 4 -> { // globo del mundo
                v.fill(x, b, z, x, b + 1, z, "polished_deepslate");
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) for (int k = -4; k <= 4; k++) {
                    double q = Math.sqrt(i * i + j * j + k * k);
                    if (q > 3.3 && q < 4.3) v.set(x + i, b + 5 + j, z + k, com.fallencities.util.Noise.n3(77, i * .35 + 9, j * .35 + 9, k * .35 + 9) > .55 ? "waxed_oxidized_copper" : i == 0 || k == 0 || j == 0 ? "iron_bars" : "light_blue_stained_glass");
                }
                yield new String[]{"UN SOLO", "MUNDO"};
            }
            case 5 -> { // rueda de la industria
                for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
                    double q = Math.hypot(i, j);
                    if (q < 1.5 || q > 2.9 && q < 4.2 || (i == 0 || j == 0) && q < 4) v.set(x + i, b + 5 + j, z, "waxed_weathered_copper");
                }
                for (int[] t : new int[][]{{5, 0}, {-5, 0}, {0, 5}, {3, 3}, {-3, 3}, {3, -3}, {-3, -3}}) v.set(x + t[0], b + 5 + t[1], z, "waxed_weathered_cut_copper");
                v.fill(x, b, z, x, b + 1, z, "waxed_weathered_copper");
                yield new String[]{"A NUESTROS", "OBREROS"};
            }
            case 6 -> { // rota: solo quedan las piernas
                for (int k : new int[]{-1, 1}) { v.fill(x + k, b, z, x + k, b + 1 + r.i(2), z, m); v.set(x + k, b, z - 1, B.f(st, S)); }
                v.set(x + 3, y - 1, z - 3, m); v.set(x + 3, y, z - 3, m); v.set(x + 4, y - 1, z - 3, B.f(st, W));
                yield new String[]{"ALCALDE", "(tachado)"};
            }
            default -> { // ala: dos hojas que suben
                for (int k = 0; k < 10; k++) { int o = (int) Math.round(3 * Math.sin(k * .3)); v.set(x - 1 - o / 2, b + k, z, m); v.set(x + 1 + o / 2, b + k, z, m); if (k % 3 == 0) v.fill(x - 1 - o / 2, b + k, z, x + 1 + o / 2, b + k, z, m); }
                yield new String[]{"LIBERTAD"};
            }
        };
        v.set(x, y + 1, z - 2, B.f("oak_wall_sign", N));
        v.tag(x, y + 1, z - 2, Arch.signTag("black", false, who.length < 3 ? new String[]{"", who[0], who.length > 1 ? who[1] : ""} : who));
    }

    /** Figura de pie, de 8 bloques. pose 1 = brazo en alto. */
    private static void person(Vox v, int x, int b, int z, String m, String st, int pose) {
        for (int k : new int[]{-1, 1}) v.fill(x + k, b, z, x + k, b + 2, z, m);
        v.fill(x - 1, b + 3, z, x + 1, b + 5, z, m);
        v.set(x, b + 6, z, m); v.set(x, b + 7, z, m);
        v.set(x, b + 8, z, m.contains("copper") ? "waxed_weathered_cut_copper_slab" : "stone_slab");
        v.fill(x - 2, b + 3, z, x - 2, b + 5, z, m);
        if (pose == 0) v.fill(x + 2, b + 3, z, x + 2, b + 5, z, m);
        else { v.fill(x + 2, b + 5, z, x + 2, b + 8, z, m); v.set(x + 2, b + 9, z, "lantern"); }
        v.set(x, b + 4, z + 1, B.f(st, N)); v.set(x, b + 3, z + 1, m); // capa
    }

    /** Jinete, a lo largo de z y mirando al norte. */
    private static void horse(Vox v, int x, int b, int z, String m, String st) {
        for (int q : new int[]{-2, 2}) for (int k : new int[]{0, 1}) v.fill(x + k, b, z + q, x + k, b + 1, z + q, m);
        v.fill(x, b + 2, z - 2, x + 1, b + 3, z + 2, m);
        v.fill(x, b + 4, z - 3, x + 1, b + 5, z - 3, m); v.fill(x, b + 5, z - 4, x + 1, b + 5, z - 4, m); v.set(x, b + 6, z - 3, B.f(st, S)); v.set(x + 1, b + 6, z - 3, B.f(st, S));
        v.fill(x, b + 2, z + 3, x, b + 3, z + 3, m);
        v.fill(x, b + 4, z, x + 1, b + 6, z, m); v.set(x, b + 7, z, m); v.set(x - 1, b + 4, z, m); v.set(x + 2, b + 5, z, m);
        v.fill(x + 2, b + 6, z - 1, x + 2, b + 9, z - 1, "iron_bars");
    }
}
