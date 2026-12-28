package com.fallencities.dev;

import com.google.gson.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** Lee modelos y texturas de los jars para el visor de desarrollo. */
final class Tex {
    static final class Img { int w, h; int[] p; }
    /** Caja con textura por cara; cross = dos planos en diagonal. Caras: 0 abajo,1 arriba,2 norte,3 sur,4 oeste,5 este. */
    static final class Box { float[] a = new float[3], b = new float[3]; Img[] t = new Img[6]; float[][] uv = new float[6][]; int[] rot = new int[6]; boolean cross; int[] tint = new int[6]; }

    static final List<ZipFile> JARS = new ArrayList<>();
    static final Map<String, Img> IMG = new ConcurrentHashMap<>();
    static final Map<String, JsonObject> MODELS = new ConcurrentHashMap<>();
    static final Map<BlockState, Box[]> CACHE = new ConcurrentHashMap<>();
    static final Img MISSING = new Img();
    static { MISSING.w = MISSING.h = 1; MISSING.p = new int[]{0xffb060b0}; }

    static void init(String dirs) throws IOException {
        for (String d : dirs.split(":")) {
            Path p = Path.of(d);
            if (Files.isDirectory(p)) try (var s = Files.list(p)) { for (Path q : s.toList()) if (q.toString().endsWith(".jar")) JARS.add(new ZipFile(q.toFile())); }
            else JARS.add(new ZipFile(p.toFile()));
        }
    }

    static byte[] read(String path) {
        for (ZipFile z : JARS) { var e = z.getEntry(path); if (e != null) try (InputStream i = z.getInputStream(e)) { return i.readAllBytes(); } catch (IOException x) { return null; } }
        try (InputStream i = Tex.class.getResourceAsStream("/" + path)) { return i == null ? null : i.readAllBytes(); } catch (IOException x) { return null; } // los del propio mod
    }

    static JsonObject json(String path) { byte[] b = read(path); return b == null ? null : JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject(); }

    static String[] id(String s) { int i = s.indexOf(':'); return i < 0 ? new String[]{"minecraft", s} : new String[]{s.substring(0, i), s.substring(i + 1)}; }

    static Img img(String t) {
        return IMG.computeIfAbsent(t, k -> {
            String[] i = id(k);
            byte[] b = read("assets/" + i[0] + "/textures/" + i[1] + ".png");
            if (b == null) return MISSING;
            try {
                BufferedImage im = ImageIO.read(new ByteArrayInputStream(b));
                Img r = new Img();
                r.w = im.getWidth(); r.h = Math.min(im.getHeight(), im.getWidth());
                r.p = im.getRGB(0, 0, r.w, r.h, null, 0, r.w);
                return r;
            } catch (Exception e) { return MISSING; }
        });
    }

    static JsonObject model(String m) {
        return MODELS.computeIfAbsent(m, k -> {
            String[] i = id(k);
            JsonObject o = json("assets/" + i[0] + "/models/" + i[1] + ".json");
            return o == null ? new JsonObject() : o;
        });
    }

    private static final Map<String, Box[]> WORN = new ConcurrentHashMap<>();

    /** La forma de un copycat con la textura de lo que imita. */
    static Box[] boxes(BlockState s, BlockState like) {
        return WORN.computeIfAbsent(s + "|" + like, k -> {
            Box[] a = boxes(s), b = boxes(like);
            if (b.length == 0) return a;
            Box[] o = new Box[a.length];
            for (int i = 0; i < a.length; i++) { Box q = o[i] = new Box(); q.a = a[i].a; q.b = a[i].b; q.uv = a[i].uv; q.rot = a[i].rot; q.cross = a[i].cross; q.t = new Img[6]; q.tint = b[0].tint; for (int f = 0; f < 6; f++) q.t[f] = b[0].t[f]; }
            return o;
        });
    }

    static Box[] boxes(BlockState s) { return CACHE.computeIfAbsent(s, Tex::build); }

