package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.IV;
import com.fallencities.Struct;
import com.fallencities.Vehicles;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Prop;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Señales, semáforos, farolas y objetos de los paquetes de Immersive Vehicles. Son sus bloques con sus datos, así que se guardan con el chunk.
 * Las calles se leen de las columnas: un poste en algunas esquinas de los cruces, alguno suelto en la acera o el arcén y conos en la calzada,
 * todo viejo: torcido, sin su señal o partido.
 */
public final class IVProps {
    private IVProps() {}

    /** Bloques puestos; lo leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder PLACED = new java.util.concurrent.atomic.LongAdder();

    private static final String PACK = "mtsofficialpack";
    private static final String[] CORNER = {"stop", "stop", "stop", "crosswalk", "crosswalk", "yield", "donotenter", "oneway_left", "oneway_right", "noparking", "priority"},
            SIDE = {"noparking", "noparking", "speedlimit", "speedlimit", "bump", "crosswalk", "turn_left", "turn_right", "deadend"},
            ROADSIDE = {"speedlimit", "speedlimit", "speedlimit", "highway", "highwayend", "route", "route", "bump", "cow", "restrictionsend"},
            AMMO = {"prop1", "prop2", "prop3", "prop4", "prop5"};

    private static volatile Block pole, decor;

    static boolean ours(BlockState s) { Block b = s.getBlock(); return b == pole || b == decor; }

    static void run(W w, WorldPlan p, City city, Cols cols) {
        double rate = FCConfig.IV_PROPS.get();
        if (rate <= 0 || !IV.has(PACK, "pole_core")) return;
        if (pole == null) {
            pole = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("mts", "pole")).orElse(null);
            decor = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("mts", "decor")).orElse(null);
            if (pole == null || decor == null) return;
        }
        if (cols.any) streets(w, p, city, cols, rate);
        landmarks(w, p, rate);
    }

    /* ---------- calles y carreteras ---------- */

    private static boolean paved(Cols c, int x, int z) { byte k = c.kind[c.i(x, z)]; return k == Cols.LANE || k == Cols.ROAD; }

