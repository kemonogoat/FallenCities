package com.fallencities;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Cada tipo de estructura, con su apartado [estructuras.<clave>]: si se genera y qué mobs salen de sus spawners. */
public enum Struct {
    TOWN("town", "Pueblos."),
    METROPOLIS("metropolis", "Metrópolis."),
    METRO("metro", "Metro, con sus estaciones y túneles. Con false las ciudades no tienen metro."),
    STADIUM("stadium", "Estadios, dentro de las metrópolis."),
    MALL("mall", "Centros comerciales grandes, dentro de las metrópolis."),
    EIFFEL("eiffel", "Torre Eiffel con catacumbas, en alguna metrópolis."),
    CRATER("crater", "Ciudades muy raras con el cráter de una bomba nuclear."),
    SURVIVOR_BASE("survivor_base", "Grupo grande de supervivientes que ocupa un edificio entero de una metrópolis: uno por ciudad como mucho."),
    NUCLEAR("nuclear", "Centrales nucleares."),
    PRIPYAT("pripyat", "Prípiat: una metrópolis muy rara, abandonada entera, con la central de Chernóbil al lado. Todo es radiactivo."),
    AIRPORT("airport", "Aeropuertos gigantes.", 6000, .75, 420, 125, Place.LAND),
    MILITARY("military", "Bases militares.", 4600, .6, 90, 90, Place.LAND),
    HARBOR("harbor", "Ciudades costeras con playa, faro y un puerto con muelles y barcos grandes.", 2600, .85, 284, 140, Place.COAST),
    LIBERTY("liberty", "Isla de la Estatua de la Libertad.", 9000, .7, 75, 75, Place.SEA),
    OIL_RIG("oil_rig", "Plataformas petrolíferas, en el mar.", 3400, .7, 88, 88, Place.SEA),
    MINE("mine", "Minas a cielo abierto."),
    MINESHAFT("mineshaft", "Minas gigantes en las montañas, en lugar de las de Minecraft."),
    BUNKER("bunker", "Refugios subterráneos secretos."),
    SURVIVOR_CAMP("survivor_camp", "Campamentos aislados de supervivientes, lejos de las ciudades.", 1700, .6, 26, 26, Place.LAND),
    TOWER("tower", "Torres de comunicación."),
    LOST_TRAIN("lost_train", "Trenes abandonados en el campo y sobre las vías principales."),
    FARM("farm", "Casas de campo aisladas."),
    ABYSS("abyss", "Pozos sin fondo: un tubo vertical de 20 bloques de radio que atraviesa el mundo hasta el vacío.", 5200, .6, 34, 34, Place.LAND),
    LAUNCH("launch", "Estaciones de lanzamiento de cohetes, con dos plataformas.", 4800, .75, 120, 120, Place.LAND),
    SEABASE("seabase", "Bases submarinas: una grande y varias pequeñas unidas por túneles de cristal.", 3600, .75, 80, 80, Place.SEA),
    COLISEUM("coliseum", "Coliseos romanos en ruinas, solo en el desierto y muy raros.", 6400, .8, 92, 92, Place.LAND),
    OBSERVATORY("observatory", "Observatorios astronómicos, en sitios altos.", 3600, .6, 42, 42, Place.LAND),
    ANTENNA("antenna", "Campos de antenas gigantes: un radiotelescopio y sus parabólicas.", 4400, .6, 100, 84, Place.LAND),
    SOLAR("solar", "Campos de paneles solares.", 3000, .6, 150, 130, Place.LAND),
    DISH("dish", "Antena parabólica gigante y orientable, en un claro.", 5600, .6, 70, 70, Place.LAND),
    DUGA("duga", "Radar ruso Duga: un muro de antenas de más de 200 bloques de largo, con su pueblo militar abandonado.", 6800, .6, 140, 60, Place.LAND),
    WINDFARM("windfarm", "Parques eólicos.", 3400, .65, 110, 90, Place.LAND),
    MOUNTAIN_MILL("mountain_mill", "Molino gigante metido dentro de una montaña.", 6000, .7, 62, 66, Place.LAND),
    REFINERY("refinery", "Refinería junto a cada puerto, unida por tuberías. Solo cuenta si está activa: separacion y probabilidad no se usan.", 4600, .65, 92, 80, Place.LAND),
    TRUCKSTOP("truckstop", "Áreas de servicio de carretera.", 2600, .6, 36, 28, Place.LAND),
    JUNKYARD("junkyard", "Desguaces de coches.", 2400, .65, 88, 72, Place.LAND),
    WATERWORKS("waterworks", "Depuradoras de agua.", 3600, .6, 100, 85, Place.LAND),
    GREEK_ISLES("greek_isles", "Archipiélago griego: varias islas con un pueblo blanco repartido entre ellas, unidas por puentes y con su puerto.", 6000, .8, 200, 200, Place.SEA),
    GOLDEN_GATE("golden_gate", "Puentes colgantes rojos gigantes, enteros o derrumbados, entre dos ciudades vecinas. Aquí separacion es lo más lejos que pueden estar las dos ciudades, y probabilidad, la de cada pareja con agua en medio.", 5200, .75, 46, 290, Place.STRAIT),
    THEME_PARK("theme_park", "Parques de diversiones abandonados.", 4600, .65, 110, 90, Place.LAND),
    SALT_MINE("salt_mine", "Minas de sal con una catedral tallada bajo tierra.", 4800, .65, 60, 60, Place.UNDER),
    CRYSTAL_CAVE("crystal_cave", "Cuevas de cristales gigantes.", 4400, .65, 50, 50, Place.UNDER),
    CISTERN("cistern", "Cisternas romanas: un bosque de columnas sobre el agua, bajo tierra.", 4800, .65, 46, 40, Place.UNDER),
    DERINKUYU("derinkuyu", "Ciudades excavadas en la roca, de muchos niveles.", 4000, .8, 60, 60, Place.UNDER),
    UNDERCITY("undercity", "Grandes ciudades subterráneas en ruinas, casi en el fondo del mundo: normales, cubiertas de sculk o llenas de lava.", 5600, .75, 240, 240, Place.UNDER),
    BACKROOMS("backrooms", "Las backrooms: un laberinto de salas amarillas enterrado, sin salida, sin mobs y en silencio.", 3600, .7, 90, 90, Place.UNDER),
    TOKYO3("tokyo3", "Tokio-3: una sola por mundo. Ciudad blanca sobre una meseta, con un geofrente debajo."),
    RIFT("rift", "Grietas gigantes que cruzan algunas metrópolis casi enteras, con el vacío o con lava en el fondo."),
    UNKNOWN_CITY("unknown_city", "La ciudad desconocida: una metrópolis con edificios flotando, sujetos con cadenas gigantes."),
    PIPELINE("pipeline", "Tuberías larguísimas entre refinerías, depuradoras y centrales nucleares."),
    INVERTED_CITY("inverted_city", "Un trozo de ciudad boca abajo en el cielo, sobre el hoyo del que se arrancó. Muy raro.", 5000, .5, com.fallencities.build.Inverted.M, com.fallencities.build.Inverted.M, Place.LAND);

