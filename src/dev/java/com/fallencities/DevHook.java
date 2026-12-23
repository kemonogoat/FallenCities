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

    /** Conduce todos los trenes montados durante left ticks, en el sentido de dir. */
    public static int left, dir = 1;

    public static void drive() {
        if (wire != null) wire.outboundMessages().clear();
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

    public static void state() {
        for (var t : com.simibubi.create.Create.RAILWAYS.trains.values()) {
            StringBuilder b = new StringBuilder();
            for (var c : t.carriages) { var p = c.getLeadingPoint().getPosition(t.graph); b.append(String.format(java.util.Locale.ROOT, " (%.0f %.0f %.0f)", p.x, p.y, p.z)); c.forEachPresentEntity(e -> b.append("+")); }
            System.out.println("DEV   tren " + t.name.getString() + " vel " + t.speed + " vagones " + t.carriages.size() + " dos sentidos " + t.doubleEnded + " descarrilado " + t.derailed + " en" + b);
        }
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
}
