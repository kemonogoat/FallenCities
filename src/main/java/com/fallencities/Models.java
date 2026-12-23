package com.fallencities;

import com.fallencities.build.B;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import com.simibubi.create.api.contraption.transformable.TransformableBlockEntity;
import com.simibubi.create.content.contraptions.StructureTransform;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Trenes y estaciones de otros autores: esquemas .nbt en config/fallencities/trains y config/fallencities/stations.
 * No van en el repositorio ni en el jar. Sin ellos se usan el vagón y la estación propios.
 * Los archivos no son de confianza: solo se conservan datos de bloques decorativos conocidos.
 */
public final class Models {
    /**
     * Vagón tendido a lo largo de X. low = capa de los bogies (1 si hay faldones junto a la vía); first y last = dónde están.
     * front = tiene mando para circular hacia X decreciente; back = hacia X creciente.
     */
    public record Car(String name, Vox base, int low, int first, int last, boolean front, boolean back, boolean flipped) {
        public int len() { return base.sx; }
        public int wide() { return base.sz; }
        /** Con el morro al otro lado. */
        public Car flip() { return new Car(name, base, low, base.sx - 1 - last, base.sx - 1 - first, back, front, !flipped); }
        /** El volumen puesto a lo largo de X, o de Z si no. */
        public Vox vox(boolean alongX) {
            Rotation r = alongX ? flipped ? Rotation.CLOCKWISE_180 : Rotation.NONE : flipped ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90;
            return VIEWS.computeIfAbsent(name + r, k -> turn(base, r));
        }
    }

    private static final Map<String, Vox> VIEWS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Map<String, Car> cars;
    private static volatile Optional<Vox> depot;

    /* ---------- lectura ---------- */

    public static Map<String, Car> cars() {
        Map<String, Car> m = cars;
        if (m == null) synchronized (Models.class) { if ((m = cars) == null) cars = m = load(); }
        return m;
    }

    /** Estación de cuatro andenes tal como viene: vías a lo largo de X, abierta hacia el este y con el suelo en la capa 6. Null si no está. */
    public static Vox depot() {
        Optional<Vox> d = depot;
        if (d == null) synchronized (Models.class) { if ((d = depot) == null) depot = d = Optional.ofNullable(loadDepot()); }
        return d.orElse(null);
    }

    private static Path dir(String k) { return FMLPaths.CONFIGDIR.get().resolve("fallencities/" + k); }

    private static Map<String, Car> load() {
        Map<String, Car> m = new TreeMap<>();
        try {
            Files.createDirectories(dir("trains"));
            try (var ls = Files.list(dir("trains"))) {
                for (Path p : (Iterable<Path>) ls.filter(q -> q.toString().endsWith(".nbt")).sorted()::iterator) {
                    String n = p.getFileName().toString().replace(".nbt", "").toLowerCase(Locale.ROOT);
                    try {
                        CompoundTag t = read(p);
                        String bad = clean(t, true);
                        if (bad != null) { FallenCities.LOG.warn("[FallenCities] tren {} descartado: falta {}", n, bad); continue; }
                        Car c = car(n, t);
                        if (c == null) FallenCities.LOG.warn("[FallenCities] tren {} descartado: tiene que medir hasta 5 de ancho y 60 de largo, con sus bogies alineados en X", n);
                        else m.put(n, c);
                    } catch (Exception | LinkageError e) { FallenCities.LOG.warn("[FallenCities] no se pudo leer el tren {}", p, e); }
                }
            }
        } catch (Exception e) { FallenCities.LOG.warn("[FallenCities] carpeta de trenes ilegible", e); }
        if (!m.isEmpty()) FallenCities.LOG.info("[FallenCities] trenes: {}", m.keySet());
        return m;
    }

    private static CompoundTag read(Path p) throws java.io.IOException {
        try (InputStream in = Files.newInputStream(p)) { return NbtIo.readCompressed(in, NbtAccounter.create(64L << 20)); }
    }

