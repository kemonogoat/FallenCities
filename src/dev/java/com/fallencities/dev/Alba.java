package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.gen.TokyoCity;
import com.fallencities.plan.Tokyo;
import com.fallencities.plan.WorldPlan;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Pruebas de la ciudad de la meseta. Con tools/suelto.sh, «clase com.fallencities.dev.Alba» deja una muestra de sus edificios para mirarla con las órdenes «mar». */
public final class Alba {
    public static void go() {
        int M = Mar.M;
        Vox v = new Vox(200, 200, 60, 0);
        v.fill(0, 0, 0, v.sx - 1, 0, v.sz - 1, "smooth_stone");
        var k = TokyoCityPlan.Kind.class;
        int[][] q = { // tipo, ancho, fondo, plantas, variante, x
                {0, 19, 19, 14, 0, 2}, {1, 15, 15, 7, 1, 26}, {2, 15, 15, 8, 0, 46}, {3, 9, 9, 2, 0, 66}, {4, 21, 15, 1, 0, 80}, {5, 15, 15, 1, 0, 108}, {6, 25, 25, 24, 0, 128}, {0, 13, 13, 9, 2, 160} };
        for (int[] a : q) {
            var b = new TokyoCityPlan.Bld(TokyoCityPlan.Kind.values()[a[0]], 0, 0, a[1], a[2], a[3], a[4]);
            long t0 = System.nanoTime();
            var p = TokyoCityBuild.make(b, 1);
            System.out.println("DEV alba " + b.kind() + " " + p.v().sx + "x" + p.v().sy + "x" + p.v().sz + " en x=" + a[5] + " barriles " + p.barrels().size() + " " + (System.nanoTime() - t0) / 1000000 + " ms");
            v.paste(p.v(), a[5], 0, 12);
        }
        Mar.set(v);
    }

