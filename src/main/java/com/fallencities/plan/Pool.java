package com.fallencities.plan;

import com.fallencities.build.Pack;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Qué se construye en cada distrito: los edificios importados, cada uno una vez por ciudad mientras queden, y los propios como relleno. */
final class Pool {
    enum Zone { CORE, CITY, SHOP, HOME, IND, ARMY }

    /** w = frente, d = fondo; f0..f1 = plantas; g y h = sótano y altura de los importados. */
    record Choice(String type, int w, int d, double weight, int f0, int f1, int g, int h) {}

    /** Edificio único: entre qué distancias al centro va, si solo en el sector industrial y cuántos por ciudad de radio 700. */
    record Special(Choice c, double d0, double d1, boolean ind, double n) {}

    private static volatile Pool cur;
    private final Map<Zone, List<Choice>> zones = new EnumMap<>(Zone.class);
    /** Importados de cada distrito y, por si se acaban, los de distritos parecidos. */
    private final Map<Zone, List<Choice>> packs = new EnumMap<>(Zone.class), spare = new EnumMap<>(Zone.class);
    private final Map<Zone, List<Choice>> parks = new EnumMap<>(Zone.class);
    final List<Special> big = new ArrayList<>(), civic = new ArrayList<>();
    final List<Choice> wild = new ArrayList<>();

    static Pool get() {
        Pool p = cur;
        if (p == null) synchronized (Pool.class) { if (cur == null) cur = new Pool(); p = cur; }
        return p;
    }

    static void clear() { cur = null; }

    private static Choice own(String t, int w, int d, double k, int f0, int f1) { return new Choice(t, w, d, k, f0, f1, 0, 0); }

    private static Choice own(String t, int w, int d, double k) { return own(t, w, d, k, 1, 2); }

