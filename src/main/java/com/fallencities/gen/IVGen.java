package com.fallencities.gen;

import com.fallencities.FCConfig;
import com.fallencities.IV;
import com.fallencities.Struct;
import com.fallencities.Vehicles;
import com.fallencities.plan.Big;
import com.fallencities.plan.City;
import com.fallencities.plan.Cols;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.Lot;
import com.fallencities.plan.Prop;
import com.fallencities.plan.Road;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Vehículos de Immersive Vehicles abandonados. Cada recinto reparte unas pocas plazas entre sus chunks según su semilla, y las calles, como
 * mucho uno por cada 4 x 4 chunks: nunca más de uno por chunk. Van como entidades en el chunk que se genera, así que se colocan una sola
 * vez y se guardan con él. Se apoyan en lo que ya esté dibujado, sin contar con el interior de cada recinto.
 */
public final class IVGen {
    private IVGen() {}

    /** Vehículos puestos y tiempo gastado; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder PLACED = new java.util.concurrent.atomic.LongAdder(), NANOS = new java.util.concurrent.atomic.LongAdder();

    /** Clases repetidas = más probables. */
    private static final String[] STREET = {"coche", "coche", "coche", "coche", "coche", "coche", "coche", "coche", "furgoneta", "furgoneta", "furgoneta", "taxi", "policia", "camion", "bus", "quad"},
            PARKING = {"coche", "coche", "coche", "coche", "furgoneta", "taxi", "quad"}, GAS = {"coche", "coche", "coche", "furgoneta", "camion"},
            POLICE = {"policia"}, FIRE = {"bomberos"}, HOSPITAL = {"furgoneta"}, JUNK = {"coche", "coche", "coche", "coche", "furgoneta", "furgoneta", "camion", "bus", "quad", "helicoptero", "avioneta"},
            TRUCKS = {"camion", "camion", "coche", "furgoneta", "bus"}, ARMY = {"tanque", "tanque", "camion", "furgoneta", "quad"}, HARBOR = {"camion", "furgoneta", "coche"}, CAMP = {"quad", "furgoneta"};

    static final boolean DEBUG = Boolean.getBoolean("fc.ivdebug") || true;
    static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.LongAdder> WHY = new java.util.concurrent.ConcurrentHashMap<>();
    static void why(String s) { WHY.computeIfAbsent(s, k -> new java.util.concurrent.atomic.LongAdder()).increment(); }
    public static String reasons() { return new java.util.TreeMap<>(WHY).toString(); }

    static void run(W w, WorldPlan p, City city, Cols cols) {
        double rate = FCConfig.IV_VEHICLES.get();
        if (rate <= 0 || !(w.chunk instanceof net.minecraft.world.level.chunk.ProtoChunk) || IV.models("coche").isEmpty()) return;
        long t0 = System.nanoTime();
        // uno por chunk: el primero que lo consiga
        if (!landmarks(w, p, rate) && !(city != null && (bigs(w, city, rate) || lots(w, p, city.lots, city, rate))) && !roads(w, p, city, rate) && city != null && cols.any) street(w, p, city, cols, rate);
        NANOS.add(System.nanoTime() - t0);
    }

    /* ---------- estructuras de fuera ---------- */

    private static boolean landmarks(W w, WorldPlan p, double rate) {
        for (Landmarks.Spot s : p.landmarks.touching(w.x0 + 8, w.z0 + 8, 12)) {
            int x1 = s.x0 + s.sizeX() - 1, z1 = s.z0 + s.sizeZ() - 1;
            if (s.x0 > w.x0 + 15 || x1 < w.x0 || s.z0 > w.z0 + 15 || z1 < w.z0) continue;
            boolean done = switch (s.type) {
                case AIRPORT -> airport(w, s, rate);
                case MILITARY -> military(w, s, rate) || scattered(w, p, s.seed, s.x0, s.z0, x1, z1, s.g, 3, ARMY, .35, rate);
                case JUNKYARD -> scattered(w, p, s.seed, s.x0, s.z0, x1, z1, s.g, 8, JUNK, .85, rate);
                case TRUCKSTOP -> scattered(w, p, s.seed, s.x0, s.z0, x1, z1, s.g, 4, TRUCKS, .35, rate);
                case HARBOR -> scattered(w, p, s.seed, s.x0, s.z0, x1, z1, s.g, 4, HARBOR, .35, rate);
                case SURVIVOR_CAMP -> scattered(w, p, s.seed, s.x0, s.z0, x1, z1, s.g, 1, CAMP, .15, rate);
                default -> false;
            };
            if (done) return true;
        }
        return false;
    }