    private static void streets(W w, WorldPlan p, City city, Cols c, double rate) {
        boolean[] done = new boolean[9];
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int i = c.i(x, z);
            byte k = c.kind[i];
            boolean walk = k == Cols.WALK || k == Cols.GREEN, verge = k == Cols.NONE;
            if (!walk && !verge) continue;
            int px = paved(c, x + 1, z) ? 1 : paved(c, x - 1, z) ? -1 : 0, pz = paved(c, x, z + 1) ? 1 : paved(c, x, z - 1) ? -1 : 0;
            if (px == 0 && pz == 0) continue;
            int near = px != 0 ? c.i(x + px, z) : c.i(x, z + pz);
            boolean road = c.kind[near] == Cols.ROAD || city == null || verge;
            int y = c.h2[near] >> 1;
            // hacia la calzada; la señal mira a lo largo, a quien llega
            int face = px != 0 ? (px > 0 ? 1 : 3) : (pz > 0 ? 2 : 0);
            if (px != 0 && pz != 0 && walk) { // esquina de cruce: como mucho una por cada 8 x 8
                Rand r = new Rand(Rand.hash(p.seed ^ 0x1F7C0L, x >> 3, z >> 3));
                int q = ((z - w.z0) >> 3) * 3 + ((x - w.x0) >> 3);
                if (done[q] || !r.chance(.22 * rate)) continue;
                done[q] = true;
                if (city != null && r.chance(city.mega ? .35 : .15)) post(w, c, r, x, y, z, 4, "pole_trafficsignal", r.chance(.5) ? px > 0 ? 1 : 3 : pz > 0 ? 2 : 0);
                else post(w, c, r, x, y, z, 3, "sign_" + r.pick(CORNER), r.chance(.5) ? px > 0 ? 1 : 3 : pz > 0 ? 2 : 0);
                continue;
            }
            Rand r = new Rand(Rand.hash(p.seed ^ 0x1F7C1L, x, z));
            if (road) { if (r.chance(.007 * rate)) post(w, c, r, x, y, z, 3, "sign_" + r.pick(ROADSIDE), px != 0 ? (r.chance(.5) ? 0 : 2) : (r.chance(.5) ? 1 : 3)); continue; }
            double d = r.d();
            if (d < .0035 * rate) post(w, c, r, x, y, z, 3, "sign_" + r.pick(SIDE), px != 0 ? (r.chance(.5) ? 0 : 2) : (r.chance(.5) ? 1 : 3));
            else if (d < .0055 * rate) post(w, c, r, x, y, z, 5, "pole_streetlight", face);
            else if (d < .0061 * rate) thing(w, c, r, x, y, z, "telephonebooth", "mtsofficialpack", face);
        }
        // un corte de tráfico olvidado: unos pocos conos junto al bordillo
        Rand r = new Rand(Rand.hash(p.seed ^ 0x1F7C2L, w.x0 >> 4, w.z0 >> 4));
        if (!r.chance(.035 * rate)) return;
        for (int t = 0; t < 12; t++) {
            int x = w.x0 + r.i(2, 13), z = w.z0 + r.i(2, 13);
            if (!paved(c, x, z)) continue;
            int dx = r.chance(.5) ? 1 : 0, dz = 1 - dx;
            String what = r.chance(.75) ? "trafficcone" : "crashbarrier";
            for (int n = -2; n <= 2; n += what.equals("trafficcone") ? 2 : 1) {
                int a = x + dx * n, b = z + dz * n;
                if (a >= w.x0 && a < w.x0 + 16 && b >= w.z0 && b < w.z0 + 16 && paved(c, a, b) && !r.chance(.2)) thing(w, c, r, a, c.h2[c.i(a, b)] >> 1, b, what, PACK, dx == 1 ? 0 : 1);
            }
            return;
        }
    }

    /* ---------- recintos ---------- */

    /** Munición tirada en las bases, conos en aeropuertos, desguaces y áreas de servicio. */
    private static void landmarks(W w, WorldPlan p, double rate) {
        for (Landmarks.Spot s : p.landmarks.touching(w.x0 + 8, w.z0 + 8, 0)) {
            String[] what = s.type == Struct.MILITARY ? AMMO : s.type == Struct.AIRPORT || s.type == Struct.TRUCKSTOP || s.type == Struct.JUNKYARD || s.type == Struct.HARBOR ? new String[]{"trafficcone"} : null;
            if (what == null) continue;
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7C3L, w.x0 >> 4, w.z0 >> 4));
            if (!r.chance(.25 * rate)) return;
            for (int n = r.i(1, 3), t = 0; t < 20 && n > 0; t++) {
                int x = w.x0 + r.i(16), z = w.z0 + r.i(16);
                if (x >= s.x0 && z >= s.z0 && x < s.x0 + s.sizeX() && z < s.z0 + s.sizeZ() && thing(w, null, r, x, s.g, z, r.pick(what), PACK, r.i(4))) n--;
            }
            return;
        }
    }

    /* ---------- bloques ---------- */

    /** La primera celda libre sobre suelo firme cerca de la cota y, o MIN_VALUE. */
    private static int stand(W w, int x, int y, int z) {
        for (int k = y + 2; k >= y - 1; k--) {
            BlockState below = w.get(x, k - 1, z);
            if (!w.get(x, k, z).isAir() || below.isAir()) continue;
            return ours(below) || !below.getFluidState().isEmpty() || !below.blocksMotion() ? Integer.MIN_VALUE : k;
        }
        return Integer.MIN_VALUE;
    }

    /** ¿Es un hueco apartado para un vehículo de Create? */
    private static boolean reserved(W w, Cols c, int x, int z) {
        if (c == null) return false;
        Object ref = c.ref[c.i(x, z)];
        if (ref instanceof City city) for (Prop q : city.propsAt(w.x0 >> 4, w.z0 >> 4))
            if (q.type().startsWith(Vehicles.PREFIX) && x >= q.x() && x < q.x() + q.w() && z >= q.z() && z < q.z() + q.d()) return true;
        return false;
    }

    private static CompoundTag item(CompoundTag t, String pack, String name) {
        t.putString("packID", pack);
        t.putString("systemName", name);
        t.putString("subName", "");
        return t;
    }

    private static CompoundTag entity(String pack, String name) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "mts:builder_base");
        return item(t, pack, name);
    }

    /** Poste de size bloques con la pieza arriba, mirando a face (0 norte, 1 este, 2 sur, 3 oeste). Algunos, partidos o sin nada. */
    private static void post(W w, Cols c, Rand r, int x, int y, int z, int size, String part, int face) {
        int base = stand(w, x, y, z);
        if (base == Integer.MIN_VALUE || reserved(w, c, x, z)) return;
        boolean broken = r.chance(.1), bare = broken || r.chance(.08);
        if (broken) size = r.i(1, 2);
        for (int k = 0; k < size; k++) if (!w.get(x, base + k, z).isAir()) return;
        double lean = r.chance(.3) ? r.i(-7, 7) : 0;
        String[] sides = {"NORTH", "EAST", "SOUTH", "WEST"};
        for (int k = 0; k < size; k++) {
            CompoundTag t = entity(PACK, "pole_core");
            t.put("NONE", item(new CompoundTag(), PACK, "pole_core"));
            if (k == size - 1 && !bare) {
                CompoundTag s = item(new CompoundTag(), PACK, part);
                if (part.equals("sign_speedlimit")) s.putString("texttext", r.pick("30", "40", "50", "60", "80"));
                if (part.equals("sign_route")) s.putString("texttext", "" + r.i(1, 99));
                t.put(sides[face], s);
            }
            // solo la pieza de arriba se tuerce: el poste sigue entero
            if (k == size - 1 && lean != 0) t.putDouble("anglesz", lean);
            w.set(x, base + k, z, pole.defaultBlockState(), t);
            PLACED.increment();
        }
    }

    private static boolean thing(W w, Cols c, Rand r, int x, int y, int z, String name, String pack, int face) {
        int base = stand(w, x, y, z);
        if (base == Integer.MIN_VALUE || reserved(w, c, x, z)) return false;
        CompoundTag t = entity(pack, name);
        t.putDouble("anglesy", face * 90 + (name.equals("trafficcone") ? r.i(-25, 25) : 0));
        w.set(x, base, z, decor.defaultBlockState(), t);
        PLACED.increment();
        return true;
    }
}
