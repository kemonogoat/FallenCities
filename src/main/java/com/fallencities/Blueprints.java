package com.fallencities;

import com.fallencities.build.B;
import com.fallencities.build.Finish;
import com.fallencities.build.Theme;
import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import com.simibubi.create.content.contraptions.StructureTransform;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Esquemas grandes de otros autores: los .nbt de la carpeta structures, del jar o de config (ver Incluido). No van en el repositorio;
 * si falta uno, su estructura no se genera. Se leen al vuelo y se guardan por columnas comprimidas, con una paleta de parejas bloque y datos:
 * un modelo de dos millones de celdas ocupa un par de megas. Los archivos no son de confianza: solo se conserva el aspecto.
 */
public final class Blueprints {
    /** Lo más que puede medir un modelo de lado. */
    private static final int MOST = 256;
    private static final Map<String, Optional<Print>> ALL = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Boolean> THERE = new java.util.concurrent.ConcurrentHashMap<>();

    /** Modelo en memoria. Las celdas son índices de la paleta; 0 = no está en el archivo. */
    public static final class Print {
        public final String name;
        public final int sx, sy, sz;
        /** Dónde empieza cada columna (z * sx + x) en runs, que lleva parejas {largo, índice} de abajo arriba. */
        private final int[] at;
        private final short[] runs;
        private final View base;
        private final Map<Rotation, View> views = new java.util.concurrent.ConcurrentHashMap<>();

        private Print(String name, int sx, int sy, int sz, int[] at, short[] runs, BlockState[] s, CompoundTag[] t) {
            this.name = name; this.sx = sx; this.sy = sy; this.sz = sz; this.at = at; this.runs = runs;
            views.put(Rotation.NONE, base = new View(this, Rotation.NONE, s, t));
        }

        public View view(Rotation r) { return views.computeIfAbsent(r, base::turn); }

        /** Con el lado norte del modelo mirando hacia ese lado. */
        public View view(Direction front) {
            return view(switch (front) { case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180; case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE; });
        }

        /** Bytes que ocupan las celdas. */
        public int bytes() { return at.length * 4 + runs.length * 2; }
    }

    /** El modelo girado: comparte las celdas y solo cambia la paleta. */
    public static final class View {
        public final Print print;
        public final int sx, sy, sz;
        private final Rotation r;
        private final BlockState[] s;
        private final CompoundTag[] t;

        private View(Print p, Rotation r, BlockState[] s, CompoundTag[] t) {
            print = p; this.r = r; this.s = s; this.t = t;
            boolean swap = r == Rotation.CLOCKWISE_90 || r == Rotation.COUNTERCLOCKWISE_90;
            sx = swap ? p.sz : p.sx; sy = p.sy; sz = swap ? p.sx : p.sz;
        }

        private View turn(Rotation r) {
            StructureTransform f = new StructureTransform(BlockPos.ZERO, Direction.Axis.Y, r, Mirror.NONE);
            BlockState[] a = new BlockState[s.length];
            CompoundTag[] b = new CompoundTag[s.length];
            for (int i = 1; i < s.length; i++) {
                a[i] = Blueprints.turn(s[i], r, f);
                if (t[i] != null) b[i] = Models.tag(s[i], a[i], t[i], f);
            }
            return new View(print, r, a, b);
        }

        public BlockState state(int i) { return s[i]; }

        /** Datos del bloque, compartidos: no modificar. Null si no tiene. */
        public CompoundTag tag(int i) { return t[i]; }

        /** Cuántos índices hay, contando el 0. */
        public int kinds() { return s.length; }

