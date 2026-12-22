package com.fallencities.plan;

import com.fallencities.util.Rand;

/** Nombres de ciudades y estaciones. */
final class Names {
    private static final String[] A = {"San ", "Santa ", "Puerto ", "Villa", "Monte", "Valde", "Torre", "Nueva ", "Alto ", "Fuente", "Castro", "Campo"};
    private static final String[] B = {"cardo", "luz", "clara", "mora", "roble", "negra", "blanca", "rey", "sauce", "lobos", "marga", "ceniza", "robledo", "hierro", "salina", "aurora", "piedra", "verde", "olmo", "alba"};
    private static final String[] ST = {"Plaza Mayor", "Universidad", "Hospital", "Mercado", "Estadio", "Los Olmos", "Puerta Sur", "Catedral", "Ayuntamiento", "Museo", "Parque Norte", "Teatro", "Industria", "La Fuente", "Embarcadero", "Republica", "Constitucion", "Jardines"};

    static String city(Rand r) {
        String a = r.pick(A), b = r.pick(B);
        return a.endsWith(" ") ? a + Character.toUpperCase(b.charAt(0)) + b.substring(1) : a + b;
    }

    static String station(Rand r) { return r.pick(ST); }
}
