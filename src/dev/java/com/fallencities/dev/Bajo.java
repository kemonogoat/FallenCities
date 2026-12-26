package com.fallencities.dev;

import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;

/** Pruebas de las ciudades subterráneas, sobre la última elegida con «hito ir UNDERCITY». Coordenadas relativas al centro; alturas sobre el suelo de ese punto. */
final class Bajo implements BlockGetter {
    static final int R = 12;
    final Undercity u;
    final Landmarks.Spot s;
    final int x0, z0, min, max;
    final ChunkAccess[] c = new ChunkAccess[4 * R * R];

    Bajo(Undercity u, Landmarks.Spot s, int min, int max, java.util.function.BiFunction<Integer, Integer, ChunkAccess> f) {
        this.u = u; this.s = s; this.min = min; this.max = max; x0 = (u.cx >> 4) - R; z0 = (u.cz >> 4) - R;
        for (int i = 0; i < 2 * R; i++) for (int j = 0; j < 2 * R; j++) c[j * 2 * R + i] = f.apply(x0 + i, z0 + j);
    }

    static void run(ServerLevel l, WorldPlan p, String[] a) throws Exception {
        if (a[1].equals("lista")) { // bajo lista n: variante de cada una en n celdas a la redonda
            int n = Integer.parseInt(a[2]);
            for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) { var o = p.landmarks.at(com.fallencities.Struct.UNDERCITY, i, j); if (o != null) { long t = System.nanoTime(); Undercity u = Undercity.of(o, p.t::near, l.getMinBuildHeight()); System.out.println("DEV   " + o.x + " " + o.g + " " + o.z + " " + u.kind + (u.ancient ? " ancestral" : "") + " alto " + u.high + " parcelas " + u.lots.size() + " plano " + (System.nanoTime() - t) / 1000000 + " ms"); } }
            return;
        }
        if (Hito.s == null) return;
        new Bajo(Undercity.of(Hito.s, p.t::near, l.getMinBuildHeight()), Hito.s, l.getMinBuildHeight(), l.getMaxBuildHeight(), l::getChunk).cmd(a);
    }

    @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
    @Override public BlockState getBlockState(BlockPos p) { return at(p.getX(), p.getY(), p.getZ()); }
    @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    @Override public int getHeight() { return max - min; }
    @Override public int getMinBuildHeight() { return min; }

    BlockState at(int x, int y, int z) {
        int i = (x >> 4) - x0, j = (z >> 4) - z0;
        ChunkAccess q = y < min || y >= max || i < 0 || j < 0 || i >= 2 * R || j >= 2 * R ? null : c[j * 2 * R + i];
        return q == null ? com.fallencities.build.B.AIR : q.getSection(q.getSectionIndex(y)).getBlockState(x & 15, y & 15, z & 15);
    }

    void cmd(String[] a) throws Exception {
        switch (a[1]) {
            case "que" -> System.out.println("DEV bajo " + u.kind + (u.ancient ? " ancestral" : "") + " base " + u.base + " alto " + u.high + " plaza " + u.plaza + " galeria " + u.gallery + " pie " + u.foot + " escalera " + u.sx + " " + u.sz + " frente " + u.front + " boca " + s.g + " parcelas " + u.lots.size() + " obras " + u.works.size() + " edificios " + Lot.BUILT + " en " + Lot.NANOS.sum() / 1000000 + " ms");
            case "vista" -> { // bajo vista salida x alto z  x alto z [fov]
                double[] c = at(a, 3), d = at(a, 6);
                for (int k = 0; k < 40 && !at((int) Math.floor(c[0]), (int) Math.floor(c[1]), (int) Math.floor(c[2])).isAir(); k++) c[1]++;
                double x = d[0] - c[0], y = c[1] - d[1], z = d[2] - c[2];
                Shot.render((bx, by, bz) -> { if (by >= max) return null; BlockState b = at(bx, by, bz); return b.isAir() ? null : b; }, new int[]{x0 << 4, min, z0 << 4}, new int[]{x0 + 2 * R << 4, Math.min(max, 200), z0 + 2 * R << 4}, c,
                    Math.toDegrees(Math.atan2(-x, z)), Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), a.length > 9 ? Double.parseDouble(a[9]) : 80, Integer.getInteger("fc.w", 900), Integer.getInteger("fc.h", 560), new java.io.File(a[2]));
            }
            case "estanco" -> { // fluidos que tocan aire de la caverna por un lado o por debajo
                int bad = 0, air = 0; Map<String, Integer> m = new TreeMap<>(); StringBuilder b = new StringBuilder();
                for (int x = u.cx - 170; x < u.cx + 170; x++) for (int z = u.cz - 170; z < u.cz + 170; z++) for (int y = min + 1; y < u.base + u.high + 8; y++) {
                    BlockState f = at(x, y, z);
                    if (f.isAir()) { air++; continue; }
                    if (f.getFluidState().isEmpty()) continue;
                    boolean loose = false;
                    for (int k = 0; k < 5; k++) if (at(x + (k == 1 ? 1 : k == 2 ? -1 : 0), k == 0 ? y - 1 : y, z + (k == 3 ? 1 : k == 4 ? -1 : 0)).isAir()) loose = true;
                    if (loose) { bad++; m.merge(com.fallencities.build.B.key(f) + (f.getFluidState().isSource() ? "" : "*"), 1, Integer::sum); if (bad < 12) b.append(' ').append(x - u.cx).append(',').append(y - u.base).append(',').append(z - u.cz); }
                }
                System.out.println("DEV bajo estanco: aire " + air + ", fluido con aire al lado o debajo " + bad + " " + m + b);
            }
            case "camino" -> camino();
            case "bloques" -> { // lo que hay dentro, de más a menos
                Map<String, Integer> m = new HashMap<>();
                for (int x = u.cx - 170; x < u.cx + 170; x++) for (int z = u.cz - 170; z < u.cz + 170; z++) if (u.open(x, z)) for (int y = u.ground(x, z); y < u.ceil(x, z); y++) m.merge(com.fallencities.build.B.key(at(x, y, z)), 1, Integer::sum);
                var e = new ArrayList<>(m.entrySet()); e.sort((c, d) -> d.getValue() - c.getValue());
                StringBuilder b = new StringBuilder(); for (int k = 0; k < Math.min(e.size(), a.length > 2 ? Integer.parseInt(a[2]) : 60); k++) b.append(' ').append(e.get(k).getKey()).append('=').append(e.get(k).getValue());
                System.out.println("DEV bajo bloques" + b);
            }
            default -> System.out.println("DEV bajo: lista, que, vista, estanco, camino, bloques");
        }
    }

    private double[] at(String[] a, int k) { int x = u.cx + Integer.parseInt(a[k]), z = u.cz + Integer.parseInt(a[k + 2]); return new double[]{x + .5, u.ground(x, z) + 1 + Double.parseDouble(a[k + 1]), z + .5}; }

    /** A pie desde la llegada hasta la plaza: subidas de un bloque como mucho y caídas de tres. */
    private void camino() {
        Map<Long, Long> from = new HashMap<>(); ArrayDeque<BlockPos> q = new ArrayDeque<>();
        BlockPos a = s.arrival(); while (!free(a)) a = a.above();
        while (hollow(a.below()) && a.getY() > min) a = a.below();
        q.add(a); from.put(a.asLong(), 0L); BlockPos end = null, deep = a;
        while (!q.isEmpty() && from.size() < 3_000_000) {
            BlockPos c = q.poll();
            if (c.getY() < deep.getY()) deep = c;
            if (c.getY() < u.base + 40 && Math.max(Math.abs(c.getX() - u.cx), Math.abs(c.getZ() - u.cz)) < (u.ancient ? 34 : 8)) { end = c; break; }
            for (int k = 0; k < 4; k++) {
                BlockPos n = c.offset(k == 0 ? 1 : k == 1 ? -1 : 0, 0, k == 2 ? 1 : k == 3 ? -1 : 0);
                if (Math.max(Math.abs(n.getX() - u.cx), Math.abs(n.getZ() - u.cz)) > 170) continue;
                if (!free(n)) { if (!free(c.above()) || !free(n.above()) || top(n) > 1) continue; n = n.above(); }
                int d = 0; while (d < 4 && hollow(n.below())) { n = n.below(); d++; }
                if (d > 3 || !free(n)) continue;
                if (from.putIfAbsent(n.asLong(), c.asLong()) == null) q.add(n);
            }
        }
        int n = 0, drop = 0; BlockPos c = end; StringBuilder w = new StringBuilder();
        while (c != null && from.get(c.asLong()) != 0L) { BlockPos b = BlockPos.of(from.get(c.asLong())); drop = Math.max(drop, b.getY() - c.getY()); if (n++ % 25 == 0) w.append(' ').append(c.getX() - u.cx).append(',').append(c.getY()).append(',').append(c.getZ() - u.cz); c = b; }
        System.out.println("DEV bajo camino: " + (end != null ? "llega a la plaza, " + n + " pasos, de " + a.toShortString() + " a " + end.toShortString() + ", mayor caida " + drop + "; por" + w : "NO llega; lo mas hondo " + (deep.getX() - u.cx) + " " + deep.getY() + " " + (deep.getZ() - u.cz)) + ", vistos " + from.size());
    }

    /** Altura de choque: 0 si se atraviesa. */
    private double top(BlockPos p) {
        BlockState b = getBlockState(p);
        if (b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) return 0;
        var s = b.getCollisionShape(this, p);
        return s.isEmpty() ? 0 : s.max(Direction.Axis.Y);
    }

    private boolean hollow(BlockPos p) { return top(p) == 0; }

    private boolean free(BlockPos p) { return getBlockState(p).getFluidState().isEmpty() && getBlockState(p.above()).getFluidState().isEmpty() && top(p) <= .5 && top(p.above()) == 0; }
}
