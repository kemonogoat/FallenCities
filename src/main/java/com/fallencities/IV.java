package com.fallencities;

import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.fml.ModList;

/**
 * Vehículos de Immersive Vehicles. No se construye nada de IV: se escribe el NBT de su entidad {@code mts:builder_existing}, con todas
 * sus piezas, y él la monta la primera vez que le toca un tick. Las definiciones de los paquetes se leen por reflexión de su PackParser,
 * que ya está cargado y no cambia: vale desde los hilos de generación. Si IV no está o cambia por dentro, no sale ningún vehículo.
 */
public final class IV {
    private IV() {}

    private static final String OF = "mtsofficialpack", OA = "oamp";

    /** Qué es cada vehículo de los paquetes; las clases son las que se piden en {@link #pick}. */
    private static final String[][] CATALOG = {
            {"coche", OF, "merc230", "fordmustang69", "scout"}, {"coche", OA, "camaro", "cagouille", "escargot", "highwayman", "luxorama", "stationmerc"},
            {"furgoneta", OA, "vwbus", "ecoline", "crocodile"}, {"quad", OF, "quad"}, {"camion", OF, "gmcbrig"}, {"bus", OA, "ikarus"}, {"bomberos", OF, "firetruck"},
            {"policia", OF, "merc230:_police"}, {"policia", OA, "luxorama:_police"}, {"taxi", OA, "luxorama:_taxi"}, {"tanque", OF, "ft17"},
            {"avioneta", OF, "mc172", "skyhawk", "vulcanair", "comanche", "e500"}, {"avion", OF, "trimotor"}, {"militar", OF, "pzlp11", "pzl37los"},
            {"helicoptero", OF, "bell206", "bell47g"}};

    /** Un vehículo con su color y lo que ocupa visto desde su origen (x a los lados, z hacia el morro). */
    public static final class Model {
        public final String pack, name, sub, kind;
        public final double minX, maxX, minZ, maxZ, height;
        private final Object item;

        private Model(String pack, String name, String sub, String kind, Object item) {
            this.pack = pack; this.name = name; this.sub = sub; this.kind = kind; this.item = item;
            Object def = get(item, "definition");
            double[] b = {0, 0, 0, 0, 0, 1.5}; // minx, maxx, minz, maxz, miny, maxy
            for (Object group : list(def, "collisionGroups")) for (Object box : list(group, "collisions")) {
                Object p = get(box, "pos");
                if (p == null) continue;
                double x = num(p, "x"), y = num(p, "y"), z = num(p, "z"), w = num(box, "width") / 2, h = num(box, "height") / 2;
                grow(b, x - w, x + w, z - w, z + w, y - h, y + h);
            }
            for (Object slot : list(def, "parts")) {
                Object p = get(slot, "pos");
                double x = num(p, "x"), y = num(p, "y"), z = num(p, "z");
                if (kind.equals("helicoptero") && has(slot, "propeller") && Math.abs(x) < .5 && y > 1.5) grow(b, x - 4.5, x + 4.5, z - 4.5, z + 4.5, y - .2, y + .3); // el rotor
                if (has(slot, "ground") || has(slot, "seat")) grow(b, x - .4, x + .4, z - .6, z + .6, y - .4, y + .8);
            }
            double wing = num(get(def, "motorized"), "wingSpan") / 2;
            minX = Math.min(b[0], -wing); maxX = Math.max(b[1], wing); minZ = b[2]; maxZ = b[3]; height = b[5] - b[4];
        }

        private static void grow(double[] b, double x0, double x1, double z0, double z1, double y0, double y1) {
            b[0] = Math.min(b[0], x0); b[1] = Math.max(b[1], x1); b[2] = Math.min(b[2], z0); b[3] = Math.max(b[3], z1); b[4] = Math.min(b[4], y0); b[5] = Math.max(b[5], y1);
        }
    }

    /** El NBT de la entidad, sin posición, y cuánto queda su origen por encima del suelo en el que apoya. */
    public record Built(CompoundTag tag, double lift) {}

