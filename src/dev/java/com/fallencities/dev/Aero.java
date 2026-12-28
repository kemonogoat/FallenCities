package com.fallencities.dev;

import com.fallencities.Vehicles;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Prueba de los vehículos: los coloca sobre una pista llana y los ensambla. */
final class Aero {
    static final Map<String, BlockPos> OFF = new HashMap<>(), AT = new HashMap<>();
    static final int Y = 200;
    private static long cpu0;
    private static int tick0;
    private static String last = "nada";

    static void run(ServerLevel l, String[] a) throws Exception {
        List<Vehicles.Spec> all = Vehicles.all().values().stream().filter(s -> !s.fixed() && !s.kinds().contains(Vehicles.SHIP) && s.name().matches(System.getProperty("fc.aero", ".*"))).toList(); // el barco no se ensambla
        switch (a[1]) {
            case "solo_estos" -> { System.setProperty("fc.aero", a[2]); return; } // los demás subcomandos solo ven los que casen
            case "pista" -> {
                for (int x = -2; x < Math.max(14, all.size() * 24 / 16 + 2); x++) for (int z = -5; z < 6; z++) l.setChunkForced(x, z, true);
                for (int x = 0; x < all.size() * 24; x++) for (int z = -64; z < 80; z++) l.setBlock(new BlockPos(x, Y - 1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                System.out.println("AERO vehiculos " + Vehicles.all().keySet());
            }
            case "pon" -> { int k = 0; for (var s : all) { BlockPos at = new BlockPos(k++ * 24 + 6, Y - 1 + s.lift(), 0); AT.put(s.name(), at); System.out.println("AERO pon " + s.name() + " " + s.w() + "x" + s.d() + " " + Vehicles.place(l, s, at, a.length > 2 ? Long.parseLong(a[2]) : 7)); } }
            case "faltan" -> { for (var s : all) { // compara lo colocado con el esquema, antes de ensamblar
                int n = 0, miss = 0, wheels = 0, bare = 0; Map<String, Integer> ids = new TreeMap<>(); BlockPos at = AT.get(s.name());
                for (var b : s.tag().getList("blocks", 10)) {
                    var c = (net.minecraft.nbt.CompoundTag) b; var q = c.getList("pos", 3); BlockPos p = at.offset(q.getInt(0), q.getInt(1), q.getInt(2)); n++;
                    if (l.getBlockState(p).isAir()) { miss++; ids.merge(s.tag().getList("palette", 10).getCompound(c.getInt("state")).getString("Name"), 1, Integer::sum); }
                    if (c.getCompound("nbt").contains("CurrentStack")) { wheels++; var be = l.getBlockEntity(p); if (be == null || !be.saveWithoutMetadata(l.registryAccess()).contains("CurrentStack")) bare++; }
                }
                System.out.println("AERO faltan " + s.name() + ": " + miss + " de " + n + " bloques, " + bare + " de " + wheels + " ruedas " + ids);
            } }
            case "monta" -> { for (var s : all) {
                BlockPos o = Vehicles.assemble(l, s, AT.get(s.name())); OFF.put(s.name(), o);
                Map<String, Integer> left = new TreeMap<>(); BlockPos at = AT.get(s.name());
                for (BlockPos p : BlockPos.betweenClosed(at, at.offset(s.w() + 2, 20, s.d() + 2))) if (!l.getBlockState(p).isAir()) left.merge(BuiltInRegistries.BLOCK.getKey(l.getBlockState(p).getBlock()).toString(), 1, Integer::sum);
                System.out.println("AERO monta " + s.name() + " " + (o == null ? "FALLO" : "ok") + " sueltos " + left);
            } }
            case "info" -> {
                var mh = java.lang.invoke.MethodHandles.publicLookup(); Class<?> K = Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer"), SK = Class.forName("dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer"), L = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel"), P = Class.forName("dev.ryanhcode.sable.companion.math.Pose3d");
                List<?> subs; Object c; java.lang.invoke.MethodHandle lp;
                try { c = mh.findStatic(K, "getContainer", java.lang.invoke.MethodType.methodType(SK, ServerLevel.class)).invoke(l); subs = (List<?>) mh.findVirtual(SK, "getAllSubLevels", java.lang.invoke.MethodType.methodType(List.class)).invoke(c); lp = mh.findVirtual(L, "logicalPose", java.lang.invoke.MethodType.methodType(P)); } catch (Throwable t) { throw new RuntimeException(t); }
                for (Object s : subs) {
                    Object pose; try { pose = lp.invoke(s); } catch (Throwable t) { throw new RuntimeException(t); }
                    var p = (org.joml.Vector3dc) pose.getClass().getMethod("position").invoke(pose); var q = (org.joml.Quaterniondc) pose.getClass().getMethod("orientation").invoke(pose);
                    var e = q.getEulerAnglesYXZ(new org.joml.Vector3d());
                    int k = Math.floorDiv((int) p.x(), 24);
                    System.out.printf("AERO info %s %-34s pos %.1f %.2f %.1f giro %.0f incl %.0f/%.0f%n", a.length > 2 ? a[2] : "", k >= 0 && k < all.size() ? all.get(k).name() : "?", p.x() - k * 24, p.y(), p.z(), Math.toDegrees(e.y), Math.toDegrees(e.x), Math.toDegrees(e.z));
                }
            }
            case "tiempos" -> { // cuánto cuesta colocar y ensamblar cada uno, [z]
                for (var s : all) {
                    BlockPos at = AT.get(s.name()).offset(0, 0, a.length > 2 ? Integer.parseInt(a[2]) : 0); long t0 = System.nanoTime(); boolean ok = Vehicles.place(l, s, at, 3); long t1 = System.nanoTime();
                    BlockPos o = Vehicles.assemble(l, s, at); long t2 = System.nanoTime();
                    System.out.printf("AERO tiempos %-34s colocar %d ms %s, ensamblar %d ms %s%n", s.name(), (t1 - t0) / 1000000, ok, (t2 - t1) / 1000000, o != null);
                }
            }
            case "solo" -> { // ensambla solo el k-ésimo de los puestos
                var s = all.get(Integer.parseInt(a[2]) % all.size()); BlockPos o = Vehicles.assemble(l, s, AT.get(s.name())); OFF.put(s.name(), o); last = s.name() + (o == null ? " (FALLO)" : "");
            }
            case "cpu" -> { // procesador por tick del hilo del servidor desde la última vez: no depende de lo cargado que esté el equipo
                long c = java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime(); int k = l.getServer().getTickCount();
                if (k > tick0) System.out.printf(Locale.ROOT, "AERO cpu %.2f ms/tick en %d ticks, tras %s%n", (c - cpu0) / 1e6 / (k - tick0), k - tick0, last);
                cpu0 = c; tick0 = k;
            }
            case "piezas" -> { // piezas móviles de Create y objetos sueltos en el suelo
                for (var e : l.getAllEntities()) {
                    String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
                    if (!id.contains("contraption") && !id.equals("minecraft:item")) continue;
                    int n = -1; try { Object c = e.getClass().getMethod("getContraption").invoke(e); n = ((Map<?, ?>) c.getClass().getMethod("getBlocks").invoke(c)).size(); } catch (ReflectiveOperationException | NullPointerException x) { /* no es una pieza móvil */ }
                    System.out.printf(Locale.ROOT, "AERO pieza %s en %.1f %.1f %.1f, %d bloques%n", id + (e instanceof net.minecraft.world.entity.item.ItemEntity i ? " " + BuiltInRegistries.ITEM.getKey(i.getItem().getItem()) : ""), e.getX(), e.getY(), e.getZ(), n);
                }
            }
            case "mspt" -> System.out.printf("AERO mspt %.1f%n", l.getServer().getAverageTickTimeNanos() / 1e6);
            case "bloques" -> { // estado de la transmisión
                for (var s : all) {
                    BlockPos o = OFF.get(s.name()); if (o == null) continue; BlockPos at = AT.get(s.name()).offset(o); StringBuilder b = new StringBuilder();
                    for (BlockPos p : BlockPos.betweenClosed(at, at.offset(s.w(), 20, s.d()))) {
                        String id = BuiltInRegistries.BLOCK.getKey(l.getBlockState(p).getBlock()).getPath(); var be = l.getBlockEntity(p);
                        if (id.matches(".*(engine|wheel_mount|gearshift|transmission|motor|accumulator|tank|pump|pipe).*") && be != null) { var n = be.saveWithoutMetadata(l.registryAccess()); b.append(' ').append(id).append(':').append(n.getFloat("Speed")).append(n.contains("TankContent") ? "/" + n.get("TankContent") : n.contains("EnergyContent") ? "/" + n.get("EnergyContent") : n.contains("BurnTime") ? "/" + n.getInt("BurnTime") : "").append(n.contains("SteeringSignalStrength") ? "/dir" + n.getInt("SteeringSignalStrength") : ""); }
                    }
                    System.out.println("AERO bloques " + s.name() + b);
                }
            }
            default -> throw new IllegalArgumentException(a[1]);
        }
    }
}