    private Pool() {
        for (Zone z : Zone.values()) {
            List<Choice> own = switch (z) {
                case CORE -> List.of(own("office", 32, 32, 6, 10, 20), own("office", 32, 48, 2, 12, 20), own("office_hurt", 32, 32, 4, 8, 16), own("office_cut", 32, 32, 3, 10, 18), own("skeleton", 32, 32, 1.5, 9, 16), own("leaning", 32, 32, 1, 7, 11), own("parking", 32, 32, 1, 3, 5), own("fallen", 32, 48, .8));
                case CITY -> List.of(own("flats", 32, 32, 3, 5, 9), own("office", 32, 32, 2, 5, 10), own("office_hurt", 32, 32, 3, 5, 9), own("hotel", 32, 32, 1.2, 5, 9), own("shop", 16, 16, 5, 3, 5), own("shop", 16, 32, 4, 3, 5), own("parking", 32, 32, 1.2, 2, 4), own("fallen", 32, 48, .5), own("ruin", 16, 16, .7), own("crater", 16, 16, .5));
                case SHOP -> List.of(own("shop", 16, 16, 9, 1, 3), own("shop", 16, 32, 5, 2, 4), own("shop", 32, 16, 3, 1, 2), own("flats", 32, 32, 1.5, 3, 5), own("parking", 32, 32, .6, 2, 3), own("ruin", 16, 16, 1));
                case HOME -> List.of(own("house", 16, 32, 5), own("house", 32, 32, 2), own("green", 16, 16, 1.6), own("ruin", 16, 16, .5), own("shop", 16, 16, .5, 0, 1));
                case IND -> List.of(own("warehouse", 32, 32, 3), own("factory", 32, 32, 2.5), own("containers", 32, 32, 2), own("mill", 32, 32, .8), own("factory", 32, 48, 1), own("ruin", 16, 16, .6), own("substation", 32, 32, .9), own("substation", 16, 16, 1.1));
                case ARMY -> List.of(own("camp", 32, 32, 1), own("checkpoint", 32, 32, 1), own("containers", 32, 32, 1));
            };
            zones.put(z, new ArrayList<>(own));
        }
        for (Pack.Item it : Pack.items().values()) {
            if (it.width() > 48 || it.depth() > 48) continue;
            for (Zone z : Zone.values()) {
                double k = it.use(z.name().toLowerCase(java.util.Locale.ROOT)), n = 0;
                for (Zone q : near(z)) n = Math.max(n, it.use(q.name().toLowerCase(java.util.Locale.ROOT)));
                if (k > 0) packs.computeIfAbsent(z, q -> new ArrayList<>()).add(of(it, k));
                else if (n > 0 && (z != Zone.HOME || it.h() <= 24)) spare.computeIfAbsent(z, q -> new ArrayList<>()).add(of(it, n));
            }
        }
        for (Pack.Item it : Pack.items().values()) {
            boolean large = it.width() > 48 || it.depth() > 48;
            if (!large && it.use("park") > 0 && it.w() == 16 && it.d() == 16) for (Zone z : Zone.values()) if (suits(it.name(), z)) parks.computeIfAbsent(z, q -> new ArrayList<>()).add(of(it, 1));
            if (!large && it.use("wild") > 0) wild.add(of(it, 1));
            if (!large && it.use("army") > 0) civic.add(new Special(of(it, 1), .6, .97, false, 1));
            if (!large) continue;
            double d0 = 9, d1 = 0;
            boolean ind = it.use("ind") > 0;
            Object[][] r = {{"core", .0, .42}, {"city", .15, .62}, {"shop", .3, .75}, {"home", .5, .95}, {"ind", .42, .97}, {"army", .62, 1.0}, {"park", .2, .9}};
            for (Object[] q : r) if (it.use((String) q[0]) > 0) { d0 = Math.min(d0, (double) q[1]); d1 = Math.max(d1, (double) q[2]); }
            if (d1 > 0) big.add(new Special(of(it, 1), d0, d1, ind, it.use("home") > 0 || it.use("shop") > 0 ? 2 : it.use("core") > 0 ? 1.4 : 1));
        }
        if (com.fallencities.build.Buildings.printed("old_industrial_building")) big.add(new Special(new Choice("nbt:old_industrial_building", 67, 45, 1, 1, 1, 1, 28), .42, .97, true, 1));
        for (Object[] o : new Object[][]{{"hospital", 32, 48, .2, .6, 1.}, {"police", 32, 32, .15, .6, 1.6}, {"fire", 32, 32, .3, .8, 1.6}, {"mall", 48, 48, .3, .7, 1.2}, {"school", 48, 32, .3, .9, 2.}, {"church", 32, 48, .2, .85, 2.4}, {"library", 32, 32, .08, .5, 1.}, {"cinema", 32, 32, .1, .6, 1.4},
                {"park", 48, 48, .1, .5, 2.}, {"park", 32, 32, .3, .95, 5.}, {"gas", 32, 32, .3, .95, 3.}, {"power", 48, 32, .5, .95, 1.}, {"camp", 32, 32, .4, .95, 2.}, {"checkpoint", 32, 32, .6, 1., 1.6}, {"plane", 32, 48, .3, 1., 1.}, {"heli", 32, 32, .15, .9, 1.4}, {"crater", 32, 32, .1, .8, 1.5},
                {"cemetery", 32, 32, .5, .95, 1.4}, {"motel", 32, 32, .6, 1., 1.4}, {"trailers", 32, 32, .7, 1., 2.}, {"water_tower", 16, 16, .55, .98, 2.}, {"radio", 16, 16, .6, 1., 1.}, {"telecom", 32, 32, .25, .98, 2.4}, {"farm", 48, 32, .88, 1.1, 4.},
                {"toppled", 32, 48, .04, .7, 5.}, {"slumped", 32, 32, .04, .8, 6.}, {"snapped", 32, 48, .04, .65, 4.}, {"fallen", 32, 48, .08, .8, 2.},
                {"bus_station", 48, 48, .15, .62, 1.2}, {"courthouse", 48, 32, .06, .45, 1.}, {"greenhouse", 48, 32, .2, .8, 1.2}, {"market", 32, 48, .18, .7, 1.6}})
            civic.add(new Special(own((String) o[0], (int) o[1], (int) o[2], 1), (double) o[3], (double) o[4], o[0].equals("power"), (double) o[5]));
    }

