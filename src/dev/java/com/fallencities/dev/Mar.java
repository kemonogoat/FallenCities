package com.fallencities.dev;

import com.fallencities.Struct;
import com.fallencities.build.*;
import com.fallencities.plan.*;
import java.io.File;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Comprueba que un volumen se recorre a pie y no tiene nada en el aire. Medidas del plano; alto, respecto a su suelo (en la petrolera, la superficie del mar). */
final class Mar {
    static final int M = 6;
    static Vox v;
    static boolean[] ok;
    /** Punto de partida de «pie»; null = desde el borde. */
    static int[] from;

    /**
     * Piezas de las estructuras grandes: clase de build/ con make(semilla, clima); SeaPods/TIPO/bocas («1010» = norte, este, sur, oeste);
     * Antennas/mast, /control o /0 a /2 (estado de la parabólica); SolarField/control, /battery o /inverter; Colosseum/arch.
     */
    private static boolean loose(String[] a) throws Exception {
        if (!Character.isLowerCase(a[2].charAt(1))) return false; // los tipos de Struct van en mayúsculas
        long seed = a.length > 3 ? Long.parseLong(a[3]) : 1, t0 = System.nanoTime(); Theme th = a.length > 4 ? Theme.valueOf(a[4]) : Theme.TEMPERATE;
        String[] p = a[2].split("/"); Vox q;
        if (p[0].equals("SeaPods")) { boolean[] b = new boolean[4]; for (int k = 0; k < 4; k++) b[k] = p[2].charAt(k) == '1'; q = SeaPods.make(SeaPods.Kind.valueOf(p[1]), b, seed, th); }
        else if (p[0].equals("Antennas") && p.length > 1) q = switch (p[1]) { case "mast" -> Antennas.mast(seed); case "control" -> Antennas.control(seed, th); default -> Antennas.dish(seed, th, Integer.parseInt(p[1]), 20, 50); };
        else if (p[0].equals("SolarField") && p.length > 1) q = p[1].equals("control") ? SolarField.control(seed, th) : SolarField.cabin(seed, p[1].equals("battery"));
        else if (p[0].equals("Buildings")) q = Buildings.make(p[1], Integer.parseInt(p[2]), Integer.parseInt(p[3]), p.length > 4 ? Integer.parseInt(p[4]) : 1, seed, .3, th); // Buildings/tipo/ancho/fondo[/plantas]
        else if (p[0].equals("Aspas")) q = Molino.sails(net.minecraft.core.Direction.valueOf(p[1]), 8);
        else if (p[0].equals("Turbine")) q = Turbine.make(seed, Turbine.State.valueOf(p[1]), 50, 24, Integer.parseInt(p[2]), th); // Turbine/estado/giro
        else if (p[0].equals("Colosseum") && p.length > 1) q = Colosseum.arch(seed);
        else q = (Vox) Class.forName("com.fallencities.build." + p[0]).getMethod("make", long.class, Theme.class).invoke(null, seed, th);
        long ms = (System.nanoTime() - t0) / 1000000;
        v = new Vox(q.sx + 2 * M, q.sy + 4, q.sz + 2 * M, q.g);
        if (!p[0].startsWith("Sea")) for (int y = 0; y <= v.g; y++) v.fill(0, y, 0, v.sx - 1, y, v.sz - 1, y == v.g ? "grass_block" : "stone");
        v.paste(q, M, 0, M); ok = null; from = null;
        System.out.println("DEV mar " + a[2] + " semilla " + seed + ": " + q.sx + "x" + q.sy + "x" + q.sz + ", " + (long) q.sx * q.sy * q.sz * 2 / 1048576 + " MB, " + ms + " ms");
        return true;
    }

