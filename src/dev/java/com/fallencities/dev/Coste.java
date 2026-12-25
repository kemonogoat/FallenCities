package com.fallencities.dev;

import com.fallencities.plan.*;
import com.fallencities.util.Memo;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;

/** Lo que cuesta planear desde cero, y una huella del plano para comprobar que una mejora no lo cambia. */
final class Coste {
    /** planos veces : planea desde cero, cada vez con el plano vacío, la metrópolis y el pueblo más cercanos y 25 chunks de campo, de carretera y de ciudad. */
    static void run(ServerLevel l, String[] a) throws Exception {
        int n = Integer.parseInt(a[1]);
        CompletableFuture.runAsync(() -> {
            WorldPlan p = fresh(l); Site mega = site(p, true), town = site(p, false); Road r = p.roadsNear(mega.cx(), mega.cz(), mega.R() * 2).stream().findFirst().orElse(null);
            int[] mid = r == null ? null : new int[]{(int) r.x[r.n / 2], (int) r.z[r.n / 2]};
            for (int k = 0; k < n; k++) {
                city(l, "metrópolis", mega); city(l, "pueblo", town);
                area(l, "campo", mega.cx() + 1700, mega.cz() + 1500);
                if (mid != null) area(l, "carretera", mid[0], mid[1]);
                area(l, "calles", mega.cx(), mega.cz());
            }
        }, net.minecraft.Util.backgroundExecutor()).join();
    }

    private static WorldPlan fresh(ServerLevel l) { WorldPlan.clear(); return WorldPlan.of(l); }

    private static Site site(WorldPlan p, boolean mega) {
        Site b = null;
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) { Site s = p.siteAt(i, j); if (s != null && s.mega() == mega && (b == null || Math.hypot(s.cx(), s.cz()) < Math.hypot(b.cx(), b.cz()))) b = s; }
        return b;
    }

    /** Tiempo de procesador de todos los hilos: el del reloj depende de lo que haga el resto del equipo. */
    private static long cpu() { return ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime(); }

    private static int nodes(WorldPlan p) {
        try {
            var f = Terrain.class.getDeclaredField("cache"); f.setAccessible(true); int n = 0;
            for (Object t : ((Map<?, ?>) f.get(p.t)).values()) if (t instanceof short[] a) { for (short v : a) if (v != Short.MIN_VALUE) n++; } else n++;
            return n;
        } catch (ReflectiveOperationException e) { return -1; }
    }

    private static void city(ServerLevel l, String n, Site s) {
        if (s == null) return;
        WorldPlan p = fresh(l); long t0 = System.nanoTime(), c0 = cpu(); City c = p.cityAt(p.siteAt(s.gx(), s.gz())); long t1 = System.nanoTime(), c1 = cpu();
        long h = 17; for (Lot o : c.lots) h = h * 31 + lot(o); for (Prop o : c.props) h = h * 31 + Objects.hash(o.type(), o.x(), o.y(), o.z(), o.w(), o.d());
        int q = (c.R + 160) / 16; for (int i = -q; i <= q; i += 2) for (int j = -q; j <= q; j += 2) { Cols w = new Cols((c.cx >> 4) + i, (c.cz >> 4) + j); c.sample(w); h = h * 31 + cols(w); }
        System.out.printf("DEV plano %s %d %d: %d ms (%d de procesador), %d alturas, huella %016x%n", n, s.cx(), s.cz(), (t1 - t0) / 1000000, (c1 - c0) / 1000000, nodes(p), h);
    }

    private static long lot(Lot o) { return Objects.hash(o.type, o.x0, o.z0, o.x1, o.z1, o.level, o.seed, o.front.name()); }

    private static long cols(Cols w) {
        long h = Arrays.hashCode(w.kind) * 31L + Arrays.hashCode(w.h2); h = h * 31 + Arrays.hashCode(w.aux); h = h * 31 + Arrays.hashCode(w.along);
        for (Object o : w.ref) h = h * 31 + (o == null ? 0 : o instanceof Lot q ? lot(q) : o.getClass().getSimpleName().hashCode());
        return h;
    }

    private static void area(ServerLevel l, String n, int x0, int z0) {
        WorldPlan p = fresh(l); long h = 17, t0 = System.nanoTime(), c0 = cpu();
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) h = h * 31 + cols(p.cols((x0 >> 4) + i, (z0 >> 4) + j));
        long t1 = System.nanoTime(); int a = nodes(p); Map<String, Long> by = new LinkedHashMap<>(); long[] g = {h};
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            int x = (x0 >> 4) + i << 4 | 8, z = (z0 >> 4) + j << 4 | 8;
            time(by, "centrales", () -> { var o = p.plants.touching(x >> 4, z >> 4); g[0] = g[0] * 31 + (o == null ? 0 : o.arrival().hashCode()); });
            time(by, "represas", () -> { var o = p.dams.near(x, z, 40); g[0] = g[0] * 31 + (o == null ? 0 : Objects.hash(o.x, o.z)); });
            time(by, "recintos", () -> { for (var o : p.landmarks.touching(x, z, Landmarks.APRON + 12)) g[0] = g[0] * 31 + Objects.hash(o.type.name(), o.x, o.z, o.g, o.front.name()); });
            time(by, "minas", () -> { for (var o : p.quarries.near(x, z, 0)) g[0] = g[0] * 31 + Objects.hash(o.x, o.z); });
            time(by, "refugios", () -> { var o = p.bunkers.near(x, z); g[0] = g[0] * 31 + (o == null ? 0 : Objects.hash(o.x, o.z, o.g)); });
            time(by, "torres", () -> { var o = p.mastNear(x, z); g[0] = g[0] * 31 + (o == null ? 0 : Objects.hash(o.x(), o.z())); });
            time(by, "trenes", () -> { var o = p.convoyNear(x, z); g[0] = g[0] * 31 + (o == null ? 0 : Objects.hash(o.x, o.z)); });
            time(by, "granjas", () -> { var o = p.farms.near(x, z, Farms.REACH); g[0] = g[0] * 31 + (o == null ? 0 : Objects.hash(o.x, o.z)); });
        }
        long t2 = System.nanoTime(), c1 = cpu(); StringBuilder b = new StringBuilder(); by.forEach((k, v) -> b.append(' ').append(k).append(' ').append(v / 1000000));
        // y, fuera del cronómetro, todos los recintos de alrededor
        for (var s : com.fallencities.Struct.values()) if (s.place != null) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) { var o = p.landmarks.at(s, Math.floorDiv(x0, s.gap()) + i, Math.floorDiv(z0, s.gap()) + j); g[0] = g[0] * 31 + (o == null ? 0 : Objects.hash(o.type.name(), o.x, o.z, o.g, o.front.name(), o.seed)); }
        System.out.printf("DEV plano de %s %d %d: columnas %d ms (%d alturas), afueras %d ms (%d alturas), en total %d de procesador:%s; todos los recintos, %d ms; huella %016x%n", n, x0, z0, (t1 - t0) / 1000000, a, (t2 - t1) / 1000000, nodes(p) - a, (c1 - c0) / 1000000, b, (System.nanoTime() - t2) / 1000000, g[0]);
    }

    private static void time(Map<String, Long> m, String k, Runnable r) { long t = System.nanoTime(); r.run(); m.merge(k, System.nanoTime() - t, Long::sum); }
}
