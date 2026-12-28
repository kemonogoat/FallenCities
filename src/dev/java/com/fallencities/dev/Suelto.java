package com.fallencities.dev;

import com.fallencities.FCConfig;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.*;

/**
 * Revisa volúmenes sueltos sin arrancar ningún servidor: registra Minecraft, imita los bloques de los mods a partir de sus jars
 * y ejecuta un guion con órdenes de {@link Mar} y {@link Grande}. Se lanza con tools/suelto.sh.
 */
final class Suelto {
    /** Propiedad de un bloque imitado cuyos valores no son ni booleanos ni números ni direcciones. */
    private static final class Text extends Property<String> {
        private final List<String> all;
        Text(String n, Collection<String> v) { super(n, String.class); all = List.copyOf(new TreeSet<>(v)); }
        @Override public Collection<String> getPossibleValues() { return all; }
        @Override public String getName(String v) { return v; }
        @Override public Optional<String> getValue(String v) { return all.contains(v) ? Optional.of(v) : Optional.empty(); }
    }

    private static List<Property<?>> next = List.of();

    private static final class Fake extends Block {
        Fake(Properties p) { super(p); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { for (var p : next) b.add(p); }
        @Override protected com.mojang.serialization.MapCodec<? extends Block> codec() { return null; }
    }

    public static void main(String[] a) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Tex.init(System.getProperty("fc.jars"));
        var reg = (MappedRegistry<Block>) BuiltInRegistries.BLOCK;
        reg.unfreeze();
        int n = 0;
        for (var z : Tex.JARS) for (var e : Collections.list(z.entries())) {
            String[] p = e.getName().split("/");
            if (p.length != 4 || !p[0].equals("assets") || !p[2].equals("blockstates") || p[1].equals("minecraft") || !p[3].endsWith(".json")) continue;
            var id = ResourceLocation.tryBuild(p[1], p[3].substring(0, p[3].length() - 5));
            if (id == null || reg.containsKey(id)) continue;
            Registry.register(reg, id, make(id.getPath(), Tex.json(e.getName()))); n++;
        }
        reg.freeze();
        tags(reg);
        var c = com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        FCConfig.SPEC.correct(c);
        var k = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructors()[0];
        k.setAccessible(true); // la configuración normal, solo en memoria
        FCConfig.SPEC.acceptConfig((net.neoforged.fml.config.IConfigSpec.ILoadedConfig) k.newInstance(c, null, null));
        System.out.println("SUELTO " + n + " bloques de mods imitados");
        for (String s : Files.readAllLines(Path.of(a[0]))) {
            s = s.replaceAll("#.*", "").trim();
            if (s.isEmpty()) continue;
            String[] q = s.split("\\s+");
            if (q[0].equals("clase")) { Class.forName(q[1]).getMethod("go").invoke(null); continue; } // clase nombre: una prueba propia, con public static void go()
            if (q[0].equals("sitios")) { Sitios.run(q); continue; }
            if (q[0].equals("obra")) { Obra.run(q); continue; }
            if (q[0].equals("ductos")) { // con el modelo de la refinería, que sin él no hay
                var p = Offline.plan(Long.parseLong(q[1]));
                Path to = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("fallencities/structures"), own = Path.of("../incluido/structures/refinery_v3.nbt");
                Files.createDirectories(to);
                if (Files.exists(own)) Files.copy(own, to.resolve("refinery_v3.nbt"), StandardCopyOption.REPLACE_EXISTING);
                Ducto.net(null, null, p, q[2], Integer.parseInt(q[3]), Integer.parseInt(q[4]), Integer.parseInt(q[5]), false); continue; }
            if (q[0].equals("puerto")) { Puerto.run(q); continue; }
            if (q[0].equals("costa")) { Costa.run(null, null, q); continue; }
            if (q[0].equals("egeo")) { Egeo.run(q); continue; }
            if (q[0].equals("recinto")) { for (int i = 0; i < Integer.parseInt(q[1]); i++) System.out.println("DEV recinto " + i + " " + com.fallencities.build.Yard.clashes(i * 31 + 3)); continue; }
            if (q[0].equals("pripiat")) Pripiat.run(null, null, null, q); else if (q[0].equals("cherno")) Cherno.run(null, null, null, q); else if (q[0].equals("grande")) Grande.run(null, null, null, q); else Mar.run(null, null, null, q);
        }
        System.exit(0);
    }

