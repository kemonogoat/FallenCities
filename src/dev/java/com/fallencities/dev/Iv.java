package com.fallencities.dev;

import com.fallencities.gen.IVGen;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * Vehículos de Immersive Vehicles cargados. iv cuenta [nombre] : cuántos hay, de qué, inclinación, apoyo, choques y lo que se han movido desde la
 * cuenta anterior. iv corta : la misma sin lista. iv plano salida [px] : cada vehículo visto desde arriba con sus cajas de choque; iv zona salida x z
 * lado : lo mismo de un cuadrado. iv ve salida n [dist] : vista 3D de los bloques alrededor del vehículo n (él no se dibuja; iv marca le pone lana
 * encima). iv fuerza : mantiene en marcha los chunks generados y despiertos sus vehículos. iv duerme : los deja dormirse, como si no hubiera nadie cerca. iv suelta : los deja descargar. iv cargados : cuántos hay. iv quita : los borra, para medir lo que cuestan. iv bloques : señales y objetos en lo generado.
 * iv lotes [n] : genera gasolineras, aparcamientos, comisarías, parques de bomberos, hospitales, centros comerciales y estadios de la ciudad elegida.
 */
final class Iv {
    private record Seen(String name, double x, double y, double z, double yaw, Object v) {}

    private static final List<Seen> LAST = new ArrayList<>();
    private static final Map<UUID, double[]> BEFORE = new HashMap<>();
    private static final Map<UUID, Double> LAST_Y = new HashMap<>();

    static Object field(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { } catch (Exception e) { throw new RuntimeException(e); }
        return null;
    }

    private static double num(Object o, String name) { return ((Number) field(o, name)).doubleValue(); }

    /** {x0, y0, z0, x1, y1, z1} de una caja de IV. */
    private static AABB aabb(Object box) {
        Object c = field(box, "globalCenter");
        double x = num(c, "x"), y = num(c, "y"), z = num(c, "z"), w = num(box, "widthRadius"), h = num(box, "heightRadius"), d = num(box, "depthRadius");
        return new AABB(x - w, y - h, z - d, x + w, y + h, z + d);
    }

    private static List<AABB> solid(Object v) { List<AABB> l = new ArrayList<>(); for (Object b : (Collection<?>) field(v, "allBlockCollisionBoxes")) l.add(aabb(b)); return l; }

    private static List<AABB> all(Object v) { List<AABB> l = new ArrayList<>(); for (Object b : (Collection<?>) field(v, "allCollisionBoxes")) l.add(aabb(b)); return l; }

