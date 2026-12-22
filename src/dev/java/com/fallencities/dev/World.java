package com.fallencities.dev;

import com.fallencities.plan.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Órdenes sobre el mundo real: plano, generación con tiempos y vistas. */
final class World {
    static final Map<Long, LevelChunk> C = new HashMap<>();
    static City city;

    /** Coordenada absoluta, o relativa al centro de la ciudad con c+N / c-N. */
    static int co(String s, int c) { return s.startsWith("c") ? c + (s.length() > 1 ? Integer.parseInt(s.substring(1).replace("+", "")) : 0) : Integer.parseInt(s); }

    static void run(MinecraftServer s, String[] a) throws Exception {
        ServerLevel l = s.overworld();
        WorldPlan p = WorldPlan.of(l);
        switch (a[0]) {
            case "big" -> { // la mayor ciudad de las celdas cercanas (opcional: clima)
                Site b = null;
                for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) { Site q = p.siteAt(i, j); if (q != null && (b == null || q.R() > b.R()) && (a.length < 2 || p.cityAt(q).theme.name().equals(a[1]))) b = q; }
                run(s, new String[]{"city", "" + b.cx(), "" + b.cz()});
            }
            case "city" -> { // city x z : elige la más cercana
                long t = System.nanoTime();
                Site q = p.nearest(Integer.parseInt(a[1]), Integer.parseInt(a[2]), 5);
                System.out.println("DEV sitio " + q + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                if (q == null) return;
                city = p.cityAt(q);
                Map<String, Integer> n = new TreeMap<>();
                for (Lot o : city.lots) n.merge(o.type, 1, Integer::sum);
                System.out.println("DEV " + city.name + " " + city.theme + " y=" + city.surf(city.cx, city.cz) + " " + n);
                System.out.println("DEV metro " + city.metro.size() + " viaducto " + (city.viaduct != null) + " objetos " + city.props.size());
                for (Metro m : city.metro) System.out.println("DEV linea x=" + m.alongX + " eje=" + m.line + " y=" + m.y + " " + m.stations);
                Cable c = p.cableNear(city.cx, city.cz);
                if (c != null) System.out.println("DEV cable " + Arrays.toString(c.p[0]) + " -> " + Arrays.toString(c.p[c.p.length - 1]));
            }
            case "map" -> { // map salida x z lado paso
                int cx = co(a[2], city == null ? 0 : city.cx), cz = co(a[3], city == null ? 0 : city.cz), S = Integer.parseInt(a[4]), st = Integer.parseInt(a[5]), N = S / st;
                BufferedImage im = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
                Map<Long, Cols> cc = new HashMap<>();
                for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
                    int x = cx - S / 2 + i * st, z = cz - S / 2 + j * st;
                    Cols q = cc.computeIfAbsent(com.fallencities.util.Memo.key(x >> 4, z >> 4), k -> p.cols(x >> 4, z >> 4));
                    int k = q.i(x, z), kd = q.kind[k];
                    double h = p.t.at(x, z), sh = Math.max(.35, Math.min(1.25, .75 + (h - p.t.at(x + 8, z + 8)) * .05));
                    int col = h < p.t.sea - 1 ? 0x3355aa : h > 130 ? 0xb0b0b0 : 0x6a9a50;
                    if (kd == Cols.LOT) { String ty = ((Lot) q.ref[k]).type; col = ty.equals("house") || ty.equals("cabin") ? 0xd9a066 : ty.equals("shop") ? 0xcc6655 : ty.equals("green") ? 0x88cc66 : List.of("office", "flats", "hotel", "office_hurt", "office_cut", "skeleton", "leaning").contains(ty) ? 0x7777dd : 0xeedd44; if (x == ((Lot) q.ref[k]).x0 || z == ((Lot) q.ref[k]).z0) col = 0x222222; }
                    else if (kd != 0) col = switch (kd) { case Cols.GREEN -> 0x44aa44; case Cols.WALK -> 0xbbbbbb; case Cols.BRIDGE -> 0xff44ff; case Cols.TUNNEL -> 0x00ffff; case Cols.ROAD -> new int[]{0x202020, 0x404040, 0x8a7a60, 0xa07040, 0xc09060}[q.aux[k] >> 20]; default -> 0x333333; };
                    int r = (int) Math.min(255, (col >> 16 & 255) * sh), g = (int) Math.min(255, (col >> 8 & 255) * sh), b = (int) Math.min(255, (col & 255) * sh);
                    im.setRGB(i, j, r << 16 | g << 8 | b);
                }
                ImageIO.write(im, "png", new File(a[1]));
            }
            case "wmap" -> { // wmap salida lado : relieve, ciudades y carreteras
                int S = Integer.parseInt(a[2]), st = 32, N = S / st, q = 3;
                BufferedImage im = new BufferedImage(N * q, N * q, BufferedImage.TYPE_INT_RGB);
                for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
                    int h = p.t.near(-S / 2 + i * st, -S / 2 + j * st), v = Math.max(0, Math.min(255, 60 + (h - 60) * 2));
                    int c = h < p.t.sea - 1 ? 0x3355aa : (v / 2 << 16) + (Math.min(255, 90 + v / 2) << 8) + v / 2;
                    for (int k = 0; k < q * q; k++) im.setRGB(i * q + k % q, j * q + k / q, c);
                }
                var gr = im.createGraphics(); double f = q / (double) st;
                Set<Road> rs = new HashSet<>();
                for (int gx = -S / 2 / p.spacing - 1; gx <= S / 2 / p.spacing; gx++) for (int gz = -S / 2 / p.spacing - 1; gz <= S / 2 / p.spacing; gz++) {
                    Site o = p.siteAt(gx, gz); if (o == null) continue;
                    gr.setColor(java.awt.Color.RED); int r = (int) (o.R() * f);
                    gr.drawOval((int) ((o.cx() + S / 2) * f) - r, (int) ((o.cz() + S / 2) * f) - r, 2 * r, 2 * r);
                    rs.addAll(p.roadsNear(o.cx(), o.cz(), 0));
                }
                for (Road r : rs) for (int i = 0; i < r.n; i += 4) { gr.setColor(r.mode[i] == City.BRIDGE ? java.awt.Color.MAGENTA : r.mode[i] == City.TUNNEL ? java.awt.Color.CYAN : r.quality[i] < 2 ? java.awt.Color.BLACK : java.awt.Color.ORANGE); gr.fillRect((int) ((r.x[i] + S / 2) * f) - 1, (int) ((r.z[i] + S / 2) * f) - 1, 3, 3); }
                ImageIO.write(im, "png", new File(a[1]));
            }
            case "gen" -> { // gen x z radio(chunks)
                int cx = co(a[1], city.cx) >> 4, cz = co(a[2], city.cz) >> 4, r = Integer.parseInt(a[3]), n = 0;
                long t = System.nanoTime();
                List<java.util.concurrent.CompletableFuture<?>> f = new ArrayList<>();
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) f.add(l.getChunkSource().getChunkFuture(cx + x, cz + z, ChunkStatus.FULL, true));
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) { C.put(com.fallencities.util.Memo.key(cx + x, cz + z), l.getChunk(cx + x, cz + z)); n++; }
                long d = (System.nanoTime() - t) / 1000000;
                System.out.println("DEV " + n + " chunks en " + d + " ms = " + d / n + " ms/chunk; memoria " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576 + " MB");
            }
            case "shot" -> { // shot salida x y z yaw pitch fov  (y con ~ = sobre el suelo)
                int x = co(a[2], city.cx), z = co(a[4], city.cz);
                double y = a[3].startsWith("~") ? Double.parseDouble(a[3].substring(1)) + (city != null && city.near(x, z, 0) ? city.surf(x, z) : p.t.at(x, z)) : Double.parseDouble(a[3]);
                shotAt(l, a[1], x + .5, y, z + .5, Double.parseDouble(a[5]), Double.parseDouble(a[6]), a.length > 7 ? Double.parseDouble(a[7]) : 70, p);
            }
            case "metro" -> { // metro salida linea estacion : tres vistas de la estación
                Metro m = city.metro.get(Integer.parseInt(a[2])); Metro.Station st = m.stations.get(Integer.parseInt(a[3]));
                int u = st.u();
                if (m.alongX) { run(s, new String[]{"gen", "" + u, "" + m.line, "2"}); shotAt(l, a[1] + "_a.png", u + 20, m.y + 5.5, m.line + 10, 90, 8, 80, p); shotAt(l, a[1] + "_b.png", u + 5, m.y + 5.2, m.line + 9, 130, 12, 85, p); shotAt(l, a[1] + "_c.png", u + 8, st.works() ? m.city.surf(u, m.line) + 9 : m.city.surf(u, m.line) + 9, m.line + 1, -40, 35, 80, p); }
                else { run(s, new String[]{"gen", "" + m.line, "" + u, "2"}); shotAt(l, a[1] + "_a.png", m.line + 10, m.y + 5.5, u + 20, 180, 8, 80, p); shotAt(l, a[1] + "_b.png", m.line + 9, m.y + 5.2, u + 5, 140, 12, 85, p); shotAt(l, a[1] + "_c.png", m.line + 1, m.city.surf(m.line, u) + 9, u + 8, -40, 35, 80, p); }
            }
            case "lot" -> { // lot salida tipo : edificio ya colocado
                for (Lot o : city.lots) if (o.type.equals(a[2])) { int x = (o.x0 + o.x1) / 2, z = (o.z0 + o.z1) / 2; run(s, new String[]{"gen", "" + x, "" + z, "3"}); shotAt(l, a[1], x - 28, o.level + 24, z - 28, -45, 30, 70, p); return; }
            }
            case "sewer" -> { int x = city.centerX(city.ix(city.cx)), z = city.centerZ(city.iz(city.cz)); run(s, new String[]{"gen", "" + x, "" + z, "2"}); shotAt(l, a[1], x + 2, city.nodeY(city.ix(x), city.iz(z)) - 10 + 2.7, z - 24, 5, 5, 85, p); }
            case "at" -> System.out.println("DEV bloque " + l.getBlockState(new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]))));
            default -> System.out.println("DEV orden desconocida " + a[0]);
        }
    }

    static void shotAt(ServerLevel l, String out, double x, double y, double z, double yaw, double pitch, double fov, WorldPlan p) throws Exception {
                int[] mn = {1 << 30, -64, 1 << 30}, mx = {-1 << 30, 320, -1 << 30};
                for (LevelChunk c : C.values()) { mn[0] = Math.min(mn[0], c.getPos().getMinBlockX()); mn[2] = Math.min(mn[2], c.getPos().getMinBlockZ()); mx[0] = Math.max(mx[0], c.getPos().getMaxBlockX() + 1); mx[2] = Math.max(mx[2], c.getPos().getMaxBlockZ() + 1); }
                int wx = (mx[0] - mn[0]) >> 4, wz = (mx[2] - mn[2]) >> 4;
                LevelChunk[] arr = new LevelChunk[wx * wz];
                for (LevelChunk c : C.values()) arr[((c.getPos().getMinBlockZ() - mn[2]) >> 4) * wx + ((c.getPos().getMinBlockX() - mn[0]) >> 4)] = c;
                int hiY = 0; for (LevelChunk c : C.values()) hiY = Math.max(hiY, c.getHighestSectionPosition() + 16);
                mx[1] = Math.min(320, hiY);
                Shot.Grid g = (bx, by, bz) -> {
                    if (bx < mn[0] || bz < mn[2] || bx >= mx[0] || bz >= mx[2] || by < -64 || by >= mx[1]) return null;
                    LevelChunk c = arr[((bz - mn[2]) >> 4) * wx + ((bx - mn[0]) >> 4)];
                    if (c == null) return null;
                    BlockState b = c.getSection(c.getSectionIndex(by)).getBlockState(bx & 15, by & 15, bz & 15);
                    return b.isAir() ? null : b;
                };
                Shot.render(g, mn, mx, new double[]{x, y, z}, yaw, pitch, fov, 900, 560, new File(out));
    }
}
