package com.fallencities;

import com.fallencities.plan.Prop;
import com.fallencities.util.Rand;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;

/**
 * Vehículos de Create Aeronautics que aparecen ya ensamblados. Son esquemas .nbt de la carpeta vehicles, del jar o de config (ver Incluido);
 * al generar la ciudad solo se reserva el sitio y se montan una única vez, cuando alguien se acerca.
 */
public final class Vehicles {
    /** Esquema utilizable: w y d son su planta; up indica qué lado del inversor es la marcha adelante. */
    public record Spec(String name, int w, int d, double weight, boolean flip, int lift, CompoundTag tag) {
        public boolean alongZ() { return d >= w; }
        public String type() { return PREFIX + name; }
    }

    public static final String PREFIX = "aero:";
    private static volatile Map<String, Spec> all;

    /* ---------- catálogo ---------- */

    public static Map<String, Spec> all() {
        Map<String, Spec> m = all;
        if (m == null) synchronized (Vehicles.class) { if ((m = all) == null) all = m = load(); }
        return m;
    }

    public static Spec pick(Rand r, boolean alongZ, int maxW, int maxD) {
        double t = 0;
        for (Spec s : all().values()) if (s.alongZ() == alongZ && s.w <= maxW && s.d <= maxD) t += s.weight;
        if (t <= 0) return null;
        t *= r.d();
        for (Spec s : all().values()) if (s.alongZ() == alongZ && s.w <= maxW && s.d <= maxD && (t -= s.weight) <= 0) return s;
        return null;
    }

    private static Map<String, Spec> load() {
        Map<String, Spec> m = new TreeMap<>();
        if (!FCConfig.VEHICLES.get() || !ModList.get().isLoaded("sable") || !ModList.get().isLoaded("simulated")) return m;
        Path conf = Incluido.file("vehicles", "vehicles.json");
        JsonObject cfg = new JsonObject();
        try { if (conf != null) cfg = JsonParser.parseString(Files.readString(conf)).getAsJsonObject(); }
        catch (Exception e) { FallenCities.LOG.warn("[FallenCities] vehicles.json mal escrito: se usan los valores normales", e); }
        for (var f : Incluido.files("vehicles", ".nbt").entrySet()) {
            String n = f.getKey();
            try (InputStream in = Files.newInputStream(f.getValue())) {
                CompoundTag t = NbtIo.readCompressed(in, NbtAccounter.create(64L << 20));
                String bad = prepare(t);
                if (bad != null) { FallenCities.LOG.warn("[FallenCities] vehículo {} descartado: falta {}", n, bad); continue; }
                ListTag s = t.getList("size", Tag.TAG_INT);
                JsonObject c = cfg.has(n) ? cfg.getAsJsonObject(n) : new JsonObject();
                double w = c.has("peso") ? c.get("peso").getAsDouble() : s.getInt(0) * s.getInt(2) > 90 ? 2 : 10;
                m.put(n, new Spec(n, s.getInt(0), s.getInt(2), w, c.has("invertir") && c.get("invertir").getAsBoolean(), c.has("altura") ? c.get("altura").getAsInt() : 1, t));
            } catch (Exception e) { FallenCities.LOG.warn("[FallenCities] no se pudo leer el vehículo {}", f.getValue(), e); }
        }
        if (!m.isEmpty()) FallenCities.LOG.info("[FallenCities] vehículos ensamblables: {}", m.keySet());
        return m;
    }

    /** Sustitutos de piezas decorativas de mods que no están. "-" = se quita. Lo que no esté aquí y falte descarta el vehículo. */
    private static final String[][] SUB = {
            {"s_a_b:graysteelblock", "create:industrial_iron_block"}, {"s_a_b:greensteelblock", "minecraft:green_concrete"}, {"s_a_b:whitelightsteelblock", "minecraft:sea_lantern"},
            {"s_a_b:whitesteelblock", "minecraft:white_concrete"}, {"s_a_b:steelblockcoloredparade", "minecraft:yellow_concrete"}, {"s_a_b:", "minecraft:light_gray_concrete"},
            {"dndecor:brass_frontlight", "-"}, {"dndecor:copper_cross_bolt", "-"}, {"dndecor:", "minecraft:green_concrete"}, {"chipped:", "minecraft:white_concrete"},
            {"createframed:", "minecraft:black_stained_glass"}, {"aeronautics_utility_objects:", "create:shaft"}, {"create_dragons_plus:", "-"}, {"tfmg:cast_iron_mechanical_pump", "create:mechanical_pump"},
            {"tfmg:", "create:fluid_pipe"}, {"drivebywiretypewriter:", "simulated:linked_typewriter"}, {"framedblocks:", "-"}, {"create_lnl:", "-"}, {"createbigcannons:", "-"},
            {"createdeco:", "minecraft:iron_block"}, {"drivebywire:", "-"}, {"createdieselgenerators:canister", "-"}, {"createdieselgenerators:pumpjack_head", "-"}, {"create_connected:dashboard", "-"}};