        /** Escribe en o los índices de una columna, de abajo arriba. Fuera del modelo, todo 0. Devuelve si hay algo. */
        public boolean column(int x, int z, short[] o) {
            Arrays.fill(o, 0, sy, (short) 0);
            if (x < 0 || z < 0 || x >= sx || z >= sz) return false;
            int a = switch (r) { case CLOCKWISE_90 -> z; case CLOCKWISE_180 -> sx - 1 - x; case COUNTERCLOCKWISE_90 -> sz - 1 - z; default -> x; };
            int b = switch (r) { case CLOCKWISE_90 -> sx - 1 - x; case CLOCKWISE_180 -> sz - 1 - z; case COUNTERCLOCKWISE_90 -> x; default -> z; };
            int k = b * print.sx + a, y = 0;
            for (int i = print.at[k]; i < print.at[k + 1]; i += 2) { int n = print.runs[i]; if (print.runs[i + 1] != 0) Arrays.fill(o, y, y + n, print.runs[i + 1]); y += n; }
            return print.at[k + 1] > print.at[k];
        }
    }

    /** ¿Está el archivo? No lo lee: sirve para no buscarle sitio a lo que no se puede dibujar. */
    public static boolean has(String name) { return THERE.computeIfAbsent(name, k -> Incluido.file("structures", k + ".nbt") != null); }

    /** El modelo, o null si falta o no vale. Se lee la primera vez: fuera del hilo del servidor. */
    public static Print get(String name) {
        Optional<Print> o = ALL.get(name);
        if (o == null) synchronized (ALL) { if ((o = ALL.get(name)) == null) ALL.put(name, o = Optional.ofNullable(load(name))); }
        return o.orElse(null);
    }

    static void clear() { ALL.clear(); THERE.clear(); }

    /* ---------- edificios sueltos ---------- */

    /** Un modelo pequeño como volumen, con el frente al norte, desgastado, con botín en los barriles. Null si falta el archivo. */
    public static Vox vox(String name, long seed, Theme th) {
        Print p = get(name);
        if (p == null || p.sx * p.sy * p.sz > 200000) return null;
        View w = p.view(Rotation.NONE);
        Vox v = new Vox(p.sx, p.sy, p.sz, 0);
        short[] c = new short[p.sy];
        for (int z = 0; z < p.sz; z++) for (int x = 0; x < p.sx; x++) {
            if (!w.column(x, z, c)) continue;
            for (int y = 0; y < p.sy; y++) if (c[y] != 0) {
                BlockState s = w.state(c[y]);
                v.set(x, y, z, s);
                CompoundTag t = s.is(net.minecraft.world.level.block.Blocks.BARREL) ? loot("industrial", Rand.hash(seed, x, z, y)) : w.tag(c[y]);
                if (t != null) v.tag(x, y, z, t);
            }
        }
        Rand r = new Rand(seed);
        Finish.last(v, r, r.d(.1, .35), th, false, .5, .6);
        return v;
    }

