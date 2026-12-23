package com.fallencities.plan;

import com.fallencities.build.Pack;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Qué se construye en cada distrito: edificios propios y, si hay paquetes locales, también los importados. */
final class Pool {
    enum Zone { CORE, CITY, SHOP, HOME, IND, ARMY }

    /** w = frente, d = fondo; f0..f1 = plantas; g y h = sótano y altura de los importados. */
    record Choice(String type, int w, int d, double weight, int f0, int f1, int g, int h) {}

    /** Edificio único: entre qué distancias al centro va, si solo en el sector industrial y cuántos por ciudad de radio 700. */
    record Special(Choice c, double d0, double d1, boolean ind, double n) {}

    private static volatile Pool cur;
    private final Map<Zone, List<Choice>> zones = new EnumMap<>(Zone.class);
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
                case IND -> List.of(own("warehouse", 32, 32, 3), own("factory", 32, 32, 2.5), own("containers", 32, 32, 2), own("mill", 32, 32, .8), own("factory", 32, 48, 1), own("ruin", 16, 16, .6));
                case ARMY -> List.of(own("camp", 32, 32, 1), own("checkpoint", 32, 32, 1), own("containers", 32, 32, 1));
            };
            zones.put(z, new ArrayList<>(own));
        }
        // parte de lo propio frente a lo importado en cada distrito
        double[] share = {.2, .26, .5, .34, .42, .5};
        for (Zone z : Zone.values()) {
            List<Choice> l = new ArrayList<>();
            double sum = 0;
            for (Pack.Item it : Pack.items().values()) {
                double k = it.use(z.name().toLowerCase(java.util.Locale.ROOT));
                if (k <= 0 || it.width() > 48 || it.depth() > 48) continue;
                l.add(of(it, k)); sum += k;
            }
            if (l.isEmpty()) continue;
            double mine = zones.get(z).stream().mapToDouble(Choice::weight).sum(), f = sum * share[z.ordinal()] / (1 - share[z.ordinal()]) / mine;
            for (Choice c : zones.get(z)) l.add(new Choice(c.type, c.w, c.d, c.weight * f, c.f0, c.f1, 0, 0));
            zones.put(z, l);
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
        for (Object[] o : new Object[][]{{"hospital", 32, 48, .2, .6, 1.}, {"police", 32, 32, .15, .6, 1.6}, {"fire", 32, 32, .3, .8, 1.6}, {"mall", 48, 48, .3, .7, 1.2}, {"school", 48, 32, .3, .9, 2.}, {"church", 32, 48, .2, .85, 2.4}, {"library", 32, 32, .08, .5, 1.}, {"cinema", 32, 32, .1, .6, 1.4},
                {"park", 48, 48, .1, .5, 2.}, {"park", 32, 32, .3, .95, 5.}, {"gas", 32, 32, .3, .95, 3.}, {"power", 48, 32, .5, .95, 1.}, {"camp", 32, 32, .4, .95, 2.}, {"checkpoint", 32, 32, .6, 1., 1.6}, {"plane", 32, 48, .3, 1., 1.}, {"heli", 32, 32, .15, .9, 1.4}, {"crater", 32, 32, .1, .8, 1.5},
                {"cemetery", 32, 32, .5, .95, 1.4}, {"motel", 32, 32, .6, 1., 1.4}, {"trailers", 32, 32, .7, 1., 2.}, {"water_tower", 16, 16, .55, .98, 2.}, {"radio", 16, 16, .6, 1., 1.}, {"telecom", 32, 32, .25, .98, 2.4}, {"farm", 48, 32, .88, 1.1, 4.},
                {"toppled", 32, 48, .04, .7, 5.}, {"slumped", 32, 32, .04, .8, 6.}, {"snapped", 32, 48, .04, .65, 4.}, {"fallen", 32, 48, .08, .8, 2.}})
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

    /** Elige uno que quepa; los usados hace poco casi no salen. null si nada cabe. */
    Choice pick(Zone z, Rand r, java.util.function.Predicate<Choice> fits, java.util.Collection<String> recent) {
        List<Choice> l = zones.get(z), ok = new ArrayList<>();
        double sum = 0;
        double[] w = new double[l.size()];
        for (Choice c : l) if (fits.test(c)) { w[ok.size()] = c.weight * (recent.contains(base(c.type)) ? .03 : 1); sum += w[ok.size()]; ok.add(c); }
        double q = r.d() * sum;
        for (int i = 0; i < ok.size(); i++) if ((q -= w[i]) < 0) return ok.get(i);
        return ok.isEmpty() ? null : ok.get(ok.size() - 1);
    }

    /** Las variantes de altura cuentan como el mismo edificio. */
    static String base(String t) { return t.endsWith("_1") ? t.substring(0, t.length() - 2) : t; }
}
