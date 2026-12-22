package com.fallencities.plan;

import com.fallencities.FCConfig;
import com.fallencities.FallenCities;
import com.fallencities.util.Memo;
import com.fallencities.util.Rand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Todo lo planeado en el mundo. Se calcula bajo demanda y es función pura de la semilla y el terreno. */
public final class WorldPlan {
    private static volatile WorldPlan cur;
    private static volatile ChunkGenerator other;

    public final ChunkGenerator gen;
    public final Terrain t;
    public final long seed;
    public final int spacing;
    private final Memo<Site> sites = new Memo<>(this::site);
    private final Memo<City> cities = new Memo<>(this::city);
    private final Memo<Road> roads = new Memo<>(this::road);
    private final Memo<Cable> cables = new Memo<>(this::cable);

    private WorldPlan(ServerLevel l) {
        gen = l.getChunkSource().getGenerator();
        seed = l.getSeed() ^ 0xFA11E4C171E5L;
        t = new Terrain(gen, l.getChunkSource().randomState(), l);
        spacing = FCConfig.SPACING.get();
    }

    /** Plan del mundo superior si este generador es el suyo; null en otras dimensiones. */
    public static WorldPlan of(ChunkGenerator g) {
        WorldPlan p = cur;
        if (p != null && p.gen == g) return p;
        if (g == other) return null;
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        ServerLevel l = s == null ? null : s.overworld();
        if (l == null) return null;
        if (l.getChunkSource().getGenerator() != g) { other = g; return null; }
        synchronized (WorldPlan.class) {
            if (cur == null || cur.gen != g) cur = new WorldPlan(l);
            return cur;
        }
    }

    public static WorldPlan of(ServerLevel l) { return of(l.getChunkSource().getGenerator()); }

    public static void clear() { cur = null; other = null; }

    /* ---------- ciudades ---------- */

    /** Busca en la celda el sitio más llano y seco; si todo es montaña o mar, no hay ciudad. */
    private Site site(long k) {
        int gx = Memo.a(k), gz = Memo.b(k);
        Rand r = new Rand(Rand.hash(seed, gx, gz));
        if (!r.chance(FCConfig.CHANCE.get())) return null;
        int lo = FCConfig.MIN_RADIUS.get(), hi = Math.max(lo, Math.min(FCConfig.MAX_RADIUS.get(), spacing * 2 / 5));
        int full = r.i(lo, hi);
        // en terreno difícil se va probando con ciudades más pequeñas
        for (int q = 0; q < 3; q++) {
            int want = (int) (full * (1 - q * .22)), bx = 0, bz = 0;
            double best = 1e9;
            for (int c = 0; c < 16; c++) {
                int x = (int) ((gx + r.d(.24, .76)) * spacing), z = (int) ((gz + r.d(.24, .76)) * spacing);
                double s = score(x, z, want);
                if (s < best) { best = s; bx = x; bz = z; }
            }
            if (best < 11 + q * 2.5) return new Site(gx, gz, bx, bz, want, r.next());
        }
        return null;
    }

    /** Rugosidad media en bloques más castigo por agua. */
    private double score(int x, int z, int R) {
        double[] h = new double[49];
        int n = 0, wet = 0;
        for (int j = -3; j <= 3; j++) for (int i = -3; i <= 3; i++) {
            if (i * i + j * j > 13) continue;
            int y = t.near(x + i * R / 4, z + j * R / 4);
            if (y < t.sea - 1) wet++;
            h[n++] = Math.max(y, t.sea);
        }
        Arrays.sort(h, 0, n);
        double m = h[n / 2], s = 0;
        for (int i = 0; i < n; i++) s += Math.min(40, Math.abs(h[i] - m));
        return s / n + (wet > n * .3 ? 100 : wet * 45.0 / n);
    }

    private City city(long k) {
        Site s = sites.get(k);
        if (s == null) return null;
        long a = System.nanoTime();
        City c = new City(Names.city(seed, s.gx(), s.gz()), s.seed(), s.cx(), s.cz(), s.R(), t);
        FallenCities.LOG.info("[FallenCities] {} planeada en {} {} (radio {}, {} parcelas) en {} ms", c.name, c.cx, c.cz, c.R, c.lots.size(), (System.nanoTime() - a) / 1_000_000);
        return c;
    }

    public Site siteAt(int gx, int gz) { return sites.get(Memo.key(gx, gz)); }

    public City cityAt(Site s) { return s == null ? null : cities.get(Memo.key(s.gx(), s.gz())); }