    /** Los parques importados dicen en el nombre para qué barrio son; los demás valen en todos. */
    private static boolean suits(String n, Zone z) {
        if (n.contains("wasteland")) return z == Zone.IND || z == Zone.ARMY;
        if (n.contains("highrise")) return z == Zone.CORE || z == Zone.CITY;
        if (n.contains("retail")) return z == Zone.CITY || z == Zone.SHOP;
        return n.contains("suburb") ? z == Zone.HOME || z == Zone.SHOP : true;
    }

    List<Choice> parks(Zone z) { return parks.getOrDefault(z, List.of()); }

    private static Choice of(Pack.Item it, double k) { return new Choice("pack:" + it.name(), it.width(), it.depth(), k, 1, 1, it.g(), it.h()); }

    private static Zone[] near(Zone z) {
        return switch (z) {
            case CORE -> new Zone[]{Zone.CITY};
            case CITY -> new Zone[]{Zone.CORE, Zone.SHOP};
            case SHOP -> new Zone[]{Zone.CITY, Zone.HOME};
            case HOME -> new Zone[]{Zone.SHOP};
            default -> new Zone[0];
        };
    }

    /** Dónde se ha puesto ya cada edificio importado de una ciudad. */
    static final class Used {
        private final Map<String, List<int[]>> at = new java.util.HashMap<>();

        void add(String type, int x, int z) { if (type.startsWith("pack:")) at.computeIfAbsent(base(type), k -> new ArrayList<>(2)).add(new int[]{x, z}); }

        boolean has(String type) { return at.containsKey(base(type)); }

        /** Distancia a la copia más cercana. */
        double far(String type, int x, int z) {
            double d = 1e9;
            for (int[] p : at.getOrDefault(base(type), List.of())) d = Math.min(d, Math.hypot(p[0] - x, p[1] - z));
            return d;
        }
    }

    /** Una copia más cerca que esto deja paso a un edificio propio, que al menos no sale igual dos veces. */
    private static final double APART = 260;

    /**
     * Elige uno que quepa en un hueco de `room` bloques de calle. Primero los importados que falten por salir, luego los de
     * distritos parecidos y, si no queda ninguno, el que tenga su copia más lejos. Los propios son relleno. null si nada cabe.
     */
    Choice pick(Zone z, Rand r, java.util.function.Predicate<Choice> fits, Used used, int x, int zz, int room) {
        List<Choice> all = new ArrayList<>();
        if (!r.chance(z == Zone.IND || z == Zone.ARMY ? .2 : .07)) for (var m : List.of(packs, spare)) {
            List<Choice> ok = new ArrayList<>();
            for (Choice c : m.getOrDefault(z, List.of())) if (fits.test(c)) { all.add(c); if (!used.has(c.type)) ok.add(c); }
            if (!ok.isEmpty()) return weighed(ok, r, room);
        }
        Choice best = null;
        double far = APART;
        for (Choice c : all) { double d = used.far(c.type, x, zz); if (d > far) { far = d; best = c; } }
        if (best != null) return best;
        List<Choice> own = new ArrayList<>();
        for (Choice c : zones.get(z)) if (fits.test(c)) own.add(c);
        return own.isEmpty() ? null : weighed(own, r, room);
    }

    /** Al azar según su peso; los que dejarían al lado un solar inservible salen menos. */
    private static Choice weighed(List<Choice> l, Rand r, int room) {
        double sum = 0;
        double[] w = new double[l.size()];
        for (int i = 0; i < w.length; i++) { int rest = room - l.get(i).w; sum += w[i] = l.get(i).weight * (rest > 4 && rest < 16 ? .25 : 1); }
        double q = r.d() * sum;
        for (int i = 0; i < w.length; i++) if ((q -= w[i]) < 0) return l.get(i);
        return l.get(w.length - 1);
    }

    /** Las variantes de altura cuentan como el mismo edificio. */
    static String base(String t) { return t.endsWith("_1") ? t.substring(0, t.length() - 2) : t; }
}
