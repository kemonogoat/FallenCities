package com.fallencities.dev;

import com.fallencities.build.Pit;
import com.fallencities.build.Traps;
import com.fallencities.plan.Quarry;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Memo;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** pozo ... : trampas, mobs y restos de fuera en la mina que ha generado la orden mina. Las trampas van por tipo (suelo o veta) y número. */
final class Shaft {
    static void run(ServerLevel l, String[] a) throws Exception {
        Quarry q = Secret.q;
        if (q == null) { System.out.println("DEV pozo: antes hay que usar mina"); return; }
        switch (a[1]) {
            case "cuenta" -> count(l, q);
            case "vista" -> { // pozo vista salida suelo|veta k : a la altura de los ojos
                Traps.Trap t = trap(l, q, a[3], Integer.parseInt(a[4])); if (t == null) return;
                double ex = t.x() + .5 + (t.vein() ? t.d().getStepX() * 4.5 : t.d().getStepZ() * 4), ez = t.z() + .5 + (t.vein() ? t.d().getStepZ() * 4.5 : t.d().getStepX() * 4), ey = t.y() + (t.vein() ? 1.2 : 2.62);
                World.shotAt(l, a[2], ex, ey, ez, Secret.yaw(ex, ez, t.x() + .5, t.z() + .5), t.vein() ? 8 : 24, 80, WorldPlan.of(l));
            }
            case "dispara" -> { // pozo dispara suelo|veta k [solo] : un zombi pisa la placa o alguien pica la veta, con el jugador al lado o (solo) lejos
                Traps.Trap t = trap(l, q, a[2], Integer.parseInt(a[3])); if (t == null) return;
                boolean alone = a.length > 4; int sx = t.d().getStepX(), sz = t.d().getStepZ();
                l.setChunkForced(t.x() >> 4, t.z() >> 4, true);
                double px = t.x() + .5 + (t.vein() ? sx * 3 : sz * 1.6), pz = t.z() + .5 + (t.vein() ? sz * 3 : sx * 1.6);
                com.fallencities.DevHook.player(l, alone ? px + 30 : px, alone ? t.y() + 30 : t.y() + (t.vein() ? -.5 : 1.1), pz);
                ServerPlayer p = l.players().get(0); p.setGameMode(alone ? GameType.CREATIVE : GameType.SURVIVAL); p.setHealth(20); p.getAbilities().flying = true;
                if (t.kind() == Traps.Kind.BARREL) { BlockPos at = new BlockPos(t.x(), t.y() + 1, t.z()); p.gameMode.useItemOn(p, l, net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(at.getCenter(), Direction.UP, at, false)); }
                else if (t.vein()) l.destroyBlock(new BlockPos(t.x(), t.y(), t.z()), false);
                else EntityType.ZOMBIE.spawn(l, new BlockPos(t.x(), t.y() + 1, t.z()), net.minecraft.world.entity.MobSpawnType.COMMAND);
                System.out.println("DEV pozo dispara " + t + (alone ? " sin jugador" : " con jugador"));
            }
            case "mira" -> { // pozo mira suelo|veta k : cómo ha quedado la trampa y la vida del jugador
                Traps.Trap t = trap(l, q, a[2], Integer.parseInt(a[3])); if (t == null) return;
                int air = 0; for (BlockPos o : BlockPos.betweenClosed(t.x() - 4, t.y() - 4, t.z() - 4, t.x() + 4, t.y(), t.z() + 4)) if (l.getBlockState(o).isAir()) air++;
                ServerPlayer p = l.players().isEmpty() ? null : l.players().get(0);
                System.out.println("DEV pozo mira: cargas " + tnt(l, t) + ", TNT encendida " + primed(l, q) + ", aire alrededor " + air + ", suelo " + l.getBlockState(new BlockPos(t.x(), t.y(), t.z())) + ", vida del jugador " + (p == null ? "-" : p.getHealth()));
                if (p != null) { if (p.isAlive()) p.setHealth(20); p.setGameMode(GameType.CREATIVE); }
            }
            case "jugador" -> { // pozo jugador v : de pie en la rampa tras v vueltas (0 = entrada; las que tenga o más = fondo)
                double v = Double.parseDouble(a[2]);
                for (int d = q.R - 4; d >= 0; d--) for (int k = 0; k < 64; k++) {
                    int x = q.x + (int) (Math.cos(k * Math.PI / 32) * d), z = q.z + (int) (Math.sin(k * Math.PI / 32) * d); double r = q.rim(x, z), n = r >= q.R ? -1 : q.down(r, q.turn(x, z));
                    if (n < Math.min(v, q.turns) || q.R - r - n * q.lane < q.lane * .5 && n < q.turns) continue;
                    com.fallencities.DevHook.player(l, x + .5, q.ground2(x, z, r, n) / 2. + 1.2, z + .5); System.out.println("DEV pozo jugador en " + x + " " + (q.ground2(x, z, r, n) / 2 + 1) + " " + z); return;
                }
            }
            case "mobs" -> { // pozo mobs : hostiles dentro de la mina, y cuántos no vienen de un generador
                int all = 0, helmet = 0, day = 0; for (var m : l.getEntitiesOfClass(Monster.class, box(q))) { all++; if (m.getRemainingFireTicks() > 0) day++; if (!m.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) helmet++; }
                System.out.printf("DEV pozo mobs %d (con casco %d, ardiendo %d), tick medio %.2f ms%n", all, helmet, day, l.getServer().getAverageTickTimeNanos() / 1e6);
            }
        }
    }

    private static AABB box(Quarry q) { return new AABB(q.x, q.g - q.depth() - 8, q.z, q.x, q.g + 20, q.z).inflate(q.reach(), 0, q.reach()); }

