package com.fallencities.dev;

import com.fallencities.Vehicles;
import com.fallencities.gen.Bays;
import com.fallencities.plan.Prop;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Censo de vehículos por el camino del juego: un jugador de mentira recorre lo generado, los marcadores se colocan y se ensamblan solos,
 * y de cada uno se apunta si está entero, si se apoya, con qué choca y cómo queda después de unos segundos de física.
 */
final class Censo {
    private static final class One {
        String name; Vehicles.Spec s; BlockPos at; Entity mark; boolean placed, done, ok; int total, miss, base, floor, gap, near, left; long when; Object sub; double x0, y0, z0, y1, tilt, far; String hits = "", why = "", lost = "";
    }

    private static final Map<UUID, One> SEEN = new LinkedHashMap<>();
    private static final Set<Object> KNOWN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static Deque<int[]> stops;
    private static List<Prop> plan;
    private static String title;
    private static int[] now, box;
    private static long since;
    /** Vistas que se sacan de los primeros colocados, antes de que se ensamblen. */
    private static int shots;
    private static ServerLevel level;

    /** vehiculo censo NOMBRE [vistas] : lo generado con «hito gen» o «gen» */
    static void start(ServerLevel l, String[] a) throws Throwable {
        level = l; SEEN.clear(); KNOWN.clear(); KNOWN.addAll(poses(l).keySet()); title = a[2]; shots = a.length > 3 ? Integer.parseInt(a[3]) : 0; stops = new ArrayDeque<>(); now = null;
        if (World.C.isEmpty()) { System.out.println("DEV FALLO censo: no hay nada generado"); stops = null; return; }
        int x0 = Integer.MAX_VALUE, z0 = x0, x1 = Integer.MIN_VALUE, z1 = x1;
        for (var c : World.C.values()) { x0 = Math.min(x0, c.getPos().getMinBlockX()); z0 = Math.min(z0, c.getPos().getMinBlockZ()); x1 = Math.max(x1, c.getPos().getMaxBlockX()); z1 = Math.max(z1, c.getPos().getMaxBlockZ()); }
        box = new int[]{x0, z0, x1, z1};
        plan = new ArrayList<>();
        if (Hito.s != null) for (var b : Bays.of(Hito.s)) if (b.car() != null && !Vehicles.get(b.car().type().substring(Vehicles.PREFIX.length())).fixed()) plan.add(b.car());
        if (Hito.s == null && World.city != null) for (Prop p : World.city.props) if (p.type().startsWith(Vehicles.PREFIX) && World.C.containsKey(com.fallencities.util.Memo.key(p.x() >> 4, p.z() >> 4))) plan.add(p);
        World.C.clear();
        int nx = Math.max(1, (x1 - x0) / 96), nz = Math.max(1, (z1 - z0) / 96);
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) { int j = i % 2 == 0 ? k : nz - 1 - k; stops.add(new int[]{x0 + (2 * i + 1) * (x1 - x0) / (2 * nx), z0 + (2 * j + 1) * (z1 - z0) / (2 * nz), 0}); }
    }

    static boolean busy() { return stops != null; }

    static void tick() {
        if (stops == null) return;
        try { step(); } catch (Throwable t) { System.out.println("DEV FALLO censo"); t.printStackTrace(System.out); stops = null; }
    }

    private static void step() throws Throwable {
        long t = level.getGameTime();
        for (Entity e : level.getAllEntities()) {
            if (!e.getTags().contains("fc_vehicle") || SEEN.containsKey(e.getUUID()) || e.getX() < box[0] || e.getX() > box[2] || e.getZ() < box[1] || e.getZ() > box[3]) continue;
            One o = new One(); o.mark = e; o.name = Vehicles.name(e); o.s = Vehicles.get(o.name); o.at = o.s == null ? e.blockPosition() : Vehicles.corner(e, o.s); SEEN.put(e.getUUID(), o);
        }
        for (One o : SEEN.values()) {
            if (o.s == null) { o.done = true; o.why = "falta el modelo"; continue; }
            if (!o.placed && !o.done && o.mark.getTags().contains("fc_placed")) { o.placed = true; look(o); }
            if (!o.done && o.mark.getRemovalReason() == Entity.RemovalReason.DISCARDED) {
                o.done = true; o.when = t;
                if (!o.placed) { o.why = "sin sitio: " + Vehicles.why; continue; }
                for (BlockPos p : BlockPos.betweenClosed(o.at, o.at.offset(o.s.w() - 1, o.s.h() - 1, o.s.d() - 1))) if (!level.getBlockState(p).isAir() && level.getBlockState(p).getFluidState().isEmpty()) o.left++;
                for (var e : poses(level).entrySet()) if (KNOWN.add(e.getKey())) { double[] p = e.getValue(); if (Math.abs(p[0] - o.at.getX()) < 40 && Math.abs(p[2] - o.at.getZ()) < 40) { o.sub = e.getKey(); o.x0 = p[0]; o.y0 = p[1]; o.z0 = p[2]; o.ok = true; } }
                if (!o.ok) o.why = "sin ensamblar";
            }
            if (o.ok && o.sub != null && t - o.when == 100) { double[] p = poses(level).get(o.sub); if (p == null) o.why = "desaparecido"; else { o.y1 = p[1]; o.tilt = p[3]; o.far = Math.hypot(p[0] - o.x0, p[2] - o.z0); System.out.printf(Locale.ROOT, "DEV quieto %s en %s: baja %.2f, se mueve %.1f, inclinado %.0f%n", o.name, o.at.toShortString(), o.y0 - o.y1, o.far, o.tilt); } o.sub = null; }
        }
        if (now != null) {
            boolean wait = t - since < (now[2] == 0 ? 60 : 30);
            for (One o : SEEN.values()) if (Math.hypot(o.at.getX() - now[0], o.at.getZ() - now[1]) < 40 && (!o.done || o.sub != null)) wait = true;
            if (wait && t - since < 400) return;
            if (wait) for (One o : SEEN.values()) if (Math.hypot(o.at.getX() - now[0], o.at.getZ() - now[1]) < 40 && (!o.done || o.sub != null)) System.out.println("DEV espera de más: " + o.name + " en " + o.at.toShortString() + (o.placed ? ", colocado" : ", sin colocar") + (o.done ? ", ensamblado" : "") + "; " + Vehicles.why);
            now = null;
        }
        now = SEEN.values().stream().filter(o -> !o.done && !TRIED.contains(o)).findFirst().map(o -> { TRIED.add(o); return new int[]{o.at.getX() + o.s.w() / 2, o.at.getZ() + o.s.d() / 2, o.at.getY() + o.s.h() + 8}; }).orElseGet(stops::poll);
        if (now == null) { end(); return; }
        since = t;
        com.fallencities.DevHook.player(level, now[0] + .5, now[2] == 0 ? com.fallencities.plan.WorldPlan.of(level).t.near(now[0], now[1]) + 40 : now[2], now[1] + .5);
    }

    private static final Set<One> TRIED = new HashSet<>();

    /** Recién colocado: piezas que faltan respecto al esquema, apoyo de su capa más baja y bloques macizos pegados a sus costados. */
    private static void look(One o) throws Exception {
        Map<String, Integer> lost = new TreeMap<>(), hit = new TreeMap<>();
        var pal = o.s.tag().getList("palette", 10); int low = 99;
        Map<Long, Integer> under = new HashMap<>();
        for (var b : o.s.tag().getList("blocks", 10)) {
            CompoundTag c = (CompoundTag) b; var q = c.getList("pos", 3); String n = pal.getCompound(c.getInt("state")).getString("Name");
            if (n.endsWith("air")) continue;
            o.total++; low = Math.min(low, q.getInt(1));
            under.merge(BlockPos.asLong(q.getInt(0), 0, q.getInt(2)), q.getInt(1), Math::min);
            if (level.getBlockState(o.at.offset(q.getInt(0), q.getInt(1), q.getInt(2))).isAir()) { o.miss++; lost.merge(n, 1, Integer::sum); }
        }
        o.lost = o.miss == 0 ? "" : lost.toString(); o.gap = 99;
        for (var e : under.entrySet()) {
            BlockPos p = o.at.offset(BlockPos.getX(e.getKey()), e.getValue(), BlockPos.getZ(e.getKey())); int k = 0;
            while (k < 12 && level.getBlockState(p.below(k + 1)).getCollisionShape(level, p.below(k + 1)).isEmpty() && level.getBlockState(p.below(k + 1)).getFluidState().isEmpty()) k++;
            o.gap = Math.min(o.gap, k); if (e.getValue() == low) { o.base++; if (k == 0) o.floor++; }
        }
        for (int x = -1; x <= o.s.w(); x++) for (int z = -1; z <= o.s.d(); z++) if (x < 0 || z < 0 || x == o.s.w() || z == o.s.d()) for (int y = 1; y < o.s.h(); y++) {
            BlockPos p = o.at.offset(x, y, z); BlockState b = level.getBlockState(p);
            if (!b.getCollisionShape(level, p).isEmpty()) { o.near++; hit.merge(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath(), 1, Integer::sum); }
        }
        o.hits = hit.toString();
        if (shots > 0) {
            shots--; for (int x = o.at.getX() - 24 >> 4; x <= o.at.getX() + o.s.w() + 24 >> 4; x++) for (int z = o.at.getZ() - 24 >> 4; z <= o.at.getZ() + o.s.d() + 24 >> 4; z++) World.C.put(com.fallencities.util.Memo.key(x, z), level.getChunk(x, z));
            double far = Math.max(o.s.w(), o.s.d()) * .5 + 6, cx = o.at.getX() + o.s.w() / 2., cy = o.at.getY() + o.s.h() / 2., cz = o.at.getZ() + o.s.d() / 2.;
            World.shotAt(level, title + "_" + shots + "_" + o.name.replace('@', '-') + ".png", cx - far, cy + far * .6, cz - far, -45, 23, 75, com.fallencities.plan.WorldPlan.of(level)); World.C.clear();
        }
    }

    private static void end() {
        stops = null; TRIED.clear();
        int ok = 0, whole = 0, air = 0, tilt = 0; Map<String, Integer> why = new TreeMap<>();
        for (One o : SEEN.values()) {
            boolean good = o.ok && o.why.isEmpty(); if (good) ok++; if (o.placed && o.miss == 0) whole++;
            if (good && Math.abs(o.y1 - o.y0) > 1.2) air++; if (good && o.tilt > 15) tilt++;
            if (!o.done) o.why = o.placed ? "colocado y sin ensamblar a tiempo" : "sin colocar a tiempo";
            if (!o.why.isEmpty()) why.merge(o.why.replaceAll(", el último.*", "").replaceAll("\\d+ bloques", "bloques"), 1, Integer::sum);
            System.out.printf(Locale.ROOT, "DEV %scenso %s %s en %s: %s; faltan %d de %d %s; apoyo %d/%d hueco %d; pegados %d %s; sueltos %d; baja %.2f, se mueve %.1f, inclinado %.0f%n", good ? "" : "FALLO ", title, o.name, o.at.toShortString(), good ? "ensamblado" : o.why, o.miss, o.total, o.lost, o.floor, o.base, o.gap, o.near, o.hits, o.left, o.y0 - o.y1, o.far, o.tilt);
        }
        int none = 0; for (Prop p : plan) if (SEEN.values().stream().noneMatch(o -> Math.abs(o.at.getX() - p.x()) < 2 && Math.abs(o.at.getZ() - p.z()) < 2)) { none++; System.out.println("DEV FALLO censo " + title + " previsto y sin marcador: " + p.type() + " en " + p.x() + " " + p.y() + " " + p.z()); }
        System.out.println("DEV CENSO " + title + ": previstos " + plan.size() + ", marcadores " + SEEN.size() + ", sin marcador " + none + ", colocados " + SEEN.values().stream().filter(o -> o.placed).count() + ", ensamblados " + ok + ", con todas sus piezas " + whole + ", se mueven más de 1 en vertical " + air + ", inclinados " + tilt + ", fallos " + why);
    }

    /** Vehículos ya montados: posición x, y, z e inclinación en grados. */
    static Map<Object, double[]> poses(ServerLevel l) throws Throwable {
        var mh = MethodHandles.publicLookup();
        Class<?> K = Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer"), SK = Class.forName("dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer"), L = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel");
        Object c = mh.findStatic(K, "getContainer", MethodType.methodType(SK, ServerLevel.class)).invoke(l);
        Map<Object, double[]> m = new IdentityHashMap<>();
        if (c == null) return m;
        for (Object s : (List<?>) mh.findVirtual(SK, "getAllSubLevels", MethodType.methodType(List.class)).invoke(c)) {
            Object pose = L.getMethod("logicalPose").invoke(s);
            var p = (org.joml.Vector3dc) pose.getClass().getMethod("position").invoke(pose); var q = (org.joml.Quaterniondc) pose.getClass().getMethod("orientation").invoke(pose);
            m.put(s, new double[]{p.x(), p.y(), p.z(), Math.toDegrees(q.transform(new org.joml.Vector3d(0, 1, 0)).angle(new org.joml.Vector3d(0, 1, 0)))});
        }
        return m;
    }
}
