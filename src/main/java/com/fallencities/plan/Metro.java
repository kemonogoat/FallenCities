package com.fallencities.plan;

import java.util.ArrayList;
import java.util.List;

/** Línea de metro recta bajo una avenida. y = altura de las vías. */
public final class Metro {
    public static final int HALF = 22;
    public final City city;
    public final boolean alongX;
    /** Coordenada fija (z si va en x). */
    public final int line, u0, u1, y;
    public final long seed;
    public final List<Station> stations = new ArrayList<>();

    /** Estación centrada en u; works = conserva luz y tren. */
    public record Station(int u, String name, boolean works) {}

    Metro(City c, boolean alongX, int line, int u0, int u1, int y, long seed) { city = c; this.alongX = alongX; this.line = line; this.u0 = u0; this.u1 = u1; this.y = y; this.seed = seed; }

    void add(int u, String name) { stations.add(new Station(u, name, stations.isEmpty())); }

    public Station at(int u) {
        for (Station s : stations) if (Math.abs(u - s.u) <= HALF) return s;
        return null;
    }

    /** Entre las dos primeras estaciones la vía está intacta: por ahí circula el tren que funciona. */
    public boolean intact(int u) { return u >= first() && u <= last(); }

    public int first() { return stations.get(0).u - HALF - 6; }

    public int last() { return stations.get(stations.size() > 1 ? 1 : 0).u + HALF + 6; }
}
