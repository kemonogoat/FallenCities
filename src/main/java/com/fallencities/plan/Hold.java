package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Struct;
import com.fallencities.Survivors;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Base de supervivientes de una metrópolis: un edificio grande de los que ya tiene su plano, como mucho uno por ciudad. No cambia el reparto de parcelas;
 * gen/HoldGen lo fortifica por encima. Función pura de la ciudad.
 */
public final class Hold {
    /** Enteros, con plantas y con sitio para vivir. Quedan fuera los rascacielos, las ruinas, los monumentos, las estaciones y los recintos de plan/Big. */
    private static final Set<String> FIT = Set.of("hospital", "mall", "school", "hotel", "flats", "office", "police", "motel");
    /** Importados que por el nombre están caídos, inclinados o no son para vivir. */
    private static final java.util.regex.Pattern BAD = java.util.regex.Pattern.compile("ruina|derrumbe|caido|inclinad|volcad|roto|partid|hueca|garaje|muralla|teatro|granja|invernadero");
    /** Puestos libres bajo techo que necesita y tope, los de su mejor planta, plantas y alto. */
    private static final int ROOM = 900, MOST = 9000, WIDE = 350, FLOORS = 3, TALL = 84;
    private static final Map<City, Optional<Hold>> ALL = new ConcurrentHashMap<>();

    public final Lot lot;
    public final Survivors.Side side;
    public final long seed;
    /** Lo que guarda gen/HoldGen entre chunks. Usar synchronized (hold). */
    public Object cache;

    private Hold(Lot lot, Survivors.Side side, long seed) { this.lot = lot; this.side = side; this.seed = seed; }

    public static void clear() { ALL.clear(); ROOFS.clear(); }

    private static final Map<City, List<Hold>> ROOFS = new ConcurrentHashMap<>();

    /**
     * Azoteas con un campamento hostil: las de los edificios más altos de la metrópolis, separadas entre sí. Alguna puede quedarse sin él si arriba no hay
     * sitio, cosa que solo se sabe al construir el edificio.
     */
    public static List<Hold> roofs(City c) {
        List<Hold> l = ROOFS.get(c);
        if (l == null) synchronized (c.lots) { l = ROOFS.computeIfAbsent(c, Hold::tops); }
        return l;
    }

    private static List<Hold> tops(City c) {
        List<Hold> l = new ArrayList<>();
        int most = c.mega && !c.pripyat ? FCConfig.ROOFS.get() : 0, left = most * 3;
        if (most == 0) return l;
        Hold home = of(c);
        WorldPlan w = WorldPlan.current();
        Crater k = w == null ? null : Crater.of(w, c);
        Rift g = Rift.of(w, c);
        List<Lot> q = new ArrayList<>(c.lots);
        q.removeIf(o -> o.empty() || o.height < 4 || (o.x1 - o.x0 + 1) * (o.z1 - o.z0 + 1) < 180 || home != null && home.lot == o || k != null && k.at((o.x0 + o.x1) / 2., (o.z0 + o.z1) / 2.) < Crater.FAR || g != null && g.hits(o.x0, o.z0, o.x1, o.z1, 16));
        q.sort(Comparator.comparingInt((Lot o) -> -o.height).thenComparingInt(o -> o.x0).thenComparingInt(o -> o.z0));
        next:
        for (Lot o : q) {
            if (l.size() == most || left == 0) break;
            for (Hold h : l) if (Math.abs(h.lot.x0 + h.lot.x1 - o.x0 - o.x1) + Math.abs(h.lot.z0 + h.lot.z1 - o.z0 - o.z1) < 120) continue next;
            Hold h = new Hold(o, Survivors.Side.HOSTILE, Rand.hash(o.seed, 0x7A07, 0xCA4));
            left--;
            if (com.fallencities.gen.HoldGen.height(h) != null) l.add(h); // hay azoteas sin sitio: agujas, coronas, ruinas
        }
        return l;
    }

    /** La de esa ciudad, o null. La primera vez construye algún edificio: fuera del hilo del servidor. */
    public static Hold of(City c) {
        Optional<Hold> h = ALL.get(c);
        if (h == null) synchronized (c.lots) { h = ALL.computeIfAbsent(c, k -> Optional.ofNullable(find(k))); }
        return h.orElse(null);
    }

