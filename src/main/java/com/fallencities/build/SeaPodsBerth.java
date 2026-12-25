package com.fallencities.build;

import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.core.Direction;

/**
 * Dársena de la base submarina: una plataforma cubierta de vigas y abierta al agua, con sitio para un submarino, y una cabina seca con escotilla.
 * Mira al oeste: la cabina queda al este, con la boca del túnel en ese lado. La capa G es el suelo de los túneles.
 */
public final class SeaPodsBerth {
    /** Medidas, capas bajo el suelo de los túneles, y hueco libre: esquina, lado, primera capa respecto a G y alto. */
    public static final int W = 42, D = 35, G = 9, BAY = 2, ROOM = 31, LOW = -7, TALL = 14;
    private static final int H = 11, X = 35;

    /** door = z de la boca; state = estado de la base. */
    public static Vox make(int door, int state, long seed) {
        Vox v = new Vox(W, G + H, D, G);
        Rand r = new Rand(seed).fork(31);
        long s = r.next();
        B.Mix deck = B.mix("smooth_stone*9,polished_andesite*2,light_gray_concrete*3"), skin = B.mix("light_gray_concrete*20,andesite"), frame = B.mix("polished_deepslate*8,deepslate_tiles"), beam = B.mix("yellow_concrete*8,yellow_terracotta*2,orange_concrete");
        // plataforma, con las franjas y las luces que marcan el hueco
        for (int x = 0; x < X; x++) for (int z = 0; z < D; z++) {
            int e = Math.min(Math.min(x, X - 1 - x), Math.min(z, D - 1 - z)), a = Math.min(x, z) % 8;
            boolean lamp = e == 3 && (x - 3) % 7 == 0 && (z - 3) % 7 == 0;
            v.set(x, 1, z, e < 2 ? frame.at(s, x, 1, z) : lamp ? B.s(state < 2 || r.chance(.25) ? "sea_lantern" : "dark_prismarine") : e == 2 ? B.s((x + z) / 2 % 2 == 0 ? "yellow_concrete" : "black_concrete") : Math.abs(z - 17) < 1 && x % 4 < 2 ? B.s("yellow_concrete") : deck.at(s, x, 1, z));
            if (e < 2 || x % 8 == 1 || z % 8 == 1) v.set(x, 0, z, frame.at(s, x, 0, z));
        }
        // columnas: esquinas y centro de los lados norte y sur; el oeste queda abierto de par en par
        for (int x : new int[]{0, 16, 33}) for (int z : new int[]{0, 33}) for (int y = 2; y < G + 7; y++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++)
            v.set(x + a, y, z + b, y % 5 == 1 ? B.s(SeaPods.METAL) : y < 4 ? B.s((a + b + y) % 2 == 0 ? "yellow_concrete" : "black_concrete") : frame.at(s, x + a, y, z + b));
        // techo de vigas y carril de la grúa
        for (int x = 0; x < X; x++) for (int z = 0; z < D; z++) {
            boolean rim = x < 2 || x > 32 || z < 2 || z > 32, cross = x % 8 == 1, rail = z == 11 || z == 23;
            if (state == 2 && !rim && Noise.n2(s, x / 6., z / 6.) > .42) continue;
            if (rim || cross) v.set(x, G + 7, z, rim ? frame.at(s, x, 7, z) : cross && z % 8 == 1 ? B.s(state == 0 || r.chance(state == 1 ? .5 : .1) ? "sea_lantern" : "dark_prismarine") : B.s(SeaPods.METAL));
            if (rail) v.set(x, G + 8, z, beam.at(s, x, 8, z));
        }
        if (state < 2) for (int z = 10; z < 25; z++) for (int x = 20; x < 23; x++) if (x != 21 || z < 12 || z > 22) v.set(x, G + 9, z, beam.at(s, x, 9, z)); // puente grúa, sobre los carriles
        // cabina: casco macizo, interior de 5x9 y ventanal a la dársena
        for (int x = X; x < W; x++) for (int z = door - 5; z <= door + 5; z++) for (int h = -2; h <= 6; h++) {
            boolean edge = x == X || x == W - 1 || z == door - 5 || z == door + 5;
            if (h == -2 && edge || h == 6 && edge) continue;
            boolean in = !edge && h > 0 && h < 5;
            v.set(x, G + h, z, in ? B.AIR : h == 0 ? edge ? frame.at(s, x, h, z) : deck.at(s, x, h, z) : h >= 5 ? B.s("smooth_stone") : x == X && h > 1 && h < 5 && Math.abs(z - door) < 5 && (z - door) % 3 != 0 ? B.s("light_blue_stained_glass") : h == 3 ? B.s("polished_andesite") : skin.at(s, x, h, z));
        }
        for (int k = -1; k <= 1; k++) for (int h = 1; h < 4; h++) v.set(W - 1, G + h, door + k, B.AIR);
        for (int k = -2; k <= 2; k++) for (int h = 1; h < 5; h++) if (Math.abs(k) == 2 || h == 4) v.set(W - 1, G + h, door + k, SeaPods.METAL);
        // vigas que unen la cabina con la plataforma y con el techo
        for (int e = -5; e <= 5; e += 10) { for (int h = -8; h < 7; h++) v.set(X, G + h, door + e, frame.at(s, X, h, door + e)); v.set(X, G + 7, door + e, frame.at(s, X, 7, door + e)); }
        // escotilla: el mar queda a ras de suelo y no sube
        for (int x = 36; x < 40; x++) for (int z = door + 1; z < door + 5; z++) {
            boolean in = x > 36 && x < 39 && z > door + 1 && z < door + 4;
            if (in) { for (int h = -2; h <= 0; h++) v.set(x, G + h, z, "water"); } else v.set(x, G, z, (x + z) % 2 == 0 ? "yellow_concrete" : "black_concrete");
        }
        // puesto de control y taquillas
        for (int z = door - 3; z <= door; z++) { v.set(36, G + 1, z, z % 2 == 0 ? "polished_deepslate" : "gray_concrete"); v.set(36, G + 2, z, r.chance(.5) ? "black_stained_glass_pane" : "lever[face=floor,facing=north]"); }
        for (int x = 37; x < 41; x += 2) v.fill(x, G + 1, door - 4, x, G + 2, door - 4, SeaPods.METAL);
        Rooms m = new Rooms(v, r.fork(1));
        m.loot(38, G + 1, door - 4, "seabase"); m.loot(40, G + 1, door - 4, "tools"); m.loot(40, G + 1, door + 4, state == 0 ? "survivor" : "bunker");
        v.set(38, G + 5, door, "sea_lantern"); if (state < 2) v.set(38, G + 5, door - 3, "sea_lantern");
        if (state == 2) SeaPods.loose(v, 0, 0, null); // vigas que se quedaron sin apoyo
        Finish.connect(v);
        return v;
    }

    private SeaPodsBerth() {}
}
