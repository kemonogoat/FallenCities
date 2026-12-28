package com.fallencities.dev;

import com.fallencities.compat.Untold;
import com.fallencities.plan.WorldPlan;
import com.fallencities.plan.Zones;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Sigue las líneas que traza Railways Untold, por reflexión sobre sus clases públicas, y cuenta las que entran en una estructura nuestra. */
final class ViaZonas {
    private static final String P = "com.vodmordia.railwaysuntold.worldgen.";
    /** Por cabeza de línea: por dónde ha pasado. */
    private static final Map<UUID, List<BlockPos>> TRACE = new LinkedHashMap<>();
    private static final Map<Object, List<BlockPos>> ROUTES = new IdentityHashMap<>();
    private static final Map<UUID, Integer> SEEN = new HashMap<>();
    private static boolean on;
    private static int turn;

    private static Object get(Object o, String m) throws ReflectiveOperationException { return o.getClass().getMethod(m).invoke(o); }

    private static List<?> heads(ServerLevel l) throws ReflectiveOperationException {
        Object placer = Class.forName(P + "placement.TrackPlacerRegistry").getMethod("get", ServerLevel.class).invoke(null, l);
        return placer == null ? List.of() : (List<?>) get(get(placer, "getHeadManager"), "getAllHeads");
    }

    private static void look(ServerLevel l) {
        try {
            for (Object h : heads(l)) {
                List<BlockPos> t = TRACE.computeIfAbsent((UUID) get(h, "getHeadId"), k -> new ArrayList<>());
                BlockPos p = (BlockPos) get(h, "getPosition");
                if (t.isEmpty() || !t.getLast().equals(p)) t.add(p.immutable());
            }
            if (l.getServer().getTickCount() % 10 != 0) return;
            Object reg = Class.forName(P + "planner.noise.CoarseRouteRegistry").getMethod("forLevel", ServerLevel.class).invoke(null, l);
            for (Object r : (Collection<?>) get(reg, "getAllRoutes")) if (!ROUTES.containsKey(r)) {
                List<BlockPos> way = new ArrayList<>();
                for (Object q : (List<?>) get(r, "getWaypoints")) way.add((BlockPos) get(q, "position"));
                ROUTES.put(r, way);
            }
        } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }

