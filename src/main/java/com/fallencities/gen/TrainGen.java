package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.Models;
import com.fallencities.build.B;
import com.fallencities.build.Mobs;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Pone trenes sobre una vía recta: enteros y con pegamento para que Create los monte, o abandonados. */
final class TrainGen {
    /**
     * (x, y, z) = bloque de vía bajo el primer bogie; el tren se extiende hacia dir (+1 o -1) en X o en Z.
     * ruin = 0 entero y listo para montar; 1 = restos. Con la lista vacía no pone nada.
     */
    static void train(W w, List<Models.Part> parts, boolean alongX, int x, int y, int z, int dir, long seed, double ruin, String loot) { train(w, parts, alongX, x, y, z, dir, seed, ruin, loot, false, 0); }

    /**
     * under = respeta lo que ya haya: los escombros que cayeron encima lo atraviesan. off = bloques, con signo, que se salen de la vía
     * los últimos vagones; 0 = ninguno.
     */
    static void train(W w, List<Models.Part> parts, boolean alongX, int x, int y, int z, int dir, long seed, double ruin, String loot, boolean under, int off) {
        int n = 0;
        for (Models.Part p : parts) {
            Models.Car c = dir > 0 ? p.car() : p.car().flip();
            int u = dir > 0 ? p.at() : -p.at() - c.len() + 1, half = c.wide() / 2, x0 = x + (alongX ? u : -half), z0 = z + (alongX ? -half : u), y0 = y + 1 - c.low();
            boolean out = off != 0 && n >= parts.size() / 2;
            int side = out ? off : 0;
            long own = Rand.hash(seed, n++, 5);
            int lx = x0 + (alongX ? 0 : Math.min(0, side)), hx = x0 + (alongX ? c.len() : c.wide() + Math.max(0, side)), lz = z0 + (alongX ? Math.min(0, side) : 0), hz = z0 + (alongX ? c.wide() + Math.max(0, side) : c.len());
            if (lx > w.x0 + 15 || lz > w.z0 + 15 || hx <= w.x0 || hz <= w.z0) continue;
            Vox v = c.vox(alongX);
            if (out) { tilt(w, v, alongX, x0, y0, z0, c.low(), side, dir > 0, own, ruin, under); continue; }
            car(w, v, c.low(), x0, y0, z0, own, ruin, under);
            if (ruin == 0) for (double[] g : Models.glue(c)) {
                double sx = alongX ? g[3] : g[5], sz = alongX ? g[5] : g[3];
                w.entity(x0 + (alongX ? g[0] : g[2]), y0 + g[1], z0 + (alongX ? g[2] : g[0]), Models.glue(sx, g[4], sz));
            } else inside(w, v, x0, y0, z0, c.low(), own, ruin, loot, false);
        }
    }

    private static void car(W w, Vox v, int low, int x0, int y0, int z0, long seed, double ruin, boolean under) {
        for (int x = Math.max(w.x0, x0); x < Math.min(w.x0 + 16, x0 + v.sx); x++) for (int z = Math.max(w.z0, z0); z < Math.min(w.z0 + 16, z0 + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState s = v.get(x - x0, y, z - z0);
            if (y >= low && soft(w.get(x, y0 + y, z))) w.set(x, y0 + y, z, B.AIR);
            if (s == null || ruin > 0 && lost(s, seed, x, y, z, ruin) || under && !free(w.get(x, y0 + y, z))) continue;
            w.set(x, y0 + y, z, s, v.tagAt(x - x0, y, z - z0));
        }
    }

    /** Vagón cruzado: cada sección se aparta un poco más de la vía, que sigue entera debajo, y se apoya en cascotes. */
    private static void tilt(W w, Vox v, boolean alongX, int x0, int y0, int z0, int low, int side, boolean grow, long seed, double ruin, boolean under) {
        int len = alongX ? v.sx : v.sz, wide = alongX ? v.sz : v.sx;
        for (int k = 0; k < len; k++) {
            int d = (int) Math.round(side * (grow ? k + 1.0 : len - k) / len);
            for (int q = 0; q < wide; q++) {
                int x = x0 + (alongX ? k : q + d), z = z0 + (alongX ? q + d : k);
                if (!w.in(x, z)) continue;
                boolean any = false;
                for (int y = low; y < v.sy; y++) {
                    BlockState s = alongX ? v.get(k, y, q) : v.get(q, y, k);
                    if (soft(w.get(x, y0 + y, z))) w.set(x, y0 + y, z, B.AIR);
                    if (s == null || lost(s, seed, x, y, z, ruin) || under && !free(w.get(x, y0 + y, z))) continue;
                    w.set(x, y0 + y, z, s, alongX ? v.tagAt(k, y, q) : v.tagAt(q, y, k));
                    any |= y <= low + 1 && !s.isAir();
                }
                if (any && w.get(x, y0 + low - 1, z).isAir() && Rand.at(seed ^ 9, x, z) < .7) w.set(x, y0 + low - 1, z, B.mix(MetroTunnel.RUBBLE).at(seed, x, 0, z));
            }
        }
    }

    private static boolean free(BlockState s) { return s.isAir() || s.is(net.minecraft.world.level.block.Blocks.COBWEB) || s.canBeReplaced() && s.getFluidState().isEmpty(); }

    /** Lo que cría un túnel y no puede atravesar un tren ni colarse entre dos vagones: plantas, telarañas y luces. Los escombros sí. */
    private static boolean soft(BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty() || RailCross.rail(s)) return false;
        return s.is(net.minecraft.world.level.block.Blocks.COBWEB) || s.canBeReplaced() || s.getBlock() instanceof net.minecraft.world.level.block.LanternBlock || s.is(net.minecraft.tags.BlockTags.LEAVES)
                || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().matches(".*(vines?(_plant)?|roots|_lamp|moss_carpet|fern|mushroom)");
    }

