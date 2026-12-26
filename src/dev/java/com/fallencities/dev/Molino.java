package com.fallencities.dev;

import com.fallencities.DevHook;
import com.fallencities.FCConfig;
import com.fallencities.build.Vox;
import com.simibubi.create.content.contraptions.bearing.BearingBlock;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.WindmillBearingBlockEntity;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Molinos que giran, sobre la estructura de hito: molino cerca u alto v | lista [corto] | aspas | coste | tiempo | si | no | para n | guarda. */
final class Molino {
    private static final Map<BlockPos, float[]> LAST = new HashMap<>();

    static void run(ServerLevel l, String[] a) {
        switch (a[1]) {
            case "cerca" -> { int[] q = Hito.s.world(Integer.parseInt(a[2]), Integer.parseInt(a[4])); DevHook.player(l, q[0] + .5, Hito.s.g + Double.parseDouble(a[3]), q[1] + .5); }
            case "lista" -> list(l, a.length > 2);
            case "tiempo" -> { double[] r = DevHook.rotors(); System.out.printf(Locale.ROOT, "DEV molino: tick medio %.3f ms; esperan %.0f, montados %.0f, gastado %.3f ms, peor pasada %.2f ms%n", l.getServer().getAverageTickTimeNanos() / 1e6, r[0], r[1], r[2], r[3]); }
            case "si", "no" -> FCConfig.ROTORS.set(a[1].equals("si"));
            case "para" -> { var b = all(l).get(Integer.parseInt(a[2])); b.disassemble(); System.out.println("DEV molino parado a mano " + b.getBlockPos().toShortString()); }
            case "coste" -> { // lo que tarda un tick de cada molino en marcha: su eje y su entidad
                var o = all(l); o.removeIf(b -> b.getMovedContraption() == null);
                for (int r = 0; r < 3; r++) {
                    long t = System.nanoTime();
                    for (int k = 0; k < 400; k++) for (var b : o) { b.tick(); b.getMovedContraption().tick(); }
                    System.out.printf(Locale.ROOT, "DEV molino coste: %d en marcha, %.4f ms por tick cada uno%n", o.size(), (System.nanoTime() - t) / 4e8 / Math.max(1, o.size()));
                }
            }
            case "aspas" -> { // cuatro rotores de Rotors.sails, uno hacia cada lado, 90 bloques sobre el centro del sitio
                int k = 0;
                for (Direction f : Direction.Plane.HORIZONTAL) {
                    Vox v = sails(f, 7);
                    int x0 = Hito.s.x - 45 + 24 * k++, y0 = Hito.s.g + 90, z0 = Hito.s.z;
                    for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) if (!v.empty(x, y, z)) l.setBlock(new BlockPos(x0 + x, y0 + y, z0 + z), v.get(x, y, z), 18);
                    BlockPos p = new BlockPos(x0 + 9, y0 + 9, z0 + 9);
                    l.getBlockEntity(p).loadWithComponents(v.tagAt(9, 9, 9), l.registryAccess());
                    DevHook.reload(l.getChunkAt(p));
                }
            }
            case "guarda" -> l.getServer().saveEverything(true, true, true);
            default -> System.out.println("DEV molino: cerca, lista, tiempo, si, no, para, guarda");
        }
    }

    static Vox sails(Direction f, int len) {
        Vox v = new Vox(19, 19, 19, 0);
        com.fallencities.Rotors.sails(v, 9, 9, 9, f, len, 4, 2, 20, "stripped_spruce_log", "white_wool");
        return v;
    }

    private static List<WindmillBearingBlockEntity> all(ServerLevel l) {
        List<WindmillBearingBlockEntity> o = new ArrayList<>();
        var s = Hito.s;
        for (int x = s.x0 - 16 >> 4; x <= s.x0 + s.sizeX() + 16 >> 4; x++) for (int z = s.z0 - 16 >> 4; z <= s.z0 + s.sizeZ() + 16 >> 4; z++) {
            var c = l.getChunkSource().getChunkNow(x, z);
            if (c != null) for (var b : c.getBlockEntities().values()) if (b instanceof WindmillBearingBlockEntity w) o.add(w);
        }
        o.sort(Comparator.comparing(b -> b.getBlockPos()));
        return o;
    }

    /** Ángulo y su cambio desde la última vez, y hacia dónde va la pala de arriba vista de frente: así se comprueba el sentido. */
    private static void list(ServerLevel l, boolean brief) {
        int n = 0, k = 0, turned = 0;
        for (var b : all(l)) {
            BlockPos p = b.getBlockPos();
            Direction f = b.getBlockState().getValue(BearingBlock.FACING);
            var e = b.getMovedContraption();
            String t = "DEV   " + k++ + " en " + p.toShortString() + " " + f;
            int left = 0;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-28, -28, -28), p.offset(28, 28, 28))) if (Math.abs((q.getX() - p.getX()) * f.getStepX() + (q.getZ() - p.getZ()) * f.getStepZ()) < 5 && l.isLoaded(q) && com.fallencities.build.B.key(l.getBlockState(q)).contains("sail")) left++;
            t += ", velas sueltas en el mundo " + left + ", marca " + b.getPersistentData().contains("fc_rotor");
            if (e != null && b.isRunning()) {
                n++;
                float now = b.getInterpolatedAngle(1); float[] was = LAST.get(p);
                long tick = l.getGameTime();
                if (was != null && was[0] != now) turned++;
                var c = (BearingContraption) e.getContraption();
                // un punto 10 bloques por encima del eje, y a dónde lo lleva girar lo que gira en un tick
                Vec3 top = new Vec3(0, 10, 0), go = VecTurn(top, f.getAxis(), b.getAngularSpeed()).subtract(top);
                Direction right = f.getCounterClockWise(); // la derecha de quien lo mira de frente
                double d = go.x * right.getStepX() + go.z * right.getStepZ();
                t += String.format(Locale.ROOT, "; gira: %d bloques, %d velas, %.1f rpm, ángulo %.1f (antes %.1f), %s visto de frente; entidad %s en %s", c.getBlocks().size(), c.getSailBlocks(), b.getGeneratedSpeed(), now, was == null ? 0 : was[0], d > 0 ? "horario" : "antihorario", e.isAlive() ? "viva" : "MUERTA", e.blockPosition().toShortString());
                LAST.put(p, new float[]{now, tick});
            } else t += "; quieto" + (b.getLastAssemblyException() == null ? "" : ", error: " + b.getLastAssemblyException().component.getString());
            if (!brief) System.out.println(t);
        }
        System.out.println("DEV molinos: " + k + " ejes, " + n + " montados, " + turned + " han girado desde la vez anterior");
    }

    private static Vec3 VecTurn(Vec3 v, Direction.Axis a, float deg) { return net.createmod.catnip.math.VecHelper.rotate(v, deg, a); }

    private Molino() {}
}