    private static volatile Map<String, List<Model>> models;
    private static volatile List<Object> parts;
    private static java.lang.reflect.Method getItem, allItems;
    private static final Map<Key, List<Object>> VALID = new ConcurrentHashMap<>();

    private record Key(Object slot, Object sub) {}

    /** Los modelos de una clase; vacío si IV no está. */
    public static List<Model> models(String kind) {
        Map<String, List<Model>> m = models;
        if (m == null) synchronized (IV.class) { if ((m = models) == null) models = m = load(); }
        return m.getOrDefault(kind, List.of());
    }

    /** ¿Existe esa pieza de un paquete? */
    public static boolean has(String pack, String name) {
        if (models("coche").isEmpty()) return false;
        try { return getItem.invoke(null, pack, name, "") != null; } catch (Exception e) { return false; }
    }

    private static Map<String, List<Model>> load() {
        Map<String, List<Model>> out = new java.util.HashMap<>();
        if (ModList.get() == null || !ModList.get().isLoaded("mts")) return out;
        try {
            Class<?> parser = Class.forName("minecrafttransportsimulator.packloading.PackParser");
            getItem = parser.getMethod("getItem", String.class, String.class, String.class);
            allItems = parser.getMethod("getAllPackItems");
            List<Object> p = new ArrayList<>();
            for (Object item : (List<?>) allItems.invoke(null)) if (get(get(item, "definition"), "generic") != null && get(item, "subDefinition") != null) p.add(item);
            p.sort(java.util.Comparator.comparing(IV::id)); // el orden en que IV los registra no es fijo
            parts = p;
            List<Object> all = new ArrayList<>((List<?>) allItems.invoke(null));
            all.sort(java.util.Comparator.comparing(IV::id));
            for (String[] row : CATALOG) for (int i = 2; i < row.length; i++) {
                String[] n = row[i].split(":");
                for (Object item : all) {
                    Object def = get(item, "definition"), sub = get(item, "subDefinition");
                    if (sub == null || get(def, "motorized") == null || !row[1].equals(get(def, "packID")) || !n[0].equals(get(def, "systemName"))) continue;
                    String s = (String) get(sub, "subName");
                    if (n.length > 1 ? !s.equals(n[1]) : s.equals("_police") || s.equals("_taxi")) continue;
                    out.computeIfAbsent(row[0], k -> new ArrayList<>()).add(new Model(row[1], n[0], s, row[0], item));
                }
            }
        } catch (Exception | LinkageError e) {
            FallenCities.LOG.error("[FallenCities] no se pudo leer los paquetes de Immersive Vehicles", e);
            out.clear();
        }
        return out;
    }

    /** Un modelo de una clase que cumpla la condición: primero el vehículo y luego el color, para que no ganen los de muchos colores. */
    public static Model pick(Rand r, String kind, java.util.function.Predicate<Model> ok) {
        Map<String, List<Model>> by = new java.util.LinkedHashMap<>();
        for (Model m : models(kind)) if (ok.test(m)) by.computeIfAbsent(m.name, k -> new ArrayList<>()).add(m);
        if (by.isEmpty()) return null;
        List<Model> l = new ArrayList<>(by.values()).get(r.i(by.size()));
        return l.get(r.i(l.size()));
    }

    /**
     * El vehículo con sus piezas. wreck (0..1) es la probabilidad de que le falte o le falle algo. Sin combustible; con algo de batería
     * los enteros. Los instrumentos de serie, puestos.
     */
    public static Built build(Model m, Rand r, double wreck) {
        try {
            boolean broken = r.chance(wreck);
            CompoundTag t = new CompoundTag();
            t.putString("id", "mts:builder_existing");
            t.putString("entityid", "EntityVehicleF_Physics");
            stamp(t, m.item);
            t.putDouble("p_brake", 1);
            if (!broken) t.putDouble("electricPower", r.d(4, 12));
            Object def = get(m.item, "definition");
            int health = (int) num(get(def, "general"), "health");
            if (broken && health > 0 && r.chance(.6)) t.putDouble("damage", Math.floor(health * r.d(.2, .8)));
            List<?> instruments = list(def, "instruments");
            for (int i = 0; i < instruments.size(); i++) {
                Object item = named((String) get(instruments.get(i), "defaultInstrument"));
                if (item == null || broken && r.chance(.4)) continue;
                t.putString("instrument" + i + "_packID", (String) get(get(item, "definition"), "packID"));
                t.putString("instrument" + i + "_systemName", (String) get(get(item, "definition"), "systemName"));
            }
            Fit f = new Fit(m, r, broken);
            f.fill(t, def, get(m.item, "subDefinition"), 0, 0);
            return new Built(t, f.bottom == Double.MAX_VALUE ? .5 : -f.bottom);
        } catch (Exception e) {
            FallenCities.LOG.error("[FallenCities] no se pudo montar {}:{}{}", m.pack, m.name, m.sub, e);
            return null;
        }
    }

