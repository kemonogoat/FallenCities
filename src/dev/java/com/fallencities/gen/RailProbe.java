package com.fallencities.gen;

import com.fallencities.Models;
import com.fallencities.plan.Rail;
import java.util.List;

/** Da a las pruebas lo que RailGen decide por dentro. */
public final class RailProbe {
    /** {f, largo, q, altura, vagones, corrido} de cada tren abandonado en la vía. */
    public static List<int[]> dead(Rail r) { return RailGen.dead(r).stream().map(d -> new int[]{d.f(), Models.length(d.parts()), d.q(), d.y(), d.parts().size(), d.off()}).toList(); }

    /** Por modelo: rincones que usa en 200 tiradas, si alguno cae en el pasillo o corta el paso, y el plano de una (B = bulto, D = puerta). */
    public static void nooks() {
        for (var c : Models.cars().values()) for (int ax = 0; ax < 2; ax++) {
            var v = c.vox(ax > 0);
            int mid = c.wide() / 2, most = 0, least = 99, aisle = 0, none = 0, cut = 0, barrels = 0;
            for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) { var s = v.get(x, y, z); if (s != null && s.getBlock().getDescriptionId().matches(".*(barrel|chest|vault).*")) barrels++; }
            List<int[]> one = List.of();
            for (int k = 0; k < 200; k++) {
                var l = TrainGen.nooks(v, true, new com.fallencities.util.Rand(k), (x, y, z) -> false);
                most = Math.max(most, l.size()); least = Math.min(least, l.size());
                if (l.isEmpty()) none++; else one = l;
                for (int[] q : l) if ((ax > 0 ? q[2] : q[0]) == mid) aisle++;
                for (int u = 2; u < c.len() - 2; u++) { final int w = u; if (l.stream().filter(q -> (ax(v) ? q[0] : q[2]) == w).count() > 1) cut++; }
            }
            System.out.println("DEV rincones " + c.name() + " x=" + (ax > 0) + " largo " + c.len() + " ancho " + c.wide() + ": de " + least + " a " + most + ", sin ninguno " + none + ", en el pasillo " + aisle + ", dos enfrentados " + cut + ", barriles del modelo " + barrels);
            if (ax > 0) for (int z = 0; z < v.sz; z++) {
                StringBuilder b = new StringBuilder();
                for (int x = 0; x < v.sx; x++) {
                    int X = x, Z = z; var s = v.get(x, c.low() + 1, z); String id = s == null ? "" : s.getBlock().getDescriptionId();
                    b.append(one.stream().anyMatch(q -> q[0] == X && q[2] == Z) ? 'B' : s == null || s.isAir() ? '.' : id.contains("door") ? 'D' : id.contains("seat") || id.contains("chair") ? 's' : '#');
                }
                System.out.println("DEV   " + b);
            }
        }
    }

    private static boolean ax(com.fallencities.build.Vox v) { return v.sx > v.sz; }

    private RailProbe() {}
}