    /** Lo que está bajo el agua: ninguna celda de aire ni bloque que no llene la suya puede tocar el exterior, que es lo no definido. */
    private static void dry(int max) {
        var l = new ArrayList<String>();
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            if (v.get(x, y, z) != null || y >= v.sy - 4) continue;
            for (Direction d : Direction.values()) { BlockState q = v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()); if (q != null && q.isAir()) { l.add(at(x, y, z)); break; } }
        }
        say("agua que toca aire", l, max);
    }

    /** Volumen de otra prueba, para mirarlo con las mismas órdenes. */
    static void set(Vox q) { v = q; ok = null; }

    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "busca" -> { // mar busca ESTADO : como «hito ir SEABASE», pero la primera entera (0), dañada (1) o en ruinas (2)
                for (int k = 0; k < 24; k++) {
                    var o = p.landmarks.nearest(Struct.SEABASE, (k % 5 - 2) * 9000, (k / 5 - 2) * 9000, 3);
                    if (o == null || SeaBase.state(o.seed) != Integer.parseInt(a[2])) continue;
                    Hito.s = o; System.out.println("DEV mar busca: " + o.x + " " + o.g + " " + o.z); return;
                }
                System.out.println("DEV mar busca: ninguna"); Hito.s = null;
            }
            case "vivo" -> { // mar vivo [jugador|vehiculo] : en la base elegida con «hito ir», estado, lava y magma ya con el mundo en marcha, y marcadores de vehículo; con jugador, deja uno de mentira en la dársena, y con vehiculo, junto al primero para que se ensamble
                var o = Hito.s; if (o == null) return;
                int lava = 0, cold = 0, magma = 0, up = 0, bubbles = 0, moving = 0; var where = new StringBuilder(); var c = new net.minecraft.core.BlockPos.MutableBlockPos();
                for (int x = o.x0; x < o.x0 + o.sizeX(); x++) for (int z = o.z0; z < o.z0 + o.sizeZ(); z++) for (int y = o.g - 34; y < o.sea; y++) {
                    BlockState b = l.getBlockState(c.set(x, y, z));
                    if (b.is(Blocks.MAGMA_BLOCK)) { magma++; if (l.getBlockState(c.move(0, 1, 0)).is(Blocks.WATER) && up++ % 12 == 0) { int[] q = o.local(x, z); where.append(' ').append(q[0]).append(',').append(y - o.g).append(',').append(q[1]); } }
                    else if (b.is(Blocks.BUBBLE_COLUMN)) bubbles++;
                    else if (b.is(Blocks.WATER) && !b.getFluidState().isSource()) moving++;
                    else if (b.is(Blocks.LAVA)) { lava++; for (Direction d : Direction.values()) { BlockState q = l.getBlockState(new net.minecraft.core.BlockPos(x, y, z).relative(d)); if (!q.is(Blocks.LAVA) && !SeaPods.full(q)) { if (cold++ % 12 == 0) { int[] n = o.local(x, z); where.append(" lava ").append(n[0]).append(',').append(y - o.g).append(',').append(n[1]).append(' ').append(B.key(q)); } break; } } }
                }
                System.out.println("DEV mar vivo: estado " + SeaBase.state(o.seed) + ", frente " + o.front + ", lava " + lava + " (sin encerrar " + cold + "), magma " + magma + " (con agua sola encima " + up + "), burbujas " + bubbles + ", agua en movimiento " + moving + where);
                for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.Marker.class, new net.minecraft.world.phys.AABB(o.x0, o.g - 40, o.z0, o.x0 + o.sizeX(), o.sea + 30, o.z0 + o.sizeZ()))) { int[] q = o.local(e.getBlockX(), e.getBlockZ()); System.out.println("DEV mar marcador " + e.getTags() + " en " + q[0] + "," + (e.getBlockY() - o.g) + "," + q[1]); if (a.length > 2 && a[2].equals("vehiculo")) { com.fallencities.DevHook.player(l, e.getX() + 1, e.getY() + 6, e.getZ() + 1); a = new String[]{"mar", "vivo"}; } }
                if (a.length > 2) com.fallencities.DevHook.player(l, o.x + .5, o.g + 1, o.z + .5);
            }
            case "suelto" -> { // mar suelto TIPO [semilla] [clima]
                if (loose(a)) return;
                Struct t = Struct.valueOf(a[2]); long seed = a.length > 3 ? Long.parseLong(a[3]) : 1; Theme th = a.length > 4 ? Theme.valueOf(a[4]) : Theme.TEMPERATE;
                long t0 = System.nanoTime(); int n = 1; long cells = 0;
                if (t == Struct.OIL_RIG) {
                    Vox q = OilRig.make(seed, th); cells = (long) q.sx * q.sy * q.sz;
                    v = new Vox(q.sx + 2 * M, q.sy + 4, q.sz + 2 * M, q.g); v.paste(q, M, 0, M);
                } else {
                    Big b = Big.loose(t, seed, .3, th); n = b.parts.size(); int lo = 0, hi = 4;
                    for (Big.Part o : b.parts) { Vox q = o.vox(); cells += (long) q.sx * q.sy * q.sz; lo = Math.min(lo, o.y - b.level - q.g); hi = Math.max(hi, o.y - b.level - q.g + q.sy); }
                    v = new Vox(b.x1 - b.x0 + 1, hi - lo + 4, b.z1 - b.z0 + 1, 2 - lo);
                    for (int y = 0; y <= v.g; y++) v.fill(0, y, 0, v.sx - 1, y, v.sz - 1, y == v.g ? "grass_block" : "stone");
                    for (Big.Part o : b.parts) v.paste(o.vox(), o.x0 - b.x0, o.y - b.level + v.g - o.vox().g, o.z0 - b.z0);
                }
                ok = null;
                System.out.println("DEV mar " + t + " semilla " + seed + ": " + n + " piezas, " + v.sx + "x" + v.sy + "x" + v.sz + ", " + cells * 2 / 1048576 + " MB, " + (System.nanoTime() - t0) / 1000000 + " ms");
            }
            case "foto" -> { // mar foto salida u alto v  u alto v [fov] [corte]
                double x = n(a[6]) - n(a[3]), y = n(a[4]) - n(a[7]), z = n(a[8]) - n(a[5]);
                int cut = a.length > 10 ? i(a[10]) + v.g : 9999;
                Shot.render((q, h, o) -> h >= cut ? null : v.get(q, h, o), new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{n(a[3]) + M + .5, n(a[4]) + v.g, n(a[5]) + M + .5}, Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? n(a[9]) : 75, 1100, 760, new File(a[2]));
            }
            case "estanco" -> dry(a.length > 2 ? i(a[2]) : 12);
            case "desde" -> { from = new int[]{i(a[2]) + M, i(a[3]) + v.g, i(a[4]) + M}; ok = null; } // mar desde u alto v: «pie» empieza a andar ahí
            case "pie" -> walk(a.length > 2 ? i(a[2]) : 12);
            case "capa" -> { // mar capa y...
                for (int k = 2; k < a.length; k++) { int y = i(a[k]) + v.g; System.out.println("CAPA y" + a[k]);
                    for (int z = 0; z < v.sz; z++) { var b = new StringBuilder("CAPA "); for (int x = 0; x < v.sx; x++) { BlockState q = v.get(x, y, z); b.append(q != null && q.is(Blocks.SPAWNER) ? 'S' : q != null && q.is(Blocks.BARREL) ? 'B' : Access.rail(q) ? '=' : q != null && step(q) ? '/' : ok != null && ok[Access.at(v, x, y, z)] ? '.' : Access.pass(v, x, y, z) ? !Access.pass(v, x, y - 1, z) ? 'o' : ' ' : '#'); } System.out.println(b); } }
            }
            default -> System.out.println("DEV mar: suelto, foto, pie, capa");
        }
    }

    private static boolean metal(BlockState s) { return s != null && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("catwalk_stairs"); }

    private static boolean step(BlockState s) { return metal(s) || s != null && s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.BOTTOM; }

    /** Hacia dónde sube: los peldaños de Create Deco miran hacia abajo. */
    private static Direction rise(BlockState s) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (B.set(s, "facing", d.getName()) == s) return metal(s) ? d.getOpposite() : d;
        return Direction.NORTH;
    }

    private static String at(int x, int y, int z) { return (x - M) + "," + (y - v.g) + "," + (z - M); }

    private static void say(String what, List<String> l, int max) { System.out.println("DEV pie: " + what + " " + l.size() + (l.isEmpty() ? "" : " " + l.subList(0, Math.min(max, l.size())))); }

    /**
     * ¿Se llega a todo desde el agua o la calle? Puestos de pie por alturas, barriles y zonas a las que no se llega, trozos que no tocan nada,
     * peldaños que no llevan a ningún sitio, barandillas atravesadas y bordes con caída sin barandilla.
     */
    private static void walk(int max) {
        ok = Access.reach(v);
        if (from != null) { ok = new boolean[ok.length]; var o = new ArrayDeque<int[]>(); o.add(from); ok[Access.at(v, from[0], from[1], from[2])] = true; Access.spread(v, o, ok, null); }
        var by = new TreeMap<Integer, int[]>(); var far = new ArrayList<String>(); var dead = new ArrayList<String>(); var cross = new ArrayList<String>(); var open = new ArrayList<String>();
        int sp = 0, all = 0; var rim = new TreeMap<Integer, Integer>();
        for (int y = 1; y < v.sy - 2; y++) for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) {
            BlockState q = v.get(x, y, z);
            if (q != null && q.is(Blocks.SPAWNER)) sp++;
            if (q != null && q.is(Blocks.BARREL)) {
                all++; boolean near = false;
                for (int dy = -2; dy <= 1; dy++) for (int e = -2; e <= 2; e++) for (int f = -2; f <= 2; f++) near |= v.in(x + e, y + dy, z + f) && ok[Access.at(v, x + e, y + dy, z + f)];
                if (!near) far.add(at(x, y, z));
            }
            boolean air = Access.pass(v, x, y + 1, z) && Access.pass(v, x, y + 2, z);
            if (step(q) && air && ok[Access.at(v, x, y + 1, z)]) { // un peldaño pisable sube a otro o a un suelo, y viene de otro o de un suelo
                Direction d = rise(q); int a = d.getStepX(), c = d.getStepZ();
                boolean up = !Access.pass(v, x + a, y, z + c) || step(v.get(x + a, y + 1, z + c)), low = !Access.pass(v, x - a, y - 1, z - c);
                if (!up || !low) dead.add(at(x, y, z));
            }
            if (Access.rail(q)) for (Direction d : Direction.Plane.HORIZONTAL) if (B.set(q, d.getName(), "true") == q && Access.pass(v, x + d.getStepX(), y, z + d.getStepZ()) && !Access.pass(v, x + d.getStepX(), y - 1, z + d.getStepZ())) { cross.add(at(x, y, z)); break; }
            boolean st = !Access.pass(v, x, y - 1, z) && Access.pass(v, x, y, z) && Access.pass(v, x, y + 1, z);
            if (!st) continue;
            boolean on = ok[Access.at(v, x, y, z)];
            int[] n = by.computeIfAbsent(y - v.g, k -> new int[2]); n[0]++; if (on) n[1]++;
            if (on) for (Direction d : Direction.Plane.HORIZONTAL) { if (Access.panel(v, x, y, z, d.getStepX(), d.getStepZ())) continue; int h = 0; while (h < 9 && y - h > 0 && Access.pass(v, x + d.getStepX(), y - h, z + d.getStepZ())) h++; if (h > 6 && Access.pass(v, x + d.getStepX(), y + 1, z + d.getStepZ()) && wide(x, y - 1, z, d)) { open.add(at(x, y, z)); rim.merge(y - v.g, 1, Integer::sum); break; } }
        }
        var b = new StringBuilder("DEV pie por alturas (se llega/hay):");
        for (var e : by.entrySet()) if (e.getValue()[0] >= 12) b.append(' ').append(e.getKey()).append(':').append(e.getValue()[1]).append('/').append(e.getValue()[0]);
        System.out.println(b);
        System.out.println("DEV pie: barriles " + all + ", generadores " + sp);
        say("barriles sin llegar", far, max); say("peldanos sin salida", dead, max); say("barandillas atravesadas", cross, max); say("bordes con caida sin barandilla", open, max); System.out.println("DEV pie: esos bordes por altura " + rim);
        // zonas aisladas
        boolean[] seen = ok.clone(); var lost = new ArrayList<String>();
        for (int y = 1; y < v.sy - 2; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            if (seen[Access.at(v, x, y, z)] || Access.pass(v, x, y - 1, z) || !Access.pass(v, x, y, z) || !Access.pass(v, x, y + 1, z)) continue;
            var q = new ArrayDeque<int[]>(); var g = new ArrayList<int[]>(); seen[Access.at(v, x, y, z)] = true; q.add(new int[]{x, y, z}); Access.spread(v, q, seen, g);
            boolean floor = false; for (int[] c : g) floor |= wide(c[0], c[1] - 1, c[2], Direction.NORTH) && wide(c[0], c[1] - 1, c[2], Direction.SOUTH);
            if (g.size() > 12 && floor) lost.add(String.format("%5d en %s", g.size(), at(x, y, z)));
        }
        lost.sort(Comparator.reverseOrder()); say("zonas aisladas", lost, max);
        // trozos sueltos: lo que no toca por una cara nada que llegue abajo
        boolean[] on = new boolean[v.sx * v.sy * v.sz]; var q = new ArrayDeque<int[]>(); var loose = new ArrayList<String>();
        for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (solid(x, 0, z)) { on[z * v.sx + x] = true; q.add(new int[]{x, 0, z}); }
        flood(q, on);
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (solid(x, y, z) && !on[(y * v.sz + z) * v.sx + x]) { on[(y * v.sz + z) * v.sx + x] = true; q.add(new int[]{x, y, z}); loose.add(flood(q, on) + " " + BuiltInRegistries.BLOCK.getKey(v.get(x, y, z).getBlock()).getPath() + " en " + at(x, y, z)); }
        say("trozos sueltos", loose, max);
    }

    /** ¿Es el borde de un suelo de verdad, y no lo alto de un tubo o de una viga? Tres de ancho y tres de fondo. */
    private static boolean wide(int x, int y, int z, Direction d) {
        for (int k = 0; k < 3; k++) for (int i = -1; i <= 1; i++) if (Access.pass(v, x - d.getStepX() * k + d.getStepZ() * i, y, z - d.getStepZ() * k + d.getStepX() * i)) return false;
        return true;
    }

    private static boolean solid(int x, int y, int z) { BlockState s = v.get(x, y, z); return s != null && !s.isAir() && !(s.getBlock() instanceof LiquidBlock); }

    private static int flood(ArrayDeque<int[]> q, boolean[] on) {
        int n = 0;
        while (!q.isEmpty()) { int[] c = q.poll(); n++; for (Direction d : Direction.values()) { int x = c[0] + d.getStepX(), y = c[1] + d.getStepY(), z = c[2] + d.getStepZ(); if (!v.in(x, y, z) || on[(y * v.sz + z) * v.sx + x] || !solid(x, y, z)) continue; on[(y * v.sz + z) * v.sx + x] = true; q.add(new int[]{x, y, z}); } }
        return n;
    }

    private static int i(String s) { return Integer.parseInt(s); }

    private static double n(String s) { return Double.parseDouble(s); }

    private Mar() {}
}