    /** Aviones y helicópteros en las plazas del aeropuerto que no usan los de Create, dos aviones tirados en la pista y coches en su aparcamiento. */
    private static boolean airport(W w, Landmarks.Spot s, double rate) {
        var bays = Bays.of(s);
        for (int i = 0; i < bays.size(); i++) {
            Bays.Bay b = bays.get(i);
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7A0L, i, 0));
            String[] kinds = switch (b.kind()) {
                case Vehicles.PLANE -> new String[]{"avioneta", "avioneta", "avioneta", "avion", "militar"};
                case Vehicles.HELI -> new String[]{"helicoptero"};
                case Vehicles.STREET -> new String[]{"coche", "furgoneta", "camion", "bus"};
                default -> null;
            };
            double odds = b.kind().equals(Vehicles.HELI) ? .8 : b.kind().equals(Vehicles.PLANE) ? .6 : .4;
            if (kinds != null && b.car() == null && r.chance(odds * rate) && inBay(w, s, r, b, kinds, .25)) return true;
        }
        for (int i = 0; i < 2; i++) { // en la pista, atravesados o alineados
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7A1L, i, 0));
            int[] c = s.world(i == 0 ? r.i(120, 320) : r.i(520, 720), r.i(com.fallencities.build.Airport.AXIS - 12, com.fallencities.build.Airport.AXIS + 12));
            if (c[0] >> 4 != w.x0 >> 4 || c[1] >> 4 != w.z0 >> 4 || !r.chance(.7 * rate)) continue;
            float yaw = Bays.toward(s, net.minecraft.core.Direction.EAST).toYRot() * -1 + (r.chance(.6) ? r.i(-8, 8) : r.i(-60, 60));
            String kind = r.pick("avioneta", "avioneta", "avion", "militar");
            IV.Model m = IV.pick(r, kind, q -> true);
            if (m != null && put(w, r, m, c[0] + .5, c[1] + .5, s.g, yaw, .45, true)) return true;
        }
        return false;
    }

    /** Las plazas libres de la base: blindados y camiones en las explanadas, helicópteros y aviones en los helipuertos. */
    private static boolean military(W w, Landmarks.Spot s, double rate) {
        var bays = Bays.of(s);
        for (int i = 0; i < bays.size(); i++) {
            Bays.Bay b = bays.get(i);
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7A2L, i, 0));
            String[] kinds = switch (b.kind()) {
                case Vehicles.ARMY -> new String[]{"tanque", "tanque", "camion", "furgoneta", "quad"};
                case Vehicles.HELI -> new String[]{"helicoptero"};
                case Vehicles.PLANE -> new String[]{"militar", "militar", "helicoptero", "avioneta"};
                default -> null;
            };
            if (kinds != null && b.car() == null && r.chance((b.kind().equals(Vehicles.ARMY) ? .35 : .6) * rate) && inBay(w, s, r, b, kinds, .3)) return true;
        }
        return false;
    }

    /** En el centro de una plaza, mirando como ella. La pone el chunk de ese centro, que solo puede mirar su parte: la plaza ya nace despejada. */
    private static boolean inBay(W w, Landmarks.Spot s, Rand r, Bays.Bay b, String[] kinds, double wreck) {
        double cx = b.x() + b.w() / 2.0, cz = b.z() + b.d() / 2.0;
        if ((int) Math.floor(cx) >> 4 != w.x0 >> 4 || (int) Math.floor(cz) >> 4 != w.z0 >> 4) return false;
        boolean alongX = b.w() > b.d();
        float yaw = alongX ? 90 : 0;
        if (r.chance(.5)) yaw += 180;
        float a = yaw;
        double room = alongX ? b.d() : b.w(), len = alongX ? b.w() : b.d();
        IV.Model m = null;
        for (int k = 0; k < 6 && m == null; k++) m = IV.pick(r, r.pick(kinds), q -> q.maxX - q.minX <= room && q.maxZ - q.minZ <= len && q.height <= b.h());
        return m != null && put(w, r, m, cx, cz, s.g, a + r.i(-4, 4), wreck, true);
    }

    /* ---------- ciudad ---------- */

    /** Aparcamientos de estadios y centros comerciales: fuera del edificio. */
    private static boolean bigs(W w, City city, double rate) {
        for (Big b : city.bigs) {
            if (b.type != Struct.MALL && b.type != Struct.STADIUM) continue;
            for (int i = 0; i < 6; i++) {
                Rand r = new Rand(Rand.hash(b.seed ^ 0x1F7B0L, i, 0));
                if (!chosen(w, r, b.x0, b.z0, b.x1, b.z1) || !r.chance(.8 * rate)) continue;
                if (search(w, r, PARKING, b.level, b.x0, b.z0, b.x1, b.z1, .3, city, null, (x, z) -> x >= b.bx0 - 1 && x <= b.bx1 + 1 && z >= b.bz0 - 1 && z <= b.bz1 + 1)) return true;
            }
        }
        return false;
    }

    /** Gasolineras, aparcamientos y las puertas de comisarías, parques de bomberos y hospitales. */
    private static boolean lots(W w, WorldPlan p, java.util.List<Lot> lots, City city, double rate) {
        for (Lot l : lots) {
            String[] kinds = switch (l.type) { case "gas" -> GAS; case "parking" -> PARKING; case "police" -> POLICE; case "fire" -> FIRE; case "hospital" -> HOSPITAL; default -> null; };
            if (kinds == null) continue;
            // el recinto y lo que tiene delante, hasta la calle
            var f = l.front;
            int x0 = l.x0 - (f.getStepX() < 0 ? 12 : 0), x1 = l.x1 + (f.getStepX() > 0 ? 12 : 0), z0 = l.z0 - (f.getStepZ() < 0 ? 12 : 0), z1 = l.z1 + (f.getStepZ() > 0 ? 12 : 0);
            if (x0 > w.x0 + 15 || x1 < w.x0 || z0 > w.z0 + 15 || z1 < w.z0) continue;
            for (int i = 0; i < (l.type.equals("gas") ? 3 : 2); i++) {
                Rand r = new Rand(Rand.hash(l.seed ^ 0x1F7B1L, i, 0));
                if (chosen(w, r, x0, z0, x1, z1) && r.chance(.75 * rate) && search(w, r, kinds, l.level, x0, z0, x1, z1, .25, city, null, null)) return true;
            }
        }
        return false;
    }

    /** Las gasolineras y aparcamientos de carretera. */
    private static boolean roads(W w, WorldPlan p, City city, double rate) {
        for (Road road : p.roadsNear(w.x0 + 8, w.z0 + 8, 32)) if (lots(w, p, road.lots, city, rate)) return true;
        return false;
    }

    /** Un sitio posible por cada 4 x 4 chunks, en el bordillo o en un carril. Alguno, muy pocos, es un helicóptero caído. */
    private static void street(W w, WorldPlan p, City city, Cols cols, double rate) {
        int cx = w.x0 >> 4, cz = w.z0 >> 4;
        Rand r = new Rand(Rand.hash(p.seed ^ 0x1F7B2L, cx >> 2, cz >> 2));
        for (int i = 0; i < Math.min(3, Math.ceil(rate)); i++) {
            int qx = r.i(4), qz = r.i(4);
            if ((cx & 3) != qx || (cz & 3) != qz || !r.chance(Math.min(1, rate - i) * (city.mega ? .7 : .45))) continue;
            Rand mine = new Rand(Rand.hash(p.seed ^ 0x1F7B3L, cx, cz));
            String[] kinds = mine.chance(.015) ? new String[]{"helicoptero"} : STREET;
            search(w, mine, kinds, Integer.MIN_VALUE, w.x0, w.z0, w.x0 + 15, w.z0 + 15, .25, city, cols, null);
            return;
        }
    }

    /* ---------- sitio libre ---------- */

    /** ¿Le toca a este chunk esa plaza del rectángulo? */
    private static boolean chosen(W w, Rand r, int x0, int z0, int x1, int z1) {
        int cx = r.i(x0 >> 4, x1 >> 4), cz = r.i(z0 >> 4, z1 >> 4);
        return cx == w.x0 >> 4 && cz == w.z0 >> 4;
    }

    /** n plazas repartidas por los chunks de un recinto, en cualquier hueco llano a su cota. */
    private static boolean scattered(W w, WorldPlan p, long seed, int x0, int z0, int x1, int z1, int y, int n, String[] kinds, double wreck, double rate) {
        for (int i = 0; i < Math.ceil(n * rate); i++) {
            Rand r = new Rand(Rand.hash(seed ^ 0x1F7B4L, i, 0));
            if (chosen(w, r, x0, z0, x1, z1) && i < n * rate + r.d() - .5 && search(w, r, kinds, y, x0, z0, x1, z1, wreck, null, null, null)) return true;
        }
        return false;
    }

    private interface Banned { boolean at(int x, int z); }

    /**
     * Prueba sitios del rectángulo dentro del chunk hasta que uno quepa. Con cols, solo en calzada y a lo largo de la calle; y = cota del
     * suelo, o MIN_VALUE para la de la calle.
     */
    private static boolean search(W w, Rand r, String[] kinds, int y, int x0, int z0, int x1, int z1, double wreck, City city, Cols cols, Banned banned) {
        int ax = Math.max(x0, w.x0), az = Math.max(z0, w.z0), bx = Math.min(x1, w.x0 + 15), bz = Math.min(z1, w.z0 + 15);
        for (int k = 0; k < 24; k++) {
            if (ax > bx || az > bz) return false;
            int x = r.i(ax, bx), z = r.i(az, bz);
            int ref = y;
            float yaw = r.i(4) * 90;
            if (cols != null) {
                int i = cols.i(x, z);
                if (!paved(cols.kind[i])) { why("calle: columna " + cols.kind[i]); continue; }
                ref = cols.h2[i] >> 1;
                // a lo largo de la calle: hacia donde la calzada sigue más
                boolean alongX = run(w, cols, x, z, 1, 0) > run(w, cols, x, z, 0, 1);
                yaw = (alongX ? 90 : 0) + (r.chance(.5) ? 180 : 0);
                yaw += r.chance(.12) ? r.i(-35, 35) : r.i(-5, 5);
            }
            IV.Model m = IV.pick(r, r.pick(kinds), q -> true);
            if (m == null) continue;
            why((cols != null ? "calle" : "recinto") + " intento");
            if (fits(w, m, x + .5, z + .5, ref, yaw, city, cols, banned, false)) return put(w, r, m, x + .5, z + .5, ref, yaw, wreck, false);
        }
        return false;
    }

    private static boolean paved(byte k) { return k == Cols.LANE || k == Cols.ROAD || k == Cols.PLAZA; }

    private static int run(W w, Cols c, int x, int z, int dx, int dz) {
        int n = 0;
        for (int s = -1; s <= 1; s += 2) for (int k = 1; k < 16; k++) {
            int a = x + s * dx * k, b = z + s * dz * k;
            if (a < c.x0 || b < c.z0 || a >= c.x0 + Cols.N || b >= c.z0 + Cols.N || !paved(c.kind[c.i(a, b)])) break;
            n++;
        }
        return n;
    }

    /** El rectángulo que ocupa en el mundo con su centro en (cx,cz): {x0, x1, z0, z1}. */
    private static double[] box(IV.Model m, double cx, double cz, float yaw) {
        double a = Math.toRadians(yaw), cos = Math.abs(Math.cos(a)), sin = Math.abs(Math.sin(a)), hw = (m.maxX - m.minX) / 2, hl = (m.maxZ - m.minZ) / 2;
        double dx = hw * cos + hl * sin, dz = hw * sin + hl * cos;
        return new double[]{cx - dx, cx + dx, cz - dz, cz + dz};
    }

    /** Altura de la cara de arriba del suelo de una columna, buscando de y+1 a y-2; NaN si no lo hay o no sirve para apoyar. */
    private static double floor(W w, int x, int z, int y) {
        for (int k = y + 1; k >= y - 2; k--) {
            BlockState b = w.get(x, k, z);
            if (!b.getFluidState().isEmpty()) { why("suelo liquido"); return Double.NaN; }
            VoxelShape s = b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (s.isEmpty()) continue;
            var box = s.bounds();
            if (box.minX < .1 && box.maxX > .9 && box.minZ < .1 && box.maxZ > .9 && box.maxY <= 1 && box.maxY >= .5) return k + box.maxY;
            why("suelo " + b.getBlock()); return Double.NaN;
        }
        return Double.NaN;
    }

    /** Cota de apoyo del rectángulo (recortado al chunk), o NaN si no está llano y libre. */
    private static double level(W w, double[] b, int y, double height) {
        int x0 = (int) Math.floor(b[0]), x1 = (int) Math.floor(b[1]), z0 = (int) Math.floor(b[2]), z1 = (int) Math.floor(b[3]);
        double lo = 1e9, hi = -1e9;
        for (int x = Math.max(x0, w.x0); x <= Math.min(x1, w.x0 + 15); x++) for (int z = Math.max(z0, w.z0); z <= Math.min(z1, w.z0 + 15); z++) {
            double f = floor(w, x, z, y);
            if (Double.isNaN(f)) return Double.NaN;
            lo = Math.min(lo, f); hi = Math.max(hi, f);
        }
        if (hi - lo > .5) { why("desnivel"); return Double.NaN; }
        for (int x = Math.max(x0, w.x0); x <= Math.min(x1, w.x0 + 15); x++) for (int z = Math.max(z0, w.z0); z <= Math.min(z1, w.z0 + 15); z++)
            for (int k = (int) Math.ceil(hi - .01); k < hi + height; k++) {
                BlockState s = w.get(x, k, z);
                if (!s.getFluidState().isEmpty() || IVProps.ours(s) || !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) { why("estorba " + s.getBlock() + " a " + (int) (k - hi)); return Double.NaN; }
            }
        return hi;
    }

    /** whole = false exige que quepa entero en el chunk, para poder mirarlo todo. */
    private static boolean fits(W w, IV.Model m, double cx, double cz, int y, float yaw, City city, Cols cols, Banned banned, boolean partial) {
        double[] b = box(m, cx, cz, yaw);
        if (!partial && (b[0] < w.x0 || b[1] >= w.x0 + 16 || b[2] < w.z0 || b[3] >= w.z0 + 16)) return false;
        int x0 = (int) Math.floor(b[0]), x1 = (int) Math.floor(b[1]), z0 = (int) Math.floor(b[2]), z1 = (int) Math.floor(b[3]);
        if (cols != null) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!paved(cols.kind[cols.i(x, z)])) { why("fuera de calzada"); return false; }
        if (banned != null) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (banned.at(x, z)) return false;
        // los sitios apartados para los vehículos de Create se ven vacíos hasta que llega alguien
        if (city != null) for (Prop p : city.propsAt(w.x0 >> 4, w.z0 >> 4))
            if (p.type().startsWith(Vehicles.PREFIX) && p.x() <= x1 && p.x() + p.w() > x0 && p.z() <= z1 && p.z() + p.d() > z0) return false;
        return !Double.isNaN(level(w, b, y, m.height));
    }

    /** Monta el vehículo y lo deja en el chunk con las ruedas en el suelo. partial: la plaza se sabe libre y solo se mira lo que cae aquí. */
    private static boolean put(W w, Rand r, IV.Model m, double cx, double cz, int y, float yaw, double wreck, boolean partial) {
        double floor = level(w, box(m, cx, cz, yaw), y, m.height);
        if (Double.isNaN(floor)) return false;
        // el origen del vehículo no está en su centro: +z del modelo mira a (sin, cos)
        double a = Math.toRadians(yaw), mx = (m.minX + m.maxX) / 2, mz = (m.minZ + m.maxZ) / 2;
        double x = cx - (mx * Math.cos(a) + mz * Math.sin(a)), z = cz - (-mx * Math.sin(a) + mz * Math.cos(a));
        IV.Built v = IV.build(m, r, wreck);
        if (v == null) return false;
        double h = floor + v.lift() + .1;
        // la entidad va donde esté su centro, que es lo que cae en el chunk; IV usa su propia posición
        var tag = v.tag();
        tag.putDouble("positionx", x); tag.putDouble("positiony", h); tag.putDouble("positionz", z);
        tag.putDouble("anglesy", yaw);
        w.entity(Math.max(w.x0, Math.min(w.x0 + 15.9, x)), h, Math.max(w.z0, Math.min(w.z0 + 15.9, z)), tag);
        PLACED.increment();
        if (DEBUG) System.out.printf("IVDEBUG puesto %s:%s en %.1f %.2f %.1f chunk %d %d%n", m.pack, m.name, x, h, z, w.x0 >> 4, w.z0 >> 4);
        return true;
    }
}