    /** Lo que ya no está: cristales y puertas antes que la chapa. Los bogies y los mandos aguantan. */
    static boolean lost(BlockState s, long seed, int x, int y, int z, double ruin) {
        if (Models.bogey(s) || s.is(com.simibubi.create.AllBlocks.TRAIN_CONTROLS.get())) return false;
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        boolean door = s.getBlock() instanceof DoorBlock || id.contains("door"), soft = door || id.contains("glass") || id.contains("window");
        return Rand.at(seed, x, door ? 0 : y, z) < (soft ? .3 : .07) * ruin;
    }

    /** Algún barril y, a veces, un spawner, arrimados a las paredes, y telarañas en lo alto. El pasillo queda libre de punta a punta. */
    static void inside(W w, Vox v, int x0, int y0, int z0, int low, long seed, double ruin, String loot, boolean sure) {
        boolean ax = v.sx > v.sz;
        int len = Math.max(v.sx, v.sz), mid = Math.min(v.sx, v.sz) / 2, y = y0 + low + 2;
        Rand r = new Rand(seed);
        List<int[]> l = nooks(v, true, r.fork(3), (x, h, z) -> v.empty(x, h, z) || lost(v.get(x, h, z), seed, x0 + x, h, z0 + z, ruin));
        int k = 0;
        if (r.chance(.5 * FCConfig.SPAWNERS.get()) && k < l.size() && !(sure && l.size() == 1)) {
            int[] q = l.get(k++);
            int x = x0 + q[0], z = z0 + q[2];
            if (room(w.get(x, y0 + q[1], z))) w.set(x, y0 + q[1], z, B.s("spawner"), Mobs.spawner(Mobs.Kind.WALKERS, new Rand(Rand.hash(seed, x, z))));
        }
        for (int n = Math.max(sure ? 1 : 0, r.i(0, 1 + len / 14)); n > 0 && k < l.size(); n--) { int[] q = l.get(k++); if (room(w.get(x0 + q[0], y0 + q[1], z0 + q[2]))) SewerGen.barrel(w, x0 + q[0], y0 + q[1], z0 + q[2], loot, seed); }
        for (int u = 2; u < len - 2; u++) for (int s = -1; s <= 1; s += 2) {
            int x = x0 + (ax ? u : mid + s), z = z0 + (ax ? mid + s : u);
            if (r.d() < .07 && w.in(x, z) && w.get(x, y + 1, z).isAir() && !w.get(x, y + 2, z).isAir()) w.set(x, y + 1, z, "cobweb");
        }
    }

    private static boolean room(BlockState s) { return free(s) || seat(s); }

    interface Hole { boolean at(int x, int y, int z); }

