package com.fallencities;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Los avisos de Infinite Railways mientras planea la red: el del chat al empezar y al acabar, y sus barras de progreso. Se reconocen por su clave de texto. */
public final class Quiet {
    public static boolean hides(Component c) { return (!FCConfig.SPEC.isLoaded() || FCConfig.QUIET.get()) && planning(c); }

    private static boolean planning(Component c) {
        if (c.getContents() instanceof TranslatableContents t) {
            String k = t.getKey();
            if (k.startsWith("infiniterailways.scan.bar.") || k.equals("infiniterailways.scan.started") || k.equals("infiniterailways.scan.finished")) return true;
            for (Object a : t.getArgs()) if (a instanceof Component x && planning(x)) return true;
        }
        for (Component s : c.getSiblings()) if (planning(s)) return true;
        return false;
    }

    private Quiet() {}
}