    private static Hold find(City c) {
        if (!c.mega || c.pripyat || !Struct.SURVIVOR_BASE.on()) return null;
        Rand r = new Rand(Rand.hash(c.seed, 0x401D, 0xBA5E));
        if (!r.chance(FCConfig.BASE_CHANCE.get())) return null;
        List<Lot> l = new ArrayList<>();
        WorldPlan w = WorldPlan.current();
        Crater k = w == null ? null : Crater.of(w, c);
        Rift g = Rift.of(w, c);
        for (Lot q : c.lots) {
            if (k != null && k.at((q.x0 + q.x1) / 2., (q.z0 + q.z1) / 2.) < Crater.FAR) continue; // derribado por la bomba
            if (g != null && g.hits(q.x0, q.z0, q.x1, q.z1, 16)) continue; // partido por la grieta, o a punto de caer
            if (q.big != null || !FIT.contains(q.type) && (!q.type.startsWith("pack:") || BAD.matcher(q.type).find()) || (q.x1 - q.x0 + 1) * (q.z1 - q.z0 + 1) < 1000) continue;
            double d = c.dist((q.x0 + q.x1) / 2., (q.z0 + q.z1) / 2.);
            if (d > .12 && d < .85) l.add(q);
        }
        // de los que ocupan más suelo, uno cualquiera; se comprueba que por dentro se pueda andar y vivir
        l.sort(Comparator.comparingInt((Lot q) -> -(q.x1 - q.x0 + 1) * (q.z1 - q.z0 + 1)).thenComparingInt(q -> q.x0).thenComparingInt(q -> q.z0));
        if (l.size() > 20) l = new ArrayList<>(l.subList(0, 20));
        while (!l.isEmpty()) {
            Lot q = l.remove(r.i(l.size()));
            Vox v = q.vox();
            if (v.sy - v.g > TALL) continue;
            Map<Integer, List<int[]>> f = new Walk(v).floors();
            int n = 0, most = 0;
            for (List<int[]> o : f.values()) { n += o.size(); most = Math.max(most, o.size()); }
            if (n >= ROOM && most >= WIDE && n <= MOST && f.size() >= FLOORS) return new Hold(q, Survivors.Side.pick(r), r.next());
        }
        FallenCities.LOG.debug("[FallenCities] {} sin edificio para supervivientes", c.name);
        return null;
    }

    /** ¿Vigilan ese punto? Para el hilo del servidor: solo contesta con lo ya calculado. */
    public static boolean guards(City c, int x, int z) {
        Optional<Hold> o = ALL.get(c);
        if (o == null || o.isEmpty()) return false;
        Lot q = o.get().lot;
        return x >= q.x0 - 14 && x <= q.x1 + 14 && z >= q.z0 - 14 && z <= q.z1 + 14;
    }

    /** La más cercana. Planea ciudades: tarda y va fuera del hilo del servidor. */
    public static Hold nearest(WorldPlan p, int x, int z, int rings) {
        if (!Struct.SURVIVOR_BASE.on() || FCConfig.BASE_CHANCE.get() == 0) return null;
        List<Site> l = new ArrayList<>();
        int s = FCConfig.SPACING.get(), gx = Math.floorDiv(x, s), gz = Math.floorDiv(z, s);
        for (int j = -rings; j <= rings; j++) for (int i = -rings; i <= rings; i++) { Site q = p.siteAt(gx + i, gz + j); if (q != null && q.mega()) l.add(q); }
        l.sort(Comparator.comparingDouble(q -> Math.hypot(x - q.cx(), z - q.cz())));
        for (Site q : l) { Hold h = of(p.cityAt(q)); if (h != null) return h; }
        return null;
    }

    /** Delante de la fachada, en la calle. */
    public BlockPos arrival() {
        int x = (lot.x0 + lot.x1) / 2, z = (lot.z0 + lot.z1) / 2;
        return switch (lot.front) {
            case SOUTH -> new BlockPos(x, lot.level + 1, lot.z1 + 9);
            case EAST -> new BlockPos(lot.x1 + 9, lot.level + 1, z);
            case WEST -> new BlockPos(lot.x0 - 9, lot.level + 1, z);
            default -> new BlockPos(x, lot.level + 1, lot.z0 - 9);
        };
    }

    /** Por dónde se anda dentro de un volumen, entrando desde la calle: camina, salta un bloque, cae hasta tres y trepa. */
    public static final class Walk {
        public final Vox v;
        /** Celdas que se atraviesan; se pueden cerrar al poner muebles. */
        public final boolean[] open;
        private final boolean[] climb;

