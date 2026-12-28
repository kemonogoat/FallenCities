package com.fallencities.dev;

import com.fallencities.build.*;
import java.io.File;
import java.nio.file.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Guion de pruebas: -Dfc.dev=archivo con una orden por línea. Solo existe en desarrollo. */
@EventBusSubscriber(modid = "fallencities")
public class Dev {
    static java.util.List<String> q;
    static int wait;
    static int[] size;

    @SubscribeEvent
    static void started(ServerStartedEvent e) throws Exception {
        String f = System.getProperty("fc.dev");
        if (f == null) return;
        Tex.init(System.getProperty("fc.jars"));
        q = new java.util.ArrayList<>(Files.readAllLines(Path.of(f)));
    }

    /** Una orden por tick; "wait n" deja pasar n ticks. */
    @SubscribeEvent
    static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        com.fallencities.DevHook.drive(); Censo.tick();
        if (q == null || Censo.busy() || com.fallencities.DevHook.busy() || --wait > 0) return;
        if (q.isEmpty()) { System.out.println("DEV FIN"); Runtime.getRuntime().halt(0); }
        String l = q.remove(0).trim();
        if (l.isEmpty() || l.startsWith("#")) return;
        if (l.startsWith("wait")) { wait = Integer.parseInt(l.substring(5).trim()); return; }
        long t = System.currentTimeMillis();
        try { run(e.getServer(), l.split("\\s+")); } catch (Throwable x) { System.out.println("DEV FALLO " + l); x.printStackTrace(System.out); }
        System.out.println("DEV " + (System.currentTimeMillis() - t) + " ms: " + l);
    }

    static void run(MinecraftServer s, String[] a) throws Exception {
        switch (a[0]) {
            // b salida tipo ancho fondo plantas semilla desgaste clima yaw pitch [corteY]
            case "b" -> {
                long t = System.nanoTime();
                Vox v = make(a[2], n(a[3]), n(a[4]), n(a[5]), Long.parseLong(a[6]), Double.parseDouble(a[7]), Theme.valueOf(a[8]));
                System.out.println("DEV construido " + a[2] + " en " + (System.nanoTime() - t) / 1000000 + " ms, cofres/spawners " + v.tags.size());
                int cut = a.length > 11 ? v.g + n(a[11]) : 9999;
                BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
                Shot.Grid g = (x, y, z) -> {
                    if (y >= cut) return null;
                    BlockState b = v.get(x, y, z);
                    return b != null ? b : y == v.g ? grass : y < v.g && y >= v.g - 2 ? dirt : null;
                };
                int top = 0;
                for (int y = v.sy - 1; y > 0 && top == 0; y--) for (int z = 0; z < v.sz && top == 0; z++) for (int x = 0; x < v.sx; x++) if (!v.empty(x, y, z)) { top = y; break; }
                top = Math.min(top, cut);
                double yaw = Double.parseDouble(a[9]), pitch = Double.parseDouble(a[10]), R = Math.max(Math.hypot(v.sx, v.sz) * .8, (top - v.g) * .95) * 1.55 + 4;
                double cy = Math.cos(Math.toRadians(yaw)), sy = Math.sin(Math.toRadians(yaw)), cp = Math.cos(Math.toRadians(pitch)), sp = Math.sin(Math.toRadians(pitch));
                double[] eye = {v.sx / 2.0 + sy * cp * R, v.g + (top - v.g) * .45 + sp * R, v.sz / 2.0 - cy * cp * R};
                Shot.render(g, new int[]{-6, 0, -6}, new int[]{v.sx + 6, v.sy, v.sz + 6}, eye, yaw, pitch, 50, size == null ? 520 : size[0], size == null ? 440 : size[1], new File(a[1]));
            }
            // vagones salida : cada modelo de tren, por los dos lados, con lo que imitan sus copycats
            case "vagones" -> {
                var all = new java.util.ArrayList<>(com.fallencities.Models.cars().values()); com.fallencities.Models.relics().forEach(all::addAll); int w = 640, h = 330;
                var img = new java.awt.image.BufferedImage(w * 2, h * Math.max(1, all.size()), java.awt.image.BufferedImage.TYPE_INT_RGB); var q = img.createGraphics();
                for (int k = 0; k < all.size(); k++) for (int e = 0; e < 2; e++) {
                    Vox v = all.get(k).base(); File f = new File(a[1] + ".tmp.png");
                    Shot.Grid g = new Shot.Grid() {
                        public BlockState at(int x, int y, int z) { return v.get(x, y, z); }
                        public Tex.Box[] boxes(BlockState b, int x, int y, int z) { var t = v.tagAt(x, y, z); BlockState m = t == null || !t.contains("Material") && !t.contains("material_data") ? b : World.camo(t, b); return m == b ? Tex.boxes(b) : Tex.boxes(b, m); }
                    };
                    Shot.render(g, new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{e == 0 ? -7 : v.sx + 5, 6, e == 0 ? -11 : v.sz + 11}, e == 0 ? -40 : 140, 12, 62, w, h, f);
                    q.drawImage(javax.imageio.ImageIO.read(f), e * w, k * h, null); q.setColor(java.awt.Color.RED); q.drawString(all.get(k).name(), e * w + 6, k * h + 14); f.delete();
                }
                javax.imageio.ImageIO.write(img, "png", new File(a[1]));
            }
            // enganche salida : dos vagones de cada modelo unidos, por fuera y sin techo; antes comprueba miles de formaciones
            case "enganche" -> {
                var bad = new java.util.TreeMap<String, Integer>(); int most = 0, len = 0;
                for (int k = 0; k < 4000; k++) for (int wk = 0; wk < 2; wk++) {
                    var l = com.fallencities.Models.train(new com.fallencities.util.Rand(k * 91L + wk), 124, wk > 0);
                    if (l.isEmpty()) { bad.merge("vacia", 1, Integer::sum); continue; }
                    most = Math.max(most, l.size()); len = Math.max(len, com.fallencities.Models.length(l));
                    for (int i = 0; i < l.size(); i++) {
                        var p = l.get(i); var v = p.car().vox(true); int f = 0, b = 0;
                        for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) if (v.get(x, y, z) != null && com.simibubi.create.AllBlocks.TRAIN_CONTROLS.has(v.get(x, y, z))) {
                            var d = v.get(x, y, z).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING); int in = d.getStepX();
                            if (in > 0) f++; else b++;
                            if (in == 0 || !com.fallencities.Models.head(v.get(x + in, y + 1, z)) || v.empty(x, y - 1, z)) bad.merge("mando mal puesto " + p.car().name(), 1, Integer::sum);
                        }
                        if (i == 0 != f > 0) bad.merge("mando delante " + f + " en " + i + " " + p.car().name(), 1, Integer::sum);
                        if (i == l.size() - 1 != b > 0) bad.merge("mando detras " + b + " en " + i + "/" + l.size() + " " + p.car().name(), 1, Integer::sum);
                        if (i > 0 && l.get(i - 1).at() + l.get(i - 1).car().len() != p.at()) bad.merge("hueco", 1, Integer::sum);
                        for (int q : new int[]{p.car().first(), p.car().last()}) if (!com.fallencities.Models.bogey(v.get(q, p.car().low(), v.sz / 2))) bad.merge("bogie " + p.car().name(), 1, Integer::sum);
                    }
                }
                System.out.println("DEV formaciones 8000, hasta " + most + " vagones y " + len + " bloques, fallos " + bad);
                var all = java.util.List.copyOf(com.fallencities.Models.cars().values()); int w = 760, h = 330;
                var img = new java.awt.image.BufferedImage(w * 2, h * Math.max(1, all.size()), java.awt.image.BufferedImage.TYPE_INT_RGB); var q = img.createGraphics();
                for (int k = 0; k < all.size(); k++) for (int e = 0; e < 2; e++) {
                    var c = all.get(k); Vox one = com.fallencities.Models.link(c.front() || !c.back() ? c : c.flip(), false, true).vox(true), two = com.fallencities.Models.link(c.back() || !c.front() ? c : c.flip(), true, false).vox(true); File f = new File(a[1] + ".tmp.png");
                    int cut = e == 0 ? 99 : c.low() + 3;
                    Shot.Grid g = new Shot.Grid() {
                        Vox of(int x) { return x < one.sx ? one : two; }
                        public BlockState at(int x, int y, int z) { return y >= cut ? null : of(x).get(x < one.sx ? x : x - one.sx, y, z); }
                        public Tex.Box[] boxes(BlockState b, int x, int y, int z) { var t = of(x).tagAt(x < one.sx ? x : x - one.sx, y, z); BlockState m = t == null || !t.contains("Material") && !t.contains("material_data") ? b : World.camo(t, b); return m == b ? Tex.boxes(b) : Tex.boxes(b, m); }
                    };
                    int n = one.sx + two.sx;
                    Shot.render(g, new int[]{0, 0, 0}, new int[]{n, one.sy, one.sz}, e == 0 ? new double[]{one.sx + 7, 6, -9} : new double[]{one.sx - 5, 11, -5}, e == 0 ? 35 : -25, e == 0 ? 15 : 50, 78, w, h, f);
                    q.drawImage(javax.imageio.ImageIO.read(f), e * w, k * h, null); q.setColor(java.awt.Color.RED); q.drawString(c.name(), e * w + 6, k * h + 14); f.delete();
                }
                javax.imageio.ImageIO.write(img, "png", new File(a[1]));
            }
            // cat salida columnas yaw pitch tipo[/ancho/fondo/plantas] ... : lámina con varios edificios
            case "cat" -> {
                int cols = n(a[2]), N = a.length - 5, w = 380, h = 340;
                var img = new java.awt.image.BufferedImage(w * cols, h * ((N + cols - 1) / cols), java.awt.image.BufferedImage.TYPE_INT_RGB);
                var g = img.createGraphics();
                for (int k = 0; k < N; k++) {
                    String[] p = a[k + 5].split("/");
                    boolean own = p.length > 1;
                    File f = new File(a[1] + ".tmp.png");
                    size = new int[]{w, h};
                    try { run(s, new String[]{"b", f.getPath(), own ? p[0] : "pack:" + p[0], own ? p[1] : "16", own ? p[2] : "16", own ? p[3] : "3", "" + (k * 7 + 5), System.getProperty("fc.decay", "0.4"), "TEMPERATE", a[3], a[4]}); g.drawImage(javax.imageio.ImageIO.read(f), k % cols * w, k / cols * h, null); } catch (Throwable x) { x.printStackTrace(System.out); }
                    size = null;
                    g.setColor(java.awt.Color.RED); g.setFont(new java.awt.Font("SansSerif", 1, 16)); g.drawString(p[0], k % cols * w + 6, k / cols * h + 18);
                    f.delete();
                }
                javax.imageio.ImageIO.write(img, "png", new File(a[1]));
            }
            // walk tipo ancho fondo plantas semillas : ¿se llega andando a cada planta?
            case "finca" -> { // finca salida FARM|CABIN|BURNT|FORT clima yaw pitch [corteY] : las piezas de una casa de campo sobre un llano
                var k = Homestead.Kind.valueOf(a[2]); Theme th = Theme.valueOf(a[3]); Vox v = new Vox(k.w, 34, k.d, 6);
                for (var p : k.pieces) { Vox q = Homestead.make(k, p, th, 11 + p.u()); v.paste(q, p.u(), v.g - q.g, p.v()); }
                int cut = a.length > 6 ? v.g + n(a[6]) : 9999; BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), path = B.s("dirt_path"), fence = B.s(Homestead.wood(th) + (k == Homestead.Kind.FORT ? "_log" : "_fence"));
                Shot.Grid g = (x, y, z) -> {
                    if (y >= cut) return null;
                    BlockState b = v.get(x, y, z);
                    if (b != null) return b;
                    if (y == v.g) return k.path(x, z) < 2.2 ? path : grass;
                    boolean line = x >= k.fu0 && x <= k.fu1 && z >= k.fv0 && z <= k.fv1 && (x == k.fu0 || x == k.fu1 || z == k.fv0 || z == k.fv1) && !(z == k.fv0 && Math.abs(x - k.gate) < 2);
                    return line && y > v.g && y <= v.g + (k == Homestead.Kind.FORT ? 3 : 1) ? fence : null;
                };
                double yaw = Double.parseDouble(a[4]), pitch = Double.parseDouble(a[5]), R = k.w * 1.15, w = Math.toRadians(yaw), c = Math.toRadians(pitch);
                Shot.render(g, new int[]{0, 0, 0}, new int[]{v.sx, v.sy, v.sz}, new double[]{v.sx / 2.0 + Math.sin(w) * Math.cos(c) * R, v.g + 4 + Math.sin(c) * R, v.sz / 2.0 - Math.cos(w) * Math.cos(c) * R}, yaw, pitch, 55, 900, 620, new File(a[1]));
            }
            case "walk" -> { java.util.stream.IntStream.range(0, n(a[5])).parallel().forEach(k -> walk(a[1], n(a[2]), n(a[3]), n(a[4]), k * 31 + 3)); }
            // crono n tipo/ancho/fondo/plantas ... : media de procesador por edificio, tras una vuelta de calentamiento
            case "crono" -> {
                var cpu = java.lang.management.ManagementFactory.getThreadMXBean();
                double sum = 0;
                for (int k = 2; k < a.length; k++) {
                    String[] p = a[k].split("/"); boolean own = p.length > 1; long t = 0; int N = n(a[1]);
                    for (int i = -N / 2; i < N; i++) { if (i == 0) t = cpu.getCurrentThreadCpuTime(); Buildings.make(own ? p[0] : "pack:" + p[0], own ? n(p[1]) : 16, own ? n(p[2]) : 16, own ? n(p[3]) : 3, i + 100, .4, Theme.TEMPERATE).facing(net.minecraft.core.Direction.EAST); }
                    double ms = (cpu.getCurrentThreadCpuTime() - t) / 1e6 / N; sum += ms;
                    System.out.printf("DEV crono %s %.2f ms%n", a[k], ms);
                }
                System.out.printf("DEV crono media %.2f ms%n", sum / (a.length - 2));
            }
            case "mapa" -> Mapa.run(a);
            case "recinto" -> { for (int k = 0; k < n(a[1]); k++) System.out.println("DEV recinto " + k + " " + com.fallencities.build.Yard.clashes(k * 31 + 3)); }
            case "capa" -> { // capa tipo w d f semilla y...  (. alcanzado, o de pie sin alcanzar, H trepar, # macizo, S generador)
                Vox v = make(a[1], n(a[2]), n(a[3]), n(a[4]), n(a[5]), 0.05, Theme.DRY); boolean[] ok = Access.reach(v);
                for (int k = 6; k < a.length; k++) { int y = n(a[k]) + v.g; System.out.println("CAPA " + a[1] + " y" + a[k]);
                    for (int z = 0; z < v.sz; z++) { var b = new StringBuilder("CAPA "); for (int x = 0; x < v.sx; x++) { BlockState q = v.get(x, y, z); b.append(q != null && q.is(net.minecraft.world.level.block.Blocks.SPAWNER) ? 'S' : Access.ladder(v, x, y, z) ? ok[Access.at(v, x, y, z)] ? 'H' : 'h' : ok[Access.at(v, x, y, z)] ? '.' : Access.stand(v, x, y, z) ? 'o' : pass(v, x, y, z) ? ' ' : '#'); } System.out.println(b); } }
            }
            case "arregla" -> { Access.only = a.length > 3 ? java.util.Set.of(a[3].split(",")) : null; Access.zip(a[1], a[2]); }
            case "secretos", "minas", "mina", "refugio", "crater" -> Secret.run(s, a);
            case "pozo" -> Shaft.run(s.overworld(), a);
            case "red" -> { if (a.length > 1 && (a[1].equals("nuclear") || a[1].equals("troncal"))) World.run(s, a); else Vias.run(s.overworld(), a); }
            case "molino" -> Molino.run(s.overworld(), a);
            case "aero" -> Aero.run(s.overworld(), a);
            case "vehiculo" -> Flota.run(s.overworld(), a);
            case "monta" -> { // monta prefijo : construye cada edificio importado de ese paquete; fallos y tiempos
                int k = 0, bad = 0; long all = 0, worst = 0; String who = "";
                for (var it : Pack.items().values()) {
                    if (!it.name().startsWith(a[1])) continue;
                    long t = System.nanoTime(); Vox v = Buildings.make("pack:" + it.name(), it.width(), it.depth(), 1, 77, .4, Theme.TEMPERATE); t = System.nanoTime() - t;
                    k++; all += t; if (t > worst) { worst = t; who = it.name(); }
                    if (v.sy <= 1 || v.sx != it.width() || v.sz != it.depth()) { bad++; System.out.println("DEV mal " + it.name()); }
                }
                System.out.println("DEV monta " + a[1] + ": " + k + " edificios, " + bad + " fallos, media " + (k == 0 ? 0 : all / k / 1000000) + " ms, peor " + worst / 1000000 + " ms " + who);
            }
            case "packs" -> Files.writeString(Path.of(a[1]), String.join("\n", Pack.items().keySet()));
            default -> World.run(s, a);
        }
    }

    /** Además de los edificios, "refugio" y "mina0".."mina6" (piezas sueltas de la mina). */
    private static Vox make(String k, int w, int d, int f, long seed, double decay, Theme t) {
        if (k.equals("refugio")) return com.fallencities.build.Bunker.make(new com.fallencities.util.Rand(seed), new int[]{6, 26});
        if (k.startsWith("aero_")) return com.fallencities.build.Yard.piece(k.substring(5), seed, t);
        if (k.startsWith("mina")) return com.fallencities.build.Pit.piece(Integer.parseInt(k.substring(4)), new com.fallencities.util.Rand(seed));
        if (k.startsWith("base_")) { // base_puerta, base_torre o base_<sector>; plantas 2 = bombardeado
            String q = k.substring(5);
            return q.equals("puerta") ? com.fallencities.build.Military.gate(seed, t) : q.equals("torre") ? com.fallencities.build.Military.tower(seed, t) : com.fallencities.build.Military.sector(com.fallencities.build.Military.Sector.valueOf(q), f == 2, seed, t);
        }
        if (k.equals("petrolera")) return com.fallencities.build.OilRig.make(seed, t);
        return Buildings.make(k, w, d, f, seed, decay, t);
    }

    static boolean pass(Vox v, int x, int y, int z) {
        BlockState b = v.get(x, y, z);
        if (b == null || b.isAir() || Access.rail(b)) return true; // la barandilla es un panel fino: solo cierra el lado que tiene puesto
        if (b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || b.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock || b.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock || b.is(net.minecraft.tags.BlockTags.CLIMBABLE) || !b.getFluidState().isEmpty()) return true;
        var s = b.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
        return s.isEmpty() || s.max(net.minecraft.core.Direction.Axis.Y) < .3;
    }

    static boolean ladder(Vox v, int x, int y, int z) { BlockState b = v.get(x, y, z); return b != null && b.is(net.minecraft.tags.BlockTags.CLIMBABLE); }

    static void walk(String type, int w, int d, int f, long seed) {
        Vox v = Buildings.make(type, w, d, f, seed, 0.05, Theme.DRY);
        int W = v.sx + 2, D = v.sz + 2;
        boolean[] ok = Access.reach(v);
        // plantas: capas con suelo pisable bajo techo, medidas frente a la capa más amplia y no frente a la parcela
        StringBuilder sb = new StringBuilder();
        int floors = 0, bad = 0, all = 0, in = 0, most = 0;
        int[] can = new int[v.sy], got = new int[v.sy];
        for (int y = 1; y < v.sy - 2; y++) {
            for (int x = 0; x < v.sx; x++) for (int z = 0; z < v.sz; z++) {
                if (!pass(v, x, y, z) || !pass(v, x, y + 1, z) || !v.solid(x, y - 1, z)) continue;
                boolean roof = false;
                for (int k = 2; k < 26 && !roof; k++) roof = v.solid(x, y + k, z);
                if (!roof) continue;
                can[y]++; if (ok[(y * D + z + 1) * W + x + 1]) got[y]++;
            }
            all += can[y]; in += got[y]; most = Math.max(most, can[y]);
        }
        for (int y = 1; y < v.sy - 2; y++) {
            if (can[y] < Math.max(12, most / 4)) continue;
            floors++;
            if (got[y] < can[y] * .4) { bad++; sb.append(" y").append(y - v.g).append(':').append(got[y]).append('/').append(can[y]); }
        }
        System.out.println("WALK " + (floors == 0 ? "SIN MEDIR " : bad == 0 ? "bien " : "MAL  ") + type + " " + v.sx + "x" + v.sz + " s" + seed + " plantas " + floors + " accesible " + (all == 0 ? 0 : 100 * in / all) + "%" + sb);
    }

    static int n(String s) { return Integer.parseInt(s); }
}
