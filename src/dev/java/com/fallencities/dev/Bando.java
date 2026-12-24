package com.fallencities.dev;

import com.fallencities.Survivors;
import com.fallencities.plan.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Pruebas de los supervivientes: quién ataca a quién, cuántos hay y qué llevan. La pista está en 0 200 0. */
final class Bando {
    private static final AABB ARENA = new AABB(-24, 190, -24, 24, 220, 24);

    private static Hold hold;
    private static final List<Mob[]> LANES = new ArrayList<>();

    private static net.minecraft.nbt.CompoundTag data(Mob m) { return m.getMainHandItem().getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag(); }

    /** arma/MODO/balas */
    private static void give(Mob m, String gun) {
        String[] g = gun.split("/"); var t = new net.minecraft.nbt.CompoundTag(); t.putString("GunId", "tacz:" + g[0]); t.putString("GunFireMode", g[1]); t.putInt("GunCurrentAmmoCount", Integer.parseInt(g[2])); t.putBoolean("HasBulletInBarrel", true);
        var s = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("tacz:modern_kinetic_gun")));
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(t)); m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, s);
    }

    private static int spawners(com.fallencities.build.Vox v) { int n = 0; for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (v.get(x, y, z) != null && v.get(x, y, z).is(Blocks.SPAWNER)) n++; return n; }

    static void run(ServerLevel l, WorldPlan p, String[] a) throws Exception {
        switch (a[1]) {
            case "pista" -> { // bandos pista: losa de piedra vacía, de día y sin mobs que aparezcan solos
                for (int x = -2; x < 2; x++) for (int z = -2; z < 2; z++) { l.setChunkForced(x, z, true); l.getChunk(x, z); }
                for (int x = -20; x < 20; x++) for (int z = -20; z < 20; z++) { l.setBlock(new BlockPos(x, 199, z), Blocks.STONE.defaultBlockState(), 2); boolean e = x == -20 || z == -20 || x == 19 || z == 19; for (int y = 200; y < 203; y++) l.setBlock(new BlockPos(x, y, z), (e ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2); }
                l.setDayTime(1000); l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, l.getServer());
                for (Mob m : l.getEntitiesOfClass(Mob.class, ARENA)) m.discard();
            }
            case "tiro" -> { // bandos tiro arma... : un NPC de TaCZ NPCs por arma, cada uno con su blanco quieto a 9 bloques
                for (Mob m : l.getEntitiesOfClass(Mob.class, ARENA)) m.discard();
                LANES.clear();
                for (int k = 2; k < a.length; k++) {
                    double x = -17 + (k - 2) * 5; var t = new net.minecraft.nbt.CompoundTag(); t.putString("id", "tacznpcs:npc");
                    var e = net.minecraft.world.entity.EntityType.loadEntityRecursive(t, l, q -> q);
                    if (!(e instanceof Mob npc)) { System.out.println("DEV tiro: FALTA tacznpcs:npc"); return; }
                    npc.moveTo(x, 200, -6, 0, 0); npc.setPersistenceRequired(); give(npc, a[k]); l.addFreshEntity(npc);
                    var husk = net.minecraft.world.entity.EntityType.HUSK.create(l); husk.moveTo(x, 200, 3, 180, 0); husk.setNoAi(true); husk.setPersistenceRequired();
                    husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000); husk.setHealth(1000); l.addFreshEntity(husk);
                    npc.setTarget(husk); LANES.add(new Mob[]{npc, husk});
                    for (int z = -10; z < 8; z++) for (int u = -2; u <= 3; u++) for (int y = 200; y < 205; y++) if (u == -2 || u == 3 || z == -10 || z == 7 || y == 204) l.setBlock(BlockPos.containing(x - .5 + u, y, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2); // cada uno solo ve su blanco
                }
            }
            case "cambia" -> { for (Mob[] m : LANES) { give(m[0], a[2]);
                if (!m[1].isAlive()) { var h = net.minecraft.world.entity.EntityType.HUSK.create(l); h.moveTo(m[1].getX(), 200, 3, 180, 0); h.setNoAi(true); h.setPersistenceRequired(); h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000); l.addFreshEntity(h); m[1] = h; }
                m[1].setHealth(1000); m[0].setTarget(m[1]); } } // bandos cambia arma : todos pasan a llevar esa
            case "balas" -> { // bandos balas : daño que ha hecho cada uno y en qué estado está su arma
                for (Mob[] m : LANES) {
                    Object goal = m[0].getClass().getField("fireAtNearestTargetGoal").get(m[0]); float hurt = 1000 - m[1].getHealth(); var t = data(m[0]);
                    System.out.printf(Locale.ROOT, "DEV tiro %s: daño %.0f, balas %d, último %s, estado %s, calor %.1f%s, vivo %s%s%n", t.getString("GunId"), hurt, t.getInt("GunCurrentAmmoCount"), goal.getClass().getField("lastResult").get(goal), goal.getClass().getField("gunState").get(goal),
                            t.getFloat("HeatAmount"), t.getBoolean("OverHeated") ? " BLOQUEADA" : "", m[0].isAlive(), hurt > 0 ? "" : " FALLO: no le ha dado");
                    if (m[0].getTarget() == null) m[0].setTarget(m[1]);
                }
            }
            case "hilo" -> { // bandos hilo : el aviso de aparición en una estructura, desde otro hilo como al generar el terreno
                var m = net.minecraft.world.entity.EntityType.PILLAGER.create(l); m.moveTo(0, 200, 12, 0, 0); m.setNoAi(true); Throwable[] bad = {null};
                var hard = l.getCurrentDifficultyAt(m.blockPosition()); // fuera del hilo del servidor se quedaría esperándolo
                var th = new Thread(() -> { try { net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent(m, l, 0, 200, 12, hard, net.minecraft.world.entity.MobSpawnType.STRUCTURE, null, null)); } catch (Throwable x) { bad[0] = x; } });
                th.start(); th.join(5000);
                boolean noted = m.getPersistentData().contains("fallencities_late_spawn"); l.addFreshEntity(m);
                System.out.println("DEV hilo: " + (bad[0] == null && !th.isAlive() && noted && !m.getPersistentData().contains("fallencities_late_spawn") ? "bien, aplazado al hilo del servidor" : "FALLO " + bad[0] + " apuntado " + noted + " atascado " + th.isAlive()));
            }
            case "mira" -> { // bandos mira [metas]: estado de cada mob de la pista
                for (Mob m : l.getEntitiesOfClass(Mob.class, ARENA)) {
                    System.out.printf(Locale.ROOT, "DEV   %s %s vida %.0f/%.0f en %.0f %.0f %.0f lleva %s blanco %s%n", m.getType().toShortString(), m.getName().getString(), m.getHealth(), m.getMaxHealth(), m.getX(), m.getY(), m.getZ(), m.getMainHandItem(), m.getTarget() == null ? "-" : m.getTarget().getName().getString());
                    if (a.length > 2) {
                        System.out.println("DEV     hace " + m.goalSelector.getAvailableGoals().stream().map(g -> g.getPriority() + ":" + g.getGoal().getClass().getSimpleName()).toList());
                        System.out.println("DEV     ataca " + m.targetSelector.getAvailableGoals().stream().map(g -> g.getPriority() + ":" + g.getGoal().getClass().getSimpleName()).toList() + " memorias " + m.getBrain().getMemories().size() + " clase " + m.getClass().getSuperclass().getName());
                    }
                }
            }
            case "cerca" -> { // bandos cerca : supervivientes a 40 bloques del jugador, si lo ven y a quién apuntan
                var j = l.players().get(0); System.out.println("DEV   jugador " + j.gameMode.getGameModeForPlayer() + " vida " + j.getHealth() + " en " + j.blockPosition().toShortString() + " en " + l.getBlockState(j.blockPosition()));
                for (Mob m : l.getEntitiesOfClass(Mob.class, j.getBoundingBox().inflate(40), m -> Survivors.side(m) != null)) System.out.println("DEV   " + Survivors.side(m) + " " + m.getName().getString() + " a " + (int) m.distanceTo(j) + (m.hasLineOfSight(j) ? " lo ve" : "") + " blanco " + (m.getTarget() == null ? "-" : m.getTarget().getName().getString()) + " " + m.blockPosition().toShortString());
            }
            case "pon" -> { // bandos pon SIDE n x z : grupo de n marcadores en la pista, alrededor de ese punto
                Survivors.Side d = Survivors.Side.valueOf(a[2]);
                for (int k = 0, n = Integer.parseInt(a[3]); k < n; k++) {
                    var t = Survivors.marker(d, d.ordinal() + 100, 7919L * k + d.ordinal(), 12);
                    var e = net.minecraft.world.entity.EntityType.loadEntityRecursive(t, l, x -> x);
                    e.moveTo(Integer.parseInt(a[4]) + k % 3 * 2 + .5, 200, Integer.parseInt(a[5]) + k / 3 * 2 + .5);
                    l.addFreshEntity(e);
                }
            }
            case "cuenta" -> { // bandos cuenta : supervivientes cargados por bando y grupo, a quién apuntan y marcadores sin despertar
                Map<String, int[]> m = new TreeMap<>(); int left = 0, out = 0;
                for (var e : l.getAllEntities()) {
                    if (e.getTags().contains("fc_survivor")) left++;
                    var d = Survivors.side(e);
                    if (d == null) continue;
                    var b = (Mob) e; var home = b.getRestrictCenter();
                    if (home.distSqr(b.blockPosition()) > 1600) out++;
                    int[] n = m.computeIfAbsent(d + " grupo " + Long.toHexString(Survivors.group(e)) + " " + e.getType().toShortString(), k -> new int[4]);
                    n[0]++; if (b.getTarget() instanceof net.minecraft.world.entity.player.Player) n[1]++; else if (b.getTarget() != null) n[Survivors.side(b.getTarget()) != null ? 2 : 3]++;
                }
                m.forEach((k, n) -> System.out.println("DEV   " + k + ": " + n[0] + ", apuntan a jugador " + n[1] + ", a superviviente " + n[2] + ", a otro mob " + n[3]));
                System.out.println("DEV bandos: marcadores sin despertar " + left + ", lejos de su puesto " + out + ", zombies " + l.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new AABB(-3e7, -64, -3e7, 3e7, 320, 3e7)).size());
            }
            case "campos" -> { // bandos campos n : tipo y bando de los campamentos en n celdas, y distancia a la ciudad más cercana
                int n = Integer.parseInt(a[2]); Map<String, Integer> m = new TreeMap<>(); double min = 1e9; int lo = 99, hi = 0, sp = 0, made = 0; long t0 = System.nanoTime();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    var o = p.landmarks.at(com.fallencities.Struct.SURVIVOR_CAMP, i, j);
                    if (o == null) continue;
                    var r = new com.fallencities.util.Rand(o.seed); var d = Survivors.Side.pick(r); var kind = com.fallencities.build.Camp.kind(d, r); String k = d + " " + kind;
                    var v = com.fallencities.build.Camp.make(o.W, o.D, kind, d, o.theme, r.next()); lo = Math.min(lo, v.ents.size()); hi = Math.max(hi, v.ents.size()); sp += spawners(v); made++;
                    if (m.merge(k, 1, Integer::sum) == 1) System.out.println("DEV   " + k + " en " + o.x + " " + o.g + " " + o.z);
                    var q = p.nearest(o.x, o.z, 1); if (q != null) min = Math.min(min, Math.hypot(o.x - q.cx(), o.z - q.cz()) - q.R() * 1.12);
                }
                System.out.println("DEV campos " + m + ", el más cercano a una ciudad queda a " + (int) min + "; supervivientes de " + lo + " a " + hi + ", spawners " + sp + ", " + made + " en total, " + (System.nanoTime() - t0) / 1000000 + " ms");
            }
            case "bases" -> { // bandos bases n : las de las metrópolis en n celdas
                int n = Integer.parseInt(a[2]), c = 0, all = 0, luck = 0, s = com.fallencities.FCConfig.SPACING.get();
                for (int i = -n; i < n; i++) for (int j = -n; j < n; j++) {
                    Site q = p.siteAt(i, j); if (q == null || !q.mega()) continue;
                    all++; City k = p.cityAt(q); if (new com.fallencities.util.Rand(com.fallencities.util.Rand.hash(k.seed, 0x401D, 0xBA5E)).chance(com.fallencities.FCConfig.BASE_CHANCE.get())) luck++; long t = System.nanoTime(); Hold h = Hold.of(k); t = System.nanoTime() - t;
                    if (h != null) { c++; System.out.printf(Locale.ROOT, "DEV   %s: %s %s de %dx%d y %d plantas en %d %d %d, a %.2f del centro, %d ms%n", k.name, h.side, h.lot.type, h.lot.x1 - h.lot.x0 + 1, h.lot.z1 - h.lot.z0 + 1, h.lot.height, h.lot.x0, h.lot.level, h.lot.z0, k.dist(h.lot.x0, h.lot.z0), t / 1000000); }
                }
                System.out.println("DEV bases: " + c + " en " + all + " metrópolis; les tocaba a " + luck);
            }
            case "aptos" -> { // bandos aptos n : en n metrópolis, edificios grandes con su sitio pisable por plantas
                int n = Integer.parseInt(a[2]);
                for (int i = -4; i < 4; i++) for (int j = -4; j < 4; j++) {
                    Site q = p.siteAt(i, j); if (q == null || !q.mega() || n-- <= 0) continue;
                    City c = p.cityAt(q); List<String> o = new ArrayList<>();
                    for (Lot t : c.lots) {
                        if ((t.x1 - t.x0 + 1) * (t.z1 - t.z0 + 1) < 500) continue;
                        double d = c.dist((t.x0 + t.x1) / 2., (t.z0 + t.z1) / 2.); if (d < .12 || d > .85) continue;
                        var v = t.vox(); if (v == null) { o.add(t.type + " sin vox"); continue; }
                        var fl = new Hold.Walk(v).floors(); int k = 0; for (var e : fl.values()) k += e.size();
                        if (k > 250) o.add(t.type + " " + v.sx + "x" + v.sz + "x" + (v.sy - v.g) + " sitios " + k + " plantas " + fl.size());
                    }
                    System.out.println("DEV " + c.name + " " + o.size() + " " + o);
                }
            }
            case "base" -> { // bandos base [k] : elige la k-ésima más cercana, la genera y dice si se sigue pudiendo andar por dentro
                hold = null; int k = a.length > 2 ? Integer.parseInt(a[2]) : 0;
                List<Site> q = new ArrayList<>(); for (int i = -4; i < 4; i++) for (int j = -4; j < 4; j++) { Site o = p.siteAt(i, j); if (o != null && o.mega()) q.add(o); }
                q.sort(Comparator.comparingDouble(o -> Math.hypot(o.cx(), o.cz())));
                for (Site o : q) { City c = p.cityAt(o); Hold h = Hold.of(c); if (h != null && k-- == 0) { hold = h; World.city = c; break; } }
                if (hold == null) return;
                Lot o = hold.lot; World.C.clear(); long t = System.nanoTime();
                World.run(l.getServer(), new String[]{"gen", "" + (o.x0 + o.x1) / 2, "" + (o.z0 + o.z1) / 2, "4"});
                System.out.println("DEV base " + hold.side + " " + o.type + " " + o.x0 + " " + o.level + " " + o.z0 + " a " + o.x1 + " " + o.z1 + " frente " + o.front + " llegada " + hold.arrival().toShortString() + " en " + (System.nanoTime() - t) / 1000000 + " ms");
                var was = o.vox(); var now = new com.fallencities.build.Vox(was.sx, was.sy, was.sz, was.g); Map<String, Integer> what = new TreeMap<>();
                for (int y = 0; y < was.sy; y++) for (int z = 0; z < was.sz; z++) for (int x = 0; x < was.sx; x++) {
                    BlockPos at = new BlockPos(o.x0 + x, o.level - was.g + y, o.z0 + z); var b = l.getBlockState(at); now.set(x, y, z, b);
                    String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                    if (id.equals("spawner") || id.endsWith("_bed") || id.equals("ladder") || id.contains("banner") || id.equals("lantern")) what.merge(id, 1, Integer::sum);
                    if (id.equals("barrel") && l.getBlockEntity(at) != null) what.merge("barril " + l.getBlockEntity(at).saveWithoutMetadata(l.registryAccess()).getString("LootTable").replace("fallencities:chests/", ""), 1, Integer::sum);
                }
                var over = com.fallencities.gen.HoldGen.overlay(hold); var sum = new com.fallencities.build.Vox(was.sx, was.sy, was.sz, was.g); int mine = 0;
                for (int y = 0; y < was.sy; y++) for (int z = 0; z < was.sz; z++) for (int x = 0; x < was.sx; x++) { var b = over.get(x, y, z); if (b != null && !b.isAir()) mine++; sum.set(x, y, z, b != null ? b : was.get(x, y, z)); }
                var f0 = new Hold.Walk(was).floors(); var f1 = new Hold.Walk(sum).floors(); var f2 = new Hold.Walk(now).floors();
                f0.forEach((y, s) -> System.out.println("DEV   planta " + (y - was.g) + ": sitios " + s.size() + " -> " + f1.getOrDefault(y, List.of()).size() + ", en el mundo " + f2.getOrDefault(y, List.of()).size()));
                boolean[] r0 = new Hold.Walk(was).reach(), r1 = new Hold.Walk(sum).reach(); int lost = 0, n0 = 0; for (int i = 0; i < r0.length; i++) if (r0[i]) { n0++; if (!r1[i]) lost++; }
                System.out.println("DEV   spawners " + spawners(was) + " -> " + spawners(sum) + "; pone " + mine + " bloques; sitios a los que se llegaba " + n0 + ", perdidos " + lost);
                System.out.println("DEV   tiene " + what);
                Map<Integer, Integer> per = new TreeMap<>();
                for (var c : World.C.values()) for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, new AABB(c.getPos().getMinBlockX(), -64, c.getPos().getMinBlockZ(), c.getPos().getMinBlockX() + 16, 320, c.getPos().getMinBlockZ() + 16), x -> x.getTags().contains("fc_survivor"))) per.merge(e.getBlockY() - o.level, 1, Integer::sum);
                System.out.println("DEV   marcadores por altura " + per);
            }
            case "foto" -> { // bandos foto salida lado alto [fov] : la fachada de la base desde fuera; lado = bloques desde el centro a lo largo de la calle
                Lot o = hold.lot; double side = Double.parseDouble(a[3]), up = Double.parseDouble(a[4]), far = a.length > 5 ? Double.parseDouble(a[5]) : 26;
                double cx = (o.x0 + o.x1 + 1) / 2., cz = (o.z0 + o.z1 + 1) / 2.; var f = o.front; var s = f.getClockWise(); double half = f.getAxis() == net.minecraft.core.Direction.Axis.X ? (o.x1 - o.x0) / 2. : (o.z1 - o.z0) / 2.;
                double x = cx + f.getStepX() * (half + far) + s.getStepX() * side, z = cz + f.getStepZ() * (half + far) + s.getStepZ() * side, y = o.level + up, dx = cx - x, dz = cz - z;
                World.shotAt(l, a[2], x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(Math.atan2(y - o.level - 7, Math.hypot(dx, dz))), 75, p);
            }
            case "dentro" -> { // bandos dentro salida n : el n-ésimo rincón con más cosas de la base a la vista
                Lot o = hold.lot; var over = com.fallencities.gen.HoldGen.overlay(hold); var w = new Hold.Walk(o.vox());
                List<int[]> things = new ArrayList<>();
                for (int y = 1; y < w.v.sy; y++) for (int z = 0; z < w.v.sz; z++) for (int x = 0; x < w.v.sx; x++) if (over.solid(x, y, z) && w.v.empty(x, y, z)) things.add(new int[]{x, y, z});
                List<double[]> best = new ArrayList<>();
                for (var fl : w.floors().values()) for (int[] c : fl) {
                    if (!over.empty(c[0], c[1], c[2])) continue;
                    double[] t = new double[7]; var eye = new net.minecraft.world.phys.Vec3(o.x0 + c[0] + .5, o.level - w.v.g + c[1] + 1.6, o.z0 + c[2] + .5);
                    for (int[] q : things) {
                        double d = Math.hypot(q[0] - c[0], q[2] - c[2]); if (Math.abs(q[1] - c[1]) > 2 || d < 3 || d > 8) continue;
                        var to = new net.minecraft.world.phys.Vec3(o.x0 + q[0] + .5, o.level - w.v.g + q[1] + .5, o.z0 + q[2] + .5);
                        var hit = l.clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                        if (hit.getBlockPos().distManhattan(BlockPos.containing(to)) > 1) continue;
                        t[0]++; t[1] += q[0] - c[0]; t[2] += q[2] - c[2];
                    }
                    if (t[0] > 0) { t[0] = Math.hypot(t[1], t[2]) / 5; t[3] = c[0]; t[4] = c[1]; t[5] = c[2]; best.add(t); }
                }
                best.sort(Comparator.comparingDouble(t -> -t[0]));
                List<double[]> take = new ArrayList<>(); for (double[] t : best) if (take.stream().allMatch(q -> Math.abs(q[4] - t[4]) > 2 || Math.hypot(q[3] - t[3], q[5] - t[5]) > 10)) take.add(t);
                double[] t = take.get(Math.min(take.size() - 1, Integer.parseInt(a[3])));
                World.shotAt(l, a[2], o.x0 + t[3] + .5, o.level - w.v.g + t[4] + 1.6, o.z0 + t[5] + .5, Math.toDegrees(Math.atan2(-t[1], t[2])), 14, 85, p);
            }
            default -> System.out.println("DEV bandos: pista, tiro, cambia, balas, hilo, pon, mira, cuenta, campos, bases, base, foto, dentro");
        }
    }
}