    private static boolean known(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r != null && BuiltInRegistries.BLOCK.containsKey(r); }

    private static String swap(String id) {
        if (known(id) || id.indexOf(':') < 0) return id;
        for (String[] s : SUB) if (id.startsWith(s[0])) return s[1];
        return null;
    }

    /** Limpia el esquema una sola vez: sustituye lo que falta y borra datos del mundo de origen. Devuelve el bloque imprescindible ausente, o null. */
    private static String prepare(CompoundTag t) {
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND), blocks = t.getList("blocks", Tag.TAG_COMPOUND);
        Set<Integer> gone = new HashSet<>();
        for (int i = 0; i < pal.size(); i++) {
            CompoundTag p = pal.getCompound(i);
            String n = p.getString("Name"), q = swap(n);
            if (q == null) return n;
            if (q.equals("-") || n.equals("minecraft:air")) gone.add(i); else p.putString("Name", q);
            if (n.equals("minecraft:chest")) { p.putString("Name", "minecraft:barrel"); p.remove("Properties"); }
        }
        ListTag keep = new ListTag();
        for (Tag b : blocks) {
            CompoundTag c = (CompoundTag) b;
            if (gone.contains(c.getInt("state"))) continue;
            if (c.contains("nbt")) {
                CompoundTag n = c.getCompound("nbt");
                for (String k : new String[]{"Source", "Network", "Owner", "LastKnownPos", "neoforge:attachments", "Controller"}) n.remove(k);
                if (n.contains("Speed")) n.putFloat("Speed", 0);
                if (n.getString("id").equals("minecraft:chest")) n.putString("id", "minecraft:barrel");
                materials(n, id -> { String q = swap(id); return q == null || q.equals("-") ? "create:industrial_iron_block" : q; });
            }
            keep.add(c);
        }
        t.put("blocks", keep);
        return null;
    }

    /** Recorre los materiales de los copycats y cambia los ids. */
    private static void materials(Tag t, java.util.function.UnaryOperator<String> f) {
        if (t instanceof CompoundTag c) {
            for (String k : List.copyOf(c.getAllKeys())) {
                boolean mat = k.equalsIgnoreCase("material"), item = k.equals("consumedItem") || k.equals("Item") && c.contains("Material");
                if (mat && c.get(k) instanceof CompoundTag m && m.contains("Name")) m.putString("Name", f.apply(m.getString("Name")));
                else if (item && c.get(k) instanceof CompoundTag m && m.contains("id")) m.putString("id", f.apply(m.getString("id")));
                else materials(c.get(k), f);
            }
        } else if (t instanceof ListTag l) for (Tag q : l) materials(q, f);
    }

    /* ---------- variaciones ---------- */

    private static final String[] STONE = {"scorchia", "crimsite", "ochrum", "asurine", "deepslate", "calcite", "diorite", "veridium", "limestone", "granite", "tuff", "scoria", "andesite", "dripstone"};
    private static final String[] DYE = {"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple"};

    private static String family(String id, String[] of) {
        String p = id.substring(id.indexOf(':') + 1), best = null;
        for (String s : of) if ((p.contains("_" + s) || p.startsWith(s)) && (best == null || s.length() > best.length())) best = s;
        return best;
    }

    /** Copia con otra pintura: cambia la piedra o el tinte dominante de la carrocería, y las tapicerías. */
    private static CompoundTag paint(CompoundTag src, Rand r) {
        CompoundTag t = src.copy();
        Map<String, String> to = new HashMap<>();
        if (r.chance(.7)) {
            Map<String, Integer> n = new TreeMap<>();
            for (Tag b : t.getList("blocks", Tag.TAG_COMPOUND)) materials(((CompoundTag) b).getCompound("nbt"), id -> {
                String f = id.startsWith("create:") ? family(id, STONE) : id.endsWith("_terracotta") || id.endsWith("_concrete") ? family(id, DYE) : null;
                if (f != null) n.merge((id.startsWith("create:") ? "s:" : "d:") + f, 1, Integer::sum);
                return id;
            });
            n.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(2).forEach(e -> {
                boolean s = e.getKey().startsWith("s:");
                to.put(e.getKey(), r.pick(s ? STONE : DYE));
            });
        }
        String seat = r.pick(DYE);
        for (Tag p : t.getList("palette", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) p; if (c.getString("Name").endsWith("_seat")) c.putString("Name", "create:" + seat + "_seat"); }
        for (Tag b : t.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag n = ((CompoundTag) b).getCompound("nbt");
            if (!to.isEmpty()) materials(n, id -> {
                boolean s = id.startsWith("create:");
                String f = s ? family(id, STONE) : id.endsWith("_terracotta") || id.endsWith("_concrete") ? family(id, DYE) : null, q = f == null ? null : to.get((s ? "s:" : "d:") + f);
                if (q == null) return id;
                String nid = id.replace(f, q);
                return known(nid) ? nid : id;
            });
            stock(n, r);
        }
        return t;
    }

    /* ---------- averías ---------- */

    /** Piezas de transmisión sueltas: se vuelven a poner con una igual. */
    private static final String GEAR = "create:(shaft|cogwheel|large_cogwheel|gearbox|andesite_encased_shaft|andesite_encased_cogwheel|encased_chain_drive)|create_connected:brass_gearbox|copycats:copycat_(shaft|cogwheel)";
    /** Chapa y adornos que pueden faltar sin que deje de andar. */
    private static final String PLATE = "copycats:copycat_(slice|layer|half_layer|half_panel|panel|byte_panel|slope_layer|stacked_half_layer|vertical_half_layer|corner_slice|board|trapdoor)|create:copycat_panel|create:andesite_bars|create:.*_seat|minecraft:.*_wool";

    /**
     * Una avería pequeña que se arregla a mano: una rueda, una pieza de la transmisión o el combustible. Y algo de chapa.
     * Solo se quitan bloques que no parten el vehículo en dos: el ensamblado recorre los que se tocan.
     */
    private static void damage(CompoundTag t, Rand r) {
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND), blocks = t.getList("blocks", Tag.TAG_COMPOUND);
        List<CompoundTag> wheels = new ArrayList<>(), gears = new ArrayList<>(), plates = new ArrayList<>();
        Map<Long, CompoundTag> at = new HashMap<>();
        for (Tag b : blocks) {
            CompoundTag c = (CompoundTag) b;
            String id = pal.getCompound(c.getInt("state")).getString("Name");
            at.put(cell(c, null), c);
            if (id.equals("offroad:wheel_mount") && c.getCompound("nbt").contains("CurrentStack")) wheels.add(c);
            else if (id.matches(GEAR)) gears.add(c);
            else if (id.matches(PLATE)) plates.add(c);
        }
        int parts = pieces(at), n = Math.min(12, (int) Math.round(plates.size() * r.d(0, .09)));
        double q = r.d();
        if (q < .4 && !wheels.isEmpty()) r.pick(wheels).getCompound("nbt").remove("CurrentStack");
        else if (q < .7) { for (int k = 0; k < 6 && !gears.isEmpty(); k++) if (drop(at, gears.remove(r.i(gears.size())), parts)) break; }
        else for (Tag b : blocks) dry(((CompoundTag) b).getCompound("nbt"));
        for (int k = 0; k < n && !plates.isEmpty(); k++) drop(at, plates.remove(r.i(plates.size())), parts);
        blocks.removeIf(b -> !at.containsKey(cell((CompoundTag) b, null)));
    }

    /** Sin una gota ni una brasa. */
    private static void dry(CompoundTag n) {
        switch (n.getString("id")) {
            case "simulated:portable_engine" -> n.getCompound("Inventory").remove("item");
            case "create:fluid_tank" -> { if (n.contains("TankContent")) n.put("TankContent", new CompoundTag()); }
            case "createdieselgenerators:large_diesel_engine_tile_entity" -> n.put("TankContent", new CompoundTag());
            case "createaddition:modular_accumulator" -> { if (n.contains("EnergyContent")) n.getCompound("EnergyContent").putInt("energy", 0); }
            default -> { }
        }
    }

    private static boolean drop(Map<Long, CompoundTag> at, CompoundTag c, int parts) {
        long k = cell(c, null);
        at.remove(k);
        if (pieces(at) <= parts) return true;
        at.put(k, c);
        return false;
    }

    private static long cell(CompoundTag c, Direction d) {
        ListTag p = c.getList("pos", Tag.TAG_INT);
        return d == null ? BlockPos.asLong(p.getInt(0), p.getInt(1), p.getInt(2)) : BlockPos.asLong(p.getInt(0) + d.getStepX(), p.getInt(1) + d.getStepY(), p.getInt(2) + d.getStepZ());
    }

    /** En cuántos trozos que no se tocan queda. */
    private static int pieces(Map<Long, CompoundTag> at) {
        Set<Long> left = new HashSet<>(at.keySet());
        ArrayDeque<CompoundTag> q = new ArrayDeque<>();
        int n = 0;
        while (!left.isEmpty()) {
            long a = left.iterator().next();
            left.remove(a); q.add(at.get(a)); n++;
            while (!q.isEmpty()) { CompoundTag c = q.poll(); for (Direction d : Direction.values()) { long k = cell(c, d); if (left.remove(k)) q.add(at.get(k)); } }
        }
        return n;
    }

    /** Combustible escaso, baterías a medias y botín en los barriles. */
    private static void stock(CompoundTag n, Rand r) {
        switch (n.getString("id")) {
            case "minecraft:barrel" -> { n.remove("Items"); n.putString("LootTable", "fallencities:chests/" + r.pick("vehicle", "garage")); n.putLong("LootTableSeed", r.next()); }
            case "simulated:portable_engine" -> {
                n.putInt("BurnTime", 0);
                CompoundTag inv = new CompoundTag();
                inv.putInt("index", 0);
                if (r.chance(.75)) { CompoundTag it = new CompoundTag(); it.putString("id", r.pick("minecraft:coal", "minecraft:charcoal")); it.putInt("count", r.i(3, 14)); inv.put("item", it); }
                n.put("Inventory", inv);
            }
            case "create:fluid_tank" -> { CompoundTag f = n.getCompound("TankContent").getCompound("Fluid"); if (f.contains("amount")) f.putInt("amount", Math.max(250, (int) (f.getInt("amount") * r.d(.1, .8)))); }
            // con el depósito del motor cebado arranca solo; después hay que bombear con la manivela
            case "createdieselgenerators:large_diesel_engine_tile_entity" -> { CompoundTag f = new CompoundTag(), k = new CompoundTag(); f.putString("id", "createdieselgenerators:diesel"); f.putInt("amount", r.i(300, 1000)); k.put("Fluid", f); n.put("TankContent", k); }
            case "createaddition:modular_accumulator" -> { CompoundTag e = n.getCompound("EnergyContent"); if (e.contains("energy")) e.putInt("energy", (int) (e.getInt("energy") * r.d(.2, 1))); }
            default -> { }
        }
    }

    /* ---------- aparición ---------- */

    private static final String MARK = "fc_vehicle", PLACED = "fc_placed";
    /** Bloques hasta el costado del vehículo a los que se ensambla. */
    private static final int NEAR = 24;
    /** Tick en que se colocó, o se volvió a cargar, cada uno de los que esperan. */
    private static final Map<UUID, Long> PLACED_AT = new HashMap<>();

    static void clear() { PLACED_AT.clear(); }

    /** Marcador que se guarda con el chunk en el sitio del vehículo: aparece una sola vez y no depende de volver a planear la ciudad. */
    public static CompoundTag marker(Prop q) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:marker");
        ListTag tags = new ListTag();
        for (String k : new String[]{MARK, "fc_name:" + q.type().substring(PREFIX.length()), "fc_seed:" + q.seed()}) tags.add(net.minecraft.nbt.StringTag.valueOf(k));
        t.put("Tags", tags);
        return t;
    }

    static void tick(ServerLevel l) {
        if (l.players().isEmpty() || all().isEmpty()) return;
        Map<Entity, Double> near = new HashMap<>();
        for (ServerPlayer p : l.players()) for (Entity e : l.getEntitiesOfClass(net.minecraft.world.entity.Marker.class, p.getBoundingBox().inflate(80, 80, 80), e -> e.getTags().contains(MARK))) near.merge(e, e.distanceToSqr(p), Math::min);
        // uno por pasada, del más cercano al más lejano: montar varios en el mismo tick pararía el servidor
        near.entrySet().stream().sorted(Map.Entry.comparingByValue()).anyMatch(e -> wake(l, e.getKey()));
    }

    /**
     * Primero coloca el esquema, que de lejos son bloques quietos y no cuestan nada. Lo ensambla cuando alguien se acerca de
     * verdad: la física de cada vehículo se paga en todos los ticks. Create necesita además unos ticks para enlazar sus piezas.
     * Devuelve si ha hecho algo.
     */
    private static boolean wake(ServerLevel l, Entity e) {
        String name = "";
        long seed = 0;
        for (String k : e.getTags()) {
            if (k.startsWith("fc_name:")) name = k.substring(8);
            if (k.startsWith("fc_seed:")) try { seed = Long.parseLong(k.substring(8)); } catch (NumberFormatException x) { seed = 0; }
        }
        Spec s = all().get(name);
        if (s == null) return false; // falta su mod o su archivo: se queda esperando
        BlockPos at = e.blockPosition().above(s.lift - 1);
        for (int i = 0; i < 4; i++) if (!l.isPositionEntityTicking(at.offset(i % 2 * (s.w - 1), 0, i / 2 * (s.d - 1)))) return false;
        if (!e.getTags().contains(PLACED)) {
            boolean ok = false;
            try { ok = place(l, s, at, seed); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo colocar {} en {}", name, at.toShortString(), x); }
            if (ok) e.addTag(PLACED); else { e.discard(); FallenCities.LOG.info("[FallenCities] vehículo {} en {}: sin sitio", name, at.toShortString()); }
            PLACED_AT.put(e.getUUID(), l.getGameTime());
            return true;
        }
        if (l.getGameTime() - PLACED_AT.computeIfAbsent(e.getUUID(), k -> l.getGameTime()) < 40 || l.getNearestPlayer(at.getX() + s.w / 2.0, at.getY(), at.getZ() + s.d / 2.0, NEAR + Math.max(s.w, s.d) / 2.0, false) == null) return false; // recién cargado: las piezas de Create aún no se han enlazado
        PLACED_AT.remove(e.getUUID());
        e.discard(); // pase lo que pase no se repite
        FallenCities.LOG.info("[FallenCities] vehículo {} en {}: {}", name, at.toShortString(), assemble(l, s, at) != null ? "ensamblado" : "sin ensamblar");
        return true;
    }

    /** Coloca el esquema si el hueco está libre de construcciones. */
    public static boolean place(ServerLevel l, Spec s, BlockPos at, long seed) {
        Rand r = new Rand(seed);
        CompoundTag t = paint(s.tag, r);
        damage(t, r);
        StructureTemplate tp = new StructureTemplate();
        tp.load(BuiltInRegistries.BLOCK.asLookup(), t);
        var size = tp.getSize();
        List<BlockPos> soft = new ArrayList<>();
        int hard = 0; // una farola o un letrero que asoman se quitan; un edificio no
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
            BlockState b = l.getBlockState(p);
            if (b.isAir()) continue;
            if (!b.canBeReplaced() && !b.getCollisionShape(l, p).isEmpty() && !b.is(net.minecraft.tags.BlockTags.LEAVES) || l.getBlockEntity(p) != null) if (++hard > 14 + Math.max(s.w, s.d) || l.getBlockEntity(p) != null && !(l.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.SignBlockEntity)) return false;
            soft.add(p.immutable());
        }
        for (BlockPos p : soft) l.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        return tp.placeInWorld(l, at, at, new StructurePlaceSettings().setKnownShape(true), l.random, 2);
    }

    /** Ensambla lo colocado en at. Devuelve el desplazamiento hasta su parcela de física, o null si falla. */
    public static BlockPos assemble(ServerLevel l, Spec s, BlockPos at) {
        try {
            AABB box = new AABB(at.getX(), at.getY(), at.getZ(), at.getX() + s.w, at.getY() + s.tag.getList("size", Tag.TAG_INT).getInt(1), at.getZ() + s.d);
            // un único pegamento para todo el vehículo: así no se deja piezas sueltas
            EntityType<?> glue = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("simulated:honey_glue"));
            for (Entity e : l.getEntitiesOfClass(Entity.class, box.inflate(1), e -> e.getType() == glue)) e.discard();
            Entity g = glue.create(l);
            g.getClass().getMethod("setBounds", AABB.class).invoke(g, box);
            l.addFreshEntity(g);
            BlockPos start = null, hub = null, desk = null;
            for (BlockPos p : BlockPos.betweenClosed(at, BlockPos.containing(box.maxX - 1, box.maxY - 1, box.maxZ - 1))) {
                String id = id(l, p);
                if (id.equals("offroad:wheel_mount") || start == null && !id.equals("minecraft:air")) start = p.immutable();
                if (id.equals("drivebywire:controller_hub")) hub = p.immutable();
                if (id.equals("create:lectern_controller")) desk = p.immutable();
            }
            if (start == null) return null;
            Object r = Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper").getMethod("assembleFromSingleBlock", net.minecraft.world.level.Level.class, BlockPos.class, BlockPos.class, boolean.class, boolean.class).invoke(null, l, start, start, true, true);
            if (r == null) return null;
            BlockPos off = (BlockPos) r.getClass().getMethod("offset").invoke(r);
            if (hub != null && desk != null) wire(l, s, at.offset(off), hub.offset(off), desk.offset(off));
            return off;
        } catch (Throwable e) {
            FallenCities.LOG.warn("[FallenCities] no se pudo ensamblar {} en {}", s.name, at.toShortString(), e);
            return null;
        }
    }

    private static String id(ServerLevel l, BlockPos p) { return BuiltInRegistries.BLOCK.getKey(l.getBlockState(p).getBlock()).toString(); }

    /** Los esquemas no guardan los cables de Drive By Wire: se tienden de nuevo del mando a la dirección y al inversor de marcha. */
    private static void wire(ServerLevel l, Spec s, BlockPos at, BlockPos hub, BlockPos desk) throws Exception {
        BlockEntity be = l.getBlockEntity(desk);
        if (be != null) { CompoundTag n = be.saveWithoutMetadata(l.registryAccess()); n.putLong("DriveByWireHub", hub.asLong()); be.loadWithComponents(n, l.registryAccess()); be.setChanged(); l.sendBlockUpdated(desk, be.getBlockState(), be.getBlockState(), 2); }
        Method c = Class.forName("edn.stratodonut.drivebywire.wire.WireNetworkManager").getMethod("createConnection", net.minecraft.world.level.Level.class, BlockPos.class, BlockPos.class, Direction.class, String.class);
        Direction seat = l.getBlockState(desk).getValue(net.minecraft.world.level.block.LecternBlock.FACING); // el conductor mira al revés que el atril
        int sy = s.tag.getList("size", Tag.TAG_INT).getInt(1);
        for (BlockPos q : BlockPos.betweenClosed(at, at.offset(s.w - 1, sy - 1, s.d - 1))) {
            BlockPos p = q.immutable();
            String id = id(l, p);
            BlockState b = l.getBlockState(p);
            if (id.equals("offroad:wheel_mount") && (p.getZ() - desk.getZ()) * seat.getStepZ() + (p.getX() - desk.getX()) * seat.getStepX() < 0) {
                Direction f = b.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
                c.invoke(null, l, hub, p, f.getCounterClockWise(), "keyLeft");
                c.invoke(null, l, hub, p, f.getClockWise(), "keyRight");
            } else if (id.equals("simulated:directional_gearshift")) {
                Direction a = (Direction) call(b.getBlock(), "getLeftDirection", b), z = (Direction) call(b.getBlock(), "getRightDirection", b);
                c.invoke(null, l, hub, p, s.flip ? z : a, "keyUp");
                c.invoke(null, l, hub, p, s.flip ? a : z, "keyDown");
            }
        }
    }

    private static Object call(Object o, String m, BlockState b) throws Exception {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) for (Method x : k.getDeclaredMethods()) if (x.getName().equals(m) && x.getParameterCount() == 1) { x.setAccessible(true); return x.invoke(o, b); }
        throw new NoSuchMethodException(m);
    }
}
