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
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Vehículos de Immersive Vehicles abandonados. Cada recinto reparte unas pocas plazas entre sus chunks según su semilla, y las calles, como
 * mucho uno por cada 3 x 3 chunks: nunca más de uno por chunk. Van como entidades en el chunk que se genera, así que se colocan una sola
 * vez y se guardan con él. Se apoyan en lo que ya esté dibujado, sin contar con el interior de cada recinto.
 */
public final class IVGen {
    private IVGen() {}

    /** Vehículos puestos y tiempo gastado; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.LongAdder PLACED = new java.util.concurrent.atomic.LongAdder(), NANOS = new java.util.concurrent.atomic.LongAdder();

    /** Clases repetidas = más probables. */
    private static final String[] STREET = {"coche", "coche", "coche", "coche", "coche", "coche", "coche", "coche", "furgoneta", "furgoneta", "furgoneta", "taxi", "policia", "camion", "bus", "quad"},
            PARKING = {"coche", "coche", "coche", "coche", "furgoneta", "taxi", "quad"}, GAS = {"coche", "coche", "coche", "furgoneta", "camion"},
            POLICE = {"policia"}, FIRE = {"bomberos"}, HOSPITAL = {"furgoneta"}, JUNK = {"coche", "coche", "coche", "coche", "furgoneta", "furgoneta", "camion", "quad", "taxi", "policia"}, JUNK_BIG = {"camion", "bus", "helicoptero", "helicoptero", "avioneta", "bomberos", "militar"},
            TRUCKS = {"camion", "camion", "coche", "furgoneta", "bus"}, ARMY = {"tanque", "tanque", "camion", "furgoneta", "quad"}, HARBOR = {"camion", "furgoneta", "coche"}, CAMP = {"quad", "furgoneta"};

    static final boolean DEBUG = Boolean.getBoolean("fc.ivdebug");
    static final java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.LongAdder> WHY = new java.util.concurrent.ConcurrentHashMap<>();
    static void why(String s) { if (DEBUG) WHY.computeIfAbsent(s, k -> new java.util.concurrent.atomic.LongAdder()).increment(); }
    public static String reasons() { return new java.util.TreeMap<>(WHY).toString(); }

    static void run(W w, WorldPlan p, City city, Cols cols) {
        double rate = FCConfig.IV_VEHICLES.get();
        if (rate <= 0 || !(w.chunk instanceof net.minecraft.world.level.chunk.ProtoChunk) || IV.models("coche").isEmpty()) return;
        long t0 = System.nanoTime();
        // las plazas fijas que toquen; si no hay ninguna, uno por chunk: el primero que lo consiga
        if (!landmarks(w, p, rate) && !(city != null && (bigs(w, p, city, rate) || lots(w, p, city.lots, city, cols, rate))) && !roads(w, p, city, cols, rate) && cols.any) street(w, p, city, cols, rate);
        NANOS.add(System.nanoTime() - t0);
    }

    /* ---------- estructuras de fuera ---------- */

    private static boolean landmarks(W w, WorldPlan p, double rate) {
        for (Landmarks.Spot s : p.landmarks.touching(w.x0 + 8, w.z0 + 8, 12)) {
            int x1 = s.x0 + s.sizeX() - 1, z1 = s.z0 + s.sizeZ() - 1;
            if (s.x0 > w.x0 + 15 || x1 < w.x0 || s.z0 > w.z0 + 15 || z1 < w.z0) continue;
            boolean done = false;
            for (Slot q : slots(s, rate)) done |= q.draw(w, s.g);
            if (done) return true;
            switch (s.type) {
                case AIRPORT -> done = runway(w, p, s, rate);
                case MILITARY -> done = scattered(w, p, s, 3, ARMY, .35, rate);
                case TRUCKSTOP -> done = scattered(w, p, s, 4, TRUCKS, .35, rate);
                case HARBOR -> done = scattered(w, p, s, 4, HARBOR, .35, rate);
                case SURVIVOR_CAMP -> done = scattered(w, p, s, 1, CAMP, .15, rate);
                default -> { }
            }
            if (done) return true;
        }
        return false;
    }

