package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Road;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La carretera por debajo del agua: baja en una zanja con muros de contención y cruza el fondo dentro de un tubo de cristal con costillas de metal.
 * La envoltura sale de las propias columnas: es toda celda pegada a un hueco de paso, así que no deja rendijas en las curvas ni en las rampas.
 */
final class TubeGen {
    private static final String METAL = "createdeco:industrial_iron_sheet_metal|iron_block", KERB = "polished_andesite";
    private static final B.Mix LINING = B.mix("stone_bricks*5,cracked_stone_bricks*2,mossy_stone_bricks*2,andesite"), ASPHALT = B.mix("gray_concrete*9,cyan_terracotta*2,cobbled_deepslate*2,tuff");

    private TubeGen() {}

    /** Última celda libre del paso en esa columna; 0 si no es un hueco de paso. Los tubos están bajo el agua; las zanjas, abiertas hasta el nivel del mar. */
    private static int ceil(Cols c, int k, int sea) {
        if (c.kind[k] != Cols.TUBE) return 0;
        int aux = c.aux[k], o = Math.abs((aux & 255) - 64), hw = aux >> 8 & 255, y = c.h2[k] >> 1;
        if (o >= hw) return 0;
        return y > sea - 7 ? sea : y + (o == hw - 1 ? 3 : o >= hw - 3 ? 4 : 5);
    }

    static void column(W w, Cols c, int sea, int x, int z, int top) {
        int k = c.i(x, z), h2 = c.h2[k], y = h2 >> 1, aux = c.aux[k], off = (aux & 255) - 64, o = Math.abs(off), hw = aux >> 8 & 255, u = c.along[k];
        Road r = (Road) c.ref[k];
        long seed = r.seed;
        boolean open = y > sea - 7, wall = o >= hw, rib = Math.floorMod(u, 6) == 0;
        int ceil = ceil(c, k, sea);
        // el hueco
        if (!wall) {
            for (int q = y + 1; q <= ceil; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
            if (open) for (int q = ceil + 1; q <= Math.max(top, sea + 4) + 3; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, B.AIR);
        }
        // la envoltura: lo que toca un hueco de al lado y no es hueco propio
        int[] near = {k + 1, k - 1, k + Cols.N, k - Cols.N};
        int lo = 999, hi = -999;
        for (int q : near) { int t = ceil(c, q, sea); if (t > 0) { lo = Math.min(lo, (c.h2[q] >> 1) + 1); hi = Math.max(hi, open || t == sea ? t : t + 1); } } // un bloque más en cada escalón del techo: así las piezas se tocan de cara
        if (wall && hi < 0) return; // más allá de la pared
        if (!wall) { lo = Math.min(lo, ceil + 1); hi = Math.max(hi, open ? ceil : ceil + 1); }
        for (int q = Math.max(lo, y + 1); q <= hi; q++) {
            if (!wall && q <= ceil) continue;
            BlockState s;
            if (open || y + 7 < q && q >= sea - 2) s = q >= sea - 1 && open ? B.s(KERB) : LINING.at(seed, x, q, z); // muro de zanja y dintel de la boca
            else if (rib) s = B.s(METAL);
            else s = wall && q == y + 1 ? B.s(KERB) : Rand.at(seed ^ 0x81, x, q, z) < .05 ? B.s(Rand.at(seed ^ 0x82, x, q, z) < .5 ? "white_stained_glass" : "tinted_glass") : B.s("glass");
            w.set(x, q, z, s);
        }
        // la zanja en tierra: los muros aguantan el terreno, y arriba llevan pretil
        if (open && wall) {
            for (int q = y + 1; q <= top; q++) if (!w.get(x, q, z).isAir()) w.set(x, q, z, LINING.at(seed, x, q, z));
            if (hi >= sea) w.set(x, Math.max(Math.max(hi, y), top) + 1, z, "stone_brick_wall");
        }
        // el firme
        boolean line = (aux & Road.CENTER) != 0 && u % 8 < 4;
        w.set(x, y, z, wall ? LINING.at(seed, x, y, z) : line ? B.s("yellow_terracotta") : o == hw - 1 ? B.s(!open && Math.floorMod(u, 12) == 6 ? "sea_lantern" : KERB) : ASPHALT.at(seed, x, y, z));
        w.set(x, y - 1, z, LINING.at(seed, x, y - 1, z));
        if ((h2 & 1) != 0 && !wall) w.set(x, y + 1, z, "polished_deepslate_slab");
        else if (!wall && !open && Rand.at(seed ^ 0x83, x, z) < .03) w.set(x, y + 1, z, "moss_carpet");
        if (o == 0 && !open && Math.floorMod(u, 12) == 0) w.set(x, ceil, z, "lantern[hanging=true]");
        // apoyos hasta el fondo
        if (o >= hw - 1 && Math.floorMod(u, 18) < 2) for (int q = y - 2; q > Math.max(w.min, y - 48) && !w.get(x, q, z).isSolid(); q--) w.set(x, q, z, LINING.at(seed, x, q, z));
        // el panel roto: una fuente en la pared, que moja unos pocos bloques y no inunda el tubo
        if (wall && !open && r.leaks.contains(u) && off > 0 == ((seed & 1) == 0)) {
            w.set(x, y + 1, z, "water");
            if (w.get(x, y + 1, z).getFluidState().isSource()) w.chunk.markPosForPostprocessing(new BlockPos(x, y + 1, z));
        }
    }
}