    /**
     * En el mundo, medidas respecto al centro y a la calle: alba info | gen r | ver salida du dy dv  hacia du dy dv [fov]
     * | jugador tipo k | giro tipo k (cuánto gira lo de esa nave o mástil).
     */
    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        Tokyo t = p.tokyo();
        if (t == null) { System.out.println("DEV alba: no hay ciudad de la meseta"); return; }
        TokyoCityPlan plan = TokyoCityPlan.of(t);
        switch (a[1]) {
            case "info" -> {
                System.out.println("DEV alba centro " + t.x + " " + t.z + " calle " + t.top + " terreno " + t.ground + " colgantes " + t.hanging().size());
                var n = new TreeMap<String, Integer>();
                for (var b : plan.all) n.merge(b.kind().name(), 1, Integer::sum);
                System.out.println("DEV alba edificios " + n);
                for (var b : plan.all) if (b.kind() == TokyoCityPlan.Kind.SPIRE || b.kind() == TokyoCityPlan.Kind.MAST || b.kind() == TokyoCityPlan.Kind.HALL)
                    System.out.println("DEV alba " + b.kind() + " en " + (b.x0() + b.w() / 2 - t.x) + " " + (b.z0() + b.d() / 2 - t.z) + " plantas " + b.floors() + " variante " + b.variant());
            }
            case "gen" -> {
                TokyoCity.NANOS.reset(); TokyoCity.CHUNKS.reset();
                World.run(s, new String[]{"gen", "" + t.x, "" + t.z, a[2]});
                long q = Math.max(1, TokyoCity.CHUNKS.sum());
                System.out.println("DEV alba: " + q + " chunks con ciudad, " + String.format(Locale.ROOT, "%.2f", TokyoCity.NANOS.sum() / 1e6 / q) + " ms cada uno");
            }
            case "ver" -> {
                double x = t.x + d(a[3]) + .5, y = t.top + d(a[4]), z = t.z + d(a[5]) + .5;
                double dx = t.x + d(a[6]) + .5 - x, dy = t.top + d(a[7]) - y, dz = t.z + d(a[8]) + .5 - z;
                World.shotAt(l, a[2], x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(-dy, Math.hypot(dx, dz))), a.length > 9 ? d(a[9]) : 70, p);
            }
            case "jugador" -> {
                var b = pick(plan, a[2], a.length > 3 ? Integer.parseInt(a[3]) : 0);
                com.fallencities.DevHook.player(l, b.x0() + b.w() / 2 + .5, t.top + 2, b.z0() + b.d() / 2 + .5);
            }
            case "giro" -> {
                var b = pick(plan, a[2], a.length > 3 ? Integer.parseInt(a[3]) : 0);
                var turns = new TreeMap<String, int[]>();
                var c = new net.minecraft.core.BlockPos.MutableBlockPos();
                for (int x = b.x0(); x < b.x0() + b.w(); x++) for (int z = b.z0(); z < b.z0() + b.d(); z++) for (int y = t.top; y < t.top + 80; y++)
                    if (l.getBlockEntity(c.set(x, y, z)) instanceof KineticBlockEntity k) {
                        int[] q = turns.computeIfAbsent(l.getBlockState(c).getBlock().getDescriptionId(), o -> new int[3]);
                        q[0]++; if (k.getSpeed() != 0) q[1]++; q[2] = Math.max(q[2], (int) Math.abs(k.getSpeed()));
                    }
                for (var e : turns.entrySet()) System.out.println("DEV alba giro " + b.kind() + " " + e.getKey() + ": " + e.getValue()[1] + " de " + e.getValue()[0] + " giran, hasta " + e.getValue()[2] + " rpm");
            }
            case "luz" -> { // dónde podría aparecer un monstruo: suelo válido, hueco y luz de bloque 0, dentro de lo generado
                var where = new TreeMap<String, Integer>();
                var sample = new ArrayList<String>();
                var c = new net.minecraft.core.BlockPos.MutableBlockPos();
                int dark = 0, seen = 0;
                for (var ch : World.C.values()) for (int x = ch.getPos().getMinBlockX(); x <= ch.getPos().getMaxBlockX(); x++) for (int z = ch.getPos().getMinBlockZ(); z <= ch.getPos().getMaxBlockZ(); z++) {
                    if (t.dist(x, z) > Tokyo.R - 3) continue;
                    for (int y = t.top + 1; y < l.getMaxBuildHeight() - 2; y++) {
                        var under = l.getBlockState(c.set(x, y - 1, z));
                        if (under.isAir() || !under.isValidSpawn(l, c, net.minecraft.world.entity.EntityType.ZOMBIE)) continue;
                        var at = l.getBlockState(c.set(x, y, z));
                        if (!at.getCollisionShape(l, c).isEmpty() || !at.getFluidState().isEmpty() || !l.getBlockState(c.set(x, y + 1, z)).getCollisionShape(l, c).isEmpty()) continue;
                        seen++;
                        if (l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, c.set(x, y, z)) > 0) continue;
                        dark++;
                        byte code = plan.at(x - t.x, z - t.z);
                        where.merge("plano " + code + (y > t.top + 3 ? " arriba" : " a ras"), 1, Integer::sum);
                        if (sample.size() < 12 && dark % 7 == 1) sample.add((x - t.x) + "," + (y - t.top) + "," + (z - t.z) + " " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(under.getBlock()).getPath() + "/" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(at.getBlock()).getPath() + " plano " + code + of(plan, x, y - t.top, z));
                    }
                }
                System.out.println("DEV alba luz: " + dark + " sitios a oscuras de " + seen + " " + where + " p. ej. " + sample);
            }
            default -> System.out.println("DEV alba: info, gen, ver, jugador, giro, luz");
        }
    }

    private static TokyoCityPlan.Bld pick(TokyoCityPlan plan, String kind, int k) {
        for (var b : plan.all) if (b.kind().name().equals(kind) && k-- == 0) return b;
        throw new IllegalArgumentException("no hay " + kind);
    }

    /** De qué edificio es un sitio, y dónde dentro de él. */
    private static String of(TokyoCityPlan plan, int x, int y, int z) {
        for (var b : plan.all) if (x >= b.x0() && x < b.x0() + b.w() && z >= b.z0() && z < b.z0() + b.d())
            return " " + b.kind() + " " + b.w() + "x" + b.d() + "x" + b.floors() + "v" + b.variant() + " en " + (x - b.x0()) + "," + y + "," + (z - b.z0());
        return "";
    }

    private static double d(String s) { return Double.parseDouble(s); }

    private Alba() {}
}
