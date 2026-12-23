package com.fallencities;

import com.fallencities.build.Vox;
import com.fallencities.util.Rand;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlockEntity;
import com.simibubi.create.content.trains.entity.AddTrainPacket;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.entity.TravellingPoint.SteerDirection;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphHelper;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import com.simibubi.create.content.trains.graph.TrackNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Trenes propios sobre la vía de otros mods. Se montan en el aire, vagón a vagón y sin tocar nada del suelo, y aparecen lejos
 * de los jugadores. Van y vienen solos; en cuanto alguien toma los mandos o les pone un horario, son suyos.
 */
final class LineTrains {
    /** Bloques que se miran por delante, y lo que se recorre alejándose del jugador antes de soltar el tren. */
    private static final int LOOK = 64, AWAY = 480;
    /** Lo que más ha tardado un tick de montaje y uno de conducción, en nanosegundos. */
    static long worstBuild, worstDrive;

    /** Tren en marcha: sentido, ticks de parada que le quedan y desvío que toma. */
    static final class Run {
        int dir, wait;
        Run(int dir) { this.dir = dir; }
    }

    /* ---------- montaje ---------- */

    /** Un tren a medio montar. */
    static final class Yard {
        final List<Models.Part> parts;
        final BlockPos sky;
        final TrackGraph graph;
        final TravellingPoint head;
        final List<CarriageContraption> bodies = new ArrayList<>();
        final List<Carriage> cars = new ArrayList<>();
        final List<Integer> gaps = new ArrayList<>();
        private TravellingPoint at;
        private double done;
        private int tail;

        /** head = punto de la vía donde queda el primer bogie, mirando hacia donde saldrá; sky = hueco en el aire donde se monta. */
        Yard(List<Models.Part> parts, BlockPos sky, TrackGraph graph, TravellingPoint head) { this.parts = parts; this.sky = sky; this.graph = graph; this.head = head; at = copy(head); }