    private static List<AABB> wheels(Object v) {
        List<AABB> l = new ArrayList<>();
        for (Object p : (List<?>) field(v, "allParts")) if (p.getClass().getSimpleName().equals("PartGroundDevice") && !Boolean.TRUE.equals(field(field(p, "placementDefinition"), "isSpare"))) l.add(aabb(field(p, "boundingBox")));
        return l;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void run(ServerLevel l, com.fallencities.plan.WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "ve" -> {
                int n = Integer.parseInt(a[3]);
                if (n >= LAST.size()) return;
                Seen v = LAST.get(n);
                double d = a.length > 4 ? Double.parseDouble(a[4]) : 14;
                World.shotAt(l, a[2], v.x - d * .6, v.y + d * .55, v.z - d * .6, -45, 33, 70, p);
            }
            case "duerme" -> { com.fallencities.IVIdle.awake = false; System.out.println("DEV iv: pueden dormirse"); }
            case "fuerza" -> { com.fallencities.IVIdle.awake = true; for (long c : World.C.keySet().stream().mapToLong(Long::longValue).toArray()) { var q = World.C.get(c).getPos(); l.setChunkForced(q.x, q.z, true); } }
            case "suelta" -> {
                com.fallencities.IVIdle.awake = false;
                for (long c : l.getForcedChunks().toLongArray()) l.setChunkForced(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), false);
                // también lo que sujeta «gen»
                Object dm = field(l.getChunkSource(), "distanceManager");
                int n = 0;
                Map<Long, Collection<?>> held = new HashMap<>();
                for (var e : ((Map<Long, Collection<?>>) (Map) field(dm, "tickets")).entrySet()) held.put(e.getKey(), new ArrayList<>(e.getValue()));
                for (var e : held.entrySet()) for (Object t : e.getValue()) {
                    var k = (net.minecraft.server.level.Ticket<?>) t;
                    if (k.getType() == net.minecraft.server.level.TicketType.START) { l.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.START, new net.minecraft.world.level.ChunkPos(e.getKey()), 33 - k.getTicketLevel(), net.minecraft.util.Unit.INSTANCE); n++; }
                }
                System.out.println("DEV iv: chunks sueltos, " + n + " reservas de gen retiradas");
                Map<String, Integer> left = new TreeMap<>();
                for (var e : ((Map<Long, Collection<?>>) (Map) field(dm, "tickets")).entrySet()) for (Object t : e.getValue()) left.merge(((net.minecraft.server.level.Ticket<?>) t).getType() + "/" + ((net.minecraft.server.level.Ticket<?>) t).getTicketLevel(), 1, Integer::sum);
                System.out.println("DEV iv reservas que quedan " + left);
            }
            case "cargados" -> System.out.println("DEV iv chunks cargados " + l.getChunkSource().getLoadedChunksCount() + ", vehículos " + ours(l).size() + ", dormidos por ahora " + com.fallencities.IVIdle.slept);
            case "quita" -> { int n = 0; for (Entity e : ours(l)) { e.discard(); n++; } System.out.println("DEV iv quitados " + n); }
            case "marca" -> { for (Seen v : LAST) {
                double t = Math.toRadians(v.yaw);
                for (int k = -2; k <= 2; k++) l.setBlock(BlockPos.containing(v.x + Math.sin(t) * k, v.y + 1, v.z + Math.cos(t) * k), (k == 2 ? net.minecraft.world.level.block.Blocks.RED_WOOL : net.minecraft.world.level.block.Blocks.YELLOW_WOOL).defaultBlockState(), 2);
            } }
            case "plano" -> sheet(l, a[2], a.length > 3 ? Integer.parseInt(a[3]) : 10);
            case "zona" -> {
                int side = Integer.parseInt(a[5]), px = Math.max(3, 1600 / side), x = World.co(a[3], World.city == null ? 0 : World.city.cx) - side / 2, z = World.co(a[4], World.city == null ? 0 : World.city.cz) - side / 2;
                var im = new java.awt.image.BufferedImage(side * px, side * px, 1); var g = im.createGraphics();
                tile(l, g, 0, 0, px, x, z, side, Integer.MIN_VALUE, "");
                javax.imageio.ImageIO.write(im, "png", new java.io.File(a[2]));
            }
            case "bloques" -> blocks();
            case "lotes" -> { // los de la ciudad elegida y sus carreteras: hasta n de cada, y los centros comerciales y estadios
                int n = a.length > 2 ? Integer.parseInt(a[2]) : 3; var city = World.city;
                Map<String, Integer> got = new TreeMap<>();
                List<com.fallencities.plan.Lot> lots = new ArrayList<>(city.lots);
                for (var q : p.roadsNear(city.cx, city.cz, 1500)) lots.addAll(q.lots);
                for (var q : lots) if (List.of("gas", "parking", "police", "fire", "hospital").contains(q.type) && got.merge(q.type, 1, Integer::sum) <= n) area(l, q.x0 - 14, q.z0 - 14, q.x1 + 14, q.z1 + 14);
                for (var b : city.bigs) if (b.type == com.fallencities.Struct.MALL || b.type == com.fallencities.Struct.STADIUM) { got.merge(b.type.name(), 1, Integer::sum); area(l, b.x0, b.z0, b.x1, b.z1); }
                System.out.println("DEV iv lotes " + got + " (como mucho " + n + " generados de cada), " + World.C.size() + " chunks");
            }
            default -> count(l, a.length > 2 ? a[2] : "", a[1].equals("cuenta"));
        }
    }

    private static void area(ServerLevel l, int x0, int z0, int x1, int z1) {
        for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) World.C.put(com.fallencities.util.Memo.key(x, z), l.getChunk(x, z));
    }

    private static List<Entity> ours(ServerLevel l) {
        List<Entity> all = new ArrayList<>();
        for (Entity e : l.getAllEntities()) if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("mts:builder_existing")) all.add(e);
        all.sort(Comparator.<Entity>comparingDouble(e -> e.getX()).thenComparingDouble(e -> e.getZ()));
        return all;
    }

    private static void count(ServerLevel l, String name, boolean list) throws Exception {
        Map<String, Integer> kinds = new TreeMap<>();
        Map<UUID, double[]> now = new HashMap<>();
        int empty = 0, parts = 0, ticking = 0, n = 0, tilted = 0, moved = 0, air = 0, hit = 0, over = 0, moving = 0, fresh = 0;
        List<List<AABB>> boxes = new ArrayList<>();
        LAST.clear();
        StringBuilder out = new StringBuilder();
        for (Entity e : ours(l)) {
            n++;
            if (l.isPositionEntityTicking(e.blockPosition())) ticking++;
            Object v = field(e, "entity");
            if (v == null) { empty++; now.put(e.getUUID(), new double[]{e.getX(), e.getY(), e.getZ()}); continue; }
            Object def = field(v, "definition"), pos = field(v, "position"), rot = field(v, "orientation"), ang = rot.getClass().getMethod("convertToAngles").invoke(rot), mo = field(v, "motion");
            String id = field(def, "packID") + ":" + field(def, "systemName");
            kinds.merge(id, 1, Integer::sum);
            int np = ((List<?>) field(v, "allParts")).size();
            parts += np;
            double x = num(pos, "x"), y = num(pos, "y"), z = num(pos, "z"), pitch = num(ang, "x"), yaw = num(ang, "y"), roll = num(ang, "z"), speed = Math.sqrt(sq(num(mo, "x")) + sq(num(mo, "y")) + sq(num(mo, "z")));
            LAST.add(new Seen(id, x, y, z, yaw, v));
            now.put(e.getUUID(), new double[]{x, y, z});
            StringBuilder bad = new StringBuilder();
            if (Math.abs(pitch) > 14 || Math.abs(roll) > 14) { tilted++; bad.append(" INCLINADO"); }
            if (speed > .02) { moving++; bad.append(" SE MUEVE"); }
            // separación de cada rueda con el suelo
            double lo = 9, hi = -9;
            for (AABB w : wheels(v)) {
                double g = -9;
                for (var s : l.getBlockCollisions(null, new AABB(w.minX, w.minY - 3, w.minZ, w.maxX, w.minY + .6, w.maxZ))) g = Math.max(g, s.max(net.minecraft.core.Direction.Axis.Y));
                lo = Math.min(lo, w.minY - g); hi = Math.max(hi, w.minY - g);
            }
            if (lo > .25 && lo < 9) { air++; bad.append(" EN EL AIRE"); }
            // cajas de choque metidas más de 0,2 en un bloque
            Set<String> in = new TreeSet<>();
            for (AABB b : solid(v)) for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ), BlockPos.containing(b.maxX, b.maxY, b.maxZ))) {
                var st = l.getBlockState(q);
                for (AABB s : st.getCollisionShape(l, q).toAabbs()) if (s.move(q).intersects(b.deflate(Math.min(.2, b.getXsize() / 3)))) in.add(BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath() + "@" + q.toShortString().replace(" ", ""));
            }
            if (!in.isEmpty()) { hit++; bad.append(" CHOCA ").append(in.size() > 5 ? new ArrayList<>(in).subList(0, 5) + "…" + in.size() : in); }
            List<AABB> mine = all(v);
            for (int k = 0; k < boxes.size(); k++) { final List<AABB> o = boxes.get(k); if (mine.stream().anyMatch(b -> o.stream().anyMatch(q -> q.intersects(b.deflate(.1))))) { over++; bad.append(" ENCIMA DEL ").append(k); } }
            boxes.add(mine);
            double[] was = BEFORE.get(e.getUUID());
            double far = was == null ? -1 : Math.sqrt(sq(was[0] - x) + sq(was[1] - y) + sq(was[2] - z));
            if (was == null) fresh++; else if (far > .3) { moved++; bad.append(String.format(Locale.ROOT, " DESPLAZADO %.2f", far)); }
            if (bad.length() > 0 && name.startsWith("caida")) for (int dx = -1; dx <= 1; dx++) { bad.append(" |"); for (int dy = 1; dy >= -3; dy--) bad.append(' ').append(BuiltInRegistries.BLOCK.getKey(l.getBlockState(BlockPos.containing(e.getX() + dx * 2, LAST_Y.computeIfAbsent(e.getUUID(), k -> y) - .8 + dy, e.getZ())).getBlock()).getPath()); }
            LAST_Y.putIfAbsent(e.getUUID(), y);
            out.append(String.format(Locale.ROOT, "DEV iv %d %s en %.1f %.2f %.1f giro %.0f incl %.1f/%.1f piezas %d ruedas %d a %.2f..%.2f%s%n", LAST.size() - 1, id, x, y, z, yaw, pitch, roll, np, wheels(v).size(), lo, hi, bad));
        }
        int gone = 0; for (UUID u : BEFORE.keySet()) if (!now.containsKey(u)) gone++;
        System.out.println("DEV iv cuenta " + name + ": " + n + " entidades (" + ticking + " en chunks activos, " + empty + " sin montar), " + parts + " piezas; inclinados " + tilted + ", en el aire " + air + ", chocan " + hit + ", encima de otro " + over + ", en marcha " + moving
                + "; frente a la cuenta anterior (" + BEFORE.size() + "): faltan " + gone + ", nuevos " + fresh + ", desplazados " + moved + "; puestos al generar " + IVGen.PLACED.sum() + " en " + IVGen.NANOS.sum() / 1000000 + " ms");
        System.out.println("DEV iv clases " + kinds);
        if (!IVGen.reasons().equals("{}")) System.out.println("DEV iv razones " + IVGen.reasons());
        if (list) System.out.print(out);
        else for (String s : out.toString().split("\n")) if (s.matches(".*(INCLINADO|AIRE|CHOCA|ENCIMA|MUEVE|DESPLAZADO).*")) System.out.println(s);
        if (n > 0) { BEFORE.clear(); BEFORE.putAll(now); }
    }

    private static double sq(double d) { return d * d; }

    /** Una casilla de 20 x 20 por vehículo de la última cuenta. */
    private static void sheet(ServerLevel l, String file, int px) throws Exception {
        int n = LAST.size(), side = 20, cols = Math.max(1, (int) Math.ceil(Math.sqrt(n))), rows = Math.max(1, (n + cols - 1) / cols), gap = 3;
        var im = new java.awt.image.BufferedImage(cols * (side * px + gap), rows * (side * px + gap), 1); var g = im.createGraphics();
        for (int i = 0; i < n; i++) { Seen v = LAST.get(i); tile(l, g, i % cols * (side * px + gap), i / cols * (side * px + gap), px, (int) Math.floor(v.x) - side / 2, (int) Math.floor(v.z) - side / 2, side, (int) Math.floor(v.y), i + " " + v.name.replaceAll(".*:", "")); }
        javax.imageio.ImageIO.write(im, "png", new java.io.File(file));
    }

    /** Suelo por su color, lo que estorba a la altura del vehículo con aspa, cajas de choque en rojo, ruedas en azul y proa en amarillo. y = cota, o MIN_VALUE para la superficie. */
    private static void tile(ServerLevel l, java.awt.Graphics2D g, int ox, int oy, int px, int x0, int z0, int side, int y, String title) {
        var clip = g.getClip(); g.setClip(ox, oy, side * px, side * px);
        for (int i = 0; i < side; i++) for (int j = 0; j < side; j++) {
            int x = x0 + i, z = z0 + j;
            if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) { g.setColor(java.awt.Color.BLACK); g.fillRect(ox + i * px, oy + j * px, px, px); continue; }
            int h = y == Integer.MIN_VALUE ? l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) - 1 : y + 2;
            boolean high = false;
            BlockPos q = new BlockPos(x, h, z);
            for (; h > -64; h--) { q = new BlockPos(x, h, z); var s = l.getBlockState(q); if (s.isAir()) continue; if (y != Integer.MIN_VALUE && h >= y && !s.getCollisionShape(l, q).isEmpty()) high = true; if (s.getMapColor(l, q) != net.minecraft.world.level.material.MapColor.NONE) break; }
            g.setColor(new java.awt.Color(l.getBlockState(q).getMapColor(l, q).col)); g.fillRect(ox + i * px, oy + j * px, px, px);
            if (high) { g.setColor(java.awt.Color.BLACK); g.drawLine(ox + i * px, oy + j * px, ox + i * px + px - 1, oy + j * px + px - 1); g.drawLine(ox + i * px + px - 1, oy + j * px, ox + i * px, oy + j * px + px - 1); }
        }
        for (Seen v : LAST) {
            if (v.x < x0 - 12 || v.z < z0 - 12 || v.x > x0 + side + 12 || v.z > z0 + side + 12 || y != Integer.MIN_VALUE && Math.abs(v.y - y) > 6) continue;
            for (AABB b : all(v.v)) box(g, ox, oy, px, x0, z0, b, new java.awt.Color(255, 40, 40, 90));
            for (AABB b : wheels(v.v)) box(g, ox, oy, px, x0, z0, b, new java.awt.Color(40, 80, 255, 190));
            double t = Math.toRadians(v.yaw); int cx = ox + (int) ((v.x - x0) * px), cz = oy + (int) ((v.z - z0) * px);
            g.setColor(java.awt.Color.YELLOW); g.drawLine(cx, cz, cx + (int) (Math.sin(t) * 3 * px), cz + (int) (Math.cos(t) * 3 * px));
        }
        g.setColor(java.awt.Color.BLACK); g.drawString(title, ox + 4, oy + 13); g.setColor(java.awt.Color.WHITE); g.drawString(title, ox + 3, oy + 12);
        g.setClip(clip);
    }

    private static void box(java.awt.Graphics2D g, int ox, int oy, int px, int x0, int z0, AABB b, java.awt.Color c) {
        int x = ox + (int) ((b.minX - x0) * px), z = oy + (int) ((b.minZ - z0) * px), w = Math.max(1, (int) (b.getXsize() * px)), d = Math.max(1, (int) (b.getZsize() * px));
        g.setColor(c); g.fillRect(x, z, w, d); g.setColor(c.darker()); g.drawRect(x, z, w, d);
    }

    /** Señales, postes y objetos en los chunks de «gen», si sus datos siguen ahí y si alguno flota. */
    private static void blocks() {
        Map<String, Integer> what = new TreeMap<>(); int n = 0, bare = 0, air = 0;
        for (var c : World.C.values()) for (var be : c.getBlockEntities().values()) {
            String id = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).toString();
            if (!id.startsWith("mts:")) continue;
            n++;
            var t = be.saveWithoutMetadata(c.getLevel().registryAccess());
            if (t.getString("systemName").isEmpty()) bare++;
            else { what.merge(t.getString("systemName"), 1, Integer::sum); for (String f : new String[]{"NORTH", "EAST", "SOUTH", "WEST"}) if (t.contains(f)) what.merge(t.getCompound(f).getString("systemName"), 1, Integer::sum); }
            if (c.getBlockState(be.getBlockPos().below()).isAir()) { air++; System.out.println("DEV iv bloque en el aire " + id + " " + be.getBlockPos().toShortString()); }
        }
        System.out.println("DEV iv bloques " + n + " en " + World.C.size() + " chunks, sin datos " + bare + ", en el aire " + air + ": " + what);
    }
}
