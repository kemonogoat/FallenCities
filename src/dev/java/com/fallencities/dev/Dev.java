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
        if (q == null || --wait > 0) return;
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
                Vox v = Buildings.make(a[2], n(a[3]), n(a[4]), n(a[5]), Long.parseLong(a[6]), Double.parseDouble(a[7]), Theme.valueOf(a[8]));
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
                Shot.render(g, new int[]{-6, 0, -6}, new int[]{v.sx + 6, v.sy, v.sz + 6}, eye, yaw, pitch, 50, 520, 440, new File(a[1]));
            }
            default -> World.run(s, a);
        }
    }

    static int n(String s) { return Integer.parseInt(s); }
}
