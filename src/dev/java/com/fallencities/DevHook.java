package com.fallencities;

/** Acceso de las pruebas a lo que no es público. */
public class DevHook {
    /** Repite el montaje dejando ver el error que Create borra al salir del modo de montaje. */
    public static void why(net.minecraft.server.level.ServerLevel l, net.minecraft.core.BlockPos at) throws Exception {
        if (!(l.getBlockEntity(at) instanceof com.simibubi.create.content.trains.station.StationBlockEntity s)) return;
        System.out.println("DEV   entra " + s.enterAssemblyMode(null) + " direccion " + s.getAssemblyDirection() + " via " + s.edgePoint.getGlobalPosition());
        s.assemble(new java.util.UUID(0, 0));
        for (String n : new String[]{"lastException", "bogeyLocations", "assemblyLength", "failedCarriageIndex", "bogeyCount"}) {
            var f = s.getClass().getDeclaredField(n); f.setAccessible(true); Object o = f.get(s);
            System.out.println("DEV   " + n + " " + (o instanceof int[] a ? java.util.Arrays.toString(a) : o instanceof com.simibubi.create.content.contraptions.AssemblyException x ? x.component.getString() + " " + x.getPosition() : o));
        }
        s.exitAssemblyMode();
    }

    public static boolean train(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Metro m) {
        for (int i = 0; i < 4; i++) if (Trains.wake(l, Trains.stop(m))) return true;
        return false;
    }

    public static boolean train(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Rail r) {
        for (int i = 0; i < 4; i++) if (Trains.wake(l, Trains.stop(r))) return true;
        return false;
    }

    public static java.util.Map<String, Integer> changed(net.minecraft.server.level.ServerLevel l) { return Keep.changed(l); }
    public static String kept() { return "chunks vigilados " + Keep.size() + ", bloques devueltos " + Keep.back + ", peor tick " + Keep.worst / 1000000 + " ms"; }

    /** Conduce todos los trenes montados durante left ticks, en el sentido de dir. */
    public static int left, dir = 1;

    private static long last, worst;
    private static int slow, ticks;

    public static void drive() {
        long now = System.nanoTime();
        if (last != 0) { worst = Math.max(worst, now - last); if (now - last > 100_000_000L) slow++; ticks++; }
        last = now;
        if (trial != null) trial.tick();
        if (wire != null) { wire.outboundMessages().clear(); fake.doTick(); } // nadie más lo hace: no tiene conexión de verdad
        if (left <= 0) return;
        left--;
        for (var t : com.simibubi.create.Create.RAILWAYS.trains.values()) {
            if (t.derailed || t.graph == null) continue;
            if (t.getCurrentStation() != null) t.leaveStation();
            t.manualTick = true;
            t.targetSpeed = t.maxSpeed() * dir;
            t.approachTargetSpeed(1);
        }
    }

    /** Nodos de la red de Create dentro de una caja, con cuántas uniones tiene cada uno. */
    public static void graph(int x0, int z0, int x1, int z1) {
        for (var g : com.simibubi.create.Create.RAILWAYS.trackNetworks.values()) {
            java.util.List<String> l = new java.util.ArrayList<>();
            for (var n : g.getNodes()) {
                var v = n.getLocation();
                if (v.x < x0 || v.x > x1 || v.z < z0 || v.z > z1) continue;
                var node = g.locateNode(n);
                l.add(String.format(java.util.Locale.ROOT, "(%.1f %.1f %.1f)->%s", v.x, v.y, v.z, g.getConnectionsFrom(node).keySet().stream().map(o -> String.format(java.util.Locale.ROOT, "%.0f,%.0f", o.getLocation().getLocation().x, o.getLocation().getLocation().z)).toList()));
            }
            java.util.Collections.sort(l);
            System.out.println("DEV grafo " + g.getNodes().size() + " nodos; en la caja " + l);
        }
    }

    /** Apunta una vía en la red de Create, como al unir una línea. */
    public static void add(net.minecraft.server.level.ServerLevel l, net.minecraft.core.BlockPos p) {
        long t = System.nanoTime();
        com.simibubi.create.content.trains.track.TrackPropagator.onRailAdded(l, p, l.getBlockState(p));
        System.out.println("DEV radd " + p.toShortString() + " " + l.getBlockState(p).getBlock() + " en " + (System.nanoTime() - t) / 1000000 + " ms");
    }

