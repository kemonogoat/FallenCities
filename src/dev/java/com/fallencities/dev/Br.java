package com.fallencities.dev;

import com.fallencities.BackroomsBlocks;
import com.fallencities.Struct;
import com.fallencities.plan.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/** Pruebas de las backrooms (tras "hito ir BACKROOMS" y "hito gen") y del sculk de las ciudades infectadas. */
final class Br {
    static void run(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        if (a[1].equals("sculk")) { sculk(m, l, p, a); return; }
        if (a[1].equals("choques")) { clash(p, Integer.parseInt(a[2])); return; }
        if (Hito.s == null || Hito.s.type != Struct.BACKROOMS) { System.out.println("DEV br: antes, hito ir BACKROOMS"); return; }
        Backrooms b = Backrooms.of(Hito.s);
        BlockPos at = b.arrival();
        int n = Backrooms.SIZE;
        switch (a[1]) {
            case "que" -> {
                boolean[] seen = new boolean[n * n];
                Deque<int[]> q = new ArrayDeque<>(List.of(new int[]{at.getX() - b.x0, at.getZ() - b.z0}));
                seen[q.peek()[1] * n + q.peek()[0]] = true;
                int reach = 0, free = 0;
                while (!q.isEmpty()) {
                    int[] c = q.poll(); reach++;
                    for (int k = 0; k < 4; k++) { int x = c[0] + (k == 0 ? 1 : k == 1 ? -1 : 0), z = c[1] + (k == 2 ? 1 : k == 3 ? -1 : 0); if (x >= 0 && z >= 0 && x < n && z < n && !seen[z * n + x] && b.at(x, z) != Backrooms.WALL) { seen[z * n + x] = true; q.add(new int[]{x, z}); } }
                }
                for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) if (b.at(x, z) != Backrooms.WALL) free++;
                System.out.println("DEV br moqueta en y=" + b.y + ", llegada " + at.toShortString() + ", terreno encima " + Hito.s.g + "; libres " + free + " de " + n * n + ", se llega a " + reach);
            }
            case "mapa" -> { // br mapa salida
                var im = new java.awt.image.BufferedImage(4 * n, 4 * n, 1);
                for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
                    BlockState c = l.getBlockState(new BlockPos(b.x0 + x, b.y + Backrooms.HEIGHT + 1, b.z0 + z));
                    int col = b.at(x, z) == Backrooms.WALL ? 0x403820 : b.at(x, z) == Backrooms.LINTEL ? 0x8a7a44 : c.is(BackroomsBlocks.LIGHT.get()) ? 0xffffff : c.is(BackroomsBlocks.LIGHT_OFF.get()) ? 0x777777 : 0xc7b55e;
                    for (int i = 0; i < 16; i++) im.setRGB(x * 4 + i % 4, z * 4 + i / 4, col);
                }
                ImageIO.write(im, "png", new java.io.File(a[2]));
            }
            case "ver" -> { // br ver salida dx alto dz  dx alto dz [fov]: relativo a la llegada y a la moqueta
                double[] c = {at.getX() + .5 + Double.parseDouble(a[3]), b.y + Double.parseDouble(a[4]), at.getZ() + .5 + Double.parseDouble(a[5])};
                double x = at.getX() + .5 + Double.parseDouble(a[6]) - c[0], y = c[1] - b.y - Double.parseDouble(a[7]), z = at.getZ() + .5 + Double.parseDouble(a[8]) - c[2];
                World.shotAt(l, a[2], c[0], c[1], c[2], Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? Double.parseDouble(a[9]) : 80, p);
            }
            case "comprobar" -> { // cerrada, sin nada suyo por encima, sin sitio donde aparezcan mobs y con su luz
                var where = new StringBuilder();
                int open = 0, above = 0, dark = 0, spawn = 0, floor = 0;
                Map<String, Integer> k = new TreeMap<>();
                var q = new BlockPos.MutableBlockPos();
                int top = b.y + Backrooms.HEIGHT + 1;
                for (int x = -2; x < n + 2; x++) for (int z = -2; z < n + 2; z++) {
                    for (int y = top + 3; y < l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, b.x0 + x, b.z0 + z); y++) if (l.getBlockState(q.set(b.x0 + x, y, b.z0 + z)).getBlock().getDescriptionId().contains("backrooms")) above++;
                    for (int y = b.y - 2; y <= top + 2; y++) {
                        BlockState s = l.getBlockState(q.set(b.x0 + x, y, b.z0 + z));
                        boolean in = x >= 0 && z >= 0 && x < n && z < n && y >= b.y && y <= top;
                        if (!in && !s.blocksMotion() && ++open <= 5) where.append(' ').append(com.fallencities.build.B.key(s)).append('@').append(x).append(',').append(y - b.y).append(',').append(z);
                        if (in) k.merge(com.fallencities.build.B.key(s), 1, Integer::sum);
                    }
                    if (x >= 0 && z >= 0 && x < n && z < n && b.at(x, z) == Backrooms.FLOOR) {
                        floor++;
                        if (l.getBrightness(LightLayer.BLOCK, q.set(b.x0 + x, b.y + 1, b.z0 + z)) == 0) dark++;
                        if (l.getBlockState(q.set(b.x0 + x, b.y, b.z0 + z)).isValidSpawn(l, q, net.minecraft.world.entity.EntityType.ZOMBIE)) spawn++;
                    }
                }
                System.out.println("DEV br comprobar: huecos en la roca de alrededor " + open + where + ", bloques propios por encima " + above + ", suelo " + floor + " (a oscuras " + dark + ", donde podría aparecer un mob " + spawn + "); dentro " + k);
                var e = l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new net.minecraft.world.phys.AABB(b.x0, b.y, b.z0, b.x0 + n, top, b.z0 + n));
                System.out.println("DEV br mobs dentro: " + e.size());
            }
            default -> System.out.println("DEV br: que, mapa, ver, comprobar, sculk, choques");
        }
    }

    /** br choques n: las backrooms y ciudades subterráneas de n celdas a la redonda, contra lo demás que se entierra. Todo debe dar 0. */
    private static void clash(WorldPlan p, int n) {
        for (Struct t : new Struct[]{Struct.BACKROOMS, Struct.UNDERCITY}) {
            int all = 0, lo = 999, hi = -999, mines = 0;
            Map<String, Integer> k = new TreeMap<>();
            for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                Landmarks.Spot s = p.landmarks.at(t, i, j);
                if (s == null) continue;
                all++;
                int[] b = s.box(-64);
                lo = Math.min(lo, b[1]); hi = Math.max(hi, b[4]);
                int r = (b[3] - b[0]) / 2;
                if (p.inCity(s.x, s.z, r)) k.merge("ciudad", 1, Integer::sum);
                if (p.plants.near(s.x, s.z, r)) k.merge("central", 1, Integer::sum);
                for (Quarry q : p.quarries.near(s.x, s.z, r + 200)) if (s.dist(q.x, q.z) < q.reach()) k.merge("mina abierta", 1, Integer::sum);
                for (Mineshafts.Mine q : p.mineshafts.near(s.x, s.z, r + 500)) { mines++; if (hits(q.layout(), b)) k.merge("mina", 1, Integer::sum); }
                for (int x = b[0]; x <= b[3]; x += 20) for (int z = b[2]; z <= b[5]; z += 20) { var q = p.bunkers.near(x, z); if (q != null && s.dist(q.x, q.z) < 60) { k.merge("refugio", 1, Integer::sum); x = b[3]; break; } }
                for (Struct o : Struct.values()) if (o.place != null && (o.place == Struct.Place.UNDER || o == Struct.ABYSS) && o != t) { Landmarks.Spot q = p.landmarks.touching(o, s.x, s.z, r); if (q != null) k.merge(o.key, 1, Integer::sum); }
            }
            System.out.println("DEV br choques " + t + ": " + all + " en " + 4 * n * n + " celdas, de y=" + lo + " a " + hi + "; minas a menos de 500: " + mines + "; pisan " + k);
        }
    }

    /** Alguna sala, galería, pozo o tramo de gruta de la mina entra en esa caja, con 3 bloques de roca de margen. */
    private static boolean hits(Mineshafts.Layout m, int[] b) {
        List<Mineshafts.Box> l = new ArrayList<>();
        for (var o : m.rooms) l.add(o.box());
        for (var o : m.galleries) l.add(o.box());
        for (var o : m.shafts) l.add(o.box());
        for (var o : m.cave) l.add(new Mineshafts.Box(o.x() - 4, o.y() - 2, o.z() - 4, o.x() + 4, o.y() + 8, o.z() + 4));
        for (var o : l) if (o.x1() + 3 >= b[0] && o.x0() - 3 <= b[3] && o.y1() + 3 >= b[1] && o.y0() - 3 <= b[4] && o.z1() + 3 >= b[2] && o.z0() - 3 <= b[5]) return true;
        return false;
    }

    /** br sculk prefijo [x z] [radio en chunks]: la ciudad infectada más cercana, dos focos generados y vistos. */
    private static void sculk(MinecraftServer m, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        long t = System.nanoTime();
        City c = Infection.nearest(p, a.length > 4 ? Integer.parseInt(a[3]) : 0, a.length > 4 ? Integer.parseInt(a[4]) : 0, 20);
        if (c == null) { System.out.println("DEV br sculk: ninguna"); return; }
        List<int[]> f = Infection.foci(p, c);
        World.city = c;
        double cover = 0, in = 0;
        for (int x = c.cx - c.R; x < c.cx + c.R; x += 4) for (int z = c.cz - c.R; z < c.cz + c.R; z += 4) if (c.dist(x, z) < 1) { in++; for (int[] o : f) if (Math.hypot(x - o[0], z - o[1]) < o[2]) { cover++; break; } }
        System.out.println("DEV br sculk: " + c.name + " en " + c.cx + " " + c.cz + " R" + c.R + ", " + f.size() + " focos que cubren el " + Math.round(100 * cover / in) + " % en " + (System.nanoTime() - t) / 1000000 + " ms");
        for (int k = 0; k < 2; k++) {
            int[] o = f.get(k);
            World.run(m, new String[]{"gen", "" + o[0], "" + o[1], a.length > 5 ? a[5] : "6"});
            int y = (int) c.surf(o[0], o[1]);
            World.shotAt(l, a[2] + k + "_alto.png", o[0] - 62, y + 70, o[1] - 62, -45, 42, 75, p);
            World.shotAt(l, a[2] + k + "_calle.png", o[0] - 22, y + 9, o[1] - 22, -45, 14, 85, p);
            Map<String, Integer> n = new TreeMap<>();
            var q = new BlockPos.MutableBlockPos();
            for (int x = o[0] - 64; x < o[0] + 64; x++) for (int z = o[1] - 64; z < o[1] + 64; z++) {
                var ch = World.C.get(com.fallencities.util.Memo.key(x >> 4, z >> 4));
                if (ch == null) continue;
                for (int h = y - 24; h < y + 120; h++) { BlockState s = ch.getBlockState(q.set(x, h, z)); if (s.getBlock().getDescriptionId().contains("sculk")) n.merge(com.fallencities.build.B.key(s), 1, Integer::sum); }
            }
            System.out.println("DEV br sculk foco " + k + " (" + o[2] + " de radio) en 128x128: " + n + "; sculk " + Infection.NANOS.sumThenReset() / 1000000 + " ms en " + Infection.CHUNKS.sumThenReset() + " chunks");
        }
    }
}