    private static int primed(ServerLevel l, Quarry q) { return l.getEntitiesOfClass(PrimedTnt.class, box(q)).size(); }

    private static int tnt(ServerLevel l, Traps.Trap t) {
        int n = 0;
        for (BlockPos o : BlockPos.betweenClosed(t.x() - 3, t.y() - 2, t.z() - 3, t.x() + 3, t.y(), t.z() + 3)) if (t.holds(o) && l.getBlockState(o).is(Blocks.TNT)) n++;
        return n;
    }

    /** La k-ésima de ese tipo que se haya llegado a poner en lo generado. */
    private static Traps.Trap trap(ServerLevel l, Quarry q, String kind, int k) {
        for (Traps.Trap t : q.traps()) if (name(t).equals(kind) && World.C.containsKey(Memo.key(t.x() >> 4, t.z() >> 4)) && (SET.contains(t) || tnt(l, t) > 0)) { SET.add(t); if (k-- == 0) return t; }
        System.out.println("DEV pozo: no hay tantas trampas de " + kind); return null;
    }

    private static String name(Traps.Trap t) { return switch (t.kind()) { case VEIN -> "veta"; case WIRE -> "cable"; case BARREL -> "barril"; default -> "suelo"; }; }

    private static final Set<Traps.Trap> SET = new LinkedHashSet<>();

    private static void count(ServerLevel l, Quarry q) {
        int[] all = new int[4], put = new int[4], load = new int[4]; int plates = 0, bad = 0; StringBuilder sb = new StringBuilder();
        for (Traps.Trap t : q.traps()) {
            if (!World.C.containsKey(Memo.key(t.x() >> 4, t.z() >> 4))) continue;
            int k = t.kind().ordinal(), n = tnt(l, t); all[k]++; load[k] += n; if (n > 0) { put[k]++; SET.add(t); }
            sb.append("\nDEV   ").append(name(t)).append(' ').append(t.x()).append(' ').append(t.y()).append(' ').append(t.z()).append(" cargas ").append(n).append(' ').append(l.getBlockState(new BlockPos(t.x(), t.y(), t.z())));
            if (t.kind() == Traps.Kind.FLOOR) for (int o = -1; o <= 1; o++) {
                BlockPos at = new BlockPos(t.x() + o * t.d().getStepX(), t.y() + 1, t.z() + o * t.d().getStepZ()); BlockState s = l.getBlockState(at);
                if (!BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("copycats")) continue;
                plates++; var e = l.getBlockEntity(at); String m = e == null ? "sin datos" : e.saveWithFullMetadata(l.registryAccess()).getCompound("Material").getString("Name"), want = BuiltInRegistries.BLOCK.getKey(l.getBlockState(at.below()).getBlock()).toString();
                if (!m.equals(want)) { bad++; sb.append(" MATERIAL ").append(m).append(" en vez de ").append(want); }
            }
        }
        System.out.println("DEV pozo trampas: suelo " + put[0] + " de " + all[0] + " (" + load[0] + " cargas), veta " + put[1] + " de " + all[1] + " (" + load[1] + " cargas), cable " + put[2] + " de " + all[2] + ", barril " + put[3] + " de " + all[3] + "; placas " + plates + ", mal vestidas " + bad + "; TNT encendida " + primed(l, q) + sb);
        // restos de fuera: lo que no ha puesto una pieza de la mina
        Map<String, Integer> odd = new TreeMap<>(); String where = ""; int spawn = 0, low = q.g - q.depth() - 8;
        for (LevelChunk c : World.C.values()) for (int x = c.getPos().getMinBlockX(); x <= c.getPos().getMaxBlockX(); x++) for (int z = c.getPos().getMinBlockZ(); z <= c.getPos().getMaxBlockZ(); z++) {
            if (q.rim(x, z) > q.R + 12) continue;
            for (int y = low; y <= q.g + 4; y++) {
                BlockState b = c.getBlockState(new BlockPos(x, y, z)); if (b.isAir()) continue;
                if (b.is(Blocks.SPAWNER)) spawn++;
                String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                if (!id.equals("bone_block") && !id.contains("amethyst") && !id.equals("calcite") && !id.contains("mossy_cobblestone") && !id.contains("sculk") && !id.contains("infested")) continue;
                boolean ours = false; for (Pit.Item o : q.items()) if (x >= o.x0() && x < o.x0() + o.v().sx && y >= o.y0() && y < o.y0() + o.v().sy && z >= o.z0() && z < o.z0() + o.v().sz) { ours = true; break; }
                if (!ours) { odd.merge(id, 1, Integer::sum); if (where.length() < 160) where += " " + x + "," + y + "," + z; }
            }
        }
        System.out.println("DEV pozo restos de fuera " + odd + where + "; spawners " + spawn);
        Set<String> st = new TreeSet<>(); // estructuras de fuera cuya caja toca el cráter
        for (LevelChunk c : World.C.values()) for (var e : c.getAllStarts().entrySet()) if (e.getValue().isValid()) for (var pc : e.getValue().getPieces()) {
            var o = pc.getBoundingBox(); double dx = Math.max(0, Math.max(o.minX() - q.x, q.x - o.maxX())), dz = Math.max(0, Math.max(o.minZ() - q.z, q.z - o.maxZ()));
            if (Math.hypot(dx, dz) < q.R && o.maxY() > q.g - q.depth() - 4) st.add(l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(e.getKey()) + " en " + o.minX() + "," + o.minY() + "," + o.minZ());
        }
        System.out.println("DEV pozo estructuras que tocan la mina " + st);
    }

    private Shaft() {}
}