    private static Block make(String id, JsonObject o) {
        Properties p = Properties.of().strength(1);
        try { // los que tienen forma propia, con su clase
            if (id.endsWith("catwalk_railing")) return (Block) Class.forName("com.github.talrey.createdeco.blocks.CatwalkRailingBlock").getConstructor(Properties.class).newInstance(p.noOcclusion());
            if (id.endsWith("catwalk_stairs")) return (Block) Class.forName("com.github.talrey.createdeco.blocks.CatwalkStairBlock").getConstructor(Properties.class, String.class).newInstance(p.noOcclusion(), "industrial_iron");
            if (id.endsWith("_catwalk")) return (Block) Class.forName("com.github.talrey.createdeco.blocks.CatwalkBlock").getConstructor(Properties.class).newInstance(p.noOcclusion());
        } catch (ReflectiveOperationException | LinkageError x) { System.out.println("SUELTO sin clase para " + id + ": " + x); }
        if (id.endsWith("_stairs")) return new StairBlock(Blocks.STONE.defaultBlockState(), p);
        if (id.endsWith("_slab")) return new SlabBlock(p);
        if (id.endsWith("_wall")) return new WallBlock(p.forceSolidOn());
        if (id.endsWith("_door") && !id.contains("sliding")) return new DoorBlock(BlockSetType.IRON, p.noOcclusion());
        if (id.endsWith("_trapdoor")) return new TrapDoorBlock(BlockSetType.IRON, p.noOcclusion());
        if (id.endsWith("_ladder")) return new LadderBlock(p.noOcclusion());
        if (id.endsWith("_bars") || id.endsWith("_pane")) return new IronBarsBlock(p.noOcclusion());
        if (id.endsWith("_fence")) return new FenceBlock(p.forceSolidOn());
        // el resto, con las propiedades que nombra su blockstate
        Map<String, Set<String>> v = new TreeMap<>();
        if (o.has("variants")) for (String k : o.getAsJsonObject("variants").keySet()) for (String kv : k.split(",")) add(v, kv);
        if (o.has("multipart")) for (var e : o.getAsJsonArray("multipart")) if (e.getAsJsonObject().has("when")) when(v, e.getAsJsonObject().getAsJsonObject("when"));
        List<Property<?>> l = new ArrayList<>();
        for (var e : v.entrySet()) {
            var s = e.getValue();
            if (s.contains("true") || s.contains("false")) l.add(BooleanProperty.create(e.getKey()));
            else if (List.of("x", "y", "z").containsAll(s)) l.add(EnumProperty.create(e.getKey(), Direction.Axis.class));
            else if (List.of("up", "down", "north", "south", "east", "west").containsAll(s)) l.add(DirectionProperty.create(e.getKey(), s.stream().map(Direction::byName).toList()));
            else if (s.stream().allMatch(q -> q.matches("\\d+"))) { var i = s.stream().mapToInt(Integer::parseInt).summaryStatistics(); if (i.getMax() > i.getMin()) l.add(IntegerProperty.create(e.getKey(), i.getMin(), i.getMax())); }
            else l.add(new Text(e.getKey(), s));
        }
        next = l;
        String all = o.toString();
        boolean full = !all.contains("cross") && !id.matches(".*(shaft|pipe|pump|valve|lamp|cog|chain|crank|sail|seat|chair|table|sofa|curtain|lantern|button|lever|belt|girder|flywheel|bearing|rail|coin|placard|decal|sign|whistle|nozzle|gauge|hinge|support).*");
        return new Fake(full ? p : p.noOcclusion());
    }

    private static void add(Map<String, Set<String>> v, String kv) { int i = kv.indexOf('='); if (i > 0) v.computeIfAbsent(kv.substring(0, i), k -> new TreeSet<>()).addAll(List.of(kv.substring(i + 1).split("\\|"))); }

    private static void when(Map<String, Set<String>> v, JsonObject w) {
        for (var e : w.entrySet()) if (e.getValue().isJsonArray()) for (var q : e.getValue().getAsJsonArray()) when(v, q.getAsJsonObject()); else add(v, e.getKey() + "=" + e.getValue().getAsString());
    }

    /** Las etiquetas de bloques de Minecraft, que solo carga un servidor. */
    private static void tags(MappedRegistry<Block> reg) throws Exception {
        Map<String, Set<Block>> got = new HashMap<>();
        Function<String, Set<Block>>[] f = new Function[1];
        f[0] = t -> {
            var have = got.get(t);
            if (have != null) return have;
            Set<Block> s = new LinkedHashSet<>(); got.put(t, s);
            try (var in = Suelto.class.getResourceAsStream("/data/minecraft/tags/block/" + t + ".json")) {
                byte[] b = in != null ? in.readAllBytes() : Tex.read("data/minecraft/tags/block/" + t + ".json");
                if (b == null) return s;
                for (var e : com.google.gson.JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("values")) {
                    if (!e.isJsonPrimitive()) continue;
                    String q = e.getAsString();
                    if (q.startsWith("#")) s.addAll(f[0].apply(q.substring(q.indexOf(':') + 1))); else BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(q)).ifPresent(s::add);
                }
            } catch (java.io.IOException x) { throw new java.io.UncheckedIOException(x); }
            return s;
        };
        Map<TagKey<Block>, List<Holder<Block>>> m = new HashMap<>();
        for (var k : net.minecraft.tags.BlockTags.class.getFields()) if (k.getType() == TagKey.class) {
            @SuppressWarnings("unchecked") TagKey<Block> t = (TagKey<Block>) k.get(null);
            Set<Block> s = new LinkedHashSet<>(f[0].apply(t.location().getPath()));
            if (t == net.minecraft.tags.BlockTags.CLIMBABLE) for (Block b : reg) if (b instanceof LadderBlock) s.add(b);
            m.put(t, s.stream().<Holder<Block>>map(Block::builtInRegistryHolder).toList());
        }
        reg.bindTags(m);
    }

    private Suelto() {}
}
