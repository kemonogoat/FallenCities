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

    public static boolean train(net.minecraft.server.level.ServerLevel l, com.fallencities.plan.Metro m, net.minecraft.core.BlockPos at) {
        for (int i = 0; i < 4; i++) if (Trains.wake(l, m, at, 64)) return true;
        return false;
    }
}
