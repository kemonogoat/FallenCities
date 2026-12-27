package com.fallencities.plan;

import java.util.ArrayList;
import java.util.List;

/**
 * Tramo recto de una línea de metro, bajo una avenida. y = altura de las vías. Los tramos de una misma línea se unen con
 * {@link Bend}; cada uno tiene sus propias coordenadas u (a lo largo) y o (a lo ancho, 0 = eje de la avenida).
 */
public final class Metro {
    /** Medio andén. Las vías de una estación son rectas en todo ese largo. */
    public static final int HALF = 38;
    public final City city;
    public final boolean alongX;
    /** Coordenada fija (z si va en x). */
    public final int line, u0, u1, y;
    public final long seed;
    /** La primera de la lista es la que funciona, si el tramo tiene alguna. */
    public final List<Station> stations = new ArrayList<>();
    /** Número de línea en la ciudad: decide su color. */
    public final int number;
    /** ¿Sigue la línea en una curva por ese extremo? */
    public final boolean open0, open1;
    /** Puntos donde se cruza con otra línea, por arriba o por abajo. */
    final List<Integer> over = new ArrayList<>();
    /** Chunks que pisa la vía unida de toda la línea, curvas incluidas. */
    public List<long[]> rails = List.of();
    /** x, z de la otra estación a la que llega el tren de este tramo (puede estar tras la curva), o null. */
    public int[] end;
    /** Lado (1 o -1) de la vía que queda libre de vagones de una estación a la otra. */
    public int clear = 1;
    private int a = 1, b = 0, c0 = 1, c1 = 0;

    /** Estación centrada en u; works = conserva luz y tren; at = vestíbulo y bocas. */
    public record Station(int u, String name, boolean works, Halt at) {}

    Metro(City c, boolean alongX, int line, int u0, int u1, int y, long seed, int number, boolean open0, boolean open1) {
        city = c; this.alongX = alongX; this.line = line; this.u0 = u0; this.u1 = u1; this.y = y; this.seed = seed; this.number = number; this.open0 = open0; this.open1 = open1;
    }

    public Station at(int u) {
        for (Station s : stations) if (Math.abs(u - s.u) <= HALF) return s;
        return null;
    }

    void keep(int from, int to) { a = from; b = to; }

    void join(int from, int to) { c0 = from; c1 = to; }

    /** La vía no tiene cortes entre la primera y la última estación de la línea. */
    public boolean joined(int u) { return u >= c0 && u <= c1; }

    public boolean joined(int from, int to) { return from <= c1 && to >= c0; }

    /** Entre las dos estaciones en servicio el túnel está entero: por ahí circula el tren que funciona. Vacío en los demás tramos. */
    public boolean intact(int u) { return u >= a && u <= b; }

    public int first() { return a; }

    public int last() { return b; }

    /** ¿Hay otra línea encima o debajo a menos de m bloques? */
    public boolean crossed(int u, int m) { for (int c : over) if (Math.abs(c - u) < m) return true; return false; }
}
