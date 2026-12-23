package com.fallencities.dev;

import com.fallencities.plan.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Juego de verdad fuera de pantalla: -Dfc.client=guion. Crea un mundo, sigue el guion y saca capturas. */
@EventBusSubscriber(modid = "fallencities", value = Dist.CLIENT)
public final class Client {
    private static final String F = System.getProperty("fc.client");
    private static List<String> q;
    private static int t, wait, i;
    private static boolean started;
    private static volatile boolean busy;

    private static Minecraft mc() { return Minecraft.getInstance(); }

    static void log(String s) { System.out.println("DEV " + s); }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post e) {
        if (F == null) return;
        t++;
        if (!started && mc().screen instanceof TitleScreen && t > 20) {
            started = true; mc().smartCull = false;
            mc().options.renderDistance().set(Integer.getInteger("fc.rd", 9));
            mc().options.pauseOnLostFocus = false;
            mc().createWorldOpenFlows().createFreshLevel("prueba", new LevelSettings("prueba", GameType.CREATIVE, false, net.minecraft.world.Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new net.minecraft.world.level.levelgen.WorldOptions(20261222L, true, false), r -> r.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).value().createWorldDimensions(), mc().screen);
            return;
        }
        if (mc().player == null || mc().level == null || busy) return;
        if (mc().screen != null && !(mc().screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen)) mc().setScreen(null);
        if (wait-- > 0) return;
        wait = 0;
        try {
            if (q == null) { q = Files.readAllLines(Path.of(F)); wait = 40; return; }
            if (i >= q.size()) { log("FIN"); F_stop(); return; }
            String l = q.get(i++).trim();
            if (!l.isEmpty()) run(l);
        } catch (Throwable x) { x.printStackTrace(); log("fallo al " + x); }
    }

    private static void F_stop() { Runtime.getRuntime().halt(0); }

    private static double c(String s, double base) { return s.startsWith("c") ? base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0) : Double.parseDouble(s); }

    private static void run(String line) throws Exception {
        String[] a = line.split(" ");
        ServerLevel l = mc().getSingleplayerServer().overworld();
        switch (a[0]) {
            case "wait" -> wait = Integer.parseInt(a[1]);
            case "hud" -> mc().options.hideGui = a[1].equals("0");
            case "holes" -> { // compara bloques de servidor y cliente alrededor, y secciones sin dibujar
                BlockPos o = mc().player.blockPosition(); int bad = 0, no = 0, tot = 0;
                for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++) { int cx = o.getX() + x, cz = o.getZ() + z;
                    if (!mc().level.hasChunk(cx >> 4, cz >> 4)) { no++; continue; }
                    for (int y = -20; y <= 6; y++) { var q = new BlockPos(cx, o.getY() + y, cz); tot++; if (mc().level.getBlockState(q) != ((net.minecraft.world.level.chunk.LevelChunk) l.getChunkSource().getChunkForLighting(cx >> 4, cz >> 4)).getBlockState(q)) bad++; } }
                log("distintos " + bad + " de " + tot + ", columnas sin chunk " + no + "; " + mc().levelRenderer.getSectionStatistics() + " todo compilado " + mc().levelRenderer.hasRenderedAllSections());
            }
            case "chunks" -> { // qué chunks de la zona visible tiene el cliente y en qué estado están los que faltan
                int rd = mc().options.getEffectiveRenderDistance(); var c0 = mc().player.chunkPosition(); int have = 0, miss = 0; Map<String, Integer> st = new TreeMap<>();
                StringBuilder sb = new StringBuilder();
                for (int z = -rd; z <= rd; z++) { for (int x = -rd; x <= rd; x++) {
                    boolean h = mc().level.hasChunk(c0.x + x, c0.z + z); sb.append(h ? '#' : '.'); if (h) { have++; continue; } if (x * x + z * z > rd * rd) continue; miss++;
                    var ch = l.getChunkSource().getChunkForLighting(c0.x + x, c0.z + z);
                    st.merge(ch == null ? "nada" : ch instanceof net.minecraft.world.level.chunk.LevelChunk ? "completo" : ((net.minecraft.world.level.chunk.ChunkAccess) ch).getPersistedStatus().toString(), 1, Integer::sum); } sb.append('\n'); }
                log("vista " + rd + " (servidor " + l.getServer().getPlayerList().getViewDistance() + "), cliente tiene " + have + ", faltan " + miss + " " + st + "; " + mc().levelRenderer.getSectionStatistics() + " todo dibujado " + mc().levelRenderer.hasRenderedAllSections() + "\n" + sb);
            }
            case "mide" -> { // mide n : coste de preparar los vertices de todos los cables a la vista, n veces
                int n = Integer.parseInt(a[1]), be = 0, links = 0; var d = mc().getBlockEntityRenderDispatcher(); var fr = mc().levelRenderer.getFrustum(); var cam = mc().gameRenderer.getMainCamera().getPosition();
                List<com.fallencities.cable.ConnectorEntity> ls = new ArrayList<>(); int rd = mc().options.getEffectiveRenderDistance(); var c0 = mc().player.chunkPosition();
                for (int x = -rd; x <= rd; x++) for (int z = -rd; z <= rd; z++) if (mc().level.hasChunk(c0.x + x, c0.z + z)) for (var o : mc().level.getChunk(c0.x + x, c0.z + z).getBlockEntities().values()) if (o instanceof com.fallencities.cable.ConnectorEntity k) { be++; var r = d.getRenderer(k); if (r.shouldRender(k, cam) && fr.isVisible(r.getRenderBoundingBox(k))) { ls.add(k); links += k.links.size(); } }
                long best = Long.MAX_VALUE, sum = 0; int vert = 0;
                try (var bb = new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 20)) { for (int j = 0; j < n; j++) {
                    int[] v = {0}; var b = new com.mojang.blaze3d.vertex.BufferBuilder(bb, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY); var ps = new com.mojang.blaze3d.vertex.PoseStack();
                    long t0 = System.nanoTime(); for (var k : ls) d.getRenderer(k).render(k, j / (float) n, ps, q -> b, 0, 0); long e = System.nanoTime() - t0; best = Math.min(best, e); if (j >= n / 2) sum += e;
                    var m = b.build(); if (m != null) { vert = m.drawState().vertexCount(); m.close(); } } }
                log(String.format(Locale.ROOT, "conectores %d, a la vista %d con %d extremos; %d vertices; %.3f ms de media, %.3f el mejor", be, ls.size(), links, vert, sum / (n - n / 2) / 1e6, best / 1e6));
            }
            case "cuadros" -> { frames = Integer.parseInt(a[1]); fn = 0; fsum = 0; wait = 0; busy = true; }
            case "usa" -> { // usa atacar|usar : pulsa la tecla mirando a donde se mire
                var k = a[1].equals("atacar") ? mc().options.keyAttack : mc().options.keyUse; net.minecraft.client.KeyMapping.click(k.getKey()); }
            case "iris" -> { var c = Class.forName("net.irisshaders.iris.api.v0.IrisApi"); Object o = c.getMethod("getInstance").invoke(null), g = c.getMethod("getConfig").invoke(o); Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig").getMethod("setShadersEnabledAndApply", boolean.class).invoke(g, a[1].equals("on")); wait = 40; }
            case "redraw" -> mc().levelRenderer.allChanged();
            case "shot" -> {
                net.minecraft.client.Screenshot.takeScreenshot(mc().getMainRenderTarget()).writeToFile(new File(a[1]));
                log("captura " + a[1] + " fps " + mc().getFps() + " en " + mc().player.blockPosition().toShortString());
            }
            case "cmd" -> { String s = line.substring(4); mc().getSingleplayerServer().execute(() -> mc().getSingleplayerServer().getCommands().performPrefixedCommand(l.getServer().getPlayerList().getPlayers().get(0).createCommandSourceStack().withPermission(4), s)); wait = 2; }
            default -> { busy = true; mc().getSingleplayerServer().execute(() -> { try { server(a, l); } catch (Throwable x) { x.printStackTrace(); log("fallo al " + line + " " + x); } busy = false; }); }
        }
    }

    private static int frames, fn; private static long fsum, f0;

    @SubscribeEvent static void f0(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) { f0 = System.nanoTime(); }

    @SubscribeEvent static void f1(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) { if (frames <= 0) return; fsum += System.nanoTime() - f0; fn++; if (--frames == 0) { log(String.format(Locale.ROOT, "%.3f ms por cuadro en %d cuadros", fsum / 1e6 / fn, fn)); busy = false; } }

    private static City city;

    private static void server(String[] a, ServerLevel l) throws Exception {
        ServerPlayer p = l.getServer().getPlayerList().getPlayers().get(0);
        WorldPlan w = WorldPlan.of(l);
        if (city == null && w.nearest(p.getBlockX(), p.getBlockZ(), 6) != null) { Site s = w.nearest(p.getBlockX(), p.getBlockZ(), 6); city = w.cityAt(s); }
        City k = city;
        switch (a[0]) {
            case "at" -> { // at x y z yaw pitch ; c = centro, y ~N sobre la calle
                double x = c(a[1], k.cx), z = c(a[3], k.cz), y = a[2].startsWith("~") ? k.surf((int) x, (int) z) + Double.parseDouble(a[2].substring(1)) : Double.parseDouble(a[2]);
                p.getAbilities().flying = true; p.onUpdateAbilities();
                p.teleportTo(l, x + .5, y, z + .5, Float.parseFloat(a[4]), Float.parseFloat(a[5]));
            }
            case "city" -> { city = w.cityAt(w.nearest(Integer.parseInt(a[1]), Integer.parseInt(a[2]), 3)); log("ciudad " + city.name + " " + city.cx + " " + city.cz); }
            case "lot" -> { // lot tipo dx dy dz yaw pitch, desde el centro de la primera parcela de ese tipo
                for (Lot o : city.lots) if (o.type.equals(a[1])) {
                    p.getAbilities().flying = true; p.onUpdateAbilities();
                    int x = (o.x0 + o.x1) / 2, z = (o.z0 + o.z1) / 2;
                    log("parcela " + o.type + " " + o.x0 + ".." + o.x1 + " " + o.z0 + ".." + o.z1 + " y " + o.level);
                    p.teleportTo(l, x + .5 + Double.parseDouble(a[2]), o.level + Double.parseDouble(a[3]), z + .5 + Double.parseDouble(a[4]), Float.parseFloat(a[5]), Float.parseFloat(a[6]));
                    break;
                }
            }
            case "prop" -> { // prop prefijo k dx dy dz yaw pitch : junto al objeto k de ese tipo más cercano al centro
                var ps = city.props.stream().filter(o -> o.type().startsWith(a[1])).sorted(java.util.Comparator.comparingDouble(o -> Math.hypot(o.x() - city.cx, o.z() - city.cz))).toList();
                Map<String, Integer> n = new TreeMap<>(); for (var o : ps) n.merge(o.type(), 1, Integer::sum);
                var o = ps.get(Integer.parseInt(a[2])); log("objetos " + ps.size() + " de " + city.props.size() + " " + n + "; voy a " + o);
                p.getAbilities().flying = true; p.onUpdateAbilities();
                p.teleportTo(l, o.x() + o.w() / 2.0 + Double.parseDouble(a[3]), o.y() + Double.parseDouble(a[4]), o.z() + o.d() / 2.0 + Double.parseDouble(a[5]), Float.parseFloat(a[6]), Float.parseFloat(a[7]));
            }
            case "info" -> {
                int mobs = l.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, p.getBoundingBox().inflate(64)).size();
                long used = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20;
                log(String.format("mobs cerca %d, tick %.1f ms, memoria %d MB, cola de chunks %d", mobs, l.getServer().getAverageTickTimeNanos() / 1e6, used, l.getChunkSource().getPendingTasksCount()));
            }
            case "tostation" -> { // tostation linea estacion
                Metro m = k.metro.get(Integer.parseInt(a[1])); var s = m.stations.get(Integer.parseInt(a[2]));
                int x = m.alongX ? s.u() : m.line, z = m.alongX ? m.line : s.u();
                log("estacion " + s.name() + " " + x + " " + m.y + " " + z);
                p.getAbilities().flying = true; p.onUpdateAbilities();
                p.teleportTo(l, x + .5, m.y + 2, z + .5, m.alongX ? 90 : 180, 5);
            }
            case "drive" -> { // mantiene W n ticks
                var trains = com.simibubi.create.Create.RAILWAYS.trains.values();
                log("trenes " + trains.size());
                for (var tr : trains) {
                    var en = tr.carriages.get(0).anyAvailableEntity();
                    if (en == null) { log("tren sin entidad"); continue; }
                    BlockPos ctl = null;
                    for (var b : en.getContraption().getBlocks().entrySet()) if (b.getValue().state().is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:controls")))) ctl = b.getKey();
                    if (ctl == null) { log("sin mandos"); continue; }
                    var at = en.toGlobalVector(net.minecraft.world.phys.Vec3.atCenterOf(ctl), 1);
                    p.teleportTo(l, at.x, at.y + 1, at.z, p.getYRot(), 0);
                    var from = en.position();
                    double mx = 0;
                    BlockPos cc = ctl;
                    en.startControlling(cc, p);
                    int n = Integer.parseInt(a[1]);
                    java.util.concurrent.atomic.AtomicInteger left = new java.util.concurrent.atomic.AtomicInteger(n);
                    DRIVE = () -> {
                        var g = en.toGlobalVector(net.minecraft.world.phys.Vec3.atCenterOf(cc), 1);
                        p.teleportTo(l, g.x, g.y + 1, g.z, p.getYRot(), 0);
                        en.control(cc, List.of(left.get() > n / 2 ? 0 : 1), p);
                        if (left.get() % 20 == 0) log(String.format("tren vel %.3f recorrido %.1f descarrilado %s", tr.speed, en.position().distanceTo(from), tr.derailed));
                        if (left.decrementAndGet() <= 0) DRIVE = null;
                    };
                    break;
                }
            }
            case "tocable" -> {
                Cable cb = w.cableNear(k.cx, k.cz);
                if (cb == null) { log("sin teleferico"); return; }
                int n = a[1].equals("top") ? cb.p.length - 1 : 0;
                log("cable " + Arrays.deepToString(cb.p));
                p.getAbilities().flying = true; p.onUpdateAbilities();
                int[] s = cb.p[n];
                p.teleportTo(l, s[0] + 9.5, s[2] + 9, s[1] + 9.5, 135, 25);
            }
            case "vuela" -> { p.getAbilities().flying = true; p.onUpdateAbilities(); }
            case "linea" -> { // linea MODELO k dx dy dz yaw pitch : junto al apoyo en pie k de ese modelo de las carreteras cercanas al origen
                Set<Road> rs = new LinkedHashSet<>(); int n = Integer.parseInt(a[2]);
                for (int gx = -1; gx <= 0; gx++) for (int gz = -1; gz <= 0; gz++) { Site o = w.siteAt(gx, gz); if (o != null) rs.addAll(w.roadsNear(o.cx() + o.R() + 200, o.cz(), 0)); }
                for (Road r : rs) if (r.power != null) for (var o : r.power.supports) if (o.model().name().equals(a[1]) && o.stands() && n-- == 0) {
                    log("apoyo " + o); p.getAbilities().flying = true; p.onUpdateAbilities();
                    p.teleportTo(l, o.x() + Double.parseDouble(a[3]), o.g() + Double.parseDouble(a[4]), o.z() + Double.parseDouble(a[5]), Float.parseFloat(a[6]), Float.parseFloat(a[7]));
                }
            }
            case "vientos" -> { // vientos dx dy dz yaw pitch : junto a la primera torre con vientos
                for (int gx = -4; gx <= 4; gx++) for (int gz = -4; gz <= 4; gz++) { Mast o = w.mastAt(gx, gz); if (o == null || o.kind != com.fallencities.build.Masts.Kind.GUYED) continue;
                    log("torre " + o.x() + " " + o.g() + " " + o.z() + " alto " + o.h()); p.getAbilities().flying = true; p.onUpdateAbilities();
                    p.teleportTo(l, o.x() + Double.parseDouble(a[1]), o.g() + Double.parseDouble(a[2]), o.z() + Double.parseDouble(a[3]), Float.parseFloat(a[4]), Float.parseFloat(a[5])); return; }
            }
            case "spin" -> { // velocidad de los transportadores cercanos
                int n = 0;
                BlockPos o = p.blockPosition();
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) { var ch = l.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
                    for (var be : ch.getBlockEntities().values()) if (be instanceof com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity cc) { n++; log("transportador " + be.getBlockPos().toShortString() + " vel " + cc.getSpeed() + " conexiones " + cc.connections); } else if (be instanceof com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity ww) log("rueda " + ww.getSpeed()); }
                log("transportadores " + n);
            }
            default -> log("orden desconocida " + a[0]);
        }
    }

    static volatile Runnable DRIVE;

    @SubscribeEvent
    static void server(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) { Runnable r = DRIVE; if (r != null) try { r.run(); } catch (Throwable x) { x.printStackTrace(); DRIVE = null; } }
}