    private static Box[] build(BlockState s) {
        var id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if (s.isAir()) return new Box[0];
        if (id.getPath().equals("lava")) return new Box[]{cube(img("minecraft:block/lava_still"))};
        if (id.getPath().equals("water")) { Box b = cube(img("minecraft:block/water_still")); b.b[1] = .89f; Arrays.fill(b.tint, 0x3f76e4); return new Box[]{b}; }
        if (id.getPath().equals("lava")) return new Box[]{cube(img("minecraft:block/lava_still"))};
        if (id.getPath().equals("chain")) { // sus dos planos van girados 45 grados sobre el eje: aquí basta una varilla
            Img c = new Img(); c.w = c.h = 1; c.p = new int[]{0xff3d4456};
            Box b = cube(c); int k = s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS).ordinal();
            for (int i = 0; i < 3; i++) if (i != k) { b.a[i] = .42f; b.b[i] = .58f; }
            return new Box[]{b};
        }
        List<Box> out = new ArrayList<>();
        try {
            JsonObject bs = json("assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json");
            Map<String, String> pr = new HashMap<>();
            for (var p : s.getProperties()) pr.put(p.getName(), val(s, p));
            if (bs != null && bs.has("variants")) {
                for (var e : bs.getAsJsonObject("variants").entrySet()) if (match(e.getKey(), pr)) { add(out, e.getValue(), id.getPath()); break; }
            } else if (bs != null && bs.has("multipart")) for (var e : bs.getAsJsonArray("multipart")) {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("when") || when(o.getAsJsonObject("when"), pr)) add(out, o.get("apply"), id.getPath());
            }
        } catch (Exception e) { System.out.println("DEV modelo " + s + ": " + e); }
        if (out.isEmpty()) { // modelos especiales: forma de colisión
            Img t = guess(id.getNamespace(), id.getPath());
            try {
                for (var bb : s.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).toAabbs()) { Box b = cube(t); b.a = new float[]{(float) bb.minX, (float) bb.minY, (float) bb.minZ}; b.b = new float[]{(float) bb.maxX, (float) bb.maxY, (float) bb.maxZ}; out.add(b); }
            } catch (Exception e) { out.add(cube(t)); }
        }
        return out.toArray(new Box[0]);
    }

    private static Img guess(String ns, String p) {
        if (p.endsWith("_bed")) return img("minecraft:block/" + p.replace("_bed", "_wool"));
        if (p.contains("sign")) return img("minecraft:block/spruce_planks");
        if (p.contains("banner")) return img("minecraft:block/green_wool");
        if (p.contains("skull") || p.contains("head")) return img("minecraft:block/bone_block_side");
        for (String c : new String[]{ns + ":block/" + p, ns + ":block/" + p + "_side", "create:block/andesite_casing"}) { Img i = img(c); if (i != MISSING) return i; }
        return MISSING;
    }

    private static Box cube(Img t) { Box b = new Box(); b.b = new float[]{1, 1, 1}; Arrays.fill(b.t, t); Arrays.fill(b.tint, -1); return b; }

    private static <T extends Comparable<T>> String val(BlockState s, net.minecraft.world.level.block.state.properties.Property<T> p) { return p.getName(s.getValue(p)); }

    private static boolean match(String k, Map<String, String> p) {
        if (k.isEmpty()) return true;
        for (String kv : k.split(",")) { String[] a = kv.split("="); if (a.length == 2 && !a[1].equals(p.get(a[0]))) return false; }
        return true;
    }

    private static boolean when(JsonObject w, Map<String, String> p) {
        if (w.has("OR")) { for (var e : w.getAsJsonArray("OR")) if (when(e.getAsJsonObject(), p)) return true; return false; }
        if (w.has("AND")) { for (var e : w.getAsJsonArray("AND")) if (!when(e.getAsJsonObject(), p)) return false; return true; }
        for (var e : w.entrySet()) if (!Arrays.asList(e.getValue().getAsString().split("\\|")).contains(p.get(e.getKey()))) return false;
        return true;
    }

    private static void add(List<Box> out, JsonElement ap, String name) {
        JsonObject o = ap.isJsonArray() ? ap.getAsJsonArray().get(0).getAsJsonObject() : ap.getAsJsonObject();
        int rx = o.has("x") ? o.get("x").getAsInt() : 0, ry = o.has("y") ? o.get("y").getAsInt() : 0;
        Map<String, String> tx = new HashMap<>();
        JsonArray el = null;
        String m = o.get("model").getAsString();
        for (int i = 0; i < 12 && m != null; i++) {
            JsonObject j = model(m);
            if (j.has("textures")) for (var e : j.getAsJsonObject("textures").entrySet()) if (e.getValue().isJsonPrimitive()) tx.putIfAbsent(e.getKey(), e.getValue().getAsString());
            if (el == null && j.has("elements")) el = j.getAsJsonArray("elements");
            m = j.has("parent") ? j.get("parent").getAsString() : null;
        }
        if (el == null) return;
        for (var e : el) {
            JsonObject q = e.getAsJsonObject();
            Box b = new Box();
            Arrays.fill(b.tint, -1);
            JsonArray f = q.getAsJsonArray("from"), t = q.getAsJsonArray("to");
            for (int i = 0; i < 3; i++) { b.a[i] = f.get(i).getAsFloat() / 16; b.b[i] = t.get(i).getAsFloat() / 16; }
            if (q.has("rotation") && Math.abs(q.getAsJsonObject("rotation").get("angle").getAsFloat()) == 45 && "y".equals(q.getAsJsonObject("rotation").get("axis").getAsString())) b.cross = true;
            String[] N = {"down", "up", "north", "south", "west", "east"};
            JsonObject faces = q.getAsJsonObject("faces");
            for (int i = 0; i < 6; i++) {
                if (!faces.has(N[i])) continue;
                JsonObject fc = faces.getAsJsonObject(N[i]);
                String r = fc.get("texture").getAsString();
                for (int k = 0; k < 8 && r != null && r.startsWith("#"); k++) r = tx.get(r.substring(1));
                b.t[i] = r == null ? MISSING : img(r);
                if (fc.has("uv")) { JsonArray u = fc.getAsJsonArray("uv"); b.uv[i] = new float[]{u.get(0).getAsFloat() / 16, u.get(1).getAsFloat() / 16, u.get(2).getAsFloat() / 16, u.get(3).getAsFloat() / 16}; }
                if (fc.has("tintindex")) b.tint[i] = name.contains("birch") ? 0x80a755 : name.contains("spruce") ? 0x619961 : 0x79a844;
            }
            for (Box c : slant(b, q)) {
                for (int k = 0; k < rx / 90; k++) rotX(c);
                for (int k = 0; k < ry / 90; k++) rotY(c);
                out.add(c);
            }
        }
    }

    /** Un listón inclinado sobre el eje x (pasamanos de escalera) se dibuja como una fila de tacos. */
    private static List<Box> slant(Box b, JsonObject q) {
        JsonObject r = q.has("rotation") ? q.getAsJsonObject("rotation") : null;
        if (r == null || !"x".equals(r.get("axis").getAsString()) || Math.abs(r.get("angle").getAsFloat()) != 45) return List.of(b);
        JsonArray at = r.getAsJsonArray("origin");
        double s = Math.sin(Math.toRadians(r.get("angle").getAsFloat())), c = Math.cos(Math.toRadians(45)), oy = at.get(1).getAsFloat() / 16, oz = at.get(2).getAsFloat() / 16, y = (b.a[1] + b.b[1]) / 2 - oy, h = (b.b[1] - b.a[1]) / 2 * 1.3;
        List<Box> l = new ArrayList<>();
        int n = Math.max(1, Math.round((b.b[2] - b.a[2]) * 14));
        for (int k = 0; k < n; k++) {
            double z = b.a[2] + (b.b[2] - b.a[2]) * (k + .5) / n - oz, cy = oy + y * c - z * s, cz = oz + y * s + z * c;
            Box o = new Box(); o.t = b.t; o.uv = b.uv; o.rot = b.rot; o.tint = b.tint.clone();
            o.a = new float[]{b.a[0], (float) (cy - h), (float) (cz - h)}; o.b = new float[]{b.b[0], (float) (cy + h), (float) (cz + h)};
            l.add(o);
        }
        return l;
    }

    /** Giro de 90° en horario visto desde arriba. */
    private static void rotY(Box b) {
        float ax = 1 - b.b[2], bx = 1 - b.a[2], az = b.a[0], bz = b.b[0];
        b.a[0] = ax; b.b[0] = bx; b.a[2] = az; b.b[2] = bz;
        perm(b, new int[]{0, 1, 4, 5, 3, 2}); // norte<-oeste, sur<-este, oeste<-sur, este<-norte
    }

    private static void rotX(Box b) {
        float ay = b.a[2], by = b.b[2], az = 1 - b.b[1], bz = 1 - b.a[1];
        b.a[1] = ay; b.b[1] = by; b.a[2] = az; b.b[2] = bz;
        perm(b, new int[]{2, 3, 1, 0, 4, 5});
    }

    private static void perm(Box b, int[] from) {
        Img[] t = b.t.clone(); float[][] u = b.uv.clone(); int[] c = b.tint.clone();
        for (int i = 0; i < 6; i++) { b.t[i] = t[from[i]]; b.uv[i] = u[from[i]]; b.tint[i] = c[from[i]]; }
    }
}
