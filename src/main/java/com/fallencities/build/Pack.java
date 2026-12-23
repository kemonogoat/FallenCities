package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.Incluido;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Edificios importados, hechos con las herramientas de tools/pack: los zips de dentro del jar (/incluido/packs) y los de
 * config/fallencities/packs, que mandan si se llaman igual. El mod funciona sin ellos; si están, casi todo sale de aquí.
 */
public final class Pack {
    /** w = ancho y d = fondo tal como están guardados; g = capas de sótano; front = lado de la entrada; use = peso por distrito. */
    public record Item(String name, int w, int d, int h, int g, Direction front, Map<String, Double> use, Zip zip) {
        /** Ancho visto desde la calle. */
        public int width() { return front.getAxis() == Direction.Axis.Z ? w : d; }

        public int depth() { return front.getAxis() == Direction.Axis.Z ? d : w; }

        public double use(String zone) { return use.getOrDefault(zone, 0.0); }
    }

    private static volatile Map<String, Item> items;
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();
    private static final Map<Block, String> BE = new ConcurrentHashMap<>();

    private Pack() {}

    public static Map<String, Item> items() {
        Map<String, Item> m = items;
        if (m != null) return m;
        synchronized (Pack.class) {
            if (items != null) return items;
            m = new TreeMap<>();
            try { Files.createDirectories(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("fallencities/packs")); } catch (java.io.IOException e) { FallenCities.LOG.warn("[FallenCities] no se pudo crear la carpeta de paquetes", e); }
            for (Path p : Incluido.files("packs", ".zip").values()) read(p, m);
            FallenCities.LOG.info("[FallenCities] {} edificios importados", m.size());
            return items = Collections.unmodifiableMap(m);
        }
    }

    /** Zip en memoria, sin descomprimir: ocupa lo que en disco (unos 5 MB entre todos) y sirve igual dentro del jar. Cada edificio se descomprime al usarlo. */
    record Zip(byte[] b, Map<String, int[]> at) {
        static Zip open(byte[] b) {
            var q = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            int e = b.length - 22;
            while (q.getInt(e) != 0x06054b50) e--;
            Map<String, int[]> m = new HashMap<>();
            for (int n = q.getShort(e + 10) & 0xffff, p = q.getInt(e + 16); n > 0; n--) {
                int len = q.getShort(p + 28) & 0xffff, o = q.getInt(p + 42);
                m.put(new String(b, p + 46, len, StandardCharsets.UTF_8), new int[]{o + 30 + (q.getShort(o + 26) & 0xffff) + (q.getShort(o + 28) & 0xffff), q.getInt(p + 20), q.getShort(p + 10)});
                p += 46 + len + (q.getShort(p + 30) & 0xffff) + (q.getShort(p + 32) & 0xffff);
            }
            return new Zip(b, m);
        }

        InputStream in(String name) throws java.io.IOException {
            int[] a = at.get(name);
            if (a == null) throw new java.io.FileNotFoundException(name);
            InputStream s = new ByteArrayInputStream(b, a[0], a[1]);
            if (a[2] == 0) return s;
            Inflater f = new Inflater(true);
            return new InflaterInputStream(s, f, 8192) {
                @Override public void close() throws java.io.IOException { super.close(); f.end(); }
            };
        }
    }

    private static void read(Path p, Map<String, Item> out) {
        try {
            Zip z = Zip.open(Files.readAllBytes(p));
            var r = new InputStreamReader(z.in("index.json"), StandardCharsets.UTF_8);
            for (var e : JsonParser.parseReader(r).getAsJsonObject().getAsJsonArray("items")) {
                JsonObject o = e.getAsJsonObject();
                Map<String, Double> use = new HashMap<>();
                for (var u : o.getAsJsonObject("use").entrySet()) use.put(u.getKey(), u.getValue().getAsDouble());
                Direction f = switch (o.get("front").getAsString()) { case "E" -> Direction.EAST; case "S" -> Direction.SOUTH; case "W" -> Direction.WEST; default -> Direction.NORTH; };
                String n = o.get("name").getAsString();
                out.put(n, new Item(n, o.get("w").getAsInt(), o.get("d").getAsInt(), o.get("h").getAsInt(), o.get("g").getAsInt(), f, use, z));
            }
        } catch (Exception e) { FallenCities.LOG.error("[FallenCities] paquete ilegible {}", p, e); }
    }

    /* ---------- bloques ---------- */

