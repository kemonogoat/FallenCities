package com.fallencities.gen;

import com.fallencities.Models;
import com.fallencities.plan.Rail;
import java.util.List;

/** Da a las pruebas lo que RailGen decide por dentro. */
public final class RailProbe {
    /** {f, largo, q, altura, vagones, corrido} de cada tren abandonado en la vía. */
    public static List<int[]> dead(Rail r) { return RailGen.dead(r).stream().map(d -> new int[]{d.f(), Models.length(d.parts()), d.q(), d.y(), d.parts().size(), d.off()}).toList(); }

    private RailProbe() {}
}