    /** Dónde se busca sitio: llano, orilla (el frente mira al agua), mar abierto, a los dos lados de un brazo de agua o de un valle (el largo va de frente a fondo) o bajo tierra, con solo la entrada fuera. */
    public enum Place { LAND, COAST, SEA, STRAIT, UNDER }

    public final String key;
    private final String text;
    private final int spacing;
    private final double chance;
    /** Medio ancho y medio fondo en bloques, con el frente al norte. Solo en las que reparte {@link com.fallencities.plan.Landmarks}. */
    public final int hw, hd;
    public final Place place;
    private ModConfigSpec.BooleanValue on;
    private ModConfigSpec.ConfigValue<List<? extends String>> mobs;
    private ModConfigSpec.IntValue gap;
    private ModConfigSpec.DoubleValue odds;

    Struct(String key, String text) { this(key, text, 0, 0, 0, 0, null); }

    Struct(String key, String text, int spacing, double chance, int hw, int hd, Place place) { this.key = key; this.text = text; this.spacing = spacing; this.chance = chance; this.hw = hw; this.hd = hd; this.place = place; }

    void define(ModConfigSpec.Builder b) {
        b.comment(text).push(key);
        on = b.comment("true = se genera; false = no aparece.").define("activa", true);
        mobs = b.comment("Mobs de sus spawners, como 'mod:mob*peso'. Vacío = los de [mobs].").defineListAllowEmpty("mobs", List.of(), () -> "", o -> o instanceof String);
        if (place != null) {
            gap = b.comment("Bloques entre una y otra (media).").defineInRange("separacion", wide(spacing), 600, 60000);
            odds = b.comment("Probabilidad de que haya una en cada celda con sitio apto.").defineInRange("probabilidad", chance, 0, 1);
        }
        b.pop();
    }

    /** Desde la 2.10 hay más naturaleza entre estructuras: las separaciones de la tabla se multiplican por 1,6. */
    private static int wide(int s) { return Math.round(s * 1.6f / 100) * 100; }

    /** Un archivo anterior guarda la separación de entonces: si nadie la cambió, pasa a la nueva. */
    void widen() { if (gap != null && gap.get() == spacing) gap.set(wide(spacing)); }

    public boolean on() { return on.get(); }

    /** ¿Le llega una carretera propia hasta {@link com.fallencities.plan.Landmarks.Spot#gate}? Las de mar no, y el pozo y los campamentos están perdidos a propósito. */
    public boolean road() { return place == Place.LAND && this != SURVIVOR_CAMP && this != ABYSS || this == HARBOR || this == GOLDEN_GATE; }

    /** ¿Tiene su propia línea de alta tensión? Sale de {@link com.fallencities.plan.Landmarks.Spot#tap}. */
    public boolean wired() { return road() && this != GOLDEN_GATE && this != COLISEUM && this != TRUCKSTOP && this != JUNKYARD && this != INVERTED_CITY; }

    /** Bloques que deja como mínimo hasta el contorno de una ciudad, además de su propio tamaño. */
    public int away() { return this == SURVIVOR_CAMP ? 320 : 90; }

    public List<? extends String> mobs() { return mobs.get(); }

    public int gap() { return this == REFINERY ? HARBOR.gap.get() : gap.get(); } // la refinería va en la celda de su puerto

    /** Con las cavernas de cristal, la cueva pequeña no sale: la sustituyen. */
    public double odds() { return on() && !(this == CRYSTAL_CAVE && FCConfig.caverns()) ? odds.get() : 0; }
}
