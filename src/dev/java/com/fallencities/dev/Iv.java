package com.fallencities.dev;

import com.fallencities.gen.IVGen;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Vehículos de Immersive Vehicles cargados. iv cuenta [prefijo] : cuántos, de qué, piezas, desplazamiento y duplicados. iv marca : planta una
 * columna de lana sobre cada uno (roja la proa) para verlos en las capturas, que no dibujan sus entidades. iv ve salida n [dist] : vista del
 * vehículo n de la última cuenta.
 */
final class Iv {
    private static final List<double[]> LAST = new ArrayList<>();

    private static Object field(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { } catch (Exception e) { throw new RuntimeException(e); }
        return null;
    }

    private static double num(Object o, String name) { return ((Number) field(o, name)).doubleValue(); }

    static void run(ServerLevel l, com.fallencities.plan.WorldPlan p, String[] a) throws Exception {
        if (a[1].equals("ve")) {
            int n = Integer.parseInt(a[3]);
            if (n >= LAST.size()) return;
            double[] v = LAST.get(n);
            double d = a.length > 4 ? Double.parseDouble(a[4]) : 14;
            World.shotAt(l, a[2], v[0] - d * .6, v[1] + d * .55, v[2] - d * .6, -45, 33, 70, p);
            return;
        }
        List<Entity> all = new ArrayList<>();
        for (Entity e : l.getAllEntities()) if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("mts:builder_existing")) all.add(e);
        all.sort(Comparator.<Entity>comparingDouble(e -> e.getX()).thenComparingDouble(e -> e.getZ()));
        Map<String, Integer> kinds = new TreeMap<>();
        List<String> spots = new ArrayList<>();
        int empty = 0, parts = 0, sunk = 0, close = 0, ticking = 0;
        double worstDrop = 0;
        LAST.clear();
        StringBuilder list = new StringBuilder();
        for (Entity e : all) {
            if (l.isPositionEntityTicking(e.blockPosition())) ticking++;
            Object v = field(e, "entity");
            if (v == null) { empty++; continue; }
            Object def = field(v, "definition"), pos = field(v, "position");
            String name = field(def, "packID") + ":" + field(def, "systemName");
            kinds.merge(name, 1, Integer::sum);
            int np = ((List<?>) field(v, "allParts")).size();
            parts += np;
            double x = num(pos, "x"), y = num(pos, "y"), z = num(pos, "z"), yaw = num(field(field(v, "orientation"), "angles"), "y");
            for (double[] o : LAST) if (Math.abs(o[0] - x) < 1 && Math.abs(o[2] - z) < 1) close++;
            LAST.add(new double[]{x, y, z, yaw});
            list.append(String.format(Locale.ROOT, "DEV iv %d %s en %.1f %.2f %.1f giro %.0f piezas %d%n", LAST.size() - 1, name, x, y, z, yaw, np));
        }
        System.out.println("DEV iv cuenta " + (a.length > 2 ? a[2] : "") + ": " + all.size() + " entidades (" + ticking + " en chunks activos, " + empty + " sin montar), " + parts + " piezas, "
                + close + " encima de otra; puestas al generar " + IVGen.PLACED.sum() + " en " + IVGen.NANOS.sum() / 1000000 + " ms");
        System.out.println("DEV iv clases " + kinds);
        System.out.println("DEV iv razones " + IVGen.reasons());
        System.out.println("DEV iv bloques puestos al generar " + com.fallencities.gen.IVProps.PLACED.sum());
        if (a[1].equals("cuenta") && list.length() > 0) System.out.print(list);
        if (a[1].equals("marca")) for (double[] v : LAST) {
            double t = Math.toRadians(v[3]);
            for (int k = -2; k <= 2; k++) {
                BlockPos at = BlockPos.containing(v[0] + Math.sin(t) * k, v[1] + 1, v[2] + Math.cos(t) * k);
                l.setBlock(at, (k == 2 ? net.minecraft.world.level.block.Blocks.RED_WOOL : net.minecraft.world.level.block.Blocks.YELLOW_WOOL).defaultBlockState(), 2);
            }
        }
    }
}