    public static boolean bogey(BlockState s) { return s != null && s.getBlock() instanceof com.simibubi.create.content.trains.bogey.AbstractBogeyBlock; }

    private static Car car(String name, CompoundTag t) {
        Vox v = vox(t, 0);
        if (v.sx > 60 || v.sz > 5 || v.sz % 2 == 0 || v.sy > 9) return null;
        int by = -1, bx = -1, last = 0, n = 0, mid = v.sz / 2;
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < 2; y++) if (bogey(v.get(x, y, mid))) { if (bx < 0) { bx = x; by = y; } else if (y != by) return null; last = x; n++; }
        if (bx < 0 || n > 2) return null;
        boolean f = false, b = false;
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
            BlockState s = v.get(x, y, z);
            if (s != null && y < by && z == mid) v.set(x, y, z, (BlockState) null); // por ahí pasa la vía
            if (s != null && s.is(com.simibubi.create.AllBlocks.TRAIN_CONTROLS.get())) {
                Direction d = s.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
                f |= d == Direction.EAST; b |= d == Direction.WEST;
            }
        }
        return new Car(name, v, by, bx, last, f, b, false);
    }

    private static Vox loadDepot() {
        Path p = dir("stations").resolve("unloading_depo.nbt");
        try {
            Files.createDirectories(p.getParent());
            if (!Files.exists(p)) return null;
            CompoundTag t = read(p);
            String bad = clean(t, false);
            if (bad != null) { FallenCities.LOG.warn("[FallenCities] estación {} descartada: falta {}", p.getFileName(), bad); return null; }
            Vox v = vox(t, 6);
            if (v.sx != 54 || v.sz != 44) { FallenCities.LOG.warn("[FallenCities] estación {} descartada: no es el modelo esperado", p.getFileName()); return null; }
            return v;
        } catch (Exception | LinkageError e) { FallenCities.LOG.warn("[FallenCities] no se pudo leer la estación {}", p, e); return null; }
    }

    private static Vox vox(CompoundTag t, int g) {
        ListTag s = t.getList("size", Tag.TAG_INT), pal = t.getList("palette", Tag.TAG_COMPOUND);
        int sx = s.getInt(0), sy = s.getInt(1), sz = s.getInt(2);
        if (sx < 1 || sy < 1 || sz < 1 || sx > 96 || sy > 64 || sz > 96) throw new IllegalArgumentException("tamaño " + sx + "x" + sy + "x" + sz);
        Vox v = new Vox(sx, sy, sz, g);
        BlockState[] st = new BlockState[pal.size()];
        for (int i = 0; i < st.length; i++) st[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pal.getCompound(i));
        for (Tag b : t.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) b;
            ListTag q = c.getList("pos", Tag.TAG_INT);
            v.set(q.getInt(0), q.getInt(1), q.getInt(2), st[c.getInt("state")]);
            if (c.contains("nbt")) v.tag(q.getInt(0), q.getInt(1), q.getInt(2), c.getCompound("nbt"));
        }
        return v;
    }

    /* ---------- limpieza ---------- */

    /** Cambios de bloque por mods ausentes: "-" = se quita. Se mira en orden; lo que no esté y falte descarta el modelo. */
    private static final String[][] SUB = {
            {"railways:track", "create:track"}, {"railways:.*bogey", "create:small_bogey"}, {"railways:.*window", "create:framed_glass"}, {"railways:.*(headstock|smokestack|buffer|coupler|semaphore|smokebox).*", "-"},
            {"railways:.*vent", "create:industrial_iron_block"}, {"railways:.*", "@create:industrial_iron_block"},
            {"dndecor:.*(support|bolt|light).*", "-"}, {"dndecor:.*girder", "create:industrial_iron_block"}, {"dndecor:.*", "@create:industrial_iron_block"}, {"dndesires:.*", "@minecraft:gray_concrete"},
            {"ihmt:.*glass", "minecraft:light_gray_stained_glass"}, {"ihmt:.*", "create:industrial_iron_block"}, {"buildersdelight:.*glass.*", "minecraft:glass"}, {"buildersdelight:.*", "minecraft:birch_planks"},
            {"interiors:.*chair", "#create:_seat"}, {"interiors:.*", "-"}, {"bits_n_bobs:.*chair", "#create:_seat"}, {"bits_n_bobs:.*", "-"}, {"loconautics:.*", "-"}, {"electroenergetics:.*", "-"},
            {"rechiseled:glowstone.*", "minecraft:glowstone"}, {"rechiseled:andesite.*", "minecraft:polished_andesite"}, {"rechiseled:.*", "minecraft:smooth_stone"},
            {"torchmaster:.*", "minecraft:lantern"}, {"sophisticatedstorage:.*", "minecraft:barrel"}, {"create_connected:.*gearbox", "create:gearbox"}, {"create_connected:.*", "-"}, {"createaddition:.*", "-"}, {"supplementaries:.*", "-"}};
    private static final String[] DYE = {"light_gray", "light_blue", "white", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "blue", "purple", "magenta", "pink"};
    private static final Map<String, String> TONE = Map.of("maroon", "red", "olive", "green", "limestone", "white", "copper", "orange", "brass", "yellow");

    private static boolean known(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r != null && BuiltInRegistries.BLOCK.containsKey(r); }

    private static String dye(String id) {
        for (var e : TONE.entrySet()) if (id.contains(e.getKey())) return e.getValue();
        for (String d : DYE) if (id.contains(d)) return d;
        return null;
    }

    /** El bloque si existe; si no, su sustituto. "@x" = hormigón del color que diga el nombre, o x; "#mod:_y" = mod:color_y. */
    private static String swap(String id) {
        if (known(id)) return id;
        for (String[] s : SUB) if (id.matches(s[0] + (s[0].endsWith("*") ? "" : ".*"))) {
            String c = dye(id.substring(id.indexOf(':') + 1)), q = s[1];
            if (q.startsWith("@")) q = c == null ? q.substring(1) : "minecraft:" + c + "_concrete";
            else if (q.startsWith("#")) q = q.substring(1).replace(":_", ":" + (c == null ? "gray" : c) + "_");
            return q.equals("-") || known(q) ? q : null;
        }
        return null;
    }

    /** Datos que se conservan: solo aspecto. Inventarios, órdenes, carteles, redes y demás se tiran. */
    private static final Set<String> KEEP = Set.of("create:copycat", "create:bogey", "create:simple_kinetic", "create:placard", "create:sliding_door", "railways:bogey", "railways:copycat_headstock", "create:track_station", "electroenergetics:rail_contact_shoe");

    private static boolean keep(String id) { return KEEP.contains(id) || id.startsWith("copycats:") || id.startsWith("framedblocks:"); }

    /** Sustituye lo que falta y borra datos del mundo de origen. Devuelve el bloque imprescindible ausente, o null. */
    private static String clean(CompoundTag t, boolean train) {
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND), keep = new ListTag();
        BitSet gone = new BitSet(), other = new BitSet();
        for (int i = 0; i < pal.size(); i++) {
            CompoundTag p = pal.getCompound(i);
            String n = p.getString("Name"), q = swap(n);
            if (q == null) return n;
            if (n.matches("minecraft:(.*command_block|structure_.*|jigsaw|.*spawner|barrier|tnt|.*sign|air|.*portal.*)")) q = "-";
            if (q.equals("-")) { gone.set(i); continue; }
            if (q.equals(n)) continue;
            other.set(i); // bloque de otra clase: sus datos ya no valen
            p.putString("Name", q);
        }
        for (Tag b : t.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) b;
            int k = c.getInt("state");
            if (gone.get(k) || k < 0 || k >= pal.size()) continue;
            String name = pal.getCompound(k).getString("Name");
            if (c.contains("nbt")) {
                CompoundTag n = c.getCompound("nbt");
                if (other.get(k) || !keep(n.getString("id"))) c.remove("nbt");
                else {
                    for (String x : new String[]{"Source", "Network", "Owner", "LastKnownPos", "neoforge:attachments", "Controller", "ForgeCaps", "OutputBuffer", "Items"}) n.remove(x);
                    if (n.contains("Speed")) n.putFloat("Speed", 0);
                    if (n.contains("BogeyData")) for (String x : List.copyOf(n.getCompound("BogeyData").getAllKeys())) if (!x.equals("BogeyStyle") && !x.equals("UpsideDown")) n.getCompound("BogeyData").remove(x);
                    materials(n);
                }
            }
            if (name.matches("create:track_signal|railways:track_coupler|minecraft:chest") || train && name.matches("(create|railways):track.*")) continue; // la vía ya está puesta
            keep.add(c);
        }
        t.put("blocks", keep);
        return null;
    }

    /** Bloques imitados por copycats y framed blocks: {"Name": id, "Properties": …} y su objeto {"id": id, "count": 1}. */
    private static void materials(Tag t) {
        if (t instanceof CompoundTag c) {
            if (c.contains("Name", Tag.TAG_STRING)) {
                String n = c.getString("Name"), q = swap(n);
                if (q == null || q.equals("-")) q = "create:industrial_iron_block";
                if (!q.equals(n)) { c.putString("Name", q); c.remove("Properties"); }
                return;
            }
            for (String k : List.copyOf(c.getAllKeys())) {
                Tag v = c.get(k);
                if (v instanceof CompoundTag m && m.contains("id", Tag.TAG_STRING) && (k.equals("Item") || k.equals("Consumed") || k.equals("consumedItem"))) {
                    if (!known(m.getString("id"))) c.put(k, new CompoundTag()); // al romperlo no devuelve nada
                } else materials(v);
            }
        } else if (t instanceof ListTag l) for (Tag q : l) materials(q);
    }

    /* ---------- giro ---------- */

    /** Copia girada, también por dentro: los copycats y las vías guardan direcciones en sus datos. */
    public static Vox turn(Vox v, Rotation r) {
        if (r == Rotation.NONE) return v;
        boolean swap = r != Rotation.CLOCKWISE_180;
        Vox o = new Vox(swap ? v.sz : v.sx, v.sy, swap ? v.sx : v.sz, v.g);
        StructureTransform f = new StructureTransform(BlockPos.ZERO, Direction.Axis.Y, r, Mirror.NONE);
        Map<BlockState, BlockState> map = new IdentityHashMap<>();
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            BlockState s = v.get(x, y, z);
            if (s == null) continue;
            int nx = switch (r) { case CLOCKWISE_90 -> v.sz - 1 - z; case CLOCKWISE_180 -> v.sx - 1 - x; default -> z; };
            int nz = switch (r) { case CLOCKWISE_90 -> x; case CLOCKWISE_180 -> v.sz - 1 - z; default -> v.sx - 1 - x; };
            BlockState q = map.computeIfAbsent(s, k -> { try { return f.apply(k); } catch (RuntimeException | LinkageError e) { return k.rotate(r); } });
            o.set(nx, y, nz, q);
            CompoundTag t = v.tagAt(x, y, z);
            if (t != null) o.tag(nx, y, nz, tag(s, q, t, f));
        }
        for (Vox.Ent e : v.ents) {
            double ex = switch (r) { case CLOCKWISE_90 -> v.sz - e.z(); case CLOCKWISE_180 -> v.sx - e.x(); default -> e.z(); };
            double ez = switch (r) { case CLOCKWISE_90 -> e.x(); case CLOCKWISE_180 -> v.sz - e.z(); default -> v.sx - e.x(); };
            o.ents.add(new Vox.Ent(ex, e.y(), ez, e.tag()));
        }
        return o;
    }

    /** Copia tumbada sobre un costado, sin bogies ni nada que no aguante de lado. alongX = hacia dónde es larga; right = cae a la derecha del eje. */
    public static Vox tip(Car car, boolean alongX, boolean right) {
        Vox v = car.vox(alongX);
        return VIEWS.computeIfAbsent(car.name + car.flipped + alongX + "tip" + right, k -> {
            boolean cw = alongX != right; // en X, el giro de reloj lleva el techo al norte; en Z, al este
            Rotation r = cw ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
            StructureTransform f = new StructureTransform(BlockPos.ZERO, alongX ? Direction.Axis.X : Direction.Axis.Z, r, Mirror.NONE);
            Vox o = alongX ? new Vox(v.sx, v.sz, v.sy, 0) : new Vox(v.sy, v.sx, v.sz, 0);
            for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                BlockState s = v.get(x, y, z);
                if (s == null || s.isAir()) continue;
                Block b = s.getBlock();
                String id = BuiltInRegistries.BLOCK.getKey(b).getPath();
                if (b instanceof net.minecraft.world.level.block.DoorBlock || b instanceof net.minecraft.world.level.block.CarpetBlock || id.contains("door") || id.contains("lantern") || id.contains("controls")) continue;
                int a = y, c = v.sy - 1 - y;
                int nx = alongX ? x : cw ? a : c, ny = alongX ? cw ? z : v.sz - 1 - z : cw ? v.sx - 1 - x : x, nz = alongX ? cw ? c : a : z;
                if (bogey(s)) { o.set(nx, ny, nz, "create:industrial_iron_block"); continue; }
                BlockState q;
                try { q = f.apply(s); } catch (RuntimeException | LinkageError e) { q = s; }
                o.set(nx, ny, nz, q);
                CompoundTag t = v.tagAt(x, y, z);
                if (t != null) o.tag(nx, ny, nz, tag(s, q, t, f));
            }
            return o;
        });
    }

    private static CompoundTag tag(BlockState s, BlockState q, CompoundTag t, StructureTransform f) {
        try {
            HolderLookup.Provider reg = ServerLifecycleHooks.getCurrentServer().registryAccess();
            BlockEntity be = s.getBlock() instanceof EntityBlock b ? b.newBlockEntity(BlockPos.ZERO, s) : null;
            if (!(be instanceof TransformableBlockEntity)) return t;
            be.loadWithComponents(t, reg);
            be.setBlockState(q);
            f.apply(be);
            CompoundTag n = be.saveWithId(reg);
            return n;
        } catch (RuntimeException | LinkageError e) {
            return t; // peor caso: una cara mira a otro lado
        }
    }

    /* ---------- composiciones ---------- */

    /** Vagón y dónde empieza, desde la cabeza del tren. */
    public record Part(Car car, int at) {}

    /**
     * Tren de varios vagones que quepa en max bloques, con 1 de hueco entre ellos y el primer bogie en at = 0.
     * works = tiene que poder circular en los dos sentidos: lleva mandos en ambos extremos.
     */
    public static List<Part> train(Rand r, int max, boolean works, Car own) {
        List<Car> all = new ArrayList<>(cars().values());
        List<List<Car>> l = new ArrayList<>();
        for (Car c : all) {
            Car a = c.front ? c : c.flip(), z = c.back ? c : c.flip();
            if (works && !a.front) continue; // sin cabina solo va de remolque
            for (int n = 1; n <= 3; n++) {
                List<Car> k = new ArrayList<>();
                for (int i = 0; i < n; i++) k.add(i == 0 ? a : i == n - 1 ? z : r.chance(.5) ? c : c.flip());
                if (length(k) <= max && (n > 1 || !works || a.back)) l.add(k);
            }
            for (Car m : all) if (m != c && !m.front && !m.back) { List<Car> k = List.of(a, m, z); if (length(k) <= max) l.add(k); }
        }
        if (l.isEmpty()) {
            List<Car> k = new ArrayList<>();
            for (int n = Math.min(works ? 3 : r.i(1, 3), Math.max(1, (max + 1) / (own.len() + 1))), i = 0; i < n; i++) k.add(own);
            l.add(k);
        }
        // de cada modelo, mejor la más larga
        int top = l.stream().mapToInt(List::size).max().orElse(1);
        if (works) l.removeIf(k -> k.size() < Math.min(2, top));
        List<Car> k = r.pick(l);
        List<Part> o = new ArrayList<>();
        int u = -k.get(0).first;
        for (Car c : k) { o.add(new Part(c, u)); u += c.len() + 1; }
        return o;
    }

    private static int length(List<Car> l) { int n = l.size() - 1; for (Car c : l) n += c.len(); return n; }

    /** Entidades de pegamento que unen el vagón entero y nada más: {x, y, z, ancho, alto, fondo}. */
    public static List<double[]> glue(Car c) {
        List<double[]> l = new ArrayList<>();
        l.add(new double[]{0, c.low, 0, c.len(), c.base.sy - c.low, c.wide()});
        if (c.low > 0) for (int s = 0; s < 2; s++) l.add(new double[]{0, 0, s == 0 ? 0 : c.wide() / 2 + 1, c.len(), 2, c.wide() / 2});
        return l;
    }

    public static CompoundTag glue(double sx, double sy, double sz) {
        CompoundTag g = new CompoundTag();
        g.putString("id", "create:super_glue");
        g.put("From", vec(0, 0, 0));
        g.put("To", vec(sx, sy, sz));
        return g;
    }

    private static ListTag vec(double x, double y, double z) { ListTag l = new ListTag(); l.add(DoubleTag.valueOf(x)); l.add(DoubleTag.valueOf(y)); l.add(DoubleTag.valueOf(z)); return l; }

    /** Vagón propio de 10x5, con sus mandos en los dos extremos si cab. */
    public static Car own(String color, boolean cab) {
        int L = 10;
        Vox v = new Vox(L, 6, 5, 0);
        for (int k = 0; k < L; k++) for (int q = -2; q <= 2; q++) {
            int a = Math.abs(q), z = q + 2;
            boolean end = k == 0 || k == L - 1, open = a == 2 && (k == 4 || k == 5);
            v.set(k, 1, z, a == 2 ? "create:railway_casing|polished_deepslate" : "create:andesite_casing|polished_andesite");
            for (int h = 2; h <= 4; h++) {
                BlockState s = B.AIR;
                if (a == 2 || end) {
                    if (open && h < 4) s = B.AIR;
                    else if (h == 3 && !(a == 2 && end)) s = B.s("create:framed_glass|glass");
                    else s = B.s(h == 4 || a == 2 && end ? "light_gray_concrete" : color + "_concrete");
                }
                v.set(k, h, z, s);
            }
            v.set(k, 5, z, "smooth_stone_slab");
            if (!end && a == 1 && k != 4 && k != 5 && k % 2 == 1) v.set(k, 2, z, "create:" + color + "_seat|" + color + "_carpet");
        }
        for (int k = 1; k < L; k += 7) v.set(k, 0, 2, "create:small_bogey[axis=x]|polished_deepslate");
        if (cab) { v.set(1, 2, 2, B.f("create:controls|lever", Direction.EAST)); v.set(L - 2, 2, 2, B.f("create:controls|lever", Direction.WEST)); }
        return new Car("propio_" + color + cab, v, 0, 1, 8, cab, cab, false);
    }

    static void clear() { cars = null; depot = null; VIEWS.clear(); }

    private Models() {}
}
