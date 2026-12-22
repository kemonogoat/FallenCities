package com.fallencities.plan;

import com.fallencities.util.Rand;

/** Nombres de ciudades y estaciones. */
final class Names {
    private static final String[] SAINT = {"San Telmo", "San Lázaro", "San Roque", "San Jacinto", "San Fermín", "San Isidro", "San Bruno", "San Gaspar", "Santa Clara", "Santa Lucía", "Santa Mora", "Santa Elvira", "Santa Inés", "Santa Brígida", "Santa Olalla", "Santa Marga"};
    private static final String[] A = {"Puerto ", "Villa", "Monte", "Valde", "Torre", "Nueva ", "Alto ", "Fuente", "Castro", "Campo", "Peña", "Rio", "Costa ", "Loma ", "Vega "};
    private static final String[] B = {"cardo", "luz", "clara", "mora", "roble", "negra", "blanca", "rey", "sauce", "lobos", "marga", "ceniza", "robledo", "hierro", "salina", "aurora", "piedra", "verde", "olmo", "alba", "cuervo", "niebla", "seca", "honda", "zarza", "encina", "plata", "cobre"};
    private static final String[] ST = {"Plaza Mayor", "Universidad", "Hospital", "Mercado", "Estadio", "Los Olmos", "Puerta Sur", "Catedral", "Ayuntamiento", "Museo", "Parque Norte", "Teatro", "Industria", "La Fuente", "Embarcadero", "República", "Constitución", "Jardines"};

    /** Recorre la lista sin repetir entre ciudades cercanas: dos celdas solo comparten nombre a decenas de miles de bloques. */
    static String city(long seed, int gx, int gz) {
        int n = SAINT.length + A.length * B.length;
        int i = (int) Math.floorMod((7L * gx + 31L * gz) * 169 + Math.floorMod(seed, 9973), (long) n);
        if (i < SAINT.length) return SAINT[i];
        i -= SAINT.length;
        String a = A[i % A.length], b = B[i / A.length];
        return a.endsWith(" ") ? a + Character.toUpperCase(b.charAt(0)) + b.substring(1) : a + (a.equals("Rio") && b.startsWith("r") ? "r" : "") + b;
    }

    static String station(Rand r) { return r.pick(ST); }
}
