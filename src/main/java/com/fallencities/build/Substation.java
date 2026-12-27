package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/** Subestación eléctrica: el recinto con pórtico donde acaba una línea junto a la ciudad. */
public final class Substation {
    private Substation() {}

    private static final Direction W = Direction.WEST;
    private static final String HULL = "createdeco:industrial_iron_hull|iron_block", BAR = "createdeco:industrial_iron_bars|iron_bars",
            MESH = "createdeco:industrial_iron_mesh_fence|iron_bars", BEAM = "create:metal_girder", PANE = "brown_stained_glass_pane";

    public static final int SW = 25, SD = 18;

    /** Enganche k de la subestación, desde su esquina; la altura, sobre el suelo. */
    public static int[] port(int k) { return new int[]{12 + (k - 1) * 5, 9, 9}; }

    /** Recinto vallado con el pórtico y una caseta de mandos. */
    public static Vox make(Rand r, Theme th) {
        Vox v = new Vox(SW, 14, SD, 1);
        Arch a = new Arch(v, r);
        a.style(Arch.CONCRETE[2], Arch.F_CONCRETE[0]);
        long s = a.seed;
        for (int x = 0; x < SW; x++) for (int z = 0; z < SD; z++) {
            boolean rim = x == 0 || z == 0 || x == SW - 1 || z == SD - 1;
            v.set(x, 1, z, Noise.fbm(s, x * .17, z * .17) > .62 ? B.s(th == Theme.DRY ? "coarse_dirt" : "grass_block") : B.mix("gravel*6,andesite*2,coarse_dirt*2,smooth_stone").at(s, x, 1, z));
            double n = Noise.n2(s ^ 5, (x + z) * .22, x > z ? 1 : 7);
            if (!rim || n > .78 || z == 0 && x > 1 && x < 6) continue;
            for (int y = 2; y <= (n < .6 ? 4 : 3); y++) v.set(x, y, z, (x + z) % 6 == 0 ? "polished_deepslate_wall" : MESH);
        }
        gear(v, 12, 1, 9, 9);
        v.walls(16, 1, 2, 22, 5, 6, a.wall, s); a.air(17, 2, 3, 21, 4, 5); v.fill(17, 1, 3, 21, 1, 5, "smooth_stone"); v.fill(16, 5, 2, 22, 5, 6, a.trim, s);
        v.door(16, 2, 4, "iron_door", W, true, false); a.rooms.keepOpen(16, 4);
        a.rooms.furnish("server", 17, 3, 21, 5, 2, 3);
        if (v.empty(21, 2, 5)) a.rooms.loot(21, 2, 5, "electronics");
        a.rooms.loot(22, 2, 15, "industrial", Direction.UP);
        a.sign(15, 3, 3, W, "red", false, "SUBESTACION", "ALTA TENSION", "NO PASAR");
        if (r.chance(.6)) a.rooms.spawner(19, 2, 13, Mobs.Kind.WALKERS);
        Finish.weather(v, r, .6);
        Finish.overgrow(v, r, FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v;
    }

    private static void gear(Vox v, int x, int y, int z, int top) {
        for (int k = -1; k <= 1; k++) {
            int u = x + 5 * k;
            v.fill(u - 1, y, z - 2, u + 1, y, z + 2, "smooth_stone");
            v.fill(u - 1, y + 1, z - 1, u + 1, y + 2, z + 1, HULL);
            v.fill(u - 1, y + 3, z - 1, u + 1, y + 3, z + 1, "smooth_stone_slab");
            for (int j = -2; j <= 2; j += 4) for (int i = -1; i <= 1; i++) for (int h = 1; h <= 2; h++) v.set(u + i, y + h, z + j, BAR);
            v.set(u, y + 3, z, HULL); v.set(u, y + 4, z, PANE); v.set(u, y + 5, z, "lightning_rod");
            for (int h = 6; h <= top; h++) if (k != 0 || h > 7) v.set(u, y + h, z, "chain");
            v.set(u, y + top + 1, z, PANE);
        }
        for (int f = -1; f <= 1; f += 2) for (int h = 1; h <= top + 2; h++) v.set(x + 8 * f, y + h, z, h == 1 ? "smooth_stone" : BEAM + "[axis=y,x=" + (h == top + 2) + ",z=false,top=true,bottom=true]|iron_bars");
        for (int i = -7; i <= 7; i++) v.set(x + i, y + top + 2, z, BEAM + "[axis=x,x=true,z=false]|iron_bars");
    }
}