        public Walk(Vox v) {
            this.v = v;
            open = new boolean[v.sx * v.sy * v.sz]; climb = new boolean[open.length];
            Map<BlockState, Integer> known = new java.util.IdentityHashMap<>();
            for (int y = 0, i = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++, i++) {
                BlockState b = v.get(x, y, z);
                int k = b == null ? 1 : known.computeIfAbsent(b, Walk::kind);
                open[i] = (k & 1) != 0; climb[i] = (k & 2) != 0;
            }
        }

        private static int kind(BlockState b) {
            var s = b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            boolean c = b.is(BlockTags.CLIMBABLE), o = c || b.getBlock() instanceof DoorBlock || b.getBlock() instanceof FenceGateBlock || s.isEmpty() || s.max(net.minecraft.core.Direction.Axis.Y) < .3;
            return (o ? 1 : 0) | (c ? 2 : 0);
        }

        private boolean in(int x, int y, int z) { return x >= 0 && z >= 0 && x < v.sx && z < v.sz && y >= 0 && y < v.sy; }

        public int i(int x, int y, int z) { return (y * v.sz + z) * v.sx + x; }

        /** Fuera de la parcela, calle a la altura del suelo. */
        public boolean open(int x, int y, int z) { return in(x, y, z) ? open[i(x, y, z)] : y > v.g; }

        public boolean climb(int x, int y, int z) { return in(x, y, z) && climb[i(x, y, z)]; }

        /** De pie sobre suelo, con sitio para la cabeza. */
        public boolean stand(int x, int y, int z) { return open(x, y, z) && open(x, y + 1, z) && !open(x, y - 1, z); }

        public boolean[] reach() {
            boolean[] ok = new boolean[open.length];
            int[] q = new int[open.length + 1];
            int n = 0;
            for (int x = 0; x < v.sx; x++) for (int z = 0; z < v.sz; z++) if (x == 0 || z == 0 || x == v.sx - 1 || z == v.sz - 1) for (int y = v.g; y <= v.g + 2; y++) if (stand(x, y, z) && !ok[i(x, y, z)]) { ok[i(x, y, z)] = true; q[n++] = i(x, y, z); }
            for (int h = 0; h < n; h++) {
                int y = q[h] / (v.sx * v.sz), z = q[h] % (v.sx * v.sz) / v.sx, x = q[h] % v.sx;
                for (int k = 0; k < 6; k++) {
                    int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                    if (nx < 0 || nz < 0 || nx >= v.sx || nz >= v.sz) continue;
                    int lo = k > 3 ? k == 4 ? 1 : -1 : -3, hi = k > 3 ? lo : 1;
                    for (int dy = lo; dy <= hi; dy++) {
                        int ny = y + dy;
                        if (ny < 1 || ny >= v.sy - 1 || !open(nx, ny, nz) || !open(nx, ny + 1, nz)) continue;
                        if (k > 3 && !climb(x, y, z) && !climb(x, ny, z) || dy > 0 && !open(x, y + 2, z)) continue;
                        boolean clear = true;
                        for (int t = dy; t < 0 && k < 4; t++) clear &= open(nx, ny - t + 1, nz);
                        if (!clear || !climb(nx, ny, nz) && open(nx, ny - 1, nz) && !climb(nx, ny - 1, nz)) continue;
                        int i = i(nx, ny, nz);
                        if (!ok[i]) { ok[i] = true; q[n++] = i; }
                    }
                }
            }
            return ok;
        }

        /** Techo a menos de quince bloques. */
        public boolean roofed(int x, int y, int z) { for (int k = 2; k < 15 && y + k < v.sy; k++) if (v.solid(x, y + k, z)) return true; return false; }

        /** Suelo pisable, bajo techo y al que se llega, por plantas (altura del aire). Solo las que dan para algo y sin sótanos, que la ciudad no siempre excava. */
        public Map<Integer, List<int[]>> floors() {
            boolean[] ok = reach();
            Map<Integer, List<int[]>> f = new TreeMap<>();
            for (int y = Math.max(1, v.g); y < v.sy - 1; y++) {
                List<int[]> l = new ArrayList<>();
                for (int z = 1; z < v.sz - 1; z++) for (int x = 1; x < v.sx - 1; x++) if (ok[i(x, y, z)] && v.empty(x, y, z) && v.empty(x, y + 1, z) && v.solid(x, y - 1, z) && roofed(x, y, z)) l.add(new int[]{x, y, z});
                if (l.size() >= 30) f.put(y, l);
            }
            return f;
        }
    }
}
