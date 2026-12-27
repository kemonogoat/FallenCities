package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Pruebas de lo que hay en el mar y la costa: volúmenes sueltos sin generar mundo y recorridos a pie. */
final class Costa {
    private static Vox v;
    /** Capa del volumen a la que llega el agua por fuera. */
    private static int water;

    static void run(ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "vol" -> { // costa vol PIEZA semilla: construye ese volumen
                long s = Long.parseLong(a[3]), t = System.nanoTime(); Theme th = Theme.TEMPERATE;
                switch (a[2]) {
                    case "isla" -> { v = Liberty.island(s, th); water = -2; }
                    case "estatua" -> { v = Liberty.statue(s, th); water = -99; }
                    case "carguero" -> { v = Ship.cargo(s, th); water = Ship.DRAFT - 1; }
                    case "hundido" -> { v = Ship.wreck(s, th); water = Ship.WSINK; }
                    case "pesquero" -> { v = Ship.trawler(s, th); water = Ship.SDRAFT - 1; }
                    case "remolcador" -> { v = Ship.tug(s, th); water = Ship.SDRAFT - 1; }
                    case "petrolero" -> { v = Ship.tanker(s, th); water = Ship.DRAFT - 1; }
                    case "ferri" -> { v = Ship.ferry(s, th); water = Ship.FDRAFT - 1; }
                    case "velero" -> { v = Ship.sailer(s, th); water = Ship.VDRAFT - 1; }
                    case "encallado" -> { v = Ship.aground(s, th); water = Ship.SDRAFT + 1; }
                    case "grua" -> { v = Port.crane(s, th, true); water = -1; }
                    case "caida" -> { v = Port.fallen(s, th); water = -1; }
                    case "patio" -> { v = Port.yard(s, th); water = -1; }
                    case "faro" -> { v = Port.lighthouse(s, th); water = -1; }
                    case "control" -> { v = Port.control(s, th); water = -1; }
                    default -> { System.out.println("DEV costa: no hay " + a[2]); return; }
                }
                System.out.println("DEV volumen " + a[2] + " " + v.sx + "x" + v.sy + "x" + v.sz + " en " + (System.nanoTime() - t) / 1000000 + " ms");
            }
            case "ver" -> { // costa ver salida x y z  x y z [fov]
                double[] c = new double[6]; for (int k = 0; k < 6; k++) c[k] = Double.parseDouble(a[3 + k]) + (k % 3 == 1 ? 0 : .5);
                double dx = c[3] - c[0], dy = c[1] - c[4], dz = c[5] - c[2]; Vox q = v; int w = water;
                Shot.Grid g = (x, y, z) -> { BlockState b = q.get(x, y, z); return b == null ? y <= w ? Blocks.WATER.defaultBlockState() : null : b.isAir() ? null : b; };
                Shot.render(g, new int[]{-30, -4, -30}, new int[]{q.sx + 30, q.sy + 1, q.sz + 30}, new double[]{c[0], c[1], c[2]}, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), a.length > 9 ? Double.parseDouble(a[9]) : 75, 900, 560, new java.io.File(a[2]));
            }
            case "pie" -> walk(v, "volumen", pts(a, 2, null), 0); // costa pie x y z  x y z ...: del primer punto a los demás, en el volumen
            case "anda" -> { // costa anda u alto v  u alto v ...: lo mismo en el mundo generado, sobre el plano de la elegida con hito ir
                Landmarks.Spot s = Hito.s; int m = 80, y0 = s.g - 40; Vox q = new Vox(s.sizeX() + 2 * m, 170, s.sizeZ() + 2 * m, 0); BlockPos.MutableBlockPos o = new BlockPos.MutableBlockPos();
                for (int x = 0; x < q.sx; x++) for (int z = 0; z < q.sz; z++) for (int y = 0; y < q.sy; y++) q.set(x, y, z, l.getBlockState(o.set(s.x0 - m + x, y0 + y, s.z0 - m + z)));
                List<int[]> t = pts(a, 2, s); for (int[] k : t) { k[0] += m; k[1] += 40; k[2] += m; }
                walk(q, "mundo", t, 0);
            }
            case "seco" -> { // costa seco u alto v  u alto v: agua dentro de esa caja del plano
                Landmarks.Spot s = Hito.s; List<int[]> t = pts(a, 2, s); int n = 0; int[] c = t.get(0), d = t.get(1); String at = "";
                for (int x = Math.min(c[0], d[0]); x <= Math.max(c[0], d[0]); x++) for (int z = Math.min(c[2], d[2]); z <= Math.max(c[2], d[2]); z++) for (int y = c[1]; y <= d[1]; y++)
                    if (!l.getFluidState(new BlockPos(s.x0 + x, s.g + y, s.z0 + z)).isEmpty() && n++ < 3) at += " " + (s.x0 + x) + "," + (s.g + y) + "," + (s.z0 + z);
                System.out.println("DEV agua en la caja: " + n + at);
            }
        }
    }

    private static List<int[]> pts(String[] a, int k, Landmarks.Spot s) {
        List<int[]> t = new ArrayList<>();
        for (; k + 2 < a.length; k += 3) { int[] q = {Integer.parseInt(a[k]), Integer.parseInt(a[k + 1]), Integer.parseInt(a[k + 2])}; if (s != null) { int[] w = s.world(q[0], q[2]); q[0] = w[0] - s.x0; q[2] = w[1] - s.z0; } t.add(q); }
        return t;
    }

    private static void walk(Vox v, String what, List<int[]> t, int slack) {
        ArrayDeque<int[]> q = new ArrayDeque<>(); boolean[] ok = new boolean[(v.sx + 2) * (v.sz + 2) * (v.sy + 2)]; List<int[]> seen = new ArrayList<>(); int[] c = t.get(0);
        for (int y = c[1] + 1; y >= c[1] - 3 && q.isEmpty(); y--) if (Access.pass(v, c[0], y, c[2]) && Access.pass(v, c[0], y + 1, c[2]) && !Access.pass(v, c[0], y - 1, c[2])) { int[] o = {c[0], y, c[2]}; q.add(o); ok[Access.at(v, o[0], o[1], o[2])] = true; }
        if (q.isEmpty()) System.out.println("DEV a pie: el punto de salida no sirve");
        Access.spread(v, q, ok, seen);
        StringBuilder b = new StringBuilder("DEV a pie (" + what + ", " + seen.size() + " sitios):"); int top = 0; for (int[] s : seen) top = Math.max(top, s[1]);
        for (int k = 1; k < t.size(); k++) { boolean any = false; int[] w = t.get(k); for (int[] s : seen) any |= Math.abs(s[0] - w[0]) <= 2 && Math.abs(s[2] - w[2]) <= 2 && Math.abs(s[1] - w[1]) <= 1; b.append(' ').append(k).append(any ? " si" : " NO"); }
        System.out.println(b + "; lo más alto " + top);
    }
}
