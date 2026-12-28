package com.fallencities.dev;

import com.fallencities.build.MineTown;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import java.io.File;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Los edificios de los pueblos mineros sueltos, en fila y sin servidor. Con tools/suelto.sh y
 * «clase com.fallencities.dev.Pueblo»: deja pueblo_CLIMA.png y pueblo_CLIMA_b.png en la carpeta build.
 */
public final class Pueblo {
    private static final String[] TYPES = {"saloon", "bank", "sheriff", "store", "office", "house", "house", "church", "tower", "stable", "headframe", "portal", "graves"};
    private static final int[][] SIZE = {{15, 13}, {11, 11}, {9, 11}, {13, 12}, {9, 11}, {9, 10}, {9, 10}, {9, 14}, {7, 7}, {11, 9}, {9, 9}, {11, 8}, {9, 7}};

    public static void go() throws Exception {
        for (Theme t : new Theme[]{Theme.DRY, Theme.COLD, Theme.TEMPERATE, Theme.LUSH}) {
            Vox all = new Vox(64, 40, 64, 6);
            int x = 1, z = 2;
            for (int i = 0; i < TYPES.length; i++) {
                Vox v = MineTown.make(TYPES[i], SIZE[i][0], SIZE[i][1], t, t == Theme.DRY, t == Theme.DRY, 77 + i * 31);
                if (x + SIZE[i][0] > 63) { x = 1; z += 19; }
                all.paste(v, x, all.g - v.g, z);
                x += SIZE[i][0] + 2;
            }
            BlockState ground = (t == Theme.DRY ? Blocks.RED_SAND : t == Theme.COLD ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState();
            Shot.Grid g = (a, y, b) -> { BlockState s = all.get(a, y, b); return s != null ? s : y == all.g ? ground : null; };
            int[] min = {0, 0, 0}, max = {all.sx, all.sy, all.sz};
            String n = t.name().toLowerCase();
            Shot.render(g, min, max, new double[]{32, all.g + 22, -20}, 0, 33, 72, 1400, 900, new File("pueblo_" + n + ".png"));
            Shot.render(g, min, max, new double[]{-9, all.g + 11, -9}, -50, 20, 75, 1400, 900, new File("pueblo_" + n + "_b.png"));
            // cortado por encima del suelo, para ver los interiores
            Shot.Grid in = (a, y, b) -> y > all.g + 3 ? null : g.at(a, y, b);
            Shot.render(in, min, max, new double[]{32, all.g + 38, 4}, 0, 62, 78, 1500, 1100, new File("pueblo_" + n + "_dentro.png"));
        }
        System.out.println("PUEBLO listo");
    }
}