    /** Une la vía como al llegar un jugador y comprueba en la red de Create que desde la primera parada se llega a las demás. */
    public static void join(net.minecraft.server.level.ServerLevel l, java.util.List<net.minecraft.world.level.ChunkPos> chunks, java.util.List<net.minecraft.core.BlockPos> tracks, java.util.List<net.minecraft.core.BlockPos> ends) {
        long t = System.nanoTime(), worst = 0;
        int calls = 0;
        boolean ok = false;
        while (!ok && calls++ < 60) { long a = System.nanoTime(); ok = Trains.rails(l, chunks, tracks); worst = Math.max(worst, System.nanoTime() - a); }
        System.out.println("DEV unir " + (ok ? "hecho" : "SIN TERMINAR") + " en " + calls + " llamadas, " + (System.nanoTime() - t) / 1000000 + " ms, la peor " + worst / 1000000 + " ms; redes " + com.simibubi.create.Create.RAILWAYS.trackNetworks.size());
        for (var g : com.simibubi.create.Create.RAILWAYS.trackNetworks.values()) {
            var seen = new java.util.HashSet<com.simibubi.create.content.trains.graph.TrackNode>();
            var q = new java.util.ArrayDeque<com.simibubi.create.content.trains.graph.TrackNode>();
            com.simibubi.create.content.trains.graph.TrackNode first = near(g, ends.get(0));
            if (first == null) continue;
            seen.add(first);
            q.add(first);
            while (!q.isEmpty()) for (var n : g.getConnectionsFrom(q.poll()).keySet()) if (seen.add(n)) q.add(n);
            var all = g.getNodes().stream().map(g::locateNode).filter(seen::contains).toList();
            StringBuilder b = new StringBuilder();
            for (var e : ends) b.append(' ').append(e.toShortString()).append(all.stream().anyMatch(n -> close(n, e)) ? " SI;" : " NO;");
            System.out.println("DEV unir red de " + g.getNodes().size() + " nodos, unidos al primero " + seen.size() + ":" + b);
        }
    }

    public static void join(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Metro m, java.util.List<net.minecraft.core.BlockPos> ends) {
        var s = Trains.stop(m);
        join(l, s.chunks(), s.tracks(), ends);
    }

    private static boolean close(com.simibubi.create.content.trains.graph.TrackNode n, net.minecraft.core.BlockPos p) {
        var v = n.getLocation().getLocation();
        double dx = Math.abs(v.x - p.getX() - .5), dz = Math.abs(v.z - p.getZ() - .5);
        return Math.abs(v.y - p.getY()) < 3 && Math.min(dx, dz) < 1.5 && Math.max(dx, dz) < 20;
    }

    private static com.simibubi.create.content.trains.graph.TrackNode near(com.simibubi.create.content.trains.graph.TrackGraph g, net.minecraft.core.BlockPos p) {
        return g.getNodes().stream().map(g::locateNode).filter(n -> close(n, p)).findFirst().orElse(null);
    }

    public static void state() {
        System.out.println("DEV   ticks " + ticks + ", peor " + worst / 1000000 + " ms, de mas de 100 ms " + slow);
        worst = 0; slow = 0; ticks = 0;
        for (var t : com.simibubi.create.Create.RAILWAYS.trains.values()) {
            StringBuilder b = new StringBuilder();
            for (var c : t.carriages) { var p = c.getLeadingPoint().getPosition(t.graph); b.append(String.format(java.util.Locale.ROOT, " (%.0f %.0f %.0f)", p.x, p.y, p.z)); c.forEachPresentEntity(e -> b.append("+")); }
            System.out.println("DEV   tren " + t.name.getString() + " vel " + t.speed + " vagones " + t.carriages.size() + " dos sentidos " + t.doubleEnded + " descarrilado " + t.derailed + " en" + b);
        }
    }

    /**
     * Prueba cada modelo en el tramo intacto de una línea de metro: lo coloca, lo monta y lo lleva a un extremo y al otro.
     * Una línea "TREN ..." por modelo.
     */
    private static Trial trial;

    public static void trial(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Metro m) { trial = new Trial(l, m); }

    public static boolean busy() { return trial != null; }

    private static final class Trial {
        final net.minecraft.server.level.ServerLevel l;
        final com.fallencities.plan.Metro m;
        final java.util.List<String> names = new java.util.ArrayList<>(Models.cars().keySet());
        final Trains.Stop stop;
        int phase, n, still, cars;
        boolean joined;
        String name, note = "";
        double lo, hi, start;

        Trial(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Metro m) { this.l = l; this.m = m; stop = Trains.stop(m); }

        /** Vía intacta que hay desde el punto de parada. */
        private int room() { return Math.min(Models.LONGEST, m.last() - m.stations.get(0).u() - com.fallencities.gen.MetroGen.STOP - 3); }

        private net.minecraft.core.BlockPos at(int u, int o, int y) { return m.alongX ? new net.minecraft.core.BlockPos(u, y, m.line + o) : new net.minecraft.core.BlockPos(m.line + o, y, u); }

