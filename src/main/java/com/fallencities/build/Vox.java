package com.fallencities.build;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Volumen de bloques de un edificio. El frente mira siempre al norte (z=0) y la capa {@link #g} es el suelo de la planta baja.
 * null = no tocar el mundo; B.AIR = vaciar.
 */
public final class Vox {
    public final int sx, sy, sz;
    /** Capa del suelo de la planta baja (lo de abajo es sótano). */
    public final int g;
    final short[] a;
    private final List<BlockState> pal = new ArrayList<>();
    private final Map<BlockState, Short> idx = new IdentityHashMap<>();
    public final Map<Integer, CompoundTag> tags = new HashMap<>();
    /** Entidades: posición local y NBT. */
    public final List<Ent> ents = new ArrayList<>();
    /** Vehículos aparcados que el desgaste no debe tocar (ver Wrecks.mend). */
    final List<Wrecks.Parked> cars = new ArrayList<>();
    /** Si este volumen es un vehículo entero. */
    boolean sound;
    /** Rasgos de cada estado de la paleta: las pasadas miran un byte y no el bloque. */
    static final int EMPTY = 1, SOLID = 2, GLASS = 4, KEEP = 8, DOOR = 16, HANG = 32;
    private byte[] traits = new byte[64];
    /** Filas (z) que se salen de la parcela por delante; {@link #split} las separa en {@link #over}. */
    int ahead;
    /** Lo que cae sobre la calle, delante de la parcela. null = nada. */
    public Vox over;
    private BlockState last;
    private short lastIdx;

    public record Ent(double x, double y, double z, CompoundTag tag) {}

    public Vox(int sx, int sy, int sz, int g) {
        this.sx = sx; this.sy = sy; this.sz = sz; this.g = g;
        a = new short[sx * sy * sz];
        pal.add(null);
        traits[0] = EMPTY;
    }

    private static byte traits(BlockState s) {
        if (s.isAir()) return EMPTY;
        var b = s.getBlock();
        int t = s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? SOLID : 0;
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath().contains("glass")) t |= GLASS;
        if (s.isFaceSturdy(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.DOWN)) t |= HANG;
        boolean door = b instanceof net.minecraft.world.level.block.DoorBlock;
        if (door) t |= DOOR;
        if (door || b instanceof net.minecraft.world.level.block.StairBlock || b instanceof net.minecraft.world.level.block.TrapDoorBlock || b instanceof net.minecraft.world.level.block.LadderBlock || s.hasBlockEntity()) t |= KEEP;
        return (byte) t;
    }

    /** Rasgos de la celda; fuera del volumen, vacío. */
    int trait(int x, int y, int z) { return in(x, y, z) ? traits[a[i(x, y, z)]] : EMPTY; }

    int trait(int i) { return traits[a[i]]; }

    /** Separa lo que se sale por delante, para que el volumen mida lo mismo que su parcela. */
    Vox split() {
        if (ahead == 0) return this;
        Vox o = new Vox(sx, sy, sz - ahead, g), f = new Vox(sx, sy, ahead, g);
        for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) {
            BlockState s = get(x, y, z);
            if (s == null) continue;
            Vox q = z < ahead ? f : o;
            q.set(x, y, z < ahead ? z : z - ahead, s);
            CompoundTag t = tagAt(x, y, z);
            if (t != null) q.tag(x, y, z < ahead ? z : z - ahead, t);
        }
        for (Ent e : ents) (e.z < ahead ? f : o).ents.add(new Ent(e.x, e.y, e.z < ahead ? e.z : e.z - ahead, e.tag));
        o.over = f;
        return o;
    }

    public boolean in(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < sx && y < sy && z < sz; }

    int i(int x, int y, int z) { return (y * sz + z) * sx + x; }

    private short id(BlockState s) {
        if (s == null) return 0;
        if (s == last) return lastIdx;
        Short k = idx.get(s);
        if (k == null) {
            k = (short) pal.size(); pal.add(s); idx.put(s, k);
            if (k >= traits.length) traits = java.util.Arrays.copyOf(traits, traits.length * 2);
            traits[k] = traits(s);
        }
        last = s; lastIdx = k;
        return k;
    }

    public BlockState get(int x, int y, int z) { return in(x, y, z) ? pal.get(a[i(x, y, z)]) : null; }

    public void set(int x, int y, int z, BlockState s) {
        if (!in(x, y, z)) return;
        int i = i(x, y, z);
        a[i] = id(s);
        if (!tags.isEmpty()) tags.remove(i);
    }

    /** Cambia solo el estado (conserva los datos del bloque). */
    void put(int x, int y, int z, BlockState s) { a[i(x, y, z)] = id(s); }

    public void set(int x, int y, int z, String s) { set(x, y, z, B.s(s)); }

    public void tag(int x, int y, int z, CompoundTag t) { if (in(x, y, z)) tags.put(i(x, y, z), t); }

    public CompoundTag tagAt(int x, int y, int z) { return tags.isEmpty() ? null : tags.get(i(x, y, z)); }

    /** Vacío o sin definir. */
    public boolean empty(int x, int y, int z) { return (trait(x, y, z) & EMPTY) != 0; }

    public boolean solid(int x, int y, int z) { return (trait(x, y, z) & SOLID) != 0; }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        for (int y = Math.max(0, y0); y <= Math.min(sy - 1, y1); y++)
            for (int z = Math.max(0, z0); z <= Math.min(sz - 1, z1); z++)
                for (int x = Math.max(0, x0); x <= Math.min(sx - 1, x1); x++) set(x, y, z, s);
    }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, String s) { fill(x0, y0, z0, x1, y1, z1, B.s(s)); }

    public void fill(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix m, long seed) {
        for (int y = Math.max(0, y0); y <= Math.min(sy - 1, y1); y++)
            for (int z = Math.max(0, z0); z <= Math.min(sz - 1, z1); z++)
                for (int x = Math.max(0, x0); x <= Math.min(sx - 1, x1); x++) set(x, y, z, m.at(seed, x, y, z));
    }

    /** Solo las cuatro paredes. */
    public void walls(int x0, int y0, int z0, int x1, int y1, int z1, B.Mix m, long seed) {
        fill(x0, y0, z0, x1, y1, z0, m, seed);
        fill(x0, y0, z1, x1, y1, z1, m, seed);
        fill(x0, y0, z0, x0, y1, z1, m, seed);
        fill(x1, y0, z0, x1, y1, z1, m, seed);
    }

    /** Puerta de dos bloques. f = hacia dónde mira. */
    public void door(int x, int y, int z, String id, Direction f, boolean open, boolean right) {
        String p = "[facing=" + f.getName() + ",hinge=" + (right ? "right" : "left") + ",open=" + open + ",half=";
        set(x, y, z, B.s(id + p + "lower]"));
        set(x, y + 1, z, B.s(id + p + "upper]"));
    }

    /** Copia girada: el frente (norte) pasa a mirar hacia f. */
    public Vox facing(Direction f) {
        Rotation r = switch (f) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        if (r == Rotation.NONE) return this;
        boolean swap = r != Rotation.CLOCKWISE_180;
        Vox o = new Vox(swap ? sz : sx, sy, swap ? sx : sz, g);
        short[] map = new short[pal.size()];
        for (int k = 1; k < map.length; k++) map[k] = o.id(B.turn(pal.get(k), r));
        int n = 0;
        for (int y = 0; y < sy; y++)
            for (int z = 0; z < sz; z++)
                for (int x = 0; x < sx; x++, n++) {
                    int nx = rx(r, x, z), nz = rz(r, x, z);
                    o.a[o.i(nx, y, nz)] = map[a[n]];
                    if (!tags.isEmpty()) { CompoundTag t = tags.get(n); if (t != null) o.tags.put(o.i(nx, y, nz), com.fallencities.cable.Link.turn(t, r)); }
                }
        for (Ent e : ents) {
            double ex = switch (r) { case CLOCKWISE_90 -> sz - e.z; case CLOCKWISE_180 -> sx - e.x; default -> e.z; };
            double ez = switch (r) { case CLOCKWISE_90 -> e.x; case CLOCKWISE_180 -> sz - e.z; default -> sx - e.x; };
            o.ents.add(new Ent(ex, e.y, ez, com.fallencities.Vehicles.turn(e.tag, r)));
        }
        if (over != null) o.over = over.facing(f);
        return o;
    }

    /** Copia con n capas más por arriba. */
    Vox taller(int n) {
        Vox o = new Vox(sx, sy + n, sz, g);
        for (int k = 1; k < pal.size(); k++) o.id(pal.get(k));
        System.arraycopy(a, 0, o.a, 0, a.length);
        o.tags.putAll(tags);
        o.ents.addAll(ents); o.cars.addAll(cars);
        return o;
    }

    private int rx(Rotation r, int x, int z) {
        return switch (r) { case CLOCKWISE_90 -> sz - 1 - z; case CLOCKWISE_180 -> sx - 1 - x; default -> z; };
    }

    private int rz(Rotation r, int x, int z) {
        return switch (r) { case CLOCKWISE_90 -> x; case CLOCKWISE_180 -> sz - 1 - z; default -> sx - 1 - x; };
    }

    /** Pega otro volumen dentro de este (los null no pisan). */
    public void paste(Vox o, int px, int py, int pz) {
        for (int y = 0; y < o.sy; y++)
            for (int z = 0; z < o.sz; z++)
                for (int x = 0; x < o.sx; x++) {
                    BlockState s = o.get(x, y, z);
                    if (s == null) continue;
                    set(px + x, py + y, pz + z, s);
                    CompoundTag t = o.tagAt(x, y, z);
                    if (t != null) tag(px + x, py + y, pz + z, t);
                }
        List<Ent> own = new ArrayList<>();
        for (Ent e : o.ents) own.add(new Ent(e.x + px, e.y + py, e.z + pz, e.tag));
        ents.addAll(own);
        if (o.sound) cars.add(new Wrecks.Parked(o, px, py, pz, o.sx, o.sy, o.sz, null));
        for (Wrecks.Parked c : o.cars) cars.add(new Wrecks.Parked(c.vox(), c.x() + px, c.y() + py, c.z() + pz, c.w(), c.h(), c.d(), c.mark() == null ? null : own.get(o.ents.indexOf(c.mark()))));
    }
}
