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
    /**
     * Esquema utilizable: w y d son su planta y h su alto; kinds, dónde puede aparecer; flip indica qué lado del inversor es la marcha adelante;
     * lift, la capa del mundo que ocupa la más baja del esquema (1 = apoyada en el suelo) o, en un barco, cuántas van bajo el agua.
     * nose, hacia dónde mira, o null si no se sabe y por tanto no se gira. fixed = decorado: se dibuja con el terreno y no se ensambla nunca.
     */
    public record Spec(String name, int w, int h, int d, double weight, boolean flip, int lift, Set<String> kinds, Direction nose, boolean fixed, CompoundTag tag) {
        public boolean alongZ() { return d >= w; }
        public String type() { return PREFIX + name; }
    }

    /** Categorías de vehicles.json: cada sitio pide la suya. El barco no se ensambla nunca: lo pone gen/Berth. */
    public static final String STREET = "calle", ARMY = "ejercito", PLANE = "avion", SHIP = "barco", SEA = "submarino", HELI = "helicoptero", CRANE = "grua";
    /** Dato propio que se guarda en el esquema de un barco: columna y capa de la cubierta a la que llega la pasarela. */
    public static final String PLANK = "fc_pasarela";

    public static final String PREFIX = "aero:";
    private static volatile Map<String, Spec> all;

    /* ---------- catálogo ---------- */

    public static Map<String, Spec> all() {
        Map<String, Spec> m = all;
        if (m == null) synchronized (Vehicles.class) { if ((m = all) == null) all = m = load(); }
        return m;
    }

    /** Uno de esa categoría para una calle: se conserva la orientación del esquema, así que solo valen los que miran a lo largo de ella. */
    public static Spec pick(Rand r, String kind, boolean alongZ, int maxW, int maxD) { return pick(r, s -> s.kinds.contains(kind) && s.alongZ() == alongZ && s.w <= maxW && s.d <= maxD); }

    /** Uno de esa categoría que quepa en el hueco, mire hacia donde mire. */
    public static Spec fit(Rand r, String kind, int maxW, int maxD, int maxH) { return pick(r, s -> s.kinds.contains(kind) && s.w <= maxW && s.d <= maxD && s.h + s.lift - 1 <= maxH); }

    /** Como fit, pero girado para que mire hacia to. fixed = los de decorado en vez de los que se montan. */
    public static Spec fit(Rand r, String kind, int maxW, int maxD, int maxH, Direction to, boolean fixed) {
        Spec c = pick(r, fixed, s -> { boolean side = s.nose != null && s.nose.getAxis() != to.getAxis(); return s.kinds.contains(kind) && (side ? s.d : s.w) <= maxW && (side ? s.w : s.d) <= maxD && s.h + s.lift - 1 <= maxH; });
        return c == null ? null : toward(c, to);
    }

    /** El de ese nombre, también si lleva detrás hacia dónde se giró («kf5s@east»). Null si falta. */
    public static Spec get(String name) {
        int g = name.indexOf('#');
        if (g >= 0) return quarter(get(name.substring(0, g)), name.charAt(g + 1) - '0');
        int k = name.indexOf('@');
        Spec s = all().get(k < 0 ? name : name.substring(0, k));
        Direction to = k < 0 ? null : Direction.byName(name.substring(k + 1));
        return s == null || to == null ? s : toward(s, to);
    }

    private static final Map<String, Spec> TURNED = new java.util.concurrent.ConcurrentHashMap<>();

    /** Copia que mira hacia to: gira bloques, datos y pegamento. La misma si ya mira ahí o no se sabe su frente. */
    public static Spec toward(Spec s, Direction to) {
        if (s.nose == null || s.nose == to) return s;
        return TURNED.computeIfAbsent(s.name + "@" + to.getName(), n -> {
            net.minecraft.world.level.block.Rotation r = net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
            for (var q : net.minecraft.world.level.block.Rotation.values()) if (q.rotate(s.nose) == to) r = q;
            boolean side = s.nose.getAxis() != to.getAxis();
            return new Spec(n, side ? s.d : s.w, s.h, side ? s.w : s.d, s.weight, s.flip, s.lift, s.kinds, to, s.fixed, Models.turn(s.tag, r));
        });
    }

    /** Copia girada k cuartos de vuelta hacia la derecha, se sepa o no su frente («truck_1#1»). */
    private static Spec quarter(Spec s, int k) {
        if (s == null || (k & 3) == 0) return s;
        return TURNED.computeIfAbsent(s.name + "#" + (k & 3), n -> {
            var r = net.minecraft.world.level.block.Rotation.values()[k & 3];
            boolean side = (k & 1) == 1;
            return new Spec(n, side ? s.d : s.w, s.h, side ? s.w : s.d, s.weight, s.flip, s.lift, s.kinds, s.nose == null ? null : r.rotate(s.nose), s.fixed, Models.turn(s.tag, r));
        });
    }

    private static Spec pick(Rand r, java.util.function.Predicate<Spec> ok) { return pick(r, false, ok); }

    private static Spec pick(Rand r, boolean fixed, java.util.function.Predicate<Spec> ok) {
        List<Spec> l = all().values().stream().filter(s -> s.fixed == fixed && ok.test(s)).toList();
        double t = 0;
        for (Spec s : l) t += s.weight;
        if (t <= 0) return null;
        t *= r.d();
        for (Spec s : l) if ((t -= s.weight) <= 0) return s;
        return null;
    }

    private static Map<String, Spec> load() {
        Map<String, Spec> m = new TreeMap<>();
        if (!FCConfig.VEHICLES.get() || ModList.get() == null || !ModList.get().isLoaded("sable") || !ModList.get().isLoaded("simulated")) return m;
        JsonObject cfg = new JsonObject();
        // el de config cambia campos sueltos: uno antiguo, sin categorías, no manda los tanques a la calle
        try { for (Path f : Incluido.layers("vehicles", "vehicles.json")) for (var e : JsonParser.parseString(Files.readString(f)).getAsJsonObject().entrySet()) {
            if (!cfg.has(e.getKey())) cfg.add(e.getKey(), new JsonObject());
            for (var k : e.getValue().getAsJsonObject().entrySet()) cfg.getAsJsonObject(e.getKey()).add(k.getKey(), k.getValue());
        } }
        catch (Exception e) { FallenCities.LOG.warn("[FallenCities] vehicles.json mal escrito: se usan los valores normales", e); }
        for (var f : Incluido.files("vehicles", ".nbt").entrySet()) {
            String n = f.getKey();
            try (InputStream in = Files.newInputStream(f.getValue())) {
                JsonObject c = cfg.has(n) ? cfg.getAsJsonObject(n) : new JsonObject();
                String bad = null;
                for (String k : strings(c, "exige")) if (!ModList.get().isLoaded(k)) { bad = "el mod " + k; break; }
                CompoundTag t = bad != null ? null : NbtIo.readCompressed(in, NbtAccounter.create(64L << 20));
                if (bad == null) bad = prepare(t);
                if (bad != null) { FallenCities.LOG.warn("[FallenCities] vehículo {} descartado: falta {}", n, bad); continue; }
                for (String k : strings(c, "quita")) drop(t, k);
                if (c.has("baja")) lower(t, c.getAsJsonArray("baja").get(0).getAsInt(), c.getAsJsonArray("baja").get(1).getAsInt());
                ListTag s = t.getList("size", Tag.TAG_INT);
                List<String> kinds = strings(c, "categoria");
                double w = c.has("peso") ? c.get("peso").getAsDouble() : s.getInt(0) * s.getInt(2) > 90 ? 2 : 10;
                if (c.has("pasarela")) { var q = c.getAsJsonArray("pasarela"); t.putIntArray(PLANK, new int[]{q.get(0).getAsInt(), q.get(1).getAsInt()}); }
                m.put(n, new Spec(n, s.getInt(0), s.getInt(1), s.getInt(2), w, c.has("invertir") && c.get("invertir").getAsBoolean(), c.has("altura") ? c.get("altura").getAsInt() : 1, kinds.isEmpty() ? Set.of(STREET) : Set.copyOf(kinds),
                        c.has("morro") ? Direction.byName(c.get("morro").getAsString()) : null, c.has("fijo") && c.get("fijo").getAsBoolean(), t));
            } catch (Exception e) { FallenCities.LOG.warn("[FallenCities] no se pudo leer el vehículo {}", f.getValue(), e); }
        }
        for (Spec s : com.fallencities.build.CoastBoats.specs()) m.putIfAbsent(s.name(), s); // las barcas del muelle
        if (!m.isEmpty()) FallenCities.LOG.info("[FallenCities] vehículos ensamblables: {}", m.keySet());
        return m;
    }

    private static List<String> strings(JsonObject c, String key) {
        if (!c.has(key)) return List.of();
        List<String> l = new ArrayList<>();
        if (c.get(key).isJsonArray()) c.getAsJsonArray(key).forEach(e -> l.add(e.getAsString())); else l.add(c.get(key).getAsString());
        return l;
    }

    /**
     * Sustitutos de piezas de mods que no están. "-" = se quita. Vale el primero que empiece igual. Lo que no esté aquí y falte descarta el vehículo.
     * Admite propiedades y alternativas ("createdeco:x[facing=up]|iron_block"); las que comparten nombre se conservan (ver suit).
     */
    private static final String[][] SUB = {
            // copycats de otros mods: el de Create o el de Copycats+ con el mismo material
            {"hotstuff:copycat_link_casing", "copycats:copycat_block|create:andesite_casing"}, {"hotstuff:copycat_", "create:copycat_panel"}, {"aerocockpit:swivel_copycat_sail", "create:copycat_panel"}, {"aerocockpit:copycat_", "create:copycat_panel"},
            {"createpropulsion:copycat_wing", "create:copycat_panel"}, {"copycatplusadditions:adv_slope_layer", "create:copycat_panel"}, {"sim_copycats:super_light_copycat_slab", "copycats:copycat_slab|create:industrial_iron_block"}, {"sim_copycats:super_heavy_copycat_slab", "copycats:copycat_slab|create:industrial_iron_block"}, {"sim_copycats:super_light_copycat", "copycats:copycat_block|create:industrial_iron_block"},
            // Concorde: motores, toberas, ruedas y cabina
            {"aerocockpit:f110_engine", "minecraft:polished_deepslate"}, {"aeroengineering:engine_exhaust_cone", "minecraft:blackstone"}, {"aerocockpit:seat", "create:gray_seat"}, {"aerocockpit:cockpit", "minecraft:lectern"}, {"aerocockpit:fuel_port", "minecraft:light_gray_concrete"}, {"aero_no_horizon:simple_wheel", "minecraft:black_concrete"},
            {"createendertransmission:", "create:andesite_casing"}, {"altitude_limiter:", "create:andesite_casing"},
            // grúas
            {"dndesires:omni_speed_controller", "create:gearbox"}, {"dndesires:fluid_hatch", "create:andesite_casing"}, {"sable_kardanwelle:", "create:shaft"}, {"aeroworks:control_desk", "minecraft:lectern"},
            {"dndecor:andesite_sheet_metal", "createdeco:andesite_sheet_metal|minecraft:polished_andesite"}, {"dndecor:industrial_plating_block", "create:industrial_iron_block"}, {"dndecor:diagonal_metal_support", "createdeco:industrial_iron_support|create:metal_girder"}, {"dndecor:orange_industrial_cogwheel", "minecraft:orange_concrete"},
            {"tfmg:brass_truss", "createdeco:brass_support|create:brass_casing"}, {"tfmg:brass_frame", "createdeco:brass_support|create:brass_casing"}, {"tfmg:steel_encased_steel_cogwheel", "create:andesite_encased_cogwheel"}, {"tfmg:steel_casing", "create:industrial_iron_block"}, {"tfmg:large_steel_cogwheel", "create:large_cogwheel"}, {"tfmg:regular_engine", "create:industrial_iron_block"}, {"tfmg:steel_mechanical_pump", "create:mechanical_pump"},
            {"bits_n_bobs:girder_strut", "create:metal_girder"}, {"createthrusters:physics_gantry_shaft", "create:gantry_shaft"}, {"createthrusters:physics_gantry_belt_wheel", "create:cogwheel"},
            // aeronaves e hidroavión
            {"createcasing:industrial_iron_gearbox", "create:gearbox"}, {"createcasing:industrial_iron_encased_shaft", "create:andesite_encased_shaft"}, {"createcasing:industrial_iron_encased_andesite_cogwheel", "create:andesite_encased_cogwheel"}, {"createcasing:industrial_iron_encased_andesite_large_cogwheel", "create:andesite_encased_large_cogwheel"},
            {"createcasing:industrial_iron_encased_chain_drive", "create:encased_chain_drive"}, {"createcasing:andesite_cogwheel", "create:cogwheel"}, {"createcasing:andesite_large_cogwheel", "create:large_cogwheel"}, {"createcasing:industrial_iron_gearshift", "create:gearshift"},
            {"dndecor:stone_metal", "minecraft:smooth_stone"}, {"dndecor:industrial_sheet_metal", "createdeco:industrial_iron_sheet_metal|create:industrial_iron_block"}, {"dndecor:diagonal_girder", "create:metal_girder"}, {"dndecor:blue_large_metal_girder", "minecraft:blue_concrete"}, {"dndecor:breaker_switch", "minecraft:lever"},
            {"farmersdelight:oak_cabinet", "minecraft:barrel"}, {"createpropulsion:redstone_converter", "minecraft:light_gray_carpet"}, {"createpropulsion:redstone_transmission", "create:gearshift"},
            {"bits_n_bobs:blue_chair", "create:blue_seat"}, {"interiors:kelp_", "create:green_seat"}, {"interiors:white_floor_chair", "create:white_seat"}, {"interiors:blue_floor_chair", "create:blue_seat"},
            {"create_submarine:floater", "minecraft:white_concrete"}, {"create_submarine:ballast_tank", "minecraft:light_gray_concrete"},
            {"s_a_b:graysteelblock", "create:industrial_iron_block"}, {"s_a_b:greensteelblock", "minecraft:green_concrete"}, {"s_a_b:whitelightsteelblock", "minecraft:sea_lantern"},
            {"s_a_b:whitesteelblock", "minecraft:white_concrete"}, {"s_a_b:steelblockcoloredparade", "minecraft:yellow_concrete"}, {"s_a_b:", "minecraft:light_gray_concrete"},
            {"dndecor:brass_frontlight", "createdeco:yellow_brass_lamp|minecraft:end_rod"}, {"dndecor:copper_cross_bolt", "minecraft:polished_blackstone_button"}, {"dndecor:", "minecraft:green_concrete"},
            {"chipped:small_gray_stained_glass", "minecraft:gray_stained_glass"}, {"chipped:woven_gray_stained_glass", "minecraft:gray_stained_glass"}, {"chipped:woven_white_stained_glass", "minecraft:white_stained_glass"}, {"chipped:", "minecraft:white_concrete"},
            {"interiors:red_floor_chair", "create:red_seat"}, {"interiors:red_cushion", "minecraft:red_carpet"}, {"interiors:", "-"}, {"bits_n_bobs:light_blue_chair", "create:light_blue_seat"}, {"bits_n_bobs:", "-"}, {"railways:black_", "minecraft:black_concrete"}, {"railways:", "create:industrial_iron_block"},
            {"createcasing:andesite_encased_fluid_pipe", "create:encased_fluid_pipe"}, {"createcasing:", "create:andesite_casing"}, {"createdieselgenerators:huge_diesel_engine", "create:industrial_iron_block"}, {"createdieselgenerators:powered_engine_shaft", "create:shaft"},
            {"createframed:", "minecraft:black_stained_glass"}, {"aeronautics_utility_objects:", "create:shaft"}, {"create_dragons_plus:fluid_hatch", "minecraft:iron_trapdoor"}, {"create_dragons_plus:", "-"}, {"tfmg:cast_iron_mechanical_pump", "create:mechanical_pump"},
            // barco: es decorado, basta con que se parezca
            {"tfmg:white_concrete_stairs", "minecraft:smooth_quartz_stairs"}, {"tfmg:white_concrete", "minecraft:white_concrete"}, {"tfmg:green_concrete", "minecraft:green_concrete"}, {"tfmg:cable_tube", "minecraft:chain"}, {"tfmg:diagonal_cable_block", "minecraft:chain"},
            {"tfmg:steel_casing_cable_hub", "create:industrial_iron_block"}, {"tfmg:aluminum_cable_hub", "minecraft:light_gray_concrete"}, {"tfmg:heavy_casing_door", "minecraft:iron_door"}, {"tfmg:heavy_plated_door", "minecraft:iron_door"}, {"tfmg:stator", "create:andesite_casing"}, {"tfmg:rotor", "create:shaft"},
            {"tfmg:heavy_casing_encased_shaft", "create:andesite_encased_shaft"}, {"tfmg:aluminum_lamp", "minecraft:end_rod"}, {"tfmg:light_bulb", "minecraft:end_rod"}, {"tfmg:steel_trapdoor", "minecraft:iron_trapdoor"}, {"create_submarine:submarine_propeller", "create:industrial_iron_block"},
            {"tfmg:", "create:fluid_pipe"}, {"drivebywiretypewriter:", "simulated:linked_typewriter"}, {"framedblocks:", "-"}, {"create_lnl:wheel", "minecraft:black_concrete"}, {"create_lnl:", "-"}, {"createbigcannons:", "-"},
            {"createdeco:brown_placard", "create:placard"}, {"createdeco:decal_", "-"}, {"createdeco:", "minecraft:iron_block"}, {"drivebywire:", "-"}, {"createdieselgenerators:canister", "-"}, {"createdieselgenerators:pumpjack_head", "-"}, {"create_connected:dashboard", "-"}};

    private static boolean known(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r != null && BuiltInRegistries.BLOCK.containsKey(r); }

    private static String swap(String id) {
        if (known(id) || id.indexOf(':') < 0) return id;
        for (String[] s : SUB) if (id.startsWith(s[0])) {
            for (String q : s[1].split("\\|")) if (q.equals("-") || known(q)) return q;
            return "-";
        }
        return null;
    }

    /**
     * El sustituto q en el sitio de p: conserva las propiedades que comparten y, si uno guarda el eje y el otro la cara, pasa de una a otro.
     * Devuelve la clase de datos que lleva el bloque nuevo, o "" si no lleva.
     */
    private static String suit(CompoundTag p, String q) {
        CompoundTag old = p.getCompound("Properties").copy();
        net.minecraft.world.level.block.Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(q));
        var def = b.getStateDefinition();
        String axis = old.getString("axis"), face = old.getString("facing");
        if (def.getProperty("facing") != null && face.isEmpty()) {
            String f = axis.isEmpty() ? old.getString("half").equals("top") ? "down" : "up" : axis.equals("x") ? "east" : axis.equals("z") ? "south" : "up";
            old.putString("facing", f);
        }
        // las cuñas de rampa miran a un lado, pero se apoyan arriba o abajo
        if (old.contains("half") && old.contains("layers")) old.putString("facing", old.getString("half").equals("top") ? "down" : "up");
        if (def.getProperty("axis") != null && axis.isEmpty() && Direction.byName(face) != null) old.putString("axis", Direction.byName(face).getAxis().getName());
        if (def.getProperty("waterlogged") != null) old.putString("waterlogged", "false");
        p.putString("Name", q);
        for (String k : List.copyOf(old.getAllKeys())) if (def.getProperty(k) == null || def.getProperty(k).getValue(old.getString(k)).isEmpty()) old.remove(k);
        p.put("Properties", old);
        if (!(b instanceof net.minecraft.world.level.block.EntityBlock e)) return "";
        try { BlockEntity be = e.newBlockEntity(BlockPos.ZERO, b.defaultBlockState()); return be == null ? "" : String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType())); }
        catch (RuntimeException | LinkageError x) { return ""; }
    }

    /** Munición de Create Big Cannons puesta como bloque: nunca se coloca. */
    private static final java.util.regex.Pattern AMMO = java.util.regex.Pattern.compile("minecraft:tnt|createbigcannons:.*(shell|cartridge|charge|_shot|grapeshot|mortar_stone|projectile|gunpowder|nitro|guncotton).*");

    /** Limpia el esquema una sola vez: sustituye lo que falta, vacía los cañones y borra datos del mundo de origen. Devuelve el bloque imprescindible ausente, o null. */
    private static String prepare(CompoundTag t) {
        thaw(t);
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND), blocks = t.getList("blocks", Tag.TAG_COMPOUND);
        Set<Integer> gone = new HashSet<>(), guns = new HashSet<>();
        Map<Integer, String> data = new HashMap<>(); // sustituidos: qué datos llevan ahora
        for (int i = 0; i < pal.size(); i++) {
            CompoundTag p = pal.getCompound(i);
            String n = p.getString("Name"), q = swap(n);
            if (n.startsWith("createbigcannons:")) guns.add(i);
            if (AMMO.matcher(n).matches()) { gone.add(i); continue; }
            if (q == null) return n;
            if (q.equals("-") || n.endsWith("air") && n.startsWith("minecraft:")) gone.add(i); else if (!q.equals(n)) data.put(i, suit(p, q));
            if (n.equals("minecraft:chest")) { p.putString("Name", "minecraft:barrel"); p.remove("Properties"); }
            for (String k : new String[]{"fire_powered", "assembly_powered"}) if (p.getCompound("Properties").contains(k)) p.getCompound("Properties").putString(k, "false");
        }
        ListTag keep = new ListTag();
        for (Tag b : blocks) {
            CompoundTag c = (CompoundTag) b;
            if (gone.contains(c.getInt("state"))) continue;
            String type = data.get(c.getInt("state"));
            if (type != null) if (type.isEmpty()) c.remove("nbt"); else if (c.contains("nbt")) c.getCompound("nbt").putString("id", type);
            if (c.contains("nbt")) {
                CompoundTag n = c.getCompound("nbt");
                for (String k : new String[]{"Source", "Network", "Owner", "LastKnownPos", "neoforge:attachments", "Controller"}) n.remove(k);
                if (n.contains("Speed")) n.putFloat("Speed", 0);
                if (n.contains("Running")) n.putBoolean("Running", false); // su contraption ya se ha deshecho en bloques
                // proyectil cargado en el tubo (State, Data, Pos) y peines de los cañones automáticos
                if (guns.contains(c.getInt("state"))) for (String k : new String[]{"State", "Data", "Pos", "Input", "Output", "ContainedStack", "Ammo", "Tracers"}) n.remove(k);
                if (n.getString("id").equals("minecraft:chest")) n.putString("id", "minecraft:barrel");
                materials(n, id -> { String q = swap(id); return q == null || q.equals("-") ? "create:industrial_iron_block" : q; });
            }
            keep.add(c);
        }
        t.put("blocks", keep);
        return null;
    }

    /** Quita del esquema los bloques con ese id: marcas de las esquinas que dejó su autor. */
    private static void drop(CompoundTag t, String id) {
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND);
        t.getList("blocks", Tag.TAG_COMPOUND).removeIf(b -> pal.getCompound(((CompoundTag) b).getInt("state")).getString("Name").equals(id));
    }

    /** Baja n bloques todo lo que hay desde la capa y: apoya una torreta guardada en el aire. Donde ya hay algo, se queda lo de abajo. */
    private static void lower(CompoundTag t, int y, int n) {
        ListTag pal = t.getList("palette", Tag.TAG_COMPOUND), all = t.getList("blocks", Tag.TAG_COMPOUND), out = new ListTag();
        java.util.Set<List<Integer>> used = new java.util.HashSet<>();
        for (int pass = 0; pass < 2; pass++) for (Tag e : all) {
            CompoundTag b = (CompoundTag) e; ListTag p = b.getList("pos", Tag.TAG_INT); boolean up = p.getInt(1) >= y;
            if (up != (pass == 1) || pal.getCompound(b.getInt("state")).getString("Name").equals("minecraft:air")) continue;
            int to = p.getInt(1) - (up ? n : 0);
            if (!used.add(List.of(p.getInt(0), to, p.getInt(2)))) continue;
            p.set(1, IntTag.valueOf(to)); out.add(b);
        }
        t.put("blocks", out);
    }

    /** Deja del esquema solo el pegamento y convierte en bloques sueltos las piezas que se guardaron en marcha: cañones apuntando, hélices y timones. */
    private static void thaw(CompoundTag t) {
        ListTag ents = t.getList("entities", Tag.TAG_COMPOUND), glue = new ListTag(), pal = t.getList("palette", Tag.TAG_COMPOUND), blocks = t.getList("blocks", Tag.TAG_COMPOUND), size = t.getList("size", Tag.TAG_INT);
        Map<Integer, CompoundTag> at = null;
        int W = size.getInt(0), H = size.getInt(1), D = size.getInt(2);
        for (Tag e : ents) {
            CompoundTag c = (CompoundTag) e, n = c.getCompound("nbt"), b = n.getCompound("Contraption").getCompound("Blocks");
            if (n.getString("id").endsWith("_glue")) { glue.add(c); continue; }
            if (!b.contains("BlockList")) continue;
            if (at == null) { at = new HashMap<>(); for (Tag q : blocks) { ListTag p = ((CompoundTag) q).getList("pos", Tag.TAG_INT); at.put((p.getInt(1) * D + p.getInt(2)) * W + p.getInt(0), (CompoundTag) q); } }
            ListTag o = c.getList("pos", Tag.TAG_DOUBLE);
            int base = pal.size();
            for (Tag p : b.getList("Palette", Tag.TAG_COMPOUND)) pal.add(p.copy());
            for (Tag q : b.getList("BlockList", Tag.TAG_COMPOUND)) {
                CompoundTag s = (CompoundTag) q;
                BlockPos l = BlockPos.of(s.getLong("Pos"));
                int x = (int) Math.floor(o.getDouble(0)) + l.getX(), y = (int) Math.floor(o.getDouble(1)) + l.getY(), z = (int) Math.floor(o.getDouble(2)) + l.getZ();
                if (x < 0 || y < 0 || z < 0 || x >= W || y >= H || z >= D) continue;
                CompoundTag old = at.get((y * D + z) * W + x);
                if (old != null && !pal.getCompound(old.getInt("state")).getString("Name").equals("minecraft:air")) continue;
                CompoundTag k = new CompoundTag();
                ListTag pos = new ListTag();
                for (int v : new int[]{x, y, z}) pos.add(IntTag.valueOf(v));
                k.put("pos", pos);
                k.putInt("state", base + s.getInt("State"));
                if (s.contains("Data") && !s.getCompound("Data").isEmpty()) k.put("nbt", s.getCompound("Data").copy());
                if (old != null) blocks.remove(old);
                blocks.add(k);
                at.put((y * D + z) * W + x, k);
            }
        }
        t.put("entities", glue);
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
        boolean flies = t.getList("palette", Tag.TAG_COMPOUND).stream().anyMatch(p -> ((CompoundTag) p).getString("Name").endsWith("propeller_bearing"));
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
            stock(n, r, flies);
        }
        return t;
    }

    /** Listos para arrancar: carbón en el motor, depósitos y baterías por encima de la mitad, y botín en los barriles. flies: con hélice de rodamiento, que espera sin combustible para no irse. */
    private static void stock(CompoundTag n, Rand r, boolean flies) {
        switch (n.getString("id")) {
            case "minecraft:barrel" -> { n.remove("Items"); n.putString("LootTable", "fallencities:chests/" + r.pick("vehicle", "garage")); n.putLong("LootTableSeed", r.next()); }
            case "simulated:portable_engine" -> {
                n.putInt("BurnTime", 0);
                if (flies) { n.remove("Inventory"); return; } // con carbón gira la hélice y el avión rueda solo
                CompoundTag inv = new CompoundTag();
                inv.putInt("index", 0);
                CompoundTag it = new CompoundTag();
                it.putString("id", r.pick("minecraft:coal", "minecraft:charcoal"));
                it.putInt("count", r.i(8, 24));
                inv.put("item", it);
                n.put("Inventory", inv);
            }
            case "create:fluid_tank" -> { CompoundTag f = n.getCompound("TankContent").getCompound("Fluid"); if (f.contains("amount")) f.putInt("amount", Math.max(250, (int) (f.getInt("amount") * r.d(.5, 1)))); }
            // con el depósito del motor cebado arranca solo; después hay que bombear con la manivela. Lo que vuela espera vacío: si no, despega solo
            case "createdieselgenerators:large_diesel_engine_tile_entity" -> { if (flies) { n.remove("TankContent"); return; } CompoundTag f = new CompoundTag(), k = new CompoundTag(); f.putString("id", "createdieselgenerators:diesel"); f.putInt("amount", r.i(600, 1000)); k.put("Fluid", f); n.put("TankContent", k); }
            case "createaddition:modular_accumulator" -> { CompoundTag e = n.getCompound("EnergyContent"); if (e.contains("energy")) e.putInt("energy", (int) (e.getInt("energy") * r.d(.5, 1))); }
            default -> { }
        }
    }

    /* ---------- aparición ---------- */

    private static final String MARK = "fc_vehicle", PLACED = "fc_placed", WET = "fc_wet:", TURN = "fc_giro:";
    /** Bloques hasta el costado del vehículo a los que se ensambla. */
    private static final int NEAR = 24;
    /** Tick en que se colocó, o se volvió a cargar, cada uno de los que esperan. */
    private static final Map<UUID, Long> PLACED_AT = new HashMap<>();

    /** Huecos de los ya ensamblados desde que se abrió el mundo. */
    private static final List<net.minecraft.world.phys.AABB> USED = new ArrayList<>();

    static void clear() { PLACED_AT.clear(); USED.clear(); }

    private static net.minecraft.world.phys.AABB box(BlockPos at, Spec s) { return new net.minecraft.world.phys.AABB(at.getX(), at.getY(), at.getZ(), at.getX() + s.w, at.getY() + s.h, at.getZ() + s.d); }

    /** Si otro vehículo ya ocupa parte del hueco: al ensamblarse se empujarían. Las plazas de edificios, recintos y carreteras no se conocen entre sí. */
    private static boolean crowded(ServerLevel l, Entity e, net.minecraft.world.phys.AABB b) {
        for (var u : USED) if (u.intersects(b)) return true;
        for (Entity o : l.getEntitiesOfClass(net.minecraft.world.entity.Marker.class, b.inflate(48), q -> q != e && q.getTags().contains(MARK) && q.getTags().contains(PLACED))) { Spec s = get(name(o)); if (s != null && box(corner(o, s), s).intersects(b)) return true; }
        return false;
    }

    /** Marcador que se guarda con el chunk en el sitio del vehículo: aparece una sola vez y no depende de volver a planear la ciudad. */
    public static CompoundTag marker(Prop q) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:marker");
        ListTag tags = new ListTag();
        for (String k : new String[]{MARK, "fc_name:" + q.type().substring(PREFIX.length()), "fc_seed:" + q.seed()}) tags.add(net.minecraft.nbt.StringTag.valueOf(k));
        t.put("Tags", tags);
        return t;
    }

    /** El de un aparcamiento, dentro de un volumen que después se gira: va en el centro de su hueco y guarda cuántos cuartos de vuelta lleva. */
    public static CompoundTag centred(Spec s, int k, long seed) {
        CompoundTag t = marker(new Prop(s.type(), 0, 0, s.w, s.d, Direction.NORTH, 0, seed));
        t.getList("Tags", Tag.TAG_STRING).add(net.minecraft.nbt.StringTag.valueOf(TURN + (k & 3)));
        return t;
    }

    /** Los datos de una entidad de un volumen que se gira: solo cambian los de un marcador puesto por su centro. */
    public static CompoundTag turn(CompoundTag t, net.minecraft.world.level.block.Rotation r) {
        ListTag l = t.getList("Tags", Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) if (l.getString(i).startsWith(TURN)) {
            CompoundTag c = t.copy();
            c.getList("Tags", Tag.TAG_STRING).set(i, net.minecraft.nbt.StringTag.valueOf(TURN + (l.getString(i).charAt(TURN.length()) - '0' + r.ordinal() & 3)));
            return c;
        }
        return t;
    }

    /** Quita del plano los objetos que asoman al hueco de un vehículo: una farola a medias no serviría. */
    public static void reserve(List<Prop> l) {
        List<Prop> own = l.stream().filter(p -> p.type().startsWith(PREFIX)).toList();
        if (!own.isEmpty()) l.removeIf(p -> {
            if (p.type().startsWith(PREFIX)) return false;
            int m = switch (p.type()) { case "lamp" -> 4; case "tree" -> 3; case "debris" -> 2; default -> p.w() * p.d() > 1 ? 0 : 1; };
            for (Prop q : own) if (p.x() < q.x() + q.w() + m && p.x() + p.w() + m > q.x() && p.z() < q.z() + q.d() + m && p.z() + p.d() + m > q.z()) return true;
            return false;
        });
    }

    /** Nombre del modelo de un marcador. */
    public static String name(Entity e) {
        String n = "", t = "";
        for (String k : e.getTags()) if (k.startsWith("fc_name:")) n = k.substring(8); else if (k.startsWith(TURN) && !k.endsWith("0")) t = "#" + k.substring(TURN.length());
        return n + t;
    }

    /** Esquina en la que se coloca el modelo de un marcador. */
    public static BlockPos corner(Entity e, Spec s) {
        for (String k : e.getTags()) if (k.startsWith(TURN)) return new BlockPos((int) Math.round(e.getX() - s.w / 2.0), e.getBlockY() + s.lift - 1, (int) Math.round(e.getZ() - s.d / 2.0));
        return e.blockPosition().above(s.lift - 1);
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
        String name = name(e);
        long seed = 0;
        for (String k : e.getTags()) if (k.startsWith("fc_seed:")) try { seed = Long.parseLong(k.substring(8)); } catch (NumberFormatException x) { seed = 0; }
        Spec s = get(name);
        if (s == null || s.fixed || s.kinds.contains(SHIP)) return false; // falta su mod o su archivo: se queda esperando
        BlockPos at = corner(e, s);
        for (int i = 0; i < 4; i++) if (!l.isPositionEntityTicking(at.offset(i % 2 * (s.w - 1), 0, i / 2 * (s.d - 1)))) return false;
        if (!e.getTags().contains(PLACED)) {
            boolean ok = false;
            try { why = "error"; if (crowded(l, e, box(at, s))) why = "otro vehículo"; else ok = place(l, s, at, seed); } catch (Throwable x) { FallenCities.LOG.warn("[FallenCities] no se pudo colocar {} en {}", name, at.toShortString(), x); }
            if (ok) { e.addTag(PLACED); if (top != Integer.MIN_VALUE) e.addTag(WET + top); } else { e.discard(); FallenCities.LOG.info("[FallenCities] vehículo {} en {}: sin sitio ({})", name, at.toShortString(), why); }
            PLACED_AT.put(e.getUUID(), l.getGameTime());
            return true;
        }
        if (l.getGameTime() - PLACED_AT.computeIfAbsent(e.getUUID(), k -> l.getGameTime()) < 40 || l.getNearestPlayer(at.getX() + s.w / 2.0, at.getY(), at.getZ() + s.d / 2.0, NEAR + Math.max(s.w, s.d) / 2.0, false) == null) return false; // recién cargado: las piezas de Create aún no se han enlazado
        PLACED_AT.remove(e.getUUID());
        e.discard(); // pase lo que pase no se repite
        boolean done = assemble(l, s, at) != null;
        if (done) USED.add(box(at, s));
        if (done) for (String k : e.getTags()) if (k.startsWith(WET)) refill(l, s, at, Integer.parseInt(k.substring(WET.length())));
        FallenCities.LOG.info("[FallenCities] vehículo {} en {}: {}", name, at.toShortString(), done ? "ensamblado" : "sin ensamblar");
        return true;
    }

    /** Hasta qué altura había agua donde se colocó el último. */
    private static int top;
    /** Por qué no se pudo colocar el último, para el registro. */
    public static String why = "";

    /** Coloca el esquema si el hueco está libre de construcciones. El plano ya lo reserva: esto solo barre lo que se haya colado y protege lo de los jugadores. */
    public static boolean place(ServerLevel l, Spec s, BlockPos at, long seed) {
        Rand r = new Rand(seed);
        CompoundTag t = paint(s.tag, r);
        StructureTemplate tp = new StructureTemplate();
        tp.load(BuiltInRegistries.BLOCK.asLookup(), t);
        List<BlockPos> soft = new ArrayList<>();
        java.util.Set<BlockPos> wet = new java.util.HashSet<>();
        // una farola, un letrero o un montón de escombros que asoman se quitan; un edificio, un baúl con cosas o una fábrica no
        int hard = 0, machines = 0, most = Math.max(14 + Math.max(s.w, s.d), s.w * s.h * s.d / 5);
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(s.w - 1, s.h - 1, s.d - 1))) {
            BlockState b = l.getBlockState(p);
            if (b.isAir()) continue;
            BlockEntity be = l.getBlockEntity(p);
            boolean own = be instanceof net.minecraft.world.Container c && !(be instanceof net.minecraft.world.RandomizableContainer q && q.getLootTable() != null) && !c.isEmpty();
            if (be != null && !(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity)) machines++;
            if (!b.canBeReplaced() && !b.getCollisionShape(l, p).isEmpty() && !b.is(net.minecraft.tags.BlockTags.LEAVES)) hard++;
            if (own || machines > 8 || hard > most) { why = (own ? "un contenedor con objetos" : machines > 8 ? "demasiadas máquinas" : hard + " bloques") + ", el último " + id(l, p) + " en " + p.toShortString(); return false; }
            soft.add(p.immutable());
            if (b.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)) wet.add(p.immutable());
        }
        for (BlockPos p : soft) { l.removeBlockEntity(p); l.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2); } // sin su bloque-entidad no suelta el botín
        why = "";
        top = wet.stream().mapToInt(BlockPos::getY).max().orElse(Integer.MIN_VALUE);
        boolean ok = tp.placeInWorld(l, at, at, new StructurePlaceSettings().setKnownShape(true), l.random, 2);
        flood(l, s, at, wet);
        return ok;
    }

    /** Devuelve el agua a los huecos que la tenían y dan al borde: el interior cerrado de un avión posado en el agua queda seco. */
    private static void flood(ServerLevel l, Spec s, BlockPos at, java.util.Set<BlockPos> wet) {
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
        for (BlockPos p : wet) {
            int x = p.getX() - at.getX(), y = p.getY() - at.getY(), z = p.getZ() - at.getZ();
            if (x == 0 || y == 0 || z == 0 || x == s.w - 1 || z == s.d - 1) todo.add(p);
        }
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            if (!wet.remove(p)) continue;
            BlockState b = l.getBlockState(p);
            if (!b.isAir() && !b.liquid()) continue;
            l.setBlock(p, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2);
            for (Direction d : Direction.values()) todo.add(p.relative(d));
        }
    }

    /** Al irse el vehículo deja un hueco: por debajo de top vuelve a ser agua. */
    private static void refill(ServerLevel l, Spec s, BlockPos at, int top) {
        java.util.Set<BlockPos> wet = new java.util.HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(at, new BlockPos(at.getX() + s.w - 1, Math.min(top, at.getY() + s.h - 1), at.getZ() + s.d - 1))) wet.add(p.immutable());
        flood(l, s, at, wet);
    }

    /** Ensambla lo colocado en at. Devuelve el desplazamiento hasta su parcela de física, o null si falla. */
    public static BlockPos assemble(ServerLevel l, Spec s, BlockPos at) {
        Keep.forget(at, 1); // sus bloques dejan de estar: que no los devuelva
        try {
            AABB box = new AABB(at.getX(), at.getY(), at.getZ(), at.getX() + s.w, at.getY() + s.h, at.getZ() + s.d);
            // un único pegamento para todo el vehículo: así no se deja piezas sueltas
            EntityType<?> glue = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("simulated:honey_glue"));
            for (Entity e : l.getEntitiesOfClass(Entity.class, box.inflate(1), e -> e.getType() == glue)) e.discard();
            Entity g = glue.create(l);
            g.getClass().getMethod("setBounds", AABB.class).invoke(g, box);
            l.addFreshEntity(g);
            BlockPos hub = null, desk = null;
            Map<String, BlockPos> starts = new java.util.LinkedHashMap<>(); // el primero de cada clase: no todos sirven para empezar
            for (BlockPos p : BlockPos.betweenClosed(at, BlockPos.containing(box.maxX - 1, box.maxY - 1, box.maxZ - 1))) {
                String id = id(l, p);
                if (!l.getBlockState(p).isAir()) starts.putIfAbsent(id, p.immutable());
                if (id.equals("drivebywire:controller_hub")) hub = p.immutable();
                if (id.equals("create:lectern_controller")) desk = p.immutable();
            }
            Method join = Class.forName("dev.simulated_team.simulated.util.SimAssemblyHelper").getMethod("assembleFromSingleBlock", net.minecraft.world.level.Level.class, BlockPos.class, BlockPos.class, boolean.class, boolean.class);
            Object r = null;
            for (String k : starts.keySet().stream().sorted(java.util.Comparator.comparing(k -> !k.equals("offroad:wheel_mount") && !k.equals("tracks:track_mount"))).limit(12).toList())
                if ((r = join.invoke(null, l, starts.get(k), starts.get(k), true, true)) != null) break;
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
        for (BlockPos q : BlockPos.betweenClosed(at, at.offset(s.w - 1, s.h - 1, s.d - 1))) {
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