        private double u(com.simibubi.create.content.trains.entity.Train t) { var p = t.carriages.get(0).getLeadingPoint().getPosition(t.graph); return m.alongX ? p.x : p.z; }

        void tick() {
            var trains = com.simibubi.create.Create.RAILWAYS.trains;
            n++;
            if (phase == 0) {
                if (n < 5) return;
                for (var t : java.util.List.copyOf(trains.values())) com.simibubi.create.Create.RAILWAYS.removeTrain(t.id);
                for (var e : java.util.List.copyOf((java.util.Collection<net.minecraft.world.entity.Entity>) (java.util.Collection<?>) l.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(stop.at()).inflate(200), e -> e instanceof com.simibubi.create.content.contraptions.glue.SuperGlueEntity || e instanceof com.simibubi.create.content.contraptions.AbstractContraptionEntity))) e.discard();
                int u0 = m.stations.get(0).u() + com.fallencities.gen.MetroGen.STOP + 1;
                for (int u = u0 - 6; u < u0 + room() + 4; u++) for (int o = 1; o <= 5; o++) for (int y = 1; y <= 6; y++) if (Math.abs(o - 3) < 2 || y < 5) { var q = at(u, o, m.y + y); if (o < 5 || y > 0) l.setBlock(q, com.fallencities.build.B.AIR, 18); }
                if (names.isEmpty()) { System.out.println("TREN fin"); trial = null; return; }
                name = names.remove(0);
                java.util.List<Models.Part> best = null;
                for (int k = 0; k < 300; k++) { // la formación más larga que lleve ese modelo
                    var f = Models.train(new com.fallencities.util.Rand(k * 77L + 5), room(), true);
                    if (f.stream().anyMatch(p -> p.car().name().startsWith(name)) && (best == null || f.size() > best.size())) best = f;
                }
                if (best == null) { System.out.println("TREN " + name + ": sin formación con cabina"); n = 0; return; }
                cars = best.size();
                note = best.stream().map(p -> p.car().name().replaceAll("_.*", "") + (p.car().flipped() ? "<" : ">")).collect(java.util.stream.Collectors.joining("+")) + " ";
                for (var p : best) {
                    var c = p.car();
                    var v = c.vox(m.alongX);
                    int u = u0 + p.at(), h = c.wide() / 2, y0 = m.y + 1 - c.low();
                    for (int x = 0; x < v.sx; x++) for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) {
                        var b = v.get(x, y, z);
                        if (b == null || b.isAir()) continue;
                        var q = at(u + (m.alongX ? x : z), 3 - h + (m.alongX ? z : x), y0 + y);
                        l.setBlock(q, b, 18);
                        var t = v.tagAt(x, y, z);
                        var be = l.getBlockEntity(q);
                        if (t != null && be != null) be.loadWithComponents(t, l.registryAccess());
                    }
                    for (double[] g : Models.glue(c)) {
                        var a = at(u, 3 - h, y0);
                        double sx = m.alongX ? g[3] : g[5], sz = m.alongX ? g[5] : g[3];
                        double x = a.getX() + (m.alongX ? g[0] : g[2]), y = a.getY() + g[1], z = a.getZ() + (m.alongX ? g[2] : g[0]);
                        l.addFreshEntity(new com.simibubi.create.content.contraptions.glue.SuperGlueEntity(l, new net.minecraft.world.phys.AABB(x, y, z, x + sx, y + g[4], z + sz)));
                    }
                }
                phase = 1; n = 0;
            } else if (phase == 1) {
                if (!joined && !(joined = Trains.rails(l, stop.chunks(), stop.tracks()))) { n = 0; return; }
                if (n < 30) return;
                if (l.getBlockEntity(stop.at()) instanceof com.simibubi.create.content.trains.station.StationBlockEntity s) {
                    if (s.getStation() == null) { if (n > 200) { say("la estación no encuentra su vía"); } return; }
                    s.enterAssemblyMode(null); s.assemble(new java.util.UUID(0, 0));
                    String err = "";
                    try { var f = s.getClass().getDeclaredField("lastException"); f.setAccessible(true); var x = (com.simibubi.create.content.contraptions.AssemblyException) f.get(s); if (x != null) err = x.component.getString() + " " + x.getPosition(); } catch (Exception e) { err = e.toString(); }
                    s.exitAssemblyMode();
                    if (trains.isEmpty()) { if (n > 80 || !err.isEmpty()) say("NO SE MONTA " + err); return; }
                    var t = trains.values().iterator().next();
                    int blocks = 0;
                    for (var c : t.carriages) { int[] k = {0}; c.forEachPresentEntity(e -> k[0] = e.getContraption().getBlocks().size()); blocks += k[0]; }
                    note += t.carriages.size() + " vagones de " + cars + (t.carriages.size() == cars ? "" : " MAL") + ", " + blocks + " bloques, dos sentidos " + t.doubleEnded;
                    lo = hi = start = u(t); phase = 2; n = 0; still = 0;
                } else if (n > 60) say("sin estación en " + stop.at());
            } else {
                if (trains.isEmpty()) { say("desaparece al circular"); return; }
                var t = trains.values().iterator().next();
                if (t.derailed || t.graph == null) { say(note + " DESCARRILA en " + t.speed); return; }
                left = 2; dir = phase == 2 ? 1 : -1;
                double u = u(t);
                lo = Math.min(lo, u); hi = Math.max(hi, u);
                still = n > 40 && Math.abs(t.speed) < .01 ? still + 1 : 0;
                if (still < 20 && n < 900) return;
                note += String.format(java.util.Locale.ROOT, "; %s hasta %.0f", phase == 2 ? "ida" : "vuelta", u - start);
                if (phase == 2) { phase = 3; n = 0; still = 0; } else say("BIEN");
            }
        }

        private void say(String s) { System.out.println("TREN " + name + ": " + s + " | " + note); left = 0; phase = 0; n = 0; note = ""; }
    }

    /** Jugador de mentira, para lo que solo se genera cuando hay alguien cerca. */
    private static net.minecraft.server.level.ServerPlayer fake;
    private static io.netty.channel.embedded.EmbeddedChannel wire;

    public static void player(net.minecraft.server.level.ServerLevel l, double x, double y, double z) {
        if (fake == null) {
            var c = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("prueba".getBytes()), "prueba"), false);
            fake = new net.minecraft.server.level.ServerPlayer(l.getServer(), l, c.gameProfile(), c.clientInformation());
            var n = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            wire = new io.netty.channel.embedded.EmbeddedChannel(n);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(n);
            l.getServer().getPlayerList().placeNewPlayer(n, fake, c);
            fake.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        }
        fake.getAbilities().flying = true;
        fake.moveTo(x, y, z, 0, 0);
        l.getChunkSource().move(fake);
        wire.outboundMessages().clear();
    }

    public static void order(net.minecraft.server.MinecraftServer s, String c) {
        s.getCommands().performPrefixedCommand((fake == null ? s.createCommandSourceStack() : fake.createCommandSourceStack().withPermission(4)).withSource(new net.minecraft.commands.CommandSource() {
            public void sendSystemMessage(net.minecraft.network.chat.Component m) { System.out.println("DEV   > " + m.getString()); }
            public boolean acceptsSuccess() { return true; }
            public boolean acceptsFailure() { return true; }
            public boolean shouldInformAdmins() { return false; }
        }), c);
    }

    /** Lo hecho junto a la vía de otros mods. */
    public static void lines(net.minecraft.server.level.ServerLevel l) { System.out.println("DEV lineas: " + Lines.state(l)); for (String s : Lines.LOG) System.out.println("DEV   " + s); }

    /** Como si otro mod acabara de poner vía en esos chunks. */
    public static void sweep(net.minecraft.server.level.ServerLevel l, java.util.List<net.minecraft.world.level.ChunkPos> c) { Lines.allow(l, c); }

    /** Chunks con vía ajena, y si un bloque de vía de ese chunk es de fuera. */
    public static java.util.Collection<Long> railed(net.minecraft.server.level.ServerLevel l) { return Lines.railed(l); }
    public static java.util.function.Predicate<net.minecraft.core.BlockPos> foreign(com.fallencities.plan.WorldPlan p, net.minecraft.world.level.chunk.LevelChunk c) { return Lines.foreign(p, c.getPos()); }

    /** Arregla ya el cruce de la vía recién puesta en esos chunks. */
    public static void cross(net.minecraft.server.level.ServerLevel l, java.util.List<net.minecraft.world.level.ChunkPos> c) { Lines.force(l, c); }

    public static java.util.List<String> done() { return Lines.LOG; }

    /** Molinos: los que esperan, los montados, lo gastado en total y en la peor pasada (ms). */
    public static double[] rotors() { return new double[]{Rotors.waiting(), Rotors.made, Rotors.nanos / 1e6, Rotors.worst / 1e6}; }

    /** Da por cargado de nuevo el chunk: sus molinos marcados pasan a esperar. */
    public static void reload(net.minecraft.world.level.chunk.LevelChunk c) { Rotors.loaded(new net.neoforged.neoforge.event.level.ChunkEvent.Load(c, false)); }
}
