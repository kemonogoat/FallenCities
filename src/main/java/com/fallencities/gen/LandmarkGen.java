package com.fallencities.gen;

import com.fallencities.Struct;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.plan.WorldPlan;
import com.fallencities.util.Noise;
import net.minecraft.world.level.block.state.BlockState;

/** Reparte el dibujo de las estructuras de plan/Landmarks. Las de tierra reciben el recinto ya llano a la cota g. */
public final class LandmarkGen {
    /** Tiempo y chunks por tipo; los leen las pruebas de src/dev. */
    public static final java.util.concurrent.atomic.AtomicLongArray NANOS = new java.util.concurrent.atomic.AtomicLongArray(Struct.values().length), CHUNKS = new java.util.concurrent.atomic.AtomicLongArray(Struct.values().length);

    static void run(W w, WorldPlan p) {
        for (Landmarks.Spot s : p.landmarks.touching(w.x0 + 8, w.z0 + 8, Landmarks.APRON + 12)) {
            long t0 = System.nanoTime();
            Struct old = w.struct;
            w.struct = s.type;
            Outskirts.Land l = new Outskirts.Land(w);
            boolean wild = s.type == Struct.MOUNTAIN_MILL || s.type == Struct.WINDFARM || s.type == Struct.GOLDEN_GATE; // siguen el terreno: ni se allanan ni pierden la vegetación
            boolean under = s.type.place == Struct.Place.UNDER; // arriba solo tocan la entrada
            if (s.type.place == Struct.Place.LAND && !wild) level(w, l, s, p);
            boolean in = s.x0 < w.x0 + 16 && s.x0 + s.sizeX() > w.x0 && s.z0 < w.z0 + 16 && s.z0 + s.sizeZ() > w.z0;
            if (s.type == Struct.BACKROOMS) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | BunkerGen.DEEP); // ni lagos, mazmorras o geodas que se metan desde el chunk de al lado
            else if (in) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | (under ? CityGen.UNDER | (Math.max(Math.abs(w.x0 + 8 - s.x), Math.abs(w.z0 + 8 - s.z)) < (s.type == Struct.DERINKUYU ? 12 : com.fallencities.plan.Under.MOUTH + 8) ? CityGen.NATURE : 0) : wild ? 0 : CityGen.NATURE));
            switch (s.type) {
                case AIRPORT -> AirportGen.run(w, s, l, p);
                case MILITARY -> MilitaryGen.run(w, s, l, p);
                case HARBOR -> HarborGen.run(w, s, l, p);
                case LIBERTY -> LibertyGen.run(w, s, l, p);
                case OIL_RIG -> OilRigGen.run(w, s, l, p);
                case SURVIVOR_CAMP -> CampGen.run(w, s, l, p);
                case ABYSS -> AbyssGen.run(w, s, l);
                case LAUNCH -> LaunchGen.run(w, s, l, p);
                case SEABASE -> SeaBaseGen.run(w, s, l, p);
                case COLISEUM -> ColosseumGen.run(w, s, l, p);
                case OBSERVATORY -> ObservatoryGen.run(w, s, l, p);
                case ANTENNA -> AntennaGen.run(w, s, l, p);
                case SOLAR -> SolarGen.run(w, s, l, p);
                case DISH -> DishGen.run(w, s, l, p);
                case DUGA -> DugaGen.run(w, s, l, p);
                case WINDFARM -> WindfarmGen.run(w, s, l, p);
                case MOUNTAIN_MILL -> MillGen.run(w, s, l, p);
                case TRUCKSTOP -> TruckstopGen.run(w, s, l, p);
                case JUNKYARD -> JunkyardGen.run(w, s, l, p);
                case WATERWORKS -> WaterworksGen.run(w, s, l, p);
                case GREEK_ISLES -> IslesGen.run(w, s, l, p);
                case GOLDEN_GATE -> GateGen.run(w, s, l, p);
                case THEME_PARK -> ThemeParkGen.run(w, s, l, p);
                case SALT_MINE -> SaltMineGen.run(w, s, l, p);
                case CRYSTAL_CAVE -> CrystalGen.run(w, s, l, p);
                case CISTERN -> CisternGen.run(w, s, l, p);
                case DERINKUYU -> DerinkuyuGen.run(w, s, l, p);
                case UNDERCITY -> UndercityGen.run(w, s, l, p);
                case INVERTED_CITY -> InvertedGen.run(w, s, l);
                default -> { }
            }
            w.struct = old;
            NANOS.addAndGet(s.type.ordinal(), System.nanoTime() - t0); CHUNKS.incrementAndGet(s.type.ordinal());
        }
        long t0 = System.nanoTime();
        HarborGen.offshore(w, p); // la flota y los pantalanes del puerto llegan más lejos que su margen
        NANOS.addAndGet(Struct.HARBOR.ordinal(), System.nanoTime() - t0);
    }

    /** Recinto llano a la cota g y taludes tendidos alrededor, como en PlantGen. */
    static void level(W w, Outskirts.Land l, Landmarks.Spot s, WorldPlan p) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > s.apron() + 12) return;
        int sea = p.t.sea;
        com.fallencities.plan.Road way = p.access.road(s);
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            double e = s.dist(x, z);
            if (e > s.apron() || e > 0 && way != null && way.covers(x, z)) continue; // su carretera ya tiene la cota buena
            double f = Math.max(0, e - 4), q = s.fall(e), wob = (Noise.n2(s.seed, x / 9., z / 9.) - .5) * 3 * Math.min(1, f / 6);
            int t = l.top(x, z), y = f == 0 ? s.g : (int) Math.round(Math.max(s.g - q + wob, Math.min(s.g + q + wob, t)));
            if (t < sea - 6 && y < sea) continue;
            MastGen.level(w, l, x, z, y, e < 3, sea);
            if (y >= sea && w.get(x, y, z).is(net.minecraft.world.level.block.Blocks.DIRT) && w.get(x, y + 1, z).isAir()) w.set(x, y, z, "grass_block"); // relleno sobre agua
        }
    }

    /** Rellano alrededor de la entrada de lo que va bajo tierra: (u,v) y w x d son su caseta en el plano. La cuesta se come como mucho 9 bloques. */
    static void mouth(W w, Outskirts.Land l, Landmarks.Spot s, WorldPlan p, int u, int v, int wide, int deep) {
        int[] a = s.world(u, v), b = s.world(u + wide - 1, v + deep - 1);
        int x0 = Math.min(a[0], b[0]), x1 = Math.max(a[0], b[0]), z0 = Math.min(a[1], b[1]), z1 = Math.max(a[1], b[1]);
        for (int z = Math.max(w.z0, z0 - 11); z <= Math.min(w.z0 + 15, z1 + 11); z++) for (int x = Math.max(w.x0, x0 - 11); x <= Math.min(w.x0 + 15, x1 + 11); x++) {
            double e = Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1))), f = Math.max(0, e - 2) * .8;
            int t = l.top(x, z), y = (int) Math.round(Math.max(s.g - f, Math.min(s.g + f, t)));
            if (e <= 11 && y != t) MastGen.level(w, l, x, z, y, e < 3, p.t.sea);
        }
    }

    /** Copia un volumen con su capa de suelo en g, sin reescribir el aire que ya lo es. */
    static void blit(W w, Vox v, int ox, int g, int oz) {
        for (int x = Math.max(w.x0, ox); x < Math.min(w.x0 + 16, ox + v.sx); x++) for (int z = Math.max(w.z0, oz); z < Math.min(w.z0 + 16, oz + v.sz); z++) for (int y = 0; y < v.sy; y++) {
            BlockState b = v.get(x - ox, y, z - oz);
            if (b == null || b.isAir() && w.get(x, g - v.g + y, z).isAir()) continue;
            w.set(x, g - v.g + y, z, b, v.tagAt(x - ox, y, z - oz));
        }
        for (Vox.Ent e : v.ents) w.entity(ox + e.x(), g - v.g + e.y(), oz + e.z(), e.tag());
    }

    private LandmarkGen() {}
}
