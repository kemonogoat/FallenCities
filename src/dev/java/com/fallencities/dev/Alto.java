package com.fallencities.dev;

import com.fallencities.FCConfig;
import com.fallencities.build.*;
import com.fallencities.gen.HoldGen;
import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Azoteas ocupadas, pozos sin fondo, minas con gente y giros de bloques. */
final class Alto {
    private static List<Hold> roofs = List.of();
    private static final Map<Long, BlockState> BEFORE = new HashMap<>();

    static void run(MinecraftServer s, ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[0]) {
            // campamentos x z : las de la metrópolis más cercana y si cabe el campamento; genera la k-ésima y la fotografía con «azotea salida k»
            case "campamentos" -> {
                Site q = p.nearest(Integer.parseInt(a[1]), Integer.parseInt(a[2]), 6, WorldPlan.Kind.METROPOLIS);
                City c = p.cityAt(q);
                int most = 0; for (Lot o : c.lots) most = Math.max(most, o.height);
                roofs = Hold.roofs(c);
                System.out.println("DEV azoteas de " + c.name + " " + c.cx + " " + c.cz + ": " + roofs.size() + ", el más alto " + most + " plantas");
                for (Hold h : roofs) { int[] o = HoldGen.height(h); System.out.println("DEV   " + h.lot.type + " " + h.lot.height + " plantas en " + h.lot.x0 + " " + h.lot.z0 + ": " + (o == null ? "SIN SITIO" : o[0] + " bloques sobre la calle, " + o[1] + " personas")); }
            }
            case "azotea" -> {
                int k = Integer.parseInt(a[2]);
                Hold h = roofs.stream().filter(o -> HoldGen.height(o) != null).skip(k).findFirst().orElse(null);
                if (h == null) { System.out.println("DEV sin azotea " + k); return; }
                int x = (h.lot.x0 + h.lot.x1) / 2, z = (h.lot.z0 + h.lot.z1) / 2, y = h.lot.level + HoldGen.height(h)[0], r = Math.max(h.lot.x1 - h.lot.x0, h.lot.z1 - h.lot.z0);
                World.C.clear(); World.run(s, new String[]{"gen", "" + x, "" + z, "5"});
                double d = r * .75 + 8, e = r * .5 + 6;
                World.shotAt(l, a[1] + "_0.png", x + d, y + e, z + d, 135, Math.toDegrees(Math.atan2(e, d * 1.42)), 70, p);
                World.shotAt(l, a[1] + "_1.png", x - d, y + e, z - d, -45, Math.toDegrees(Math.atan2(e, d * 1.42)), 70, p);
                if (a.length > 3) com.fallencities.DevHook.player(l, x, y + 12, z);
            }
            // gente [radio] : mobs alrededor del jugador, por tipo
            case "gente" -> {
                var pl = l.players().get(0); Map<String, Integer> n = new TreeMap<>(); double low = 999, high = -999;
                for (var m : l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, pl.getBoundingBox().inflate(a.length > 1 ? Integer.parseInt(a[1]) : 60))) { n.merge(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString(), 1, Integer::sum); low = Math.min(low, m.getY()); high = Math.max(high, m.getY()); }
                System.out.println("DEV gente junto a " + pl.blockPosition().toShortString() + ": " + n + " entre y=" + (int) low + " e y=" + (int) high);
            }
            // ocupadas 0..1 : proporción de minas con gente, antes de situarlas
            case "ocupadas" -> FCConfig.MINE_BANDITS.set(Double.parseDouble(a[1]));
            // fondo : el pozo elegido con «hito ir ABYSS» y ya generado: que el hueco esté vacío hasta el final, sin agua y con suelo en la rampa
            case "fondo" -> {
                var o = Hito.s; int solid = 0, wet = 0, bed = 0, cols = 0, near = 0; Map<String, Integer> what = new TreeMap<>();
                for (int u = 0; u < o.W; u++) for (int v = 0; v < o.D; v++) {
                    int[] q = o.world(u, v); double r = Abyss.radius(u, v);
                    LevelChunk c = l.getChunk(q[0] >> 4, q[1] >> 4);
                    if (r < Abyss.R) cols++;
                    for (int y = l.getMinBuildHeight(); y < o.g + 1; y++) {
                        BlockState b = c.getBlockState(new BlockPos(q[0], y, q[1]));
                        if (r < Abyss.R) { if (!b.isAir()) { if (y == l.getMinBuildHeight()) bed++; else { solid++; what.merge(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath(), 1, Integer::sum); } } if (!b.getFluidState().isEmpty()) wet++; }
                        else if (r < Abyss.OUT + 1 && !b.getFluidState().isEmpty()) near++;
                    }
                }
                System.out.println("DEV pozo sin fondo: " + cols + " columnas, lecho sin quitar " + bed + ", bloques dentro " + solid + " " + what + ", líquido dentro " + wet + " y en la rampa " + near + "; en el centro se cae hasta y=" + l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, o.x, o.z));
            }
            // rampa : si se llega andando desde la entrada hasta el final de la rampa, y a cuántos barriles y spawners
            case "rampa" -> { for (int k = 1; k < 5; k++) {
                int g = 120 + k * 7; Vox v = Abyss.make(k * 977L, g); boolean[] ok = Access.reach(v); int low = g;
                for (int y = 0; y < g && low == g; y++) for (int i = 0; i < v.sx * v.sz; i++) if (ok[Access.at(v, i % v.sx, y, i / v.sx)]) { low = y; break; }
                int box = 0, no = 0; for (int i : v.tags.keySet()) { int x = i % v.sx, y = i / (v.sx * v.sz), z = i % (v.sx * v.sz) / v.sx; String id = B.key(v.get(x, y, z)); if (!id.equals("barrel")) continue; box++; boolean near = false; for (int q = 0; q < 125 && !near; q++) { int xx = x + q % 5 - 2, yy = y + q / 5 % 5 - 2, zz = z + q / 25 - 2; near = v.in(xx, yy, zz) && ok[Access.at(v, xx, yy, zz)]; } if (!near) no++; }
                System.out.println("DEV rampa: suelo en la capa " + g + ", se llega andando a la capa " + low + "; barriles " + box + ", sin acceso " + no);
            } }
            // cruza salida : como haría otro mod de trenes, una vía con su terraplén, su túnel y una curva por mitad de la estructura de «hito ir»; mira : qué queda y qué ha cambiado
            case "cruza" -> {
                var o = Hito.s; int r = 40;
                if (a[1].equals("mira")) {
                    int n = 0, rails = 0; Map<String, Integer> what = new TreeMap<>();
                    for (var e : BEFORE.entrySet()) { BlockState b = l.getBlockState(BlockPos.of(e.getKey())); if (com.fallencities.gen.RailCross.rail(b)) rails++; if (b != e.getValue()) { n++; what.merge(BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath() + " en vez de " + BuiltInRegistries.BLOCK.getKey(e.getValue().getBlock()).getPath(), 1, Integer::sum); } }
                    System.out.println("DEV cruza: vías que quedan " + rails + ", bloques distintos " + n + " " + what + "; " + com.fallencities.DevHook.kept() + "; redes de Create " + com.simibubi.create.Create.RAILWAYS.trackNetworks.size() + ", objetos sueltos " + l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o.x - 60, 0, o.z - 60, o.x + 60, 200, o.z + 60)).stream().collect(java.util.stream.Collectors.groupingBy(i -> i.getItem().getItem() + " edad " + i.tickCount / 40 * 40, TreeMap::new, java.util.stream.Collectors.counting())));
                    return;
                }
                World.C.clear(); World.run(s, new String[]{"gen", "" + o.x, "" + o.z, "5"});
                BEFORE.clear();
                for (int x = o.x - r; x <= o.x + r; x++) for (int z = o.z - r; z <= o.z + r; z++) for (int y = o.g - 12; y < o.g + 60; y++) { var q = new BlockPos(x, y, z); BEFORE.put(q.asLong(), l.getBlockState(q)); }
                World.shotAt(l, a[1] + "_antes.png", o.x + 50, o.g + 40, o.z + 50, 135, 30, 75, p);
                var rail = com.simibubi.create.AllBlocks.TRACK.getDefaultState();
                for (int x = o.x - r + 6; x <= o.x + r - 6; x++) {
                    for (int v = -4; v <= 4; v++) for (int y = 0; y <= 10; y++) l.setBlock(new BlockPos(x, o.g + y, o.z + v), y == 0 ? net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
                for (int x = o.x - r + 6; x <= o.x + r - 6; x++) l.setBlock(new BlockPos(x, o.g + 1, o.z), rail.setValue(com.simibubi.create.content.trains.track.TrackBlock.SHAPE, com.simibubi.create.content.trains.track.TrackShape.XO), 3);
                World.shotAt(l, a[1] + "_cruzada.png", o.x + 50, o.g + 40, o.z + 50, 135, 30, 75, p);
            }
            // giros : bloques que no vuelven a su estado tras cuatro cuartos de vuelta, y si nuestra corrección los arregla
            case "giros" -> {
                Map<String, Integer> bad = new TreeMap<>(), ours = new TreeMap<>(); int n = 0;
                for (var b : BuiltInRegistries.BLOCK) for (BlockState q : b.getStateDefinition().getPossibleStates()) {
                    n++; String id = BuiltInRegistries.BLOCK.getKey(b).toString();
                    try {
                        BlockState t = q, u = q; for (int k = 0; k < 4; k++) { t = t.rotate(Rotation.CLOCKWISE_90); u = B.turn(u, Rotation.CLOCKWISE_90); }
                        if (t != q || q.rotate(Rotation.CLOCKWISE_90).rotate(Rotation.COUNTERCLOCKWISE_90) != q) bad.merge(id, 1, Integer::sum);
                        if (u != q) ours.merge(id, 1, Integer::sum);
                    } catch (RuntimeException | LinkageError e) { bad.merge(id + " (error)", 1, Integer::sum); }
                }
                System.out.println("DEV giros: " + n + " estados; mal con el giro del propio mod " + bad); System.out.println("DEV giros: mal con el nuestro " + ours);
            }
            default -> { }
        }
    }
}
