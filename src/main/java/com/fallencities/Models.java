package com.fallencities;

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
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Trenes y estaciones de otros autores: esquemas .nbt de las carpetas trains y stations, del jar o de config (ver Incluido).
 * No van en el repositorio. Sin ellos no hay trenes y se usa la estación propia.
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
    /** Los demasiado anchos, altos o con demasiados bogies para circular: vagones de un mismo tren, en orden. Solo aparecen abandonados. */
    private static final Map<String, List<Car>> RELICS = new java.util.concurrent.ConcurrentSkipListMap<>();
    private static final Set<String> RELIC = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile Map<String, Car> cars;
    private static volatile Optional<Vox> depot;

    /* ---------- lectura ---------- */

    public static Map<String, Car> cars() {
        Map<String, Car> m = cars;
        if (m == null) synchronized (Models.class) { if ((m = cars) == null) cars = m = load(); }
        return m;
    }

    /** Trenes que no circulan, cada uno con sus vagones de la cabeza a la cola. */
    public static List<List<Car>> relics() { cars(); return List.copyOf(RELICS.values()); }

    /** Estación de cuatro andenes tal como viene: vías a lo largo de X, abierta hacia el este y con el suelo en la capa 6. Null si no está. */
    public static Vox depot() {
        Optional<Vox> d = depot;
        if (d == null) synchronized (Models.class) { if ((d = depot) == null) depot = d = Optional.ofNullable(loadDepot()); }
        return d.orElse(null);
    }

    private static Map<String, Car> load() {
        Map<String, Car> m = new TreeMap<>();
        Incluido.files("trains", ".nbt").forEach((n, p) -> {
            try {
                CompoundTag t = read(p);
                String bad = clean(t, true);
                if (bad != null) { FallenCities.LOG.warn("[FallenCities] tren {} descartado: falta {}", n, bad); return; }
                Car c = car(n, t);
                List<Car> old = c == null ? relic(n, t) : List.of();
                if (!old.isEmpty()) { old.forEach(o -> RELIC.add(o.name)); RELICS.put(n, old); FallenCities.LOG.info("[FallenCities] tren {}: no puede circular, solo aparece abandonado ({} vagones)", n, old.size()); }
                else if (c == null) FallenCities.LOG.warn("[FallenCities] tren {} descartado: tiene que medir hasta 5 de ancho y 60 de largo, con sus bogies alineados en X", n);
                else m.put(n, c);
            } catch (Exception | LinkageError e) { FallenCities.LOG.warn("[FallenCities] no se pudo leer el tren {}", p, e); }
        });
        if (m.isEmpty()) FallenCities.LOG.warn("[FallenCities] no hay ningún modelo de tren válido: el mundo se genera sin trenes");
        else FallenCities.LOG.info("[FallenCities] trenes: {}", m.keySet());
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

    /** Tren entero que no cabe en los túneles: se tiende a lo largo de X con el morro delante y se parte por donde no hay nada. Vacía si tampoco vale así. */
    private static List<Car> relic(String name, CompoundTag t) {
        Vox v = vox(t, 0);
        // una chimenea de Railways falla al girarla: sin ella, que también se giraría al generar
        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) if (v.get(x, y, z) != null && !turns(v.get(x, y, z))) v.set(x, y, z, (BlockState) null);
        if (v.sz > v.sx) v = turn(v, Rotation.COUNTERCLOCKWISE_90);
        List<Car> l = new ArrayList<>();
        if (v.sz > 7 || v.sz % 2 == 0 || v.sy > 12) return l;
        int mid = v.sz / 2;
        for (int a = 0; a < v.sx; a++) {
            if (blank(v, a)) continue;
            int b = a, first = -1, last = 0;
            while (b < v.sx && !blank(v, b)) b++;
            Vox o = new Vox(b - a, v.sy, v.sz, 0);
            for (int x = a; x < b; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
                BlockState s = v.get(x, y, z);
                if (s == null) continue;
                o.set(x - a, y, z, s);
                if (v.tagAt(x, y, z) != null) o.tag(x - a, y, z, v.tagAt(x, y, z));
                if (y == 0 && z == mid && bogey(s)) { if (first < 0) first = x - a; last = x - a; }
            }
            if (first < 0 || b - a > 60) return List.of();
            l.add(new Car(name + "~" + l.size(), o, 0, first, last, false, false, false));
            a = b;
        }
        return l;
    }

    private static boolean turns(BlockState b) {
        try { for (Rotation r : Rotation.values()) b.rotate(r).mirror(net.minecraft.world.level.block.Mirror.FRONT_BACK); return true; }
        catch (RuntimeException e) { return false; }
    }

    private static boolean blank(Vox v, int x) {
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) if (!v.empty(x, y, z)) return false;
        return true;
    }

    private static Vox loadDepot() {
        Path p = Incluido.file("stations", "unloading_depo.nbt");
        if (p == null) return null;
        try {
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
            {"createcasing:.*fluid_tank", "create:fluid_tank"}, {"createcasing:.*steam_whistle", "create:steam_whistle"}, {"createcasing:.*plough", "create:mechanical_plough"}, {"createcasing:.*roller", "create:mechanical_roller"}, {"createcasing:.*portable_storage_interface", "create:portable_storage_interface"}, {"createcasing:.*", "create:andesite_casing"},
            {"fluidlogistics:.*tank", "create:industrial_iron_block"}, {"bellsandwhistles:.*pilot", "minecraft:polished_deepslate"}, {"bellsandwhistles:.*", "-"}, {"interiors:seatwood_planks", "minecraft:spruce_planks"},
            {"dndecor:diagonal_metal_support", "create:metal_girder"}, {"dndecor:.*(support|bolt|light).*", "-"}, {"dndecor:.*girder", "create:industrial_iron_block"}, {"dndecor:.*", "@create:industrial_iron_block"}, {"dndesires:.*", "@minecraft:gray_concrete"},
            {"ihmt:.*glass", "minecraft:light_gray_stained_glass"}, {"ihmt:.*", "create:industrial_iron_block"}, {"buildersdelight:.*glass.*", "minecraft:glass"}, {"buildersdelight:.*", "minecraft:birch_planks"},
            {"interiors:.*chair", "#create:_seat"}, {"interiors:.*", "-"}, {"bits_n_bobs:.*chair", "#create:_seat"}, {"bits_n_bobs:.*", "-"}, {"loconautics:.*", "-"}, {"electroenergetics:.*", "-"},
            {"rechiseled:glowstone.*", "minecraft:glowstone"}, {"rechiseled:andesite.*", "minecraft:polished_andesite"}, {"rechiseled:.*", "minecraft:smooth_stone"},
            {"torchmaster:.*", "minecraft:lantern"}, {"sophisticatedstorage:.*", "minecraft:barrel"}, {"create_connected:.*gearbox", "create:gearbox"}, {"create_connected:.*", "-"}, {"createaddition:.*", "-"}, {"supplementaries:.*", "-"}};
    private static final String[] DYE = {"light_gray", "light_blue", "white", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "blue", "purple", "magenta", "pink"};
    private static final Map<String, String> TONE = Map.of("maroon", "red", "olive", "green", "limestone", "white", "copper", "orange", "brass", "yellow");

    static boolean known(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r != null && BuiltInRegistries.BLOCK.containsKey(r); }

    static String dye(String id) {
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

    private static boolean keep(String id) { return KEEP.contains(id) || id.startsWith("copycats:"); }

    /** Sustituye lo que falta y borra datos del mundo de origen. Devuelve el bloque imprescindible ausente, o null. */
    private static String clean(CompoundTag t, boolean train) {
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND), keep = new ListTag();
        BitSet gone = new BitSet(), other = new BitSet(), cat = new BitSet();
        for (int i = 0; i < pal.size(); i++) {
            CompoundTag p = pal.getCompound(i);
            String n = p.getString("Name"), q = swap(n);
            if (n.startsWith("copycats:") && !known(n)) { cat.set(i); continue; }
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
            if (cat.get(k)) { plain(c, pal, pal.getCompound(k)); keep.add(c); continue; }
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

    /**
     * Sin Copycats+: cada pieza pasa a ser un panel de Create con el mismo material y pegado al mismo lado; las gruesas, un bloque
     * entero, y las puertas, puertas correderas de Create.
     */
    static void plain(CompoundTag c, ListTag pal, CompoundTag old) {
        String kind = old.getString("Name").substring("copycats:copycat_".length());
        CompoundTag p = old.getCompound("Properties"), n = c.getCompound("nbt"), mat = n.getCompound("Material"), st = new CompoundTag(), q = new CompoundTag();
        CompoundTag parts = n.getCompound("material_data");
        Map<String, Integer> times = new HashMap<>(); // de varias piezas en un bloque, el material que más se repite
        for (String k : new TreeSet<>(parts.getAllKeys())) {
            CompoundTag m = parts.getCompound(k).getCompound("material");
            String id = m.getString("Name");
            if (!id.isEmpty() && !id.equals("create:copycat_base") && times.merge(id, 1, Integer::sum) > times.getOrDefault(mat.getString("Name"), 0)) mat = m;
        }
        mat = mat.copy();
        if (!mat.contains("Name") || mat.getString("Name").equals("create:copycat_base")) mat.putString("Name", "create:industrial_iron_block");
        materials(mat);
        c.remove("nbt");
        String f = p.getString("facing");
        int on = 0;
        for (String k : p.getAllKeys()) if (p.getString(k).equals("true") && k.contains("_")) on++;
        // de octavos: si todos están en la misma mitad vertical, es un panel pegado a ese lado
        String side = "";
        if (kind.equals("byte") && on > 1) for (String d : new String[]{"north", "south", "east", "west"})
            if (p.getAllKeys().stream().allMatch(k -> !k.contains("_") || !p.getString(k).equals("true") || k.contains(d))) side = d;
        boolean whole = kind.equals("stairs") || kind.equals("byte") && on > 2 && side.isEmpty() || p.getString("type").equals("double");
        for (String k : new String[]{"layers", "negative_layers", "positive_layers"}) if (p.contains(k) && Integer.parseInt(p.getString(k)) > 4) whole = true;
        if (kind.endsWith("door") && !kind.endsWith("trapdoor")) {
            st.putString("Name", "create:framed_glass_door");
            for (String k : new String[]{"facing", "hinge", "half"}) q.putString(k, p.getString(k));
            q.putString("open", "false");
        } else if (whole) st = mat;
        else {
            if (!side.isEmpty()) f = Direction.byName(side).getOpposite().getName();
            else if (kind.equals("board")) { f = "up"; for (Direction d : Direction.values()) if (p.getString(d.getName()).equals("true")) f = d.getOpposite().getName(); }
            else if (kind.equals("slab")) { boolean top = p.getString("type").equals("top"); f = p.getString("axis").equals("x") ? top ? "west" : "east" : p.getString("axis").equals("z") ? top ? "north" : "south" : top ? "down" : "up"; }
            else if (Direction.byName(f) == null || kind.equals("half_layer") || kind.equals("slope_layer")) f = p.getString("half").equals("top") || p.getString("top_northeast").equals("true") || p.getString("top_southwest").equals("true") ? "down" : "up";
            else if (!kind.equals("layer")) f = Direction.byName(f).getOpposite().getName(); // estas miran hacia el lado al que se pegan; los paneles, al contrario
            st.putString("Name", "create:copycat_panel");
            q.putString("facing", f);
            CompoundTag t = new CompoundTag();
            t.putString("id", "create:copycat"); t.put("Material", mat); t.put("Item", new CompoundTag()); t.putBoolean("EnableCT", true);
            c.put("nbt", t);
        }
        if (!q.isEmpty()) st.put("Properties", q);
        int k = pal.indexOf(st);
        if (k < 0) { k = pal.size(); pal.add(st); }
        c.putInt("state", k);
    }

    /** Bloques imitados por los copycats: {"Name": id, "Properties": …} y su objeto {"id": id, "count": 1}. */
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
                    if (!known(m.getString("id")) || m.getString("id").equals("minecraft:air")) c.put(k, new CompoundTag()); // al romperlo no devuelve nada; el aire como objeto llena el registro de avisos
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
            BlockState q = map.computeIfAbsent(s, k -> turn(k, f, r));
            o.set(nx, y, nz, q);
            CompoundTag t = v.tagAt(x, y, z);
            if (t != null) o.tag(nx, y, nz, tag(s, q, t, f));
        }
        for (Vox.Ent e : v.ents) {
            double ex = switch (r) { case CLOCKWISE_90 -> v.sz - e.z(); case CLOCKWISE_180 -> v.sx - e.x(); default -> e.z(); };
            double ez = switch (r) { case CLOCKWISE_90 -> e.x(); case CLOCKWISE_180 -> v.sz - e.z(); default -> v.sx - e.x(); };
            o.ents.add(new Vox.Ent(ex, e.y(), ez, Vehicles.turn(e.tag(), r)));
        }
        return o;
    }

    private static BlockState turn(BlockState k, StructureTransform f, Rotation r) {
        try { return com.fallencities.build.B.key(k).equals("metal_girder") ? com.fallencities.build.B.turn(k, r) : f.apply(k); } catch (RuntimeException | LinkageError e) { return k.rotate(r); }
    }

    /** Lo mismo con un esquema entero, sin perder los datos de ningún bloque ni el pegamento. */
    static CompoundTag turn(CompoundTag src, Rotation r) {
        CompoundTag t = src.copy();
        ListTag size = t.getList("size", Tag.TAG_INT), pal = t.getList("palette", Tag.TAG_COMPOUND), to = new ListTag();
        int W = size.getInt(0), D = size.getInt(2);
        StructureTransform f = new StructureTransform(BlockPos.ZERO, Direction.Axis.Y, r, Mirror.NONE);
        BlockState[] a = new BlockState[pal.size()], b = new BlockState[a.length];
        for (int k = 0; k < a.length; k++) { a[k] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pal.getCompound(k)); b[k] = turn(a[k], f, r); to.add(NbtUtils.writeBlockState(b[k])); }
        t.put("palette", to);
        for (Tag e : t.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            ListTag p = c.getList("pos", Tag.TAG_INT);
            double[] q = spin(p.getInt(0) + .5, p.getInt(2) + .5, W, D, r);
            p.set(0, IntTag.valueOf((int) Math.floor(q[0]))); p.set(2, IntTag.valueOf((int) Math.floor(q[1])));
            if (c.contains("nbt")) c.put("nbt", tag(a[c.getInt("state")], b[c.getInt("state")], c.getCompound("nbt"), f));
        }
        for (Tag e : t.getList("entities", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e, n = c.getCompound("nbt");
            ListTag p = c.getList("pos", Tag.TAG_DOUBLE), i = c.getList("blockPos", Tag.TAG_INT), u = n.getList("From", Tag.TAG_DOUBLE), v = n.getList("To", Tag.TAG_DOUBLE);
            double[] q = spin(p.getDouble(0), p.getDouble(2), W, D, r);
            c.put("pos", vec(q[0], p.getDouble(1), q[1]));
            if (i.size() == 3) { i.set(0, IntTag.valueOf((int) Math.floor(q[0]))); i.set(2, IntTag.valueOf((int) Math.floor(q[1]))); }
            if (u.size() != 3 || v.size() != 3) continue;
            // sus esquinas se guardan respecto a la entidad
            double[] g = spin(u.getDouble(0), u.getDouble(2), 0, 0, r), h = spin(v.getDouble(0), v.getDouble(2), 0, 0, r);
            n.put("From", vec(Math.min(g[0], h[0]), u.getDouble(1), Math.min(g[1], h[1]))); n.put("To", vec(Math.max(g[0], h[0]), v.getDouble(1), Math.max(g[1], h[1])));
        }
        size.set(0, IntTag.valueOf(r == Rotation.CLOCKWISE_180 ? W : D)); size.set(2, IntTag.valueOf(r == Rotation.CLOCKWISE_180 ? D : W));
        return t;
    }

    private static double[] spin(double x, double z, int w, int d, Rotation r) {
        return switch (r) { case CLOCKWISE_90 -> new double[]{d - z, x}; case CLOCKWISE_180 -> new double[]{w - x, d - z}; case COUNTERCLOCKWISE_90 -> new double[]{z, w - x}; default -> new double[]{x, z}; };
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
                if (b instanceof net.minecraft.world.level.block.DoorBlock || b instanceof net.minecraft.world.level.block.CarpetBlock || id.contains("door") || id.contains("lantern")) continue;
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

    static CompoundTag tag(BlockState s, BlockState q, CompoundTag t, StructureTransform f) {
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

    /** Largo máximo de un tren que Create monta: explora 128 bloques desde la estación. También admite 20 bogies, y seis vagones llevan 12. */
    public static final int LONGEST = 124, MOST = 6;
    /** Cuántos trenes de cada diez, más o menos, quieren 1, 2… 6 vagones. */
    private static final double[] SIZES = {1.2, 1.8, 2, 2, 1.7, 1.3};

    /** De 1 a 6 vagones que quepan en max bloques. Vacía si no hay ningún modelo válido. */
    public static List<Part> train(Rand r, int max, boolean works) { return train(r, max, works, 1, MOST); }

    /**
     * Un solo tren de least a most vagones (menos si no caben en max bloques), unidos por fuelles y con el primer bogie en at = 0.
     * works = tiene que poder circular en los dos sentidos: lleva mandos en ambos extremos. Vacía si no hay modelos o ninguno cabe.
     * No prueba combinaciones: elige el modelo de los extremos y va llenando el sitio que queda.
     */
    public static List<Part> train(Rand r, int max, boolean works, int least, int most) {
        if (works) max = Math.min(max, LONGEST);
        List<Car> all = List.copyOf(cars().values());
        double t = 0;
        for (int n = least; n <= Math.min(most, SIZES.length); n++) t += SIZES[n - 1];
        t *= r.d();
        int n = least;
        while (n < Math.min(most, SIZES.length) && (t -= SIZES[n - 1]) > 0) n++;
        int small = all.stream().mapToInt(Car::len).min().orElse(99);
        for (; n > 0; n--) {
            final int k = n, room = max;
            // los dos extremos son del mismo modelo; en medio cabe al menos el vagón más corto
            Car c = pick(r, all, o -> (!works || (k == 1 ? o.front && o.back : o.front || o.back)) && (k == 1 ? o.len() : 2 * o.len() + 1 + (k - 2) * (small + 1)) <= room);
            if (c == null) continue;
            List<Car> l = new ArrayList<>();
            l.add(c.front ? c : c.flip());
            int left = max - 2 * c.len() - 1;
            boolean mixed = r.chance(.35); // la mayoría de los trenes son de un solo modelo, con algún remolque
            for (int i = 1; i < n - 1; i++) {
                int fit = left - 1 - (n - 2 - i) * (small + 1);
                Car m = c.len() <= fit && !(mixed && r.chance(.6)) ? c : pick(r, all, o -> o.len() <= fit);
                l.add(r.chance(.5) ? m : m.flip());
                left -= m.len() + 1;
            }
            if (n > 1) l.add(c.back ? c : c.flip());
            List<Part> o = new ArrayList<>();
            int u = -l.get(0).first;
            for (Car q : l) { o.add(new Part(q, u)); u += q.len() + 1; }
            return couple(o);
        }
        return List.of();
    }

    /** Modelos con más peso: salen el triple que los demás. */
    private static double weight(Car c) { return c.name.startsWith("mitsubishi_eidan") || c.name.startsWith("ej_3") ? 3 : 1; }

    private static Car pick(Rand r, List<Car> all, java.util.function.Predicate<Car> ok) {
        double t = 0;
        for (Car c : all) if (ok.test(c)) t += weight(c);
        t *= r.d();
        Car last = null;
        for (Car c : all) if (ok.test(c)) { last = c; if ((t -= weight(c)) <= 0) break; }
        return last;
    }

    /** Bloques que ocupa por delante del primer bogie, incluido este. */
    public static int length(List<Part> l) { return l.isEmpty() ? 0 : l.get(l.size() - 1).at + l.get(l.size() - 1).car.len(); }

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

    /* ---------- enganche ---------- */

    private static final Map<String, Vox> LINKED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * El vagón tal como va dentro de un tren. fore y aft = sigue otro por delante (u decreciente) o por detrás. Las puntas enganchadas
     * pierden puerta, mandos, faros y topes; lo que sobresalían pasa a ser fuelle, y la de atrás se alarga además el bloque que las separa.
     * Así el fuelle va de caja a caja, pero cada mitad es solo de su vagón: Create los monta aparte y cada uno gira con el suyo.
     * Las puntas libres llevan siempre mandos. No cambia dónde quedan los bogies.
     */
    public static Car link(Car c, boolean fore, boolean aft) {
        if (RELIC.contains(c.name)) return c;
        boolean lo = c.flipped ? aft : fore, hi = c.flipped ? fore : aft; // en las coordenadas del modelo sin girar
        int add = aft ? 1 : 0, sh = aft && c.flipped ? 1 : 0;
        Vox v = LINKED.computeIfAbsent(c.name + "~" + (lo ? 1 : 0) + (hi ? 1 : 0) + add + sh, k -> {
            Vox b = c.base, o = new Vox(b.sx + add, b.sy, b.sz, b.g);
            for (int x = 0; x < b.sx; x++) for (int y = 0; y < b.sy; y++) for (int z = 0; z < b.sz; z++) {
                BlockState s = b.get(x, y, z);
                if (s == null) continue;
                o.set(x + sh, y, z, s);
                CompoundTag t = b.tagAt(x, y, z);
                if (t != null) o.tag(x + sh, y, z, t);
            }
            int x0 = sh, x1 = sh + b.sx - 1;
            if (lo) { open(o, x0, 1, c.low); bellows(o, x0, 1, c.low, x0); } else cab(o, x0, 1, c.low);
            if (hi) { open(o, x1, -1, c.low); bellows(o, x1, -1, c.low, o.sx - 1 - x1); } else cab(o, x1, -1, c.low);
            return o;
        });
        return new Car(c.name + "~" + (lo ? 1 : 0) + (hi ? 1 : 0) + add + sh, v, c.low, c.first, c.last, c.flipped ? !hi : !lo, c.flipped ? !lo : !hi, c.flipped);
    }

    /** Abre el paso en una punta. d = hacia dentro. */
    private static void open(Vox v, int end, int d, int low) {
        int mid = v.sz / 2;
        for (int k = 0; k < 4; k++) {
            int x = end + d * k;
            for (int z = 0; z < v.sz; z++) for (int y = low; y < v.sy; y++) if (controls(v.get(x, y, z))) v.set(x, y, z, (BlockState) null);
            if (!floor(v.get(x, low + 1, mid))) v.set(x, low + 1, mid, (BlockState) null);
            v.set(x, low + 2, mid, (BlockState) null);
        }
        for (int z = mid - 1; z <= mid + 1; z++) { // topes y enganches: el fuelle ocupa su sitio
            BlockState s = v.get(end, low, z);
            String id = s == null ? "" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (s == null || id.matches("shaft|knuckle|.*(headstock|buffer|coupler).*")) v.set(end, low, z, SILL);
        }
    }

    /** ¿Es solo el suelo de su hueco, y se puede pisar? */
    private static boolean floor(BlockState s) {
        if (s == null || s.getBlock() instanceof net.minecraft.world.level.block.CarpetBlock) return true;
        for (var p : s.getProperties()) {
            String n = p.getName(), q = s.getValue(p).toString();
            if (n.equals("facing")) return q.equals("up");
            if (q.equals("true") && (n.equals("north") || n.equals("south") || n.equals("east") || n.equals("west") || n.equals("up"))) return false;
        }
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("board");
    }

    private static boolean controls(BlockState s) { return s != null && s.is(com.simibubi.create.AllBlocks.TRAIN_CONTROLS.get()); }

    private static boolean seat(BlockState s) {
        if (s == null || s.isAir()) return true;
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return id.endsWith("seat") || id.contains("chair");
    }

    /** ¿Cabe ahí la cabeza de quien se sienta debajo? Un panel fino pegado a la pared o al techo no molesta. */
    public static boolean head(BlockState s) { return s == null || s.isAir() || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().matches(".*(board|panel)"); }

    /** Mandos en una punta que no los trae: en el primer hueco junto al pasillo, mirando hacia dentro y con un asiento detrás. */
    private static void cab(Vox v, int end, int d, int low) {
        Direction f = d > 0 ? Direction.EAST : Direction.WEST;
        for (int k = 0; k < 4; k++) for (int z = 0; z < v.sz; z++) for (int y = low; y < v.sy; y++) {
            BlockState s = v.get(end + d * k, y, z);
            if (controls(s) && s.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING) == f) return;
        }
        int mid = v.sz / 2, y = low + 1;
        for (int k = 1; k < 6; k++) for (int s = -1; s <= 1; s += 2) {
            int x = end + d * k, z = mid + s * d;
            BlockState under = v.get(x, low, z), up = v.get(x + d, y + 1, z);
            if (under == null || under.isAir() || !seat(v.get(x, y, z)) || !seat(v.get(x + d, y, z)) || !head(up)) continue;
            v.set(x, y, z, com.simibubi.create.AllBlocks.TRAIN_CONTROLS.getDefaultState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, f));
            v.set(x + d, y, z, "create:gray_seat");
            return;
        }
    }

    /** Piso del paso entre vagones, a la altura del de dentro. */
    private static final String SILL = "create:polished_cut_deepslate_slab[type=top]|polished_deepslate_slab[type=top]";
    /** Chapa ondulada: hace de pliegues. */
    private static final String FOLD = "createdeco:industrial_iron_sheet_metal";

    /** Fuelle de una punta: more bloques hacia fuera y, hacia dentro, los que haya hasta donde empieza la caja del vagón. d = hacia dentro. */
    private static void bellows(Vox v, int end, int d, int low, int more) {
        int n = 0;
        while (n < 3 && !sided(v, end + d * n, low + 1, low + 3)) n++;
        if (n == 3) n = 0; // sin costados: se deja la punta como está
        int in = end + d * n;
        boolean square = sided(v, in, low + 3, low + 3) || sided(v, in + d, low + 3, low + 3); // los costados llegan hasta el techo; si no, es redondeado
        for (int k = -more; k < n; k++) fold(v, end + d * k, low, square);
    }

    /** ¿Tiene ahí la caja algún costado, entre esas alturas? */
    private static boolean sided(Vox v, int x, int y0, int y1) {
        for (int y = y0; y <= y1; y++) for (int z = 0; z < v.sz; z += Math.max(1, v.sz - 1)) { BlockState s = v.get(x, y, z); if (s != null && !s.isAir()) return true; }
        return false;
    }

    /** Un bloque de fuelle con la sección del vagón: piso, costados finos y techo, hueco por dentro. */
    private static void fold(Vox v, int x, int low, boolean square) {
        int mid = v.sz / 2;
        boolean wide = mid > 1; // en los de 5 de ancho, los costados van por fuera del hueco de 3, pegados a él
        for (int z = 0; z < v.sz; z++) for (int y = low + 1; y < v.sy; y++) v.set(x, y, z, (BlockState) null);
        for (int z = Math.max(0, mid - 1); z <= Math.min(v.sz - 1, mid + 1); z++) if (!bogey(v.get(x, low, z))) v.set(x, low, z, SILL);
        if (mid == 0) return;
        int a = wide ? mid - 2 : 0, b = wide ? mid + 2 : v.sz - 1;
        for (int y = low + 1; y <= low + (wide && square ? 3 : 2); y++) {
            panel(v, x, y, a, wide ? Direction.NORTH : Direction.SOUTH, "y");
            panel(v, x, y, b, wide ? Direction.SOUTH : Direction.NORTH, "y");
        }
        for (int z = mid - 1; z <= mid + 1; z++) {
            if (!wide) panel(v, x, low + 3, z, Direction.UP, "z");
            else if (square || z == mid) panel(v, x, low + 3, z, Direction.DOWN, "z");
            else v.set(x, low + 3, z, "create:polished_cut_scorchia_stairs[facing=" + (z < mid ? "south" : "north") + ",half=bottom]|blackstone_stairs[facing=" + (z < mid ? "south" : "north") + ",half=bottom]");
        }
    }

    /** Panel fino de Create con aspecto de fuelle, pegado a la cara contraria a la que mira. axis = hacia dónde van los pliegues. */
    private static void panel(Vox v, int x, int y, int z, Direction face, String axis) {
        CompoundTag t = new CompoundTag(), m = new CompoundTag(), q = new CompoundTag();
        q.putString("axis", axis);
        m.putString("Name", FOLD); m.put("Properties", q);
        t.putString("id", "create:copycat"); t.put("Material", m); t.put("Item", new CompoundTag()); t.putBoolean("EnableCT", true);
        v.set(x, y, z, "create:copycat_panel[facing=" + face.getName() + "]");
        v.tag(x, y, z, t);
    }

    /** Engancha los vagones de una formación, que ya dejan un bloque entre ellos. */
    private static List<Part> couple(List<Part> l) {
        List<Part> o = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) o.add(new Part(link(l.get(i).car, i > 0, i < l.size() - 1), l.get(i).at));
        return o;
    }

    static void clear() { cars = null; depot = null; VIEWS.clear(); LINKED.clear(); Blueprints.clear(); }

    private Models() {}
}