    /** Lo que se va eligiendo para un vehículo: las ruedas y los asientos, iguales en todo él. */
    private static final class Fit {
        final Model m;
        final Rand r;
        final boolean noEngine, flat;
        int drop, noSeat;
        double bottom = Double.MAX_VALUE;
        Object wheel, seat;

        Fit(Model m, Rand r, boolean broken) {
            this.m = m; this.r = r;
            noEngine = broken && r.chance(.4);
            flat = broken && r.chance(.6);
            drop = broken && r.chance(.55) ? r.i(1, 2) : 0;
            noSeat = broken && r.chance(.3) ? r.i(1, 3) : 0;
        }

        void fill(CompoundTag tag, Object def, Object sub, int depth, double baseY) throws Exception {
            List<?> slots = list(def, "parts");
            for (int i = 0; i < slots.size(); i++) {
                Object slot = slots.get(i), item = choose(slot, sub, depth);
                if (item == null) continue;
                double y = baseY + num(get(slot, "pos"), "y");
                boolean spare = Boolean.TRUE.equals(get(slot, "isSpare")), ground = has(slot, "ground") && !spare;
                if (ground) {
                    bottom = Math.min(bottom, y - num(get(get(item, "definition"), "ground"), "height") / 2);
                    if (drop > 0 && tyre(item) && r.chance(.4)) { drop--; continue; }
                }
                if (has(slot, "engine") && noEngine) continue;
                if (has(slot, "seat") && noSeat > 0 && r.chance(.5)) { noSeat--; continue; }
                if (has(slot, "propeller") && m.kind.equals("militar") && r.chance(.3)) continue;
                CompoundTag p = new CompoundTag();
                stamp(p, item);
                if (ground && flat && tyre(item) && r.chance(.5)) p.putDouble("isFlat", 1);
                if (has(slot, "engine")) p.putDouble("engine_hours", r.d(50, 900));
                if (depth < 3) fill(p, get(item, "definition"), get(item, "subDefinition"), depth + 1, y);
                tag.put("part_" + i, p);
            }
        }

        /** ¿Es una rueda que puede faltar o pincharse? Las orugas y los patines pinchados no sostienen nada: el vehículo se hundiría o volcaría. */
        private static boolean tyre(Object item) { Object def = get(item, "definition"); return "ground_wheel".equals(get(get(def, "generic"), "type")) && num(get(def, "ground"), "flatHeight") > 0; }