    /** Ciudad cuyo recinto toca el punto con margen m. */
    public City cityNear(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s != null && Math.abs(x - s.cx()) <= s.R() + 48 + m && Math.abs(z - s.cz()) <= s.R() + 48 + m) return cityAt(s);
        }
        return null;
    }

    /** ¿Está el punto dentro del contorno? Barato: no planea la ciudad. */
    public boolean inCity(int x, int z, int m) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s != null && Math.hypot(x - s.cx(), z - s.cz()) <= s.R() * 1.08 + m) return true;
        }
        return false;
    }

    public Site nearest(int x, int z, int rings) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        Site best = null;
        double bd = 1e18;
        for (int q = 0; q <= rings; q++) {
            for (int j = -q; j <= q; j++) for (int i = -q; i <= q; i++) {
                if (Math.max(Math.abs(i), Math.abs(j)) != q) continue;
                Site s = siteAt(gx + i, gz + j);
                if (s == null) continue;
                double d = Math.hypot(x - s.cx(), z - s.cz());
                if (d < bd) { bd = d; best = s; }
            }
            if (best != null && q > 0) break;
        }
        return best;
    }

    /* ---------- carreteras ---------- */

    /** Clave: celda y dirección (0 este, 1 sur, 2 diagonal). */
    private Road road(long k) {
        int gz = Memo.b(k), a = Memo.a(k), dir = Math.floorMod(a, 3), gx = Math.floorDiv(a, 3);
        Site s = siteAt(gx, gz), o = target(gx, gz, dir);
        if (s == null || o == null) return null;
        long t0 = System.nanoTime();
        Road r = Road.build(this, cityAt(s), cityAt(o), Rand.hash(seed ^ 0x0AD, a, gz));
        FallenCities.LOG.info("[FallenCities] carretera {} - {}: {} en {} ms", cityAt(s).name, cityAt(o).name, r == null ? "sin paso" : r.n + " bloques", (System.nanoTime() - t0) / 1_000_000);
        return r;
    }

    private Site target(int gx, int gz, int dir) {
        if (dir == 2) return Rand.at(seed ^ 0xD1A6, gx, gz) < .22 ? siteAt(gx + 1, gz + 1) : null;
        for (int q = 1; q <= 2; q++) { Site o = siteAt(gx + (dir == 0 ? q : 0), gz + (dir == 1 ? q : 0)); if (o != null) return o; }
        return null;
    }

    public List<Road> roadsNear(int x, int z, int m) {
        if (!FCConfig.ROADS.get()) return List.of();
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        List<Road> l = null;
        for (int j = -2; j <= 1; j++) for (int i = -2; i <= 1; i++) for (int d = 0; d < 3; d++) {
            Site s = siteAt(gx + i, gz + j);
            if (s == null) continue;
            Site o = target(gx + i, gz + j, d);
            if (o == null) continue;
            int q = Road.MARGIN + m;
            if (x < Math.min(s.cx(), o.cx()) - q || x > Math.max(s.cx(), o.cx()) + q || z < Math.min(s.cz(), o.cz()) - q || z > Math.max(s.cz(), o.cz()) + q) continue;
            Road r = roads.get(Memo.key((gx + i) * 3 + d, gz + j));
            if (r != null) { if (l == null) l = new ArrayList<>(3); l.add(r); }
        }
        return l == null ? List.of() : l;
    }

    /* ---------- teleféricos ---------- */

    private Cable cable(long k) { return Cable.build(this, cities.get(k)); }

    public Cable cableNear(int x, int z) {
        int gx = Math.floorDiv(x, spacing), gz = Math.floorDiv(z, spacing);
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            Site s = siteAt(gx + i, gz + j);
            if (s != null && Math.hypot(x - s.cx(), z - s.cz()) <= s.R() + Cable.REACH + 60) return cables.get(Memo.key(s.gx(), s.gz()));
        }
        return null;
    }

    /* ---------- consulta ---------- */

    public Cols cols(int chunkX, int chunkZ) {
        Cols c = new Cols(chunkX, chunkZ);
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8;
        City city = cityNear(x, z, Cols.N);
        if (city != null) city.sample(c);
        for (Road r : roadsNear(x, z, 32)) r.sample(c);
        return c;
    }

    /** ¿Debe quedar libre de estructuras ajenas? */
    public boolean reserved(int chunkX, int chunkZ) {
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8;
        if (inCity(x, z, 96)) return true;
        for (Road r : roadsNear(x, z, 48)) if (r.near(chunkX, chunkZ, 3)) return true;
        return false;
    }
}