    /** Primera alternativa que exista, con las propiedades del original que admita. Nunca falla. */
    public static BlockState state(String spec) {
        return STATES.computeIfAbsent(spec, k -> {
            String[] first = null;
            for (String one : k.split("\\|")) {
                int b = one.indexOf('[');
                String id = b < 0 ? one : one.substring(0, b);
                String[] own = b < 0 ? new String[0] : one.substring(b + 1, one.length() - 1).split(",");
                if (first == null) first = own;
                ResourceLocation rl = ResourceLocation.tryParse(id);
                if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) continue;
                BlockState s = BuiltInRegistries.BLOCK.get(rl).defaultBlockState();
                for (String[] l : own == first ? new String[][]{first} : new String[][]{first, own}) for (String q : l) { int e = q.indexOf('='); if (e > 0) s = B.set(s, q.substring(0, e), q.substring(e + 1)); }
                return B.set(s, "waterlogged", "false");
            }
            FallenCities.LOG.warn("[FallenCities] sin bloque para {}", k);
            return B.AIR;
        });
    }

    private static final String[][][] TINT = {{},
            {{"dark_oak", "spruce"}, {"spruce", "dark_oak"}, {"cut_scorchia", "cut_deepslate"}, {"cut_calcite", "cut_limestone"}, {"red_concrete", "brown_concrete"}, {"yellow_", "orange_"}},
            {{"cut_limestone", "cut_calcite"}, {"cut_scorchia", "cut_scoria"}, {"cut_deepslate", "cut_scorchia"}, {"oak_", "birch_"}, {"light_gray_concrete", "white_concrete"}, {"blue_", "cyan_"}},
            {{"cut_limestone", "cut_dripstone"}, {"cut_calcite", "cut_diorite"}, {"cut_scoria", "cut_scorchia"}, {"cut_tuff", "cut_andesite"}, {"spruce", "oak"}, {"white_concrete", "light_gray_concrete"}},
            {{"cut_limestone", "cut_andesite"}, {"cut_scorchia", "cut_tuff"}, {"cut_andesite", "cut_limestone"}, {"dark_oak", "jungle"}, {"gray_concrete", "brown_terracotta"}, {"jungle", "spruce"}}};

    /** Cambia una familia de materiales por otra con la misma forma, para que el mismo edificio no se repita igual. */
    private static BlockState tint(BlockState s, int k) {
        if (k == 0 || s == null || s.isAir()) return s;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        String p = id.getPath();
        if (p.contains("leaves") || p.contains("glass")) return s;
        for (String[] t : TINT[k]) {
            int i = p.indexOf(t[0]);
            if (i < 0 || t[0].equals("oak_") && (i > 0 && p.startsWith("dark", Math.max(0, i - 5)))) continue;
            ResourceLocation n = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), p.replace(t[0], t[1]));
            return BuiltInRegistries.BLOCK.containsKey(n) ? BuiltInRegistries.BLOCK.get(n).withPropertiesOf(s) : s;
        }
        return s;
    }

    private static String entityId(BlockState s) {
        return BE.computeIfAbsent(s.getBlock(), b -> {
            var e = b instanceof EntityBlock q ? q.newBlockEntity(BlockPos.ZERO, s) : null;
            return e instanceof net.minecraft.world.RandomizableContainer ? String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(e.getType())) : "";
        });
    }

    /* ---------- montaje ---------- */

    private static String utf(DataInputStream in) throws java.io.IOException { return in.readUTF(); }

    private static int var(DataInputStream in) throws java.io.IOException {
        int n = 0, s = 0, b;
        do { b = in.readUnsignedByte(); n |= (b & 127) << s; s += 7; } while (b > 127);
        return n;
    }

    /** Edificio con el frente al norte, ya variado, dañado, con botín y zombies. */
    static Vox make(String name, long seed, double decay, Theme th) {
        Item it = items().get(name);
        if (it == null) return new Vox(1, 1, 1, 0);
        Rand r = new Rand(seed);
        Vox v;
        Map<Integer, String> loot = new TreeMap<>();
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(it.zip.in("b/" + name + ".bin"), 1 << 16))) {
            int sx = in.readUnsignedShort(), sy = in.readUnsignedShort(), sz = in.readUnsignedShort(), g = in.readUnsignedShort(), n = in.readUnsignedShort();
            boolean big = sx * sz > 48 * 48;
            v = new Vox(sx, sy + 6, sz, g);
            int tint = big ? r.chance(.6) ? 0 : r.i(TINT.length) : r.i(TINT.length);
            BlockState[] pal = new BlockState[n + 2];
            pal[1] = B.AIR;
            for (int k = 2; k < pal.length; k++) pal[k] = tint(state(utf(in)), tint);
            in.readInt();
            for (int i = 0, all = sx * sy * sz; i < all; ) {
                int k = var(in), c = var(in);
                if (k != 0) for (int q = 0; q < c; q++) { int p = i + q, l = sx * sz; v.set(p % sx, p / l, p % l / sx, pal[k]); }
                i += c;
            }
            for (int k = in.readInt(); k > 0; k--) { int p = in.readInt(); String t = utf(in); CompoundTag c = keep(t); if (c != null) v.tags.put(p, c); }
            for (int k = in.readInt(); k > 0; k--) loot.put(in.readInt(), utf(in));
        } catch (Exception e) { FallenCities.LOG.error("[FallenCities] edificio ilegible {}", name, e); return new Vox(1, 1, 1, 0); }
        fill(v, r, name, loot);
        boolean open = it.use.containsKey("park") || it.use.containsKey("wild");
        if (!open) { hurt(v, r, decay); v = Masts.roofs(v, r.fork(0xA27)); }
        Finish.weather(v, r, .3 + decay * .55);
        if (!open) Finish.overgrow(v, r, (.4 + decay * .75) * FCConfig.GREEN.get(), th);
        Finish.connect(v);
        return v.facing(turn(it.front));
    }

    /** Giro que lleva el lado f al norte. */
    private static Direction turn(Direction f) { return f == Direction.EAST ? Direction.WEST : f == Direction.WEST ? Direction.EAST : f; }

    /** Solo se conservan los datos de carteles y estandartes: lo demás cambió de formato. */
    private static CompoundTag keep(String t) {
        if (!t.contains("sign") && !t.contains("banner")) return null;
        try { CompoundTag c = TagParser.parseTag(t); return c.contains("front_text") || c.contains("patterns") ? c : null; } catch (Exception e) { return null; }
    }

    private static void fill(Vox v, Rand r, String name, Map<Integer, String> loot) {
        // botín repartido: unos pocos contenedores por planta llevan algo, el resto están vacíos
        int lay = v.sx * v.sz;
        double max = Math.max(3, Math.min(70, v.sx * v.sz / 256.0 * (v.sy / 6.0) * 1.3)), p = Math.min(.9, max / Math.max(1, loot.size())) * FCConfig.LOOT.get();
        for (var e : loot.entrySet()) {
            int k = e.getKey(), x = k % v.sx, y = k / lay, z = k % lay / v.sx;
            if (!r.chance(p)) continue;
            BlockState s = v.get(x, y, z);
            if (s == null || s.isAir()) continue;
            String id = entityId(s);
            if (id.isEmpty()) { s = B.s("barrel[facing=up]"); v.set(x, y, z, s); id = "minecraft:barrel"; }
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("LootTable", "fallencities:chests/" + e.getValue());
            t.putLong("LootTableSeed", r.next());
            v.tag(x, y, z, t);
        }
        // zombies: en suelos interiores despejados
        BlockState sp = Blocks.SPAWNER.defaultBlockState();
        int want = (int) Math.round(v.sx * v.sz * v.sy / 9000.0 * r.d(.6, 1.3)), had = 0, kept = 0;
        for (int i = 0; i < v.a.length; i++) if (v.a[i] != 0 && v.get(i % v.sx, i / lay, i % lay / v.sx) == sp) had++;
        // los que trae el edificio ocupan como mucho la mitad del cupo
        for (int i = 0; i < v.a.length && had > 0; i++) {
            int x = i % v.sx, y = i / lay, z = i % lay / v.sx;
            if (v.a[i] == 0 || v.get(x, y, z) != sp) continue;
            v.set(x, y, z, B.AIR);
            if (r.chance(want * .5 / had)) { spawner(v, r, x, y, z, name); kept++; }
        }
        want -= kept;
        for (int k = 0, n = 0; k < want * 30 && n < want; k++) {
            int x = r.i(2, v.sx - 3), z = r.i(2, v.sz - 3), y = r.i(1, v.sy - 8);
            if (!v.solid(x, y - 1, z) || !v.empty(x, y, z) || !v.empty(x, y + 1, z)) continue;
            boolean roof = false;
            for (int q = 2; q < 7 && !roof; q++) roof = v.solid(x, y + q, z);
            for (int q = 0; q < 9; q++) roof &= v.empty(x - 1 + q % 3, y, z - 1 + q / 3); // nunca en un pasillo estrecho ni en una escalera
            if (!roof) continue;
            spawner(v, r, x, y, z, name);
            n++;
        }
    }

    private static void spawner(Vox v, Rand r, int x, int y, int z, String name) {
        if (!r.chance(FCConfig.SPAWNERS.get())) return;
        v.set(x, y, z, "spawner");
        v.tag(x, y, z, Mobs.spawner(name.contains("laborat") || name.contains("alien") ? Mobs.Kind.INFECTED_LAB : r.chance(.2) ? Mobs.Kind.SPECIAL : Mobs.Kind.WALKERS, r));
    }

    /** Boquetes en las fachadas y pisos altos; lo suelto cae y deja escombros. */
    private static void hurt(Vox v, Rand r, double decay) {
        int top = 0;
        for (int y = v.sy - 1; y > v.g && top == 0; y--) for (int k = 0; k < v.sx * v.sz; k += 3) if (!v.empty(k % v.sx, y, k / v.sx)) { top = y; break; }
        int high = top - v.g;
        if (high < 9 || !r.chance(.25 + decay * .55)) return;
        int n = Math.max(1, (int) Math.round((high / 26.0 + v.sx * v.sz / 1600.0) * decay * r.d(.5, 1.5)));
        for (int k = 0; k < n; k++) {
            boolean ns = r.chance(.5), lo = r.chance(.5);
            double x = ns ? r.i(1, v.sx - 2) : lo ? 0 : v.sx - 1, z = ns ? lo ? 0 : v.sz - 1 : r.i(1, v.sz - 2);
            Finish.blast(v, r, x, v.g + r.d(6, high + 2), z, r.d(2.4, 3.4 + Math.min(3.5, high / 22.0)));
        }
        Finish.settle(v, r, .35);
    }
}