        /** La pieza de una ranura, o null si queda vacía: la de serie; si no la hay, una que valga según el tipo. */
        private Object choose(Object slot, Object sub, int depth) throws Exception {
            Object std = named((String) get(slot, "defaultPart"));
            if (std != null && valid(slot, sub).contains(std)) return std;
            List<Object> v = valid(slot, sub);
            if (v.isEmpty()) return std;
            if (has(slot, "ground")) {
                if (Boolean.TRUE.equals(get(slot, "isSpare")) && r.chance(.6)) return null;
                Object w = wheel != null && v.contains(wheel) ? wheel : any(v, "ground_wheel", m.pack.equals(OA) ? new String[]{"wheelsport", "wheelvintage", "wheeloffroad"} : new String[]{"wheellarge", "wheelmedium", "wheelsmall"});
                if (w == null) w = any(v, "ground_wheel", "wheel");
                if (w == null) w = any(v, "ground_skid", "");
                if (w == null) w = any(v, "ground_tread", "");
                if (wheel == null) wheel = w;
                return w;
            }
            if (has(slot, "engine") || has(slot, "propeller")) return v.get(r.i(v.size()));
            if (has(slot, "seat")) {
                if (seat == null || !v.contains(seat)) seat = m.pack.equals(OA) ? any(v, "seat", "sportseat", "vintageseat") : any(v, "seat", "carseat", "seat");
                return seat;
            }
            List<?> custom = list(slot, "customTypes");
            if (custom.contains("crocodileroof")) return r.chance(.7) ? any(v, "generic", "crocodile_") : null;
            if (custom.contains("scoutroof")) return r.chance(.3) ? any(v, "generic", "scouthardtop") : null;
            if (custom.contains("brigbed")) return r.chance(.6) ? any(v, "generic", "brigbedflat", "brigbedstake", "brigbedtransport") : null;
            return std;
        }

        private Object any(List<Object> from, String type, String... names) {
            List<Object> l = new ArrayList<>();
            for (Object o : from) {
                Object def = get(o, "definition");
                String t = (String) get(get(def, "generic"), "type"), n = (String) get(def, "systemName");
                if (t != null && t.startsWith(type)) for (String q : names) if (n.startsWith(q)) { l.add(o); break; }
            }
            return l.isEmpty() ? null : l.get(r.i(l.size()));
        }
    }

    /** Las piezas de los paquetes que IV deja poner en esa ranura. */
    private static List<Object> valid(Object slot, Object sub) {
        return VALID.computeIfAbsent(new Key(slot, sub), k -> {
            List<Object> l = new ArrayList<>();
            List<?> types = list(slot, "types");
            for (Object item : parts) {
                Object def = get(item, "definition");
                if (!types.contains(get(get(def, "generic"), "type"))) continue;
                try {
                    for (var f : item.getClass().getMethods()) if (f.getName().equals("isPartValidForPackDef")) { if ((Boolean) f.invoke(item, slot, sub, true)) l.add(item); break; }
                } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            }
            return l;
        });
    }

    /** "paquete:pieza" como lo escriben los paquetes; null si no existe. */
    private static Object named(String s) throws Exception {
        if (s == null) return null;
        int i = s.indexOf(':');
        return i < 0 ? null : getItem.invoke(null, s.substring(0, i), s.substring(i + 1), "");
    }

    private static void stamp(CompoundTag t, Object item) {
        Object def = get(item, "definition"), sub = get(item, "subDefinition");
        t.putString("packID", (String) get(def, "packID"));
        t.putString("systemName", (String) get(def, "systemName"));
        t.putString("subName", sub == null ? "" : (String) get(sub, "subName"));
    }

    private static String id(Object item) {
        Object def = get(item, "definition"), sub = get(item, "subDefinition");
        return get(def, "packID") + ":" + get(def, "systemName") + (sub == null ? "" : get(sub, "subName"));
    }

    private static boolean has(Object slot, String prefix) {
        for (Object t : list(slot, "types")) if (((String) t).startsWith(prefix)) return true;
        return false;
    }

    private static final Map<String, java.util.Optional<java.lang.reflect.Field>> FIELDS = new ConcurrentHashMap<>();

    /** Campo público de un objeto de IV, o null. */
    private static Object get(Object o, String name) {
        if (o == null) return null;
        var f = FIELDS.computeIfAbsent(o.getClass().getName() + "." + name, k -> {
            try { return java.util.Optional.of(o.getClass().getField(name)); } catch (NoSuchFieldException e) { return java.util.Optional.empty(); }
        });
        try { return f.isEmpty() ? null : f.get().get(o); } catch (IllegalAccessException e) { return null; }
    }

    private static List<?> list(Object o, String name) { return get(o, name) instanceof List<?> l ? l : List.of(); }

    private static double num(Object o, String name) { return get(o, name) instanceof Number n ? n.doubleValue() : 0; }
}