    /**
     * Rincones de un vagón donde cabe un bulto, en orden al azar: suelo firme, pegados a una pared, lejos de puertas y mandos, y sin
     * cortar el paso aunque se llenen todos; donde todo son asientos, el sitio de uno. aisle = nunca en la fila central. gone = lo que le falta a ese vagón.
     */
    static List<int[]> nooks(Vox v, boolean aisle, Rand r, Hole gone) {
        boolean ax = v.sx > v.sz;
        int mid = Math.min(v.sx, v.sz) / 2;
        boolean[] go = new boolean[v.sx * v.sy * v.sz];
        int all = 0;
        for (int x = 0; x < v.sx; x++) for (int z = 0; z < v.sz; z++) {
            int top = v.sy - 1;
            while (top > 0 && pass(v.get(x, top, z))) top--; // solo bajo techo
            for (int y = 1; y + 1 < top; y++) if (pass(v.get(x, y, z)) && pass(v.get(x, y + 1, z)) && !pass(v.get(x, y - 1, z))) go[at(v, x, y, z)] = true;
        }
        // lo que se recorre andando: el mayor trozo unido
        boolean[] main = null;
        boolean[] seen = new boolean[go.length];
        for (int k = 0; k < go.length; k++) if (go[k] && !seen[k]) {
            boolean[] f = new boolean[go.length];
            int n = flood(v, go, k, f);
            for (int i = 0; i < f.length; i++) seen[i] |= f[i];
            if (n > all) { all = n; main = f; }
        }
        List<int[]> o = new java.util.ArrayList<>();
        if (main == null) return o;
        List<int[]> l = new java.util.ArrayList<>();
        for (int x = 0; x < v.sx; x++) for (int y = 1; y < v.sy - 1; y++) for (int z = 0; z < v.sz; z++) {
            int q = (ax ? z : x) - mid;
            boolean seat = seat(v.get(x, y, z));
            if (seat ? !beside(v, main, x, y, z) : !main[at(v, x, y, z)] || !air(v.get(x, y, z))) continue;
            if (aisle && q == 0 || gone.at(x, y - 1, z)) continue;
            int walls = 0;
            boolean bad = !full(v.get(x, y - 1, z)), side = false;
            for (int d = 0; d < 4 && !bad; d++) {
                int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), b = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (a < 0 || b < 0 || a >= v.sx || b >= v.sz) { bad = true; break; }
                BlockState s = v.get(a, y, b);
                for (int h = 0; h < 2; h++) bad |= door(v.get(a, y + h, b)) || v.get(a, y + h, b) != null && v.get(a, y + h, b).is(com.simibubi.create.AllBlocks.TRAIN_CONTROLS.get());
                if (pass(s) || seat(s)) continue;
                walls++;
                side |= !aisle || (ax ? b - z : a - x) == Integer.signum(q);
            }
            if (!bad && side) l.add(new int[]{x, y, z, walls});
        }
        java.util.Map<int[], Double> note = new java.util.IdentityHashMap<>();
        for (int[] q : l) note.put(q, r.d() - q[3]); // mejor cuanto más arrinconado
        l.sort(java.util.Comparator.comparingDouble(note::get));
        for (int[] q : l) {
            int k = at(v, q[0], q[1] + (seat(v.get(q[0], q[1], q[2])) ? 1 : 0), q[2]);
            if (!main[k]) { if (seat(v.get(q[0], q[1], q[2]))) o.add(q); if (o.size() > 7) break; continue; } // un asiento no era paso
            main[k] = false;
            int from = 0;
            while (from < main.length && !main[from]) from++;
            if (from < main.length && flood(v, main, from, new boolean[main.length]) == all - 1) { all--; o.add(q); } else main[k] = true;
            if (o.size() > 7) break;
        }
        return o;
    }

    /** ¿Se llega a ese asiento desde el pasillo? */
    private static boolean beside(Vox v, boolean[] main, int x, int y, int z) {
        for (int d = 0; d < 4; d++) for (int h = 0; h < 2; h++) {
            int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), b = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (a >= 0 && b >= 0 && a < v.sx && b < v.sz && main[at(v, a, y + h, b)]) return true;
        }
        return false;
    }

    private static int at(Vox v, int x, int y, int z) { return (x * v.sy + y) * v.sz + z; }

    /** Marca en out lo que se alcanza a pie desde k, con escalones de un bloque. Devuelve cuánto es. */
    private static int flood(Vox v, boolean[] go, int k, boolean[] out) {
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        q.add(k);
        out[k] = true;
        int n = 0;
        while (!q.isEmpty()) {
            int c = q.poll(), z = c % v.sz, y = c / v.sz % v.sy, x = c / v.sz / v.sy;
            n++;
            for (int d = 0; d < 4; d++) for (int h = -1; h <= 1; h++) {
                int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), b = z + (d == 2 ? 1 : d == 3 ? -1 : 0), e = y + h;
                if (a < 0 || b < 0 || e < 0 || a >= v.sx || b >= v.sz || e >= v.sy) continue;
                int i = at(v, a, e, b);
                if (go[i] && !out[i]) { out[i] = true; q.add(i); }
            }
        }
        return n;
    }

    private static boolean air(BlockState s) { return s == null || s.isAir(); }

    private static boolean seat(BlockState s) { return s != null && s.getBlock() instanceof com.simibubi.create.content.contraptions.actors.seat.SeatBlock; }

    private static boolean door(BlockState s) { return s != null && (s.getBlock() instanceof DoorBlock || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("door")); }

    /** ¿Se atraviesa andando? Las puertas cuentan como abiertas. */
    private static boolean pass(BlockState s) {
        if (air(s) || door(s) || s.getBlock() instanceof net.minecraft.world.level.block.CarpetBlock) return true;
        try { return s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty(); } catch (RuntimeException e) { return false; } // copycats sin datos
    }

    /** ¿Sostiene un barril sin que se vea flotando? */
    private static boolean full(BlockState s) {
        if (pass(s)) return false;
        try { return s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).max(net.minecraft.core.Direction.Axis.Y) > .99; } catch (RuntimeException e) { return true; }
    }

    private TrainGen() {}
}
