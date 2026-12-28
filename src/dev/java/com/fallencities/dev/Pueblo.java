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
    private static final String[] TYPES = {"saloon", "store", "house", "office", "tower", "stable", "headframe", "portal", "graves"};
    private static final int[][] SIZE = {{15, 13}, {13, 12}, {9, 10}, {9, 11}, {7, 7}, {9, 8}, {9, 9}, {11, 8}, {7, 6}};

    public static void go() throws Exception {
        for (Theme t : new Theme[]{Theme.DRY, Theme.COLD, Theme.TEMPERATE, Theme.LUSH}) {
            Vox all = new Vox(66, 40, 44, 6);
            int x = 1, z = 2;
            for (int i = 0; i < TYPES.length; i++) {
                Vox v = MineTown.make(TYPES[i], SIZE[i][0], SIZE[i][1], t, t == Theme.DRY, t == Theme.DRY, 77 + i * 31);
                if (x + SIZE[i][0] > 65) { x = 1; z = 24; }
                all.paste(v, x, all.g - v.g, z);
                x += SIZE[i][0] + 2;
            }
            BlockState ground = (t == Theme.DRY ? Blocks.RED_SAND : t == Theme.COLD ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState();
            Shot.Grid g = (a, y, b) -> { BlockState s = all.get(a, y, b); return s != null ? s : y == all.g ? ground : null; };
            int[] min = {0, 0, 0}, max = {all.sx, all.sy, all.sz};
            String n = t.name().toLowerCase();
            Shot.render(g, min, max, new double[]{33, all.g + 26, -30}, 0, 30, 62, 1200, 700, new File("pueblo_" + n + ".png"));
            Shot.render(g, min, max, new double[]{-16, all.g + 18, -20}, -45, 27, 62, 1200, 700, new File("pueblo_" + n + "_b.png"));
        }
        System.out.println("PUEBLO listo");
    }
}