        /** Monta un vagón. 1 = tren listo, 0 = sigue, -1 = no se puede. */
        int step(ServerLevel l) {
            Models.Part p = parts.get(cars.size());
            Models.Car c = p.car();
            Vox v = c.vox(true);
            BlockPos o = sky.offset(0, 0, -(c.wide() / 2));
            BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
            for (int x = -1; x <= v.sx; x++) for (int y = -1; y <= v.sy; y++) for (int z = -1; z <= v.sz; z++) if (!l.isLoaded(q.setWithOffset(o, x, y, z)) || !l.getBlockState(q).isAir()) return -1;
            CarriageContraption body = new CarriageContraption(Direction.EAST);
            List<SuperGlueEntity> glue = new ArrayList<>();
            boolean ok = false;
            try {
                for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
                    BlockState s = v.get(x, y, z);
                    if (s == null || s.isAir()) continue;
                    q.setWithOffset(o, x, y, z);
                    l.setBlock(q, s, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_INVISIBLE);
                    var t = v.tagAt(x, y, z);
                    BlockEntity be = t == null ? null : l.getBlockEntity(q);
                    if (be != null) be.loadWithComponents(t, l.registryAccess());
                }
                for (double[] g : Models.glue(c)) {
                    SuperGlueEntity e = new SuperGlueEntity(l, new AABB(o.getX() + g[0], o.getY() + g[1], o.getZ() + g[2], o.getX() + g[0] + g[3], o.getY() + g[1] + g[4], o.getZ() + g[2] + g[5]));
                    l.addFreshEntity(e);
                    glue.add(e);
                }
                BlockPos first = o.offset(c.first(), c.low(), c.wide() / 2);
                if (!body.assemble(l, first)) return -1;
                CarriageBogey a = bogey(l, first, p.at() + c.first()), b = null;
                int span = 0;
                if (body.getSecondBogeyPos() != null) { span = c.last() - c.first(); b = bogey(l, body.getSecondBogeyPos(), p.at() + c.last()); if (b == null) return -1; }
                if (a == null) return -1;
                if (!cars.isEmpty()) gaps.add(p.at() + c.first() - tail);
                tail = p.at() + c.last();
                bodies.add(body);
                cars.add(new Carriage(a, b, span));
                body.removeBlocksFromWorld(l, BlockPos.ZERO);
                body.expandBoundsAroundAxis(Direction.Axis.Y);
                ok = true;
            } catch (com.simibubi.create.content.contraptions.AssemblyException e) {
                FallenCities.LOG.warn("[FallenCities] no se pudo montar {}: {}", c.name(), e.component.getString());
            } finally {
                for (SuperGlueEntity e : glue) e.discard();
                for (int y = v.sy - 1; y >= 0; y--) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) if (!l.getBlockState(q.setWithOffset(o, x, y, z)).isAir()) { l.removeBlockEntity(q); l.setBlock(q, com.fallencities.build.B.AIR, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS); }
            }
            return !ok ? -1 : cars.size() == parts.size() ? 1 : 0;
        }

        /** Bogie a u bloques por detrás del primero, con sus dos ejes ya sobre la vía. */
        private CarriageBogey bogey(ServerLevel l, BlockPos p, int u) {
            if (!(l.getBlockState(p).getBlock() instanceof AbstractBogeyBlock<?> t) || !(l.getBlockEntity(p) instanceof AbstractBogeyBlockEntity e)) return null;
            double half = t.getWheelPointSpacing() / 2;
            TravellingPoint a = back(u - half), b = a == null ? null : back(u + half);
            return b == null ? null : new CarriageBogey(t, false, e.getBogeyData(), a, b);
        }

        private TravellingPoint back(double u) {
            double d = u - done;
            if (Math.abs(d) > 1e-6) { at.travel(graph, -d, straight(at)); if (at.blocked) return null; }
            done = u;
            return copy(at);
        }

        /** Lo pone en circulación. */
        Train launch(ServerLevel l, String name) {
            Train t = new Train(UUID.randomUUID(), null, graph, cars, gaps, bodies.stream().anyMatch(CarriageContraption::hasBackwardControls), 0);
            t.name = Component.literal(name);
            for (int i = 0; i < cars.size(); i++) cars.get(i).setContraption(l, bodies.get(i));
            t.collectInitiallyOccupiedSignalBlocks();
            Create.RAILWAYS.addTrain(t);
            CatnipServices.NETWORK.sendToAllClients(new AddTrainPacket(t));
            return t;
        }
    }

    static TravellingPoint copy(TravellingPoint p) { return new TravellingPoint(p.node1, p.node2, p.edge, p.position, false); }

    private static TravellingPoint.ITrackSelector straight(TravellingPoint p) { return p.steer(SteerDirection.NONE, new Vec3(0, 1, 0)); }

    /**
     * Sitio para un tren de len bloques: desde la vía recta at se aleja de from cuanto pueda, sin salir de donde ok deja. El punto
     * devuelto mira hacia from. Null si la línea es corta, ya tiene un tren cerca o el grafo aún no la conoce.
     */
    static TravellingPoint place(ServerLevel l, BlockPos at, Direction axis, int len, Vec3 from, BiPredicate<Double, Double> ok, TrackGraph[] out) {
        TravellingPoint best = null;
        double far = 0;
        for (Direction.AxisDirection s : Direction.AxisDirection.values()) {
            TrackGraphLocation g = TrackGraphHelper.getGraphLocationAt(l, at, s, new Vec3(axis.getStepX(), 0, axis.getStepZ()));
            if (g == null) return null;
            TrackNode a = g.graph.locateNode(g.edge.getFirst()), b = g.graph.locateNode(g.edge.getSecond());
            TrackEdge e = a == null || b == null ? null : g.graph.getConnectionsFrom(a).get(b);
            if (e == null) return null;
            TravellingPoint p = new TravellingPoint(a, b, e, g.position, false);
            double gone = 0;
            while (gone < AWAY) {
                TravellingPoint q = copy(p);
                double m = q.travel(g.graph, 16, straight(q));
                Vec3 v = q.getPosition(g.graph);
                if (q.blocked || m < 15.5 || !ok.test(v.x, v.z)) break;
                p = q; gone += m;
            }
            if (gone < len + 40) continue;
            // vuelve lo que mide el tren: la cola queda en el extremo y la cabeza mira hacia atrás
            p.reverse(g.graph);
            p.travel(g.graph, len + 12, straight(p));
            double d = p.getPosition(g.graph).distanceTo(from);
            if (!p.blocked && d > far && d > 90) { far = d; best = p; out[0] = g.graph; }
        }
        if (best == null) return null;
        Vec3 v = best.getPosition(out[0]);
        return anyNear(v, 320) ? null : best;
    }

    /** ¿Hay algún tren montado a menos de d? */
    static boolean anyNear(Vec3 v, double d) {
        for (Train t : Create.RAILWAYS.trains.values()) for (Carriage c : t.carriages) if (c.getLeadingPoint().edge != null && t.graph != null && c.getLeadingPoint().getPosition(t.graph).distanceTo(v) < d) return true;
        return false;
    }

    /* ---------- conducción ---------- */

    /** Cada tick: mantiene la marcha. Cada 10: mira si se acaba la vía o hay otro tren, y entonces frena, espera y se da la vuelta. */
    static void drive(Map<UUID, Run> runs, long tick, BiPredicate<Double, Double> ok) {
        long t0 = System.nanoTime();
        for (Iterator<Map.Entry<UUID, Run>> i = runs.entrySet().iterator(); i.hasNext();) {
            var e = i.next();
            Train t = Create.RAILWAYS.trains.get(e.getKey());
            Run r = e.getValue();
            if (t == null || t.derailed || t.runtime.getSchedule() != null || t.navigation.destination != null || held(t)) { i.remove(); continue; }
            if (t.graph == null) continue;
            if (r.wait > 0) {
                if (Math.abs(t.speed) > .001) { t.manualTick = true; t.targetSpeed = 0; t.approachTargetSpeed(1); continue; }
                if (--r.wait == 0) { r.dir = -r.dir; t.manualSteer = SteerDirection.values()[(int) Math.floorMod(Rand.hash(t.id.getLeastSignificantBits(), tick, 1), 3L)]; }
                continue;
            }
            if ((tick + (t.id.hashCode() & 7)) % 10 == 0 && !clear(t, r.dir, ok)) { r.wait = 260; continue; }
            t.manualTick = true;
            t.targetSpeed = Math.min(t.maxSpeed(), t.maxTurnSpeed()) * .85 * r.dir;
            t.approachTargetSpeed(1);
        }
        worstDrive = Math.max(worstDrive, System.nanoTime() - t0);
    }

    /** ¿Lo lleva alguien? */
    private static boolean held(Train t) {
        boolean[] k = {false};
        for (Carriage c : t.carriages) c.forEachPresentEntity(e -> k[0] |= e.getControllingPlayer().isPresent());
        return k[0];
    }

    private static boolean clear(Train t, int dir, BiPredicate<Double, Double> ok) {
        TravellingPoint p = copy(dir > 0 ? t.carriages.get(0).getLeadingPoint() : t.carriages.get(t.carriages.size() - 1).getTrailingPoint());
        if (p.edge == null) return false;
        Set<TrackEdge> way = new HashSet<>();
        Vec3 from = p.getPosition(t.graph);
        for (int d = 0; d < LOOK; d += 8) {
            p.travel(t.graph, 8 * dir, p.steer(t.manualSteer, new Vec3(0, 1, 0)));
            if (p.blocked) return false;
            way.add(p.edge);
            TrackEdge o = t.graph.getConnectionsFrom(p.node2).get(p.node1);
            if (o != null) way.add(o);
        }
        Vec3 v = p.getPosition(t.graph);
        if (!ok.test(v.x, v.z)) return false;
        for (Train o : Create.RAILWAYS.trains.values()) {
            if (o == t || o.graph != t.graph) continue;
            for (Carriage c : o.carriages) for (TravellingPoint q : new TravellingPoint[]{c.getLeadingPoint(), c.getTrailingPoint()}) if (q.edge != null && way.contains(q.edge)) {
                Vec3 w = q.getPosition(o.graph);
                // en la misma vía y por delante
                if (w.distanceTo(from) < LOOK + 30 && w.subtract(from).dot(v.subtract(from)) > 0) return false;
            }
        }
        return true;
    }

    private LineTrains() {}
}