    static void run(ServerLevel l, String[] a) {
        switch (a[2]) {
            // red zonas empieza [sin] : antes de que entre el jugador; sin = como si no se le dijera nada
            case "empieza" -> {
                Untold.off = a.length > 3;
                if (!on) NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> look(l));
                on = true;
            }
            // red zonas sigue : lleva al jugador a la cabeza de línea que lleva más tiempo sin visitarse
            case "sigue" -> {
                try {
                    Object best = null; int least = Integer.MAX_VALUE;
                    for (Object h : heads(l)) if (!(boolean) get(h, "isComplete")) { int n = SEEN.getOrDefault((UUID) get(h, "getHeadId"), 0); if (n < least) { least = n; best = h; } }
                    if (best == null) { System.out.println("DEV sin cabezas de línea vivas"); return; }
                    SEEN.put((UUID) get(best, "getHeadId"), ++turn);
                    BlockPos p = (BlockPos) get(best, "getPosition");
                    com.fallencities.DevHook.player(l, p.getX(), p.getY() + 50, p.getZ());
                } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
            }
            case "cuenta" -> count(l);
        }
    }

    /** Puntos cada 2 bloques. Un salto de más de 100 no es vía puesta. */
    private static List<double[]> points(List<BlockPos> t, int most) {
        List<double[]> o = new ArrayList<>();
        for (int i = 1; i < t.size(); i++) {
            BlockPos p = t.get(i - 1), q = t.get(i);
            double d = Math.sqrt(p.distSqr(q));
            if (d > most) continue;
            for (double k = 0; k < d; k += 2) o.add(new double[]{p.getX() + (q.getX() - p.getX()) * k / d, p.getY() + (q.getY() - p.getY()) * k / d, p.getZ() + (q.getZ() - p.getZ()) * k / d});
        }
        return o;
    }

    private static void count(ServerLevel l) {
        WorldPlan w = WorldPlan.of(l);
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            Map<Long, List<Zones.Box>> cells = new HashMap<>();
            int lines = 0, bad = 0; double len = 0; Map<String, Integer> kinds = new TreeMap<>(); List<String> list = new ArrayList<>();
            Set<Zones.Box> near = new HashSet<>(); int pipes = 0;
            for (var e : TRACE.entrySet()) {
                List<double[]> p = points(e.getValue(), 100);
                if (p.size() < 8) continue;
                lines++; len += p.size() * 2;
                Map<Zones.Box, double[]> hit = hits(w, cells, p, near);
                if (!hit.isEmpty()) bad++;
                hit.forEach((b, q) -> { kinds.merge(b.what(), 1, Integer::sum); list.add(b.what() + " " + b.x() + "," + b.z() + " en " + (int) q[0] + "," + (int) q[1] + "," + (int) q[2] + " (" + (int) q[3] * 2 + " bloques)"); });
                boolean in = false;
                for (double[] q : p) { boolean now = w.pipes.close((int) q[0], (int) q[2], 3); if (now && !in) pipes++; in = now; }
            }
            int badRoutes = 0, routes = 0; Map<String, Integer> planned = new TreeMap<>();
            for (List<BlockPos> r : ROUTES.values()) {
                List<double[]> p = points(r, 5000);
                if (p.isEmpty()) continue;
                routes++;
                for (double[] q : p) q[1] = 70;
                var hit = hits(w, cells, p, near);
                if (!hit.isEmpty()) badRoutes++;
                hit.keySet().forEach(b -> planned.merge(b.what(), 1, Integer::sum));
            }
            System.out.println("DEV zonas " + (Untold.off ? "SIN" : "CON") + " aviso: líneas " + lines + ", " + (int) len + " bloques; entran en una estructura " + bad + " " + kinds + "; cruces de tubería " + pipes);
            for (String s : list) System.out.println("DEV   " + s);
            System.out.println("DEV rutas planeadas " + routes + "; pasan por una estructura " + badRoutes + " " + planned + "; estructuras a menos de 200 bloques de una línea " + near.size());
            for (Zones.Box b : near) System.out.println("DEV   cerca " + b.what() + " " + b.x() + "," + b.z() + " medio lado " + (b.x1() - b.x0()) / 2 + "," + (b.z1() - b.z0()) / 2);
            for (var t : TRACE.values()) if (t.size() > 3) System.out.println("DEV   línea " + t.getFirst().toShortString() + " > " + t.getLast().toShortString() + " en " + t.size() + " tramos");
        }, net.minecraft.Util.backgroundExecutor()).join();
        System.out.println("DEV " + Untold.state() + "; " + com.fallencities.DevHook.kept());
    }

    /** Estructuras que tocan esos puntos: el primero dentro y cuántos. */
    private static Map<Zones.Box, double[]> hits(WorldPlan w, Map<Long, List<Zones.Box>> cells, List<double[]> p, Set<Zones.Box> near) {
        Map<Zones.Box, double[]> o = new LinkedHashMap<>();
        for (double[] q : p) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            int cx = Math.floorDiv((int) q[0], 1024) + i, cz = Math.floorDiv((int) q[2], 1024) + j;
            for (Zones.Box b : cells.computeIfAbsent(com.fallencities.util.Memo.key(cx, cz), k -> Zones.in(w, cx * 1024, cz * 1024, 1024))) {
                if (b.y1() > 60 && q[0] > b.x0() - 200 && q[0] < b.x1() + 200 && q[2] > b.z0() - 200 && q[2] < b.z1() + 200) near.add(b);
                if (b.has(q[0], q[1], q[2])) o.computeIfAbsent(b, k -> new double[]{q[0], q[1], q[2], 0})[3]++;
            }
        }
        return o;
    }
}
