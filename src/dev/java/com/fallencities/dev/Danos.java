package com.fallencities.dev;

import com.fallencities.build.Buildings;
import com.fallencities.build.Vox;
import com.fallencities.build.Wrecks;
import com.fallencities.build.Junkyard;
import com.fallencities.build.Theme;
import com.fallencities.util.Rand;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** Cuenta los coches de adorno que hay de verdad y mira si a cada uno le falta una rueda, un cristal o el techo. Se reconocen por el asiento y los dos parachoques. */
public final class Danos {
    private int all, whole, burnt;
    private final Map<String, Integer> miss = new TreeMap<>();

    private static String id(BlockState s) { return s == null ? "" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(); }

    private void look(Function<BlockPos, BlockState> w, BlockPos p) {
        for (Direction f : Direction.Plane.HORIZONTAL) {
            if (!id(w.apply(p.relative(f, 3).below())).endsWith("_stairs") || !id(w.apply(p.relative(f, -2).below())).endsWith("_stairs")) continue;
            all++;
            String body = id(w.apply(p.below()));
            if (body.equals("cobbled_deepslate")) { burnt++; return; }
            int wheel = 0, glass = 0, roof = 0;
            Direction s = f.getClockWise();
            for (int o = -1; o <= 1; o++) for (int k = -1; k <= 2; k++) {
                BlockPos q = p.relative(s, o).relative(f, k);
                if (o != 0 && (k == 2 || k == -1) && !id(w.apply(q.below())).equals("black_wool")) wheel++;
                if (k == 2 || o == 0 && k == 0) continue;
                BlockState g = w.apply(q), r = w.apply(q.above());
                if (g == null || g.isAir()) glass++;
                if (r == null || r.isAir()) roof++;
            }
            if (wheel + glass + roof == 0) whole++;
            if (wheel > 0) miss.merge("sin rueda", 1, Integer::sum);
            if (glass > 0) miss.merge("sin cristal", 1, Integer::sum);
            if (roof > 0) miss.merge("sin techo", 1, Integer::sum);
            return;
        }
    }

    private void say(String what) { System.out.println("DEV DAÑOS " + what + ": coches " + all + ", enteros " + whole + " (" + (all == 0 ? 0 : 100 * whole / all) + " %), quemados " + burnt + " " + miss); }

    /** vehiculo danos NOMBRE : los de los chunks generados. */
    static void world(String name) {
        Danos d = new Danos();
        for (var c : World.C.values()) for (int i = 0; i < c.getSectionsCount(); i++) {
            var sec = c.getSection(i);
            if (sec.hasOnlyAir() || !sec.maybeHas(s -> id(s).equals("black_seat"))) continue;
            int y0 = c.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) if (id(sec.getBlockState(x, y, z)).equals("black_seat"))
                d.look(p -> { var k = World.C.get(com.fallencities.util.Memo.key(p.getX() >> 4, p.getZ() >> 4)); return k == null ? null : k.getBlockState(p); }, new BlockPos(c.getPos().getMinBlockX() + x, y0 + y, c.getPos().getMinBlockZ() + z));
        }
        d.say(name);
    }

    private void vox(Vox v) {
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (id(v.get(x, y, z)).equals("black_seat")) look(p -> v.get(p.getX(), p.getY(), p.getZ()), new BlockPos(x, y, z));
    }

    /** vehiculo muestra n : edificios sueltos con coches, ya con su desgaste, y el desguace. */
    static void sample(int n, Theme th) {
        for (String t : new String[]{"parking", "gas", "checkpoint", "police", "hospital", "motel", "house", "warehouse", "bus_station", "containers"}) {
            Danos d = new Danos();
            int[] m = Buildings.min(t);
            for (int k = 0; k < n; k++) d.vox(Buildings.make(t, m[0] + 8, m[1] + 8, 3, Rand.hash(7, k, t.hashCode()), .5, th));
            d.say(t);
        }
        Danos d = new Danos();
        for (int k = 0; k < 2000; k++) d.vox(Wrecks.car(new Rand(k), k % 4));
        d.say("coche suelto");
        d = new Danos();
        for (int k = 0; k < 12; k++) d.vox(Junkyard.make(k, th));
        d.say("desguace");
    }

    /** clase com.fallencities.dev.Danos (tools/suelto.sh). */
    public static void go() { sample(25, Theme.TEMPERATE); }
}