    /** Una plaza fija: qué vehículo, su centro y el rectángulo que ocupa. Puede pasar de un chunk a otro: cada uno despeja su parte y lo pone el del centro. */
    private record Slot(IV.Model m, double x, double z, float yaw, double wreck, int x0, int z0, int x1, int z1, int h, Rand r) {
        static Slot of(IV.Model m, double x, double z, float yaw, double wreck, Rand r) {
            double[] b = box(m, x, z, yaw);
            return new Slot(m, x, z, yaw, wreck, (int) Math.floor(b[0]), (int) Math.floor(b[2]), (int) Math.floor(b[1]), (int) Math.floor(b[3]), (int) Math.ceil(m.height + .3), r);
        }

        boolean over(int a0, int b0, int a1, int b1) { return a0 <= x1 && a1 >= x0 && b0 <= z1 && b1 >= z0; }

        /** Devuelve si toca este chunk. */
        boolean draw(W w, int g) {
            if (x0 > w.x0 + 15 || x1 < w.x0 || z0 > w.z0 + 15 || z1 < w.z0) return false;
            for (int a = Math.max(x0, w.x0); a <= Math.min(x1, w.x0 + 15); a++) for (int b = Math.max(z0, w.z0); b <= Math.min(z1, w.z0 + 15); b++) {
                for (int y = g + 1; y <= g + h; y++) if (!w.get(a, y, b).isAir()) w.set(a, y, b, com.fallencities.build.B.AIR);
                for (int y = g - 2; y <= g; y++) if (!(full(w.get(a, y, b)) == 1)) w.set(a, y, b, y == g ? "andesite" : "stone"); // socavones
            }
            if ((int) Math.floor(x) >> 4 == w.x0 >> 4 && (int) Math.floor(z) >> 4 == w.z0 >> 4) place(w, r, m, x, z, g + 1, yaw, wreck);
            return true;
        }
    }

