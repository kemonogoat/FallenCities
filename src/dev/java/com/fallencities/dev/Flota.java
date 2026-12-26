package com.fallencities.dev;

import com.fallencities.FCConfig;
import com.fallencities.Struct;
import com.fallencities.Vehicles;
import com.fallencities.gen.Bays;
import com.fallencities.plan.Prop;
import com.fallencities.plan.WorldPlan;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Vehículos uno a uno y en su sitio: catálogo, plazas de los recintos, huecos de las calles y barco. */
final class Flota {
    private record Wait(Vehicles.Spec s, BlockPos at) {}
    private static final List<Wait> WAIT = new ArrayList<>();

    static void run(ServerLevel l, String[] a) throws Exception {
        WorldPlan p = WorldPlan.of(l);
        switch (a[1]) {
            case "lista" -> { for (var s : Vehicles.all().values()) System.out.println("DEV vehiculo " + s.name() + " " + s.w() + "x" + s.h() + "x" + s.d() + " " + new TreeSet<>(s.kinds()) + (s.fixed() ? " fijo" : "") + (s.nose() == null ? "" : " morro " + s.nose()) + " altura " + s.lift() + ", " + s.tag().getList("blocks", 10).size() + " bloques"); }
            // antes de elegir ciudad o estructura: lo planeado ya no cambia. Solo en memoria
            case "siempre" -> { FCConfig.VEHICLE_RATE.set(a.length > 2 ? Double.parseDouble(a[2]) : 1); System.out.println("DEV vehiculo proporción " + FCConfig.VEHICLE_RATE.get()); }
            case "pon" -> { // vehiculo pon NOMBRE x y z : sobre una losa a esa altura
                Vehicles.Spec s = Vehicles.get(a[2].toLowerCase(Locale.ROOT));
                if (s == null) { System.out.println("DEV FALLO vehiculo " + a[2] + ": no está; falta su mod o su archivo"); return; }
                if (s.kinds().contains(Vehicles.SHIP)) { System.out.println("DEV vehiculo " + s.name() + ": los barcos no se ensamblan, ver «vehiculo barco»"); return; }
                BlockPos o = new BlockPos(Integer.parseInt(a[3]), Integer.parseInt(a[4]), Integer.parseInt(a[5]));
                for (BlockPos q : BlockPos.betweenClosed(o.offset(-4, 0, -4), o.offset(s.w() + 3, 0, s.d() + 3))) l.setBlock(q, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                put(l, s, o.above(s.lift()), 7);
            }
            case "busca" -> { // vehiculo busca TIPO CATEGORIA : elige, como «hito ir», la estructura más cercana con una plaza ocupada de esa categoría
                Hito.s = null;
                for (int q = 0; q < 9 && Hito.s == null; q++) for (int i = -q; i <= q && Hito.s == null; i++) for (int j = -q; j <= q; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != q) continue;
                    var s = p.landmarks.at(com.fallencities.Struct.valueOf(a[2]), i, j);
                    if (s != null && Bays.of(s).stream().anyMatch(b -> b.kind().equals(a[3]) && b.car() != null)) { Hito.s = s; break; }
                }
                System.out.println("DEV vehiculo busca " + a[2] + " " + a[3] + ": " + (Hito.s == null ? "ninguna" : Hito.s.x + " " + Hito.s.g + " " + Hito.s.z));
            }
            case "ver" -> { // vehiculo ver salida k|nombre : imagen del colocado k (0 = primero) o del primero que empiece así, antes de montarlo
                int k = 0;
                if (a[3].matches("\\d+")) k = Integer.parseInt(a[3]); else while (k < WAIT.size() && !WAIT.get(k).s.name().startsWith(a[3])) k++;
                if (k >= WAIT.size()) { System.out.println("DEV vehiculo ver: solo hay " + WAIT.size() + " colocados"); return; }
                Wait w = WAIT.get(k); double far = Math.max(w.s.w(), w.s.d()) * .5 + 6, cx = w.at.getX() + w.s.w() / 2., cy = w.at.getY() + w.s.h() / 2., cz = w.at.getZ() + w.s.d() / 2.;
                World.shotAt(l, a[2], cx - far, cy + far * .6, cz - far, -45, 23, 75, p);
                System.out.println("DEV vehiculo ver " + a[2] + " " + w.s.name());
            }
            case "monta" -> { // unos 45 ticks después de colocar, como en el juego
                for (Wait w : WAIT) {
                    if (w.s.fixed()) continue; // decorado
                    long t0 = System.nanoTime();
                    BlockPos off = Vehicles.assemble(l, w.s, w.at);
                    long ms = (System.nanoTime() - t0) / 1000000;
                    int left = 0;
                    Map<String, Integer> what = new TreeMap<>();
                    for (BlockPos q : BlockPos.betweenClosed(w.at, w.at.offset(w.s.w() - 1, w.s.h() - 1, w.s.d() - 1))) if (!l.getBlockState(q).isAir()) { left++; what.merge(q.getY() - w.at.getY() + ":" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(q).getBlock()), 1, Integer::sum); }
                    System.out.println((off == null || left > 0 ? "DEV FALLO vehiculo " : "DEV vehiculo ") + w.s.name() + " en " + w.at.toShortString() + ": " + (off == null ? "sin ensamblar" : "ensamblado") + ", " + ms + " ms, " + left + " bloques sueltos" + (left > 0 ? " " + what : ""));
                }
                WAIT.clear();
            }
            case "ciudad" -> { // vehiculo ciudad k : elige la metrópolis k-ésima de los alrededores que no sea Prípiat
                Hito.s = null; int k = Integer.parseInt(a[2]);
                for (int q = 0; q < 12; q++) for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != q) continue;
                    var o = p.siteAt(i, j);
                    if (o == null || !o.mega() || o.pripyat() || k-- != 0) continue;
                    World.run(l.getServer(), new String[]{"city", "" + o.cx(), "" + o.cz()}); return;
                }
            }
            case "plano" -> { // vehiculo plano : lo que hay en el plano de la última ciudad, por tipo, y dónde acaban los utilizables
                var m = new java.util.TreeMap<String, Integer>(); var at = new StringBuilder();
                for (var q : World.city.props) if (q.type().startsWith(com.fallencities.Vehicles.PREFIX) || q.type().matches("car|burnt|police|ambulance|bus|truck|tank|collapse|barricade")) {
                    m.merge(q.type(), 1, Integer::sum);
                    if (q.type().startsWith(com.fallencities.Vehicles.PREFIX)) at.append(' ').append((q.x() - World.city.cx) / 16).append(',').append((q.z() - World.city.cz) / 16);
                }
                System.out.println("DEV PLANO " + m + " chunks desde el centro:" + at);
            }
            case "danos" -> Danos.world(a[2]); // vehiculo danos NOMBRE : coches de adorno de lo generado, enteros y con piezas de menos
            case "muestra" -> Danos.sample(Integer.parseInt(a[2]), com.fallencities.build.Theme.TEMPERATE); // vehiculo muestra n : lo mismo en edificios sueltos
            case "censo" -> { try { Censo.start(l, a); } catch (Throwable t) { throw new RuntimeException(t); } } // vehiculo censo NOMBRE [vistas] : recorre lo generado como un jugador y apunta cómo queda cada uno
            case "reparto" -> { // vehiculo reparto TIPO n : qué toca en las plazas de todas las de ese tipo en n celdas
                int n = Integer.parseInt(a[3]), at = 0;
                Map<String, Map<String, Integer>> m = new TreeMap<>();
                Map<String, String> first = new TreeMap<>(); // para ir a verla con «hito ir TIPO x z»
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    var s = p.landmarks.at(com.fallencities.Struct.valueOf(a[2]), i, j);
                    if (s == null) continue;
                    at++;
                    var spot = s;
                    for (var b : Bays.of(s)) m.computeIfAbsent(b.kind() + " " + b.w() + "x" + b.d() + "x" + b.h() + " (la primera en " + first.computeIfAbsent(b.kind(), k -> spot.x + " " + spot.z) + ")", k -> new TreeMap<>()).merge(b.car() == null ? "vacía" : b.car().type(), 1, Integer::sum);
                }
                System.out.println("DEV reparto " + a[2] + ": " + at + " sitios");
                m.forEach((k, v) -> System.out.println("DEV   " + k + " " + v));
            }
            case "plazas" -> { // vehiculo plazas [pon] : las de la estructura elegida con «hito ir»; con pon, coloca los de las ocupadas (tras «hito gen»)
                int n = 0;
                for (var b : Bays.of(Hito.s)) {
                    if (b.car() != null) n++;
                    System.out.println("DEV plaza " + b.kind() + " " + b.w() + "x" + b.d() + " alto " + b.h() + " en " + b.x() + " " + (Hito.s.g + 1) + " " + b.z() + ": " + (b.car() == null ? "vacía" : b.car().type()));
                    if (a.length > 2 && b.car() != null) put(l, b.car());
                }
                System.out.println("DEV plazas " + Hito.s.type + ": " + n + " ocupadas; barco " + Bays.berth(Hito.s));
            }
            case "marcadores" -> { // vehiculo marcadores [pon] : los que hay en el mundo dentro de la estructura elegida. Sin pon, solo carga sus chunks: esperar unos ticks
                var o = Hito.s;
                if (a.length < 3) { for (int x = o.x0 >> 4; x <= o.x0 + o.sizeX() >> 4; x++) for (int z = o.z0 >> 4; z <= o.z0 + o.sizeZ() >> 4; z++) l.setChunkForced(x, z, true); return; }
                var q = l.getEntitiesOfClass(net.minecraft.world.entity.Marker.class, new net.minecraft.world.phys.AABB(o.x0, l.getMinBuildHeight(), o.z0, o.x0 + o.sizeX(), l.getMaxBuildHeight(), o.z0 + o.sizeZ()), e -> e.getTags().stream().anyMatch(k -> k.startsWith("fc_name:")));
                System.out.println("DEV vehiculo marcadores " + o.type + ": " + q.size());
                for (var e : q) {
                    var s = Vehicles.get(e.getTags().stream().filter(k -> k.startsWith("fc_name:")).findFirst().get().substring(8));
                    BlockPos at = e.blockPosition().above(s.lift() - 1);
                    int[] c = o.local(e.getBlockX(), e.getBlockZ());
                    System.out.println("DEV vehiculo marcador " + e.getTags() + " en el plano " + c[0] + "," + (at.getY() - o.g) + "," + c[1] + ", " + s.w() + "x" + s.h() + "x" + s.d());
                    e.discard();
                    put(l, s, at, 7);
                }
            }
            case "calles" -> { // vehiculo calles n : coloca los n primeros de la ciudad elegida, cada uno en su hueco
                List<Prop> q = World.city.props.stream().filter(o -> o.type().startsWith(Vehicles.PREFIX)).toList();
                int ok = 0, n = Math.min(q.size(), Integer.parseInt(a[2]));
                for (Prop o : q.subList(0, n)) if (put(l, o)) ok++;
                System.out.println((ok < n ? "DEV FALLO" : "DEV") + " vehiculo calles: " + ok + " de " + n + " con sitio (" + q.size() + " en la ciudad)");
            }
            case "barco" -> { // vehiculo barco muelle|fondeado n : busca un puerto con el barco ahí en n celdas a la redonda y lo elige
                int n = Integer.parseInt(a[3]);
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    var s = p.landmarks.at(Struct.HARBOR, i, j);
                    if (s != null && a[2].equals(Bays.berth(s))) { Hito.s = s; System.out.println("DEV vehiculo barco " + a[2] + " en el puerto " + s.x + " " + s.g + " " + s.z); return; }
                }
                System.out.println("DEV FALLO vehiculo barco: ningún puerto en " + 4 * n * n + " celdas");
            }
            default -> System.out.println("DEV vehiculo: lista, siempre, pon, ver, monta, plazas, calles, barco");
        }
    }

    private static boolean put(ServerLevel l, Prop p) {
        Vehicles.Spec s = Vehicles.get(p.type().substring(Vehicles.PREFIX.length()));
        return s != null && !s.fixed() && put(l, s, new BlockPos(p.x(), p.y() + s.lift(), p.z()), p.seed());
    }

    private static boolean put(ServerLevel l, Vehicles.Spec s, BlockPos at, long seed) {
        for (int x = at.getX() - 8 >> 4; x <= at.getX() + s.w() + 8 >> 4; x++) for (int z = at.getZ() - 8 >> 4; z <= at.getZ() + s.d() + 8 >> 4; z++) { l.setChunkForced(x, z, true); World.C.put(com.fallencities.util.Memo.key(x, z), l.getChunk(x, z)); } // World.C: lo que sale en las imágenes
        long t0 = System.nanoTime();
        boolean ok = Vehicles.place(l, s, at, seed);
        long ms = (System.nanoTime() - t0) / 1000000;
        System.out.println((ok ? "DEV vehiculo " : "DEV FALLO vehiculo ") + s.name() + " en " + at.toShortString() + ": " + (ok ? "colocado en " + ms + " ms" : "sin sitio (" + Vehicles.why + ")"));
        if (ok) WAIT.add(new Wait(s, at));
        return ok;
    }
}