    /** Datos de un barril con botín sin abrir. */
    public static CompoundTag loot(String table, long seed) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:barrel");
        if (Rand.at(seed, 1, 1) >= FCConfig.LOOT.get()) return t;
        t.putString("LootTable", "fallencities:chests/" + table);
        t.putLong("LootTableSeed", seed);
        return t;
    }

    /* ---------- lectura ---------- */

    private static Print load(String name) {
        Path p = Incluido.file("structures", name + ".nbt");
        if (p == null) return null;
        long t0 = System.nanoTime();
        try (InputStream in = Files.newInputStream(p); DataInputStream d = new DataInputStream(new BufferedInputStream(new GZIPInputStream(in), 1 << 16))) {
            Print o = new Reader().read(name, d);
            FallenCities.LOG.info("[FallenCities] modelo {}: {}x{}x{}, {} aspectos, {} KB, leído en {} ms", name, o.sx, o.sy, o.sz, o.base.s.length - 1, o.bytes() / 1024, (System.nanoTime() - t0) / 1000000);
            return o;
        } catch (Exception | LinkageError e) { FallenCities.LOG.warn("[FallenCities] no se pudo leer el modelo {}", p, e); return null; }
    }

    /** Lee el esquema bloque a bloque, sin montar en memoria su árbol de etiquetas: el del molino serían más de cien megas. */
    private static final class Reader {
        private final NbtAccounter count = NbtAccounter.create(256L << 20);
        private int[] size = new int[0];
        private ListTag pal = new ListTag();
        /** Bloques: posición empaquetada, estado y datos. */
        private int[] pos = new int[1 << 14], what = new int[1 << 14];
        private int n;
        private final List<CompoundTag> tags = new ArrayList<>(List.of(new CompoundTag()));
        private final Map<CompoundTag, Integer> ids = new HashMap<>();

        Print read(String name, DataInputStream d) throws IOException {
            if (d.readByte() != Tag.TAG_COMPOUND) throw new IOException("no es un esquema");
            d.readUTF();
            for (byte k; (k = d.readByte()) != Tag.TAG_END; ) {
                String key = d.readUTF();
                if (key.equals("blocks") && k == Tag.TAG_LIST) blocks(d);
                else if (key.equals("size") && k == Tag.TAG_LIST) size = ints(d);
                else if (key.equals("palette") && k == Tag.TAG_LIST) pal = (ListTag) TagTypes.getType(k).load(d, count);
                else TagTypes.getType(k).skip(d, count);
            }
            if (size.length != 3 || size[0] < 1 || size[1] < 1 || size[2] < 1 || Math.max(size[0], Math.max(size[1], size[2])) > MOST) throw new IOException("tamaño " + Arrays.toString(size));
            return pack(name);
        }

        private int[] ints(DataInputStream d) throws IOException {
            byte k = d.readByte();
            int m = d.readInt();
            if (k != Tag.TAG_INT || m < 0 || m > 3) throw new IOException("lista inesperada");
            int[] o = new int[m];
            for (int i = 0; i < m; i++) o[i] = d.readInt();
            return o;
        }

        private void blocks(DataInputStream d) throws IOException {
            byte kind = d.readByte();
            int m = d.readInt();
            if (m > 0 && kind != Tag.TAG_COMPOUND || m > 1 << 23) throw new IOException("lista de bloques inesperada");
            for (int i = 0; i < m; i++) {
                int[] q = null;
                int s = -1, t = 0;
                for (byte k; (k = d.readByte()) != Tag.TAG_END; ) {
                    String key = d.readUTF();
                    if (key.equals("pos") && k == Tag.TAG_LIST) q = ints(d);
                    else if (key.equals("state") && k == Tag.TAG_INT) s = d.readInt();
                    else if (key.equals("nbt") && k == Tag.TAG_COMPOUND) {
                        CompoundTag c = looks((CompoundTag) TagTypes.getType(k).load(d, NbtAccounter.create(1L << 20)));
                        if (c != null) { Integer id = ids.get(c); if (id == null) { ids.put(c, id = tags.size()); tags.add(c); } t = id; }
                    } else TagTypes.getType(k).skip(d, count);
                }
                if (q == null || q.length != 3 || s < 0 || Math.min(q[0], Math.min(q[1], q[2])) < 0 || Math.max(q[0], Math.max(q[1], q[2])) >= MOST) throw new IOException("bloque sin sitio");
                if (s >= 1 << 12 || t >= 1 << 19) throw new IOException("demasiados aspectos");
                if (n == pos.length) { pos = Arrays.copyOf(pos, n * 2); what = Arrays.copyOf(what, n * 2); }
                pos[n] = q[0] | q[1] << 8 | q[2] << 16;
                what[n++] = s | t << 12;
            }
        }

        private Print pack(String name) throws IOException {
            int sx = size[0], sy = size[1], sz = size[2];
            short[] cell = new short[sx * sy * sz];
            List<BlockState> states = new ArrayList<>(Collections.singletonList(null));
            List<CompoundTag> data = new ArrayList<>(Collections.singletonList(null));
            Map<Integer, Short> seen = new HashMap<>();
            Map<Object, Short> same = new HashMap<>();
            for (int i = 0; i < n; i++) {
                Short k = seen.get(what[i]);
                if (k == null) {
                    Look l = look(pal.getCompound(what[i] & 4095), what[i] >> 12 == 0 ? null : tags.get(what[i] >> 12));
                    k = l == null ? Short.valueOf((short) 0) : same.get(l);
                    if (k == null) {
                        if (states.size() > Short.MAX_VALUE) throw new IOException("demasiados aspectos");
                        same.put(l, k = (short) states.size()); states.add(l.s); data.add(l.t);
                    }
                    seen.put(what[i], k);
                }
                int x = pos[i] & 255, y = pos[i] >> 8 & 255, z = pos[i] >> 16 & 255;
                if (x < sx && y < sy && z < sz) cell[(z * sx + x) * sy + y] = k;
            }
            int[] at = new int[sx * sz + 1];
            short[] runs = new short[1 << 16];
            int m = 0;
            for (int c = 0; c < sx * sz; c++) {
                at[c] = m;
                int top = sy;
                while (top > 0 && cell[c * sy + top - 1] == 0) top--;
                for (int y = 0; y < top; ) {
                    int e = y + 1;
                    while (e < top && cell[c * sy + e] == cell[c * sy + y]) e++;
                    if (m + 2 > runs.length) runs = Arrays.copyOf(runs, runs.length * 2);
                    runs[m++] = (short) (e - y); runs[m++] = cell[c * sy + y];
                    y = e;
                }
            }
            at[sx * sz] = m;
            return new Print(name, sx, sy, sz, at, Arrays.copyOf(runs, m), states.toArray(new BlockState[0]), data.toArray(new CompoundTag[0]));
        }
    }

    /* ---------- bloques ---------- */

    private record Look(BlockState s, CompoundTag t) {}

    /** De los datos de un bloque, solo los que cambian su aspecto: el material de los copycats y las curvas de vía. Null si no queda nada. */
    private static CompoundTag looks(CompoundTag t) {
        String id = t.getString("id");
        if (id.equals("create:track")) {
            if (t.getList("Connections", Tag.TAG_COMPOUND).isEmpty()) return null;
            CompoundTag o = new CompoundTag();
            o.putString("id", id); o.put("Connections", t.get("Connections"));
            return o;
        }
        if (!id.equals("create:copycat") && !id.startsWith("copycats:") && !id.startsWith("framedblocks:")) return null;
        for (String x : new String[]{"Owner", "neoforge:attachments", "NeoForgeData", "ForgeCaps", "aeroclaims:Placer", "Items", "Inventory", "Source", "Network"}) t.remove(x);
        items(t);
        return t;
    }

    /** Al romperlos no devuelven nada. */
    private static void items(CompoundTag t) {
        for (String k : List.copyOf(t.getAllKeys())) if (t.get(k) instanceof CompoundTag c) { if (k.equals("Item") || k.equals("consumedItem")) t.put(k, new CompoundTag()); else items(c); }
    }

    /** Bloque y datos que se dibujan, con sustituto si es de un mod que falta. Null = no se pone nada. */
    private static Look look(CompoundTag p, CompoundTag t) {
        String id = p.getString("Name");
        if (id.matches(NEVER)) return null;
        if (id.matches(".*:(.*chest|barrel|item_vault|.*shulker_box|hopper|dispenser|dropper)")) return new Look(B.s("barrel[facing=up]"), null);
        if (t != null) names(t);
        CompoundTag q = p.getCompound("Properties");
        if (id.startsWith("copycats:") && !Models.known(id)) return cat(p, t == null ? new CompoundTag() : t);
        if (Models.known(id)) {
            BlockState s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), p);
            return s.isAir() ? null : new Look(rest(s), t);
        }
        String c = swap(id, q);
        if (c == null) return null;
        BlockState s = B.s(c);
        for (String k : q.getAllKeys()) s = B.set(s, k, q.getString(k));
        return new Look(rest(s), null);
    }

    /** Lo que no se copia nunca: carteles y rarezas del mundo de origen, motores sin fin y piezas que solo son restos de otra. */
    private static final String NEVER = "minecraft:(.*command_block|structure_.*|jigsaw|.*spawner|barrier|light|tnt|bedrock|.*sign|air|cave_air|.*portal.*)|create:(creative_.*|fake_track)|railways:buffer.*";

    /** Parado y apagado: sin agua metida, sin fuego y sin luz. */
    private static BlockState rest(BlockState s) {
        String id = B.key(s);
        s = B.set(s, "waterlogged", "false");
        if (id.equals("blaze_burner")) s = B.set(s, "blaze", "none");
        if (id.endsWith("_lamp")) s = B.set(s, "lit", "false");
        return s;
    }

    /** Sustitutos por mods ausentes. Se mira en orden; "-" = se quita, "@" = hormigón del color que diga el nombre o lo que siga. */
    private static final String[][] SUB = {
            {"createpropulsion:.*tank", "railways:light_gray_plated_locometal|light_gray_concrete"},
            {"(tfmg|createdieselgenerators):.*(fluid|distillation)_tank", "gray_concrete"}, {"tfmg:steel_chemical_vat", "create:industrial_iron_block"}, {"tfmg:fireproof_chemical_vat", "bricks"},
            {"tfmg:.*concrete_powder", "white_concrete_powder"}, {"tfmg:.*concrete", "@smooth_stone"}, {"tfmg:cinder_block", "smooth_stone"}, {"tfmg:factory_floor", "polished_andesite"},
            {"tfmg:glass_.*pipe", "create:glass_fluid_pipe"}, {"tfmg:.*smart_fluid_pipe", "create:smart_fluid_pipe"}, {"tfmg:.*mechanical_pump", "create:mechanical_pump"}, {"tfmg:industrial_pipe", "create:weathered_iron_block"}, {"tfmg:.*_pipe", "create:fluid_pipe"},
            {"tfmg:.*encased_shaft", "create:andesite_encased_shaft"}, {"tfmg:.*gearbox", "create:gearbox"}, {"(tfmg|dndecor):.*cogwheel", "create:cogwheel"}, {"tfmg:rotor", "create:shaft"}, {"tfmg:stator", "waxed_weathered_copper"},
            {"tfmg:(electric_motor|generator|accumulator)", "create:brass_casing"}, {"tfmg:heavy_machinery_casing", "create:industrial_iron_block"}, {"tfmg:steel_distillation.*", "create:andesite_casing"}, {"tfmg:casting_basin", "create:basin"}, {"tfmg:industrial_mixer", "create:mechanical_mixer"},
            {"tfmg:cable_connector", "lightning_rod"}, {"tfmg:.*truss|createdieselgenerators:.*girder", "create:metal_girder"}, {"tfmg:.*", "-"},
            {"struts:.*", "createdeco:industrial_iron_bars|iron_bars"}, {"bits_n_bobs:industrial_grating.*", "createdeco:industrial_iron_catwalk|iron_bars"}, {"bits_n_bobs:.*", "create:metal_girder"},
            {"createendertransmission:.*", "create:andesite_casing"}, {"vsfluidlink:.*", "-"},
            {"chipped:.*calcite.*", "calcite"}, {"chipped:granite.*", "polished_granite"}, {"chipped:grill_.*", "@gray_concrete"}, {"chipped:.*", "@smooth_stone"},
            {"railways:.*(smokestack|headstock|coupler|semaphore).*", "-"}, {"railways:black_hazard.*", "white_concrete"}, {"railways:.*hazard.*", "yellow_concrete"}, {"railways:track.*", "create:track"},
            {"railways:tuff.*", "create:polished_cut_tuff"}, {"railways:diorite.*", "polished_diorite"}, {"railways:granite.*", "polished_granite"}, {"railways:ochrum.*", "create:polished_cut_ochrum"}, {"railways:.*", "@create:industrial_iron_block"},
            {"amendments:wall_lantern", "createdeco:yellow_iron_lamp|wall_torch"}, {"createdieselgenerators:.*", "create:industrial_iron_block"}, {"createdeco:.*(bricks|window|door|lamp|ladder|railing|stairs|support|decal).*", "-"}, {"createdeco:.*", "create:industrial_iron_block"}};

    private static String swap(String id, CompoundTag q) {
        if (id.endsWith("_tank") && q.getString("shape").startsWith("window")) return "light_gray_stained_glass";
        if (id.equals("tfmg:air_intake") && !q.getString("invisible").equals("true")) return "create:encased_fan";
        if (id.equals("createdeco:long_red_bricks") || id.equals("createdeco:corner_red_bricks")) return "bricks";
        if (id.equals("createdeco:industrial_iron_window")) return "create:industrial_iron_window";
        for (String[] s : SUB) if (id.matches(s[0])) {
            if (s[1].equals("-")) return null;
            if (!s[1].startsWith("@")) return s[1];
            String c = Models.dye(id.substring(id.indexOf(':') + 1));
            return c == null ? s[1].substring(1) : c + "_concrete";
        }
        return null;
    }

    /** Cambia los materiales de copycats que sean de mods ausentes. */
    private static void names(Tag t) {
        if (t instanceof ListTag l) { for (Tag q : l) names(q); return; }
        if (!(t instanceof CompoundTag c)) return;
        String n = c.getString("Name");
        if (n.isEmpty()) { for (String k : List.copyOf(c.getAllKeys())) names(c.get(k)); return; }
        if (Models.known(n)) return;
        String q = swap(n, new CompoundTag());
        c.putString("Name", BuiltInRegistries.BLOCK.getKey(B.s(q == null ? "create:industrial_iron_block" : q).getBlock()).toString());
        c.remove("Properties");
    }

    /** Copycat sin Copycats+: losa o escalera del mismo material si la hay; si no, lo más parecido de Create. */
    private static Look cat(CompoundTag p, CompoundTag t) {
        String id = p.getString("Name"), mat = material(t);
        CompoundTag q = p.getCompound("Properties");
        String like = id.endsWith("_slab") && q.getString("axis").equals("y") ? "_slab" : id.endsWith("_stairs") && !id.contains("vertical") ? "_stairs" : id.endsWith("_fence") ? "_fence" : null;
        if (like != null) for (String m : new String[]{mat, mat.replaceFirst("s$", ""), mat.replaceFirst("^minecraft:(white|light_gray|calcite).*", "minecraft:smooth_quartz")}) if (Models.known(m + like)) {
            BlockState s = B.s(m + like);
            for (String k : q.getAllKeys()) s = B.set(s, k, q.getString(k));
            return new Look(rest(s), null);
        }
        CompoundTag c = new CompoundTag();
        ListTag one = new ListTag();
        c.put("nbt", t);
        Models.plain(c, one, p);
        BlockState s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), one.getCompound(c.getInt("state")));
        return s.isAir() ? null : new Look(rest(s), c.contains("nbt") ? c.getCompound("nbt") : null);
    }

    private static String material(CompoundTag t) {
        String m = t.getCompound("Material").getString("Name");
        CompoundTag parts = t.getCompound("material_data");
        for (String k : new TreeSet<>(parts.getAllKeys())) { String n = parts.getCompound(k).getCompound("material").getString("Name"); if (!n.isEmpty() && !n.equals("create:copycat_base")) m = n; }
        return m.isEmpty() ? "create:industrial_iron_block" : m;
    }

    /** Todas las vigas de esta familia giran mal, no solo la de Create (ver {@link B#turn}). */
    private static BlockState turn(BlockState s, Rotation r, StructureTransform f) {
        if (B.key(s).endsWith("metal_girder")) return B.turn(s, r);
        if (B.key(s).endsWith("_girder") && r != Rotation.CLOCKWISE_180) {
            String x = val(s, "x"), z = val(s, "z");
            BlockState o = s.rotate(r);
            return x.isEmpty() || z.isEmpty() ? o : B.set(B.set(o, "x", z), "z", x);
        }
        try { return f.apply(s); } catch (RuntimeException | LinkageError e) { return s.rotate(r); }
    }

    private static String val(BlockState s, String prop) { for (var p : s.getProperties()) if (p.getName().equals(prop)) return s.getValue(p).toString(); return ""; }

    private Blueprints() {}
}