    /** Las plazas fijas de una estructura con vehículo: las que no usan los de Create y los claros del desguace. Función pura de su semilla. */
    private static java.util.List<Slot> slots(Landmarks.Spot s, double rate) {
        java.util.List<Slot> l = new java.util.ArrayList<>();
        if (s.type == Struct.JUNKYARD) { junkyard(s, rate, l); return l; }
        if (s.type != Struct.AIRPORT && s.type != Struct.MILITARY) return l;
        boolean army = s.type == Struct.MILITARY;
        var bays = Bays.of(s);
        for (int i = 0; i < bays.size(); i++) {
            Bays.Bay b = bays.get(i);
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7A0L, i, 0));
            String[] kinds = switch (b.kind()) {
                case Vehicles.PLANE -> army ? new String[]{"militar", "militar", "helicoptero", "avioneta"} : new String[]{"avioneta", "avioneta", "avioneta", "avion", "militar"};
                case Vehicles.HELI -> new String[]{"helicoptero"};
                case Vehicles.STREET -> new String[]{"coche", "furgoneta", "camion", "bus"};
                case Vehicles.ARMY -> army ? ARMY : null;
                default -> null;
            };
            double odds = b.kind().equals(Vehicles.HELI) ? .8 : b.kind().equals(Vehicles.PLANE) ? .6 : .4;
            if (kinds == null || b.car() != null || !r.chance(odds * rate)) continue;
            boolean alongX = b.w() > b.d();
            float yaw = (alongX ? 90 : 0) + (r.chance(.5) ? 180 : 0);
            double room = alongX ? b.d() : b.w(), len = alongX ? b.w() : b.d();
            IV.Model m = null;
            for (int k = 0; k < 6 && m == null; k++) m = IV.pick(r, r.pick(kinds), q -> q.maxX - q.minX <= room - 1 && q.maxZ - q.minZ <= len - 1 && q.height <= b.h());
            if (m == null) continue;
            Slot q = Slot.of(m, b.x() + b.w() / 2.0, b.z() + b.d() / 2.0, yaw + r.i(-3, 3), .28, r);
            // algunas plazas se pisan entre sí
            if (l.stream().noneMatch(o -> q.over(o.x0, o.z0, o.x1, o.z1)) && bays.stream().noneMatch(o -> o.car() != null && q.over(o.x(), o.z(), o.x() + o.w() - 1, o.z() + o.d() - 1))) l.add(q);
        }
        return l;
    }

    /** Los claros del desguace: en cada uno dos filas, de coches o de dos cosas grandes, con huecos. */
    private static void junkyard(Landmarks.Spot s, double rate, java.util.List<Slot> l) {
        int k = 0;
        boolean swap = s.front.getAxis() == net.minecraft.core.Direction.Axis.X;
        for (int[] c : com.fallencities.build.Junkyard.clearings()) for (int row = 0; row < 2; row++) {
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7A3L, k++, 0));
            double wide = c[2] - c[0] + 1, deep = (c[3] - c[1] + 1) / 2.0;
            boolean big = r.chance(.4);
            int n = big ? 2 : (int) (wide / 6);
            for (int i = 0; i < n; i++) {
                boolean used = r.chance(.7 * rate);
                Rand q = r.fork(i);
                if (!used) continue;
                IV.Model m = null;
                for (int t = 0; t < 8 && m == null; t++) m = IV.pick(q, q.pick(big ? JUNK_BIG : JUNK), o -> o.maxX - o.minX <= wide / n - 1 && o.maxZ - o.minZ <= deep - .5);
                if (m == null) continue;
                int[] at = s.world(0, 0), du = s.world(1, 0), dv = s.world(0, 1);
                double u = c[0] + wide / n * (i + .5), v = c[1] + deep * (row + .5); // en celdas; el centro de la columna u está en u + .5
                double x = at[0] + .5 + (du[0] - at[0]) * (u - .5) + (dv[0] - at[0]) * (v - .5), z = at[1] + .5 + (du[1] - at[1]) * (u - .5) + (dv[1] - at[1]) * (v - .5);
                l.add(Slot.of(m, x, z, (swap ? 90 : 0) + (q.chance(.5) ? 180 : 0) + q.i(-6, 6), .85, q));
            }
        }
    }

    /** Dos aviones tirados en la pista, atravesados o alineados. */
    private static boolean runway(W w, WorldPlan p, Landmarks.Spot s, double rate) {
        for (int i = 0; i < 2; i++) {
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7A1L, i, 0));
            int[] c = s.world(i == 0 ? r.i(120, 320) : r.i(520, 720), r.i(com.fallencities.build.Airport.AXIS - 12, com.fallencities.build.Airport.AXIS + 12));
            if (c[0] >> 4 != w.x0 >> 4 || c[1] >> 4 != w.z0 >> 4 || !r.chance(.7 * rate)) continue;
            float along = s.front.getAxis() == net.minecraft.core.Direction.Axis.X ? 0 : 90; // la pista va a lo ancho del recinto
            for (int k = 0; k < 30; k++) {
                IV.Model m = IV.pick(r, r.pick("avioneta", "avioneta", "militar"), q -> true);
                double x = w.x0 + r.i(4, 11) + .5, z = w.z0 + r.i(4, 11) + .5;
                float yaw = along + (r.chance(.5) ? 180 : 0) + (r.chance(.6) ? r.i(-8, 8) : r.i(-60, 60));
                if (m != null && fits(w, p, m, x, z, s.g, yaw, null, null, null)) return put(w, r, m, x, z, s.g, yaw, .45);
            }
        }
        return false;
    }

    /* ---------- ciudad ---------- */

    /** Aparcamientos de estadios y centros comerciales: fuera del edificio. */
    private static boolean bigs(W w, WorldPlan p, City city, double rate) {
        for (Big b : city.bigs) {
            if (b.type != Struct.MALL && b.type != Struct.STADIUM) continue;
            for (int i = 0; i < 6; i++) {
                Rand r = new Rand(Rand.hash(b.seed ^ 0x1F7B0L, i, 0));
                if (!chosen(w, r, b.x0, b.z0, b.x1, b.z1) || !r.chance(.8 * rate)) continue;
                if (search(w, p, r, PARKING, b.level, b.x0, b.z0, b.x1, b.z1, .3, city, null, false, (x, z) -> x >= b.bx0 - 1 && x <= b.bx1 + 1 && z >= b.bz0 - 1 && z <= b.bz1 + 1)) return true;
            }
        }
        return false;
    }

    /** Gasolineras, aparcamientos y las puertas de comisarías, parques de bomberos y hospitales. */
    private static boolean lots(W w, WorldPlan p, java.util.List<Lot> lots, City city, Cols cols, double rate) {
        for (Lot l : lots) {
            String[] kinds = switch (l.type) { case "gas" -> GAS; case "parking" -> PARKING; case "police" -> POLICE; case "fire" -> FIRE; case "hospital" -> HOSPITAL; default -> null; };
            if (kinds == null) continue;
            // el recinto y lo que tiene delante, hasta la calle
            var f = l.front;
            int x0 = l.x0 - (f.getStepX() < 0 ? 12 : 0), x1 = l.x1 + (f.getStepX() > 0 ? 12 : 0), z0 = l.z0 - (f.getStepZ() < 0 ? 12 : 0), z1 = l.z1 + (f.getStepZ() > 0 ? 12 : 0);
            if (x0 > w.x0 + 15 || x1 < w.x0 || z0 > w.z0 + 15 || z1 < w.z0) continue;
            for (int i = 0; i < (l.type.equals("gas") ? 3 : 2); i++) {
                Rand r = new Rand(Rand.hash(l.seed ^ 0x1F7B1L, i, 0));
                if (chosen(w, r, x0, z0, x1, z1) && r.chance(.75 * rate) && search(w, p, r, kinds, l.level, x0, z0, x1, z1, .25, city, cols, false, null)) return true;
            }
        }
        return false;
    }

    /** Las gasolineras y aparcamientos de carretera. */
    private static boolean roads(W w, WorldPlan p, City city, Cols cols, double rate) {
        for (Road road : p.roadsNear(w.x0 + 8, w.z0 + 8, 32)) if (lots(w, p, road.lots, city, cols, rate)) return true;
        return false;
    }

    /** Un sitio posible por cada 3 x 3 chunks, en el bordillo o en un carril. Alguno, muy pocos, es un helicóptero caído. */
    private static void street(W w, WorldPlan p, City city, Cols cols, double rate) {
        int cx = w.x0 >> 4, cz = w.z0 >> 4;
        Rand r = new Rand(Rand.hash(p.seed ^ 0x1F7B2L, Math.floorDiv(cx, 3), Math.floorDiv(cz, 3)));
        for (int i = 0; i < Math.min(3, Math.ceil(rate)); i++) {
            int qx = r.i(3), qz = r.i(3);
            if (Math.floorMod(cx, 3) != qx || Math.floorMod(cz, 3) != qz || !r.chance(Math.min(1, rate - i) * (city == null ? .25 : city.mega ? .5 : .35))) continue;
            Rand mine = new Rand(Rand.hash(p.seed ^ 0x1F7B3L, cx, cz));
            String[] kinds = mine.chance(.015) ? new String[]{"helicoptero"} : STREET;
            search(w, p, mine, kinds, Integer.MIN_VALUE, w.x0, w.z0, w.x0 + 15, w.z0 + 15, .25, city, cols, true, null);
            return;
        }
    }

    /* ---------- sitio libre ---------- */

    /** ¿Le toca a este chunk esa plaza del rectángulo? */
    private static boolean chosen(W w, Rand r, int x0, int z0, int x1, int z1) {
        int cx = r.i(x0 >> 4, x1 >> 4), cz = r.i(z0 >> 4, z1 >> 4);
        return cx == w.x0 >> 4 && cz == w.z0 >> 4;
    }

    /** n plazas repartidas por los chunks de un recinto, en cualquier hueco llano a su cota que no sea una plaza marcada. */
    private static boolean scattered(W w, WorldPlan p, Landmarks.Spot s, int n, String[] kinds, double wreck, double rate) {
        int x1 = s.x0 + s.sizeX() - 1, z1 = s.z0 + s.sizeZ() - 1;
        for (int i = 0; i < Math.ceil(n * rate); i++) {
            Rand r = new Rand(Rand.hash(s.seed ^ 0x1F7B4L, i, 0));
            if (!chosen(w, r, s.x0, s.z0, x1, z1) || i >= n * rate + r.d() - .5) continue;
            var bays = Bays.of(s);
            if (search(w, p, r, kinds, s.g, s.x0, s.z0, x1, z1, wreck, null, null, false, (x, z) -> { for (Bays.Bay b : bays) if (x >= b.x() && x < b.x() + b.w() && z >= b.z() && z < b.z() + b.d()) return true; return false; })) return true;
        }
        return false;
    }

    private interface Banned { boolean at(int x, int z); }

    /**
     * Prueba sitios del rectángulo dentro del chunk hasta que uno quepa. En la calzada, a lo largo de la calle y a su cota; fuera de ella, a la cota y,
     * o nada si street.
     */
    private static boolean search(W w, WorldPlan p, Rand r, String[] kinds, int y, int x0, int z0, int x1, int z1, double wreck, City city, Cols cols, boolean street, Banned banned) {
        int ax = Math.max(x0, w.x0), az = Math.max(z0, w.z0), bx = Math.min(x1, w.x0 + 15), bz = Math.min(z1, w.z0 + 15);
        if (ax > bx || az > bz) return false;
        for (int k = 0, tries = 0; k < 24 && tries < 90; tries++) {
            int x = r.i(ax, bx), z = r.i(az, bz);
            int ref = y;
            float yaw = r.i(4) * 90;
            boolean lane = cols != null && paved(cols.kind[cols.i(x, z)]);
            if (street && !lane) continue;
            if (lane) {
                int i = cols.i(x, z);
                ref = cols.h2[i] >> 1;
                // a lo largo de la calle: hacia donde la calzada sigue más
                boolean alongX = run(w, cols, x, z, 1, 0) > run(w, cols, x, z, 0, 1);
                yaw = (alongX ? 90 : 0) + (r.chance(.5) ? 180 : 0);
                yaw += r.chance(.12) ? r.i(-35, 35) : r.i(-5, 5);
            }
            k++;
            IV.Model m = IV.pick(r, r.pick(kinds), q -> true);
            if (m == null) continue;
            why((street ? "calle" : "recinto") + " intento");
            // lo justo hacia dentro para que quepa en el chunk
            double[] b = box(m, 0, 0, yaw);
            if (b[1] >= 7.9 || b[3] >= 7.9) { why("no cabe en el chunk"); continue; }
            double cx = Math.max(w.x0 + b[1] + .05, Math.min(w.x0 + 15.95 - b[1], x + .5)), cz = Math.max(w.z0 + b[3] + .05, Math.min(w.z0 + 15.95 - b[3], z + .5));
            if (fits(w, p, m, cx, cz, ref, yaw, city, lane ? cols : null, banned)) return put(w, r, m, cx, cz, ref, yaw, wreck);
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

    /** Alto de un bloque que sirve de suelo (entero o de media altura), o NaN. */
    private static double full(BlockState b) {
        VoxelShape s = b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (s.isEmpty()) return Double.NaN;
        var box = s.bounds();
        return box.minX < .1 && box.maxX > .9 && box.minZ < .1 && box.maxZ > .9 && box.maxY <= 1 && box.maxY >= .5 ? box.maxY : Double.NaN;
    }

    /** Altura de la cara de arriba del suelo de una columna, buscando de y+1 a y-2; NaN si no lo hay o no sirve para apoyar. */
    private static double floor(W w, int x, int z, int y) {
        for (int k = y + 1; k >= y - 2; k--) {
            BlockState b = w.get(x, k, z);
            if (!b.getFluidState().isEmpty()) { why("suelo liquido"); return Double.NaN; }
            if (b.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) continue;
            double t = full(b);
            if (Double.isNaN(t)) why("suelo " + b.getBlock());
            return k + t;
        }
        return Double.NaN;
    }

    /** Cota de apoyo del rectángulo (recortado al chunk), o NaN si no está libre y llano. Uno largo admite medio bloque de cuesta, pero solo a lo largo. */
    private static double level(W w, double[] b, int y, double height, float yaw) {
        int x0 = (int) Math.floor(b[0]), x1 = (int) Math.floor(b[1]), z0 = (int) Math.floor(b[2]), z1 = (int) Math.floor(b[3]);
        double lo = 1e9, hi = -1e9;
        double turn = Math.abs(Mth.wrapDegrees(yaw * 2)) / 2; // 0 = a lo largo de z, 90 = de x
        boolean alongX = turn > 45, slope = Math.max(b[1] - b[0], b[3] - b[2]) > 3.2 && Math.min(turn, 90 - turn) < 10;
        double[] row = new double[16];
        java.util.Arrays.fill(row, Double.NaN);
        for (int x = Math.max(x0, w.x0); x <= Math.min(x1, w.x0 + 15); x++) for (int z = Math.max(z0, w.z0); z <= Math.min(z1, w.z0 + 15); z++) {
            double f = floor(w, x, z, y);
            if (Double.isNaN(f)) return Double.NaN;
            lo = Math.min(lo, f); hi = Math.max(hi, f);
            int k = alongX ? x - w.x0 : z - w.z0;
            if (Double.isNaN(row[k])) row[k] = f; else if (Math.abs(row[k] - f) > .1) { why("ladeado"); return Double.NaN; }
        }
        if (hi - lo > (slope ? .5 : .1)) { why("desnivel"); return Double.NaN; }
        for (int x = Math.max(x0, w.x0); x <= Math.min(x1, w.x0 + 15); x++) for (int z = Math.max(z0, w.z0); z <= Math.min(z1, w.z0 + 15); z++)
            for (int k = (int) Math.ceil(hi - .01); k < hi + height; k++) {
                BlockState s = w.get(x, k, z);
                if (!s.getFluidState().isEmpty() || IVProps.ours(s) || !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) { why("estorba " + s.getBlock() + " a " + (int) (k - hi)); return Double.NaN; }
            }
        return hi;
    }

    /** ¿Cabe entero en el chunk, sobre suelo llano y libre? */
    private static boolean fits(W w, WorldPlan p, IV.Model m, double cx, double cz, int y, float yaw, City city, Cols cols, Banned banned) {
        double[] b = box(m, cx, cz, yaw);
        if (b[0] < w.x0 || b[1] >= w.x0 + 16 || b[2] < w.z0 || b[3] >= w.z0 + 16) { why("no cabe en el chunk"); return false; }
        int x0 = (int) Math.floor(b[0]), x1 = (int) Math.floor(b[1]), z0 = (int) Math.floor(b[2]), z1 = (int) Math.floor(b[3]);
        if (cols != null) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!paved(cols.kind[cols.i(x, z)])) { why("fuera de calzada"); return false; }
        if (banned != null) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (banned.at(x, z)) return false;
        if (reserved(w, p, city, x0, z0, x1, z1)) { why("plaza de Create"); return false; }
        return !Double.isNaN(level(w, b, y, m.height, yaw));
    }

    /** ¿Hay un sitio apartado para un vehículo de Create? Se ven vacíos hasta que llega alguien. */
    static boolean reserved(W w, WorldPlan p, City city, int x0, int z0, int x1, int z1) {
        if (city != null && reserved(city.propsAt(w.x0 >> 4, w.z0 >> 4), x0, z0, x1, z1)) return true;
        for (Road r : p.roadsNear(w.x0 + 8, w.z0 + 8, 32)) if (r.near(w.x0 >> 4, w.z0 >> 4, 0) && reserved(r.props, x0, z0, x1, z1)) return true;
        return false;
    }

    private static boolean reserved(java.util.List<Prop> l, int x0, int z0, int x1, int z1) {
        for (Prop q : l) if (q.type().startsWith(Vehicles.PREFIX) && q.x() <= x1 && q.x() + q.w() > x0 && q.z() <= z1 && q.z() + q.d() > z0) return true;
        return false;
    }

    private static boolean put(W w, Rand r, IV.Model m, double cx, double cz, int y, float yaw, double wreck) {
        double floor = level(w, box(m, cx, cz, yaw), y, m.height, yaw);
        return !Double.isNaN(floor) && place(w, r, m, cx, cz, floor, yaw, wreck);
    }

    /** Monta el vehículo y lo deja en el chunk con las ruedas a la altura floor. */
    private static boolean place(W w, Rand r, IV.Model m, double cx, double cz, double floor, float yaw, double wreck) {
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
        com.fallencities.IVIdle.mark(tag);
        w.entity(Math.max(w.x0, Math.min(w.x0 + 15.9, x)), h, Math.max(w.z0, Math.min(w.z0 + 15.9, z)), tag);
        PLACED.increment();
        if (DEBUG) System.out.printf("IVDEBUG puesto %s:%s en %.1f %.2f %.1f chunk %d %d%n", m.pack, m.name, x, h, z, w.x0 >> 4, w.z0 >> 4);
        return true;
    }
}
