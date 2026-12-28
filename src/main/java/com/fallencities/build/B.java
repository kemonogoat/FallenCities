package com.fallencities.build;

import com.fallencities.util.Rand;
import com.mojang.brigadier.StringReader;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Paleta. Los bloques se piden por texto ("mod:bloque[prop=valor]") y se admiten alternativas separadas por "|":
 * se usa la primera que exista, así un mod opcional ausente nunca rompe la generación.
 */
public final class B {
    private static final Map<String, BlockState> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Mix> MIXES = new ConcurrentHashMap<>();
    public static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private B() {}

    public static BlockState s(String spec) { return CACHE.computeIfAbsent(spec, B::parse); }

    private static BlockState parse(String spec) {
        for (String one : spec.split("\\|")) {
            try {
                BlockState st = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), new StringReader(one.indexOf(':') < 0 ? "minecraft:" + one : one), false).blockState();
                if (one.contains("metal_girder[") && !one.contains("axis=")) return set(st, "axis", one.contains("x=true") ? "x" : one.contains("z=true") ? "z" : "y"); // sin eje, al tocar un bloque vecino se vuelve poste
                // la barandilla de Create Deco trae de serie el lado norte puesto: sin esto sale un panel atravesado en cada bloque
                return one.contains("catwalk_railing") && !one.contains("north=") ? set(st, "north", "false") : st;
            } catch (Exception e) {
                if (one.indexOf(':') < 0) LogUtils.getLogger().error("[FallenCities] bloque inválido: {}", one, e);
            }
        }
        LogUtils.getLogger().warn("[FallenCities] sin bloque para {}", spec);
        return AIR;
    }

    /** Bloque orientado: sustituye "facing". */
    public static BlockState f(String spec, Direction d) {
        BlockState st = s(spec);
        for (var p : st.getProperties()) if (p.getName().equals("facing")) return set(st, "facing", d.getName());
        return st;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static BlockState set(BlockState st, String prop, String val) {
        for (net.minecraft.world.level.block.state.properties.Property p : st.getProperties())
            if (p.getName().equals(prop)) {
                var v = p.getValue(val);
                return v.isPresent() ? st.setValue(p, (Comparable) v.get()) : st;
            }
        return st;
    }

    /** Gira un bloque. Create gira mal su viga metálica: las de un sentido quedan de poste y las del otro, de cruz. */
    public static BlockState turn(BlockState s, net.minecraft.world.level.block.Rotation r) {
        BlockState o = s.rotate(r);
        if (r != net.minecraft.world.level.block.Rotation.NONE) o = Energy.turned(s, o, r);
        // hay barandillas de otros mods que al girar pierden el agua
        if (o != s && val(s, "waterlogged").equals("true")) o = set(o, "waterlogged", "true");
        if (r == net.minecraft.world.level.block.Rotation.NONE || r == net.minecraft.world.level.block.Rotation.CLOCKWISE_180 || !key(s).equals("metal_girder")) return o;
        return set(set(o, "x", val(s, "z")), "z", val(s, "x"));
    }

    private static String val(BlockState s, String prop) { for (var p : s.getProperties()) if (p.getName().equals(prop)) return s.getValue(p).toString(); return ""; }

    /** Nombre del bloque, sin el del mod. */
    public static String key(BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(); }

    public static boolean exists(String id) {
        return BuiltInRegistries.BLOCK.containsKey(net.minecraft.resources.ResourceLocation.parse(id));
    }

    /** Mezcla con pesos: "stone*5,cobblestone,andesite*2". */
    public static Mix mix(String spec) { return MIXES.computeIfAbsent(spec, Mix::new); }

    public static final class Mix {
        private final BlockState[] t;

        Mix(String spec) {
            List<BlockState> l = new ArrayList<>();
            int depth = 0, from = 0;
            for (int i = 0; i <= spec.length(); i++) {
                char c = i == spec.length() ? ',' : spec.charAt(i);
                if (c == '[') depth++;
                if (c == ']') depth--;
                if (c == ',' && depth == 0) {
                    String e = spec.substring(from, i).trim();
                    from = i + 1;
                    int n = 1, k = e.lastIndexOf('*');
                    if (k > 0) { n = Integer.parseInt(e.substring(k + 1)); e = e.substring(0, k); }
                    BlockState st = s(e);
                    for (int j = 0; j < n; j++) l.add(st);
                }
            }
            t = l.toArray(new BlockState[0]);
        }

        public BlockState get(Rand r) { return t[r.i(t.length)]; }

        public BlockState at(long seed, int x, int y, int z) { return t[(int) (Rand.at(seed, x, y, z) * t.length)]; }

        public BlockState first() { return t[0]; }
    }
}
