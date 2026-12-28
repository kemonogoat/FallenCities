package com.fallencities;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/** config/fallencities-common.toml */
public final class FCConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue SPACING;
    /** Última versión de los valores normales que ya se aplicó a este archivo. */
    private static final ModConfigSpec.IntValue REVISION;
    /** Valor normal de la separación hasta la 2.1. */
    private static final int OLD_SPACING = 2800;
    public static final ModConfigSpec.DoubleValue CHANCE;
    public static final ModConfigSpec.IntValue MIN_RADIUS;
    public static final ModConfigSpec.IntValue MAX_RADIUS;
    public static final ModConfigSpec.BooleanValue ROADS, POWER;
    public static final ModConfigSpec.IntValue MAST_SPACING, PIPE_LENGTH;
    public static final ModConfigSpec.IntValue BUNKER_SPACING;
    public static final ModConfigSpec.DoubleValue BUNKER_CHANCE, MINE_CHANCE;
    public static final ModConfigSpec.DoubleValue MAST_CHANCE, NUCLEAR, PIPE_CHANCE;
    public static final ModConfigSpec.IntValue FARM_SPACING, GALLERY_SPACING, GALLERY_CARTS;
    public static final ModConfigSpec.DoubleValue GALLERY_CHANCE;
    public static final ModConfigSpec.DoubleValue FARM_CHANCE;
    public static final ModConfigSpec.BooleanValue RADIATION;
    public static final ModConfigSpec.IntValue CONVOY_SPACING;
    public static final ModConfigSpec.DoubleValue CONVOY_CHANCE;
    public static final ModConfigSpec.DoubleValue RUIN;
    public static final ModConfigSpec.DoubleValue MEGA;
    public static final ModConfigSpec.IntValue TOWN_MIN, TOWN_MAX;
    public static final ModConfigSpec.DoubleValue GREEN;
    /** Parte de las ciudades invadidas por raíces y árboles gigantes (plan/Overgrowth). */
    public static final ModConfigSpec.DoubleValue ROOTS;
    public static final ModConfigSpec.DoubleValue LOOT;
    public static final ModConfigSpec.DoubleValue SPAWNERS;
    public static final ModConfigSpec.BooleanValue TRAINS, VEHICLES, ROTORS;
    public static final ModConfigSpec.DoubleValue VEHICLE_RATE;
    public static final ModConfigSpec.DoubleValue IV_VEHICLES;
    public static final ModConfigSpec.DoubleValue IV_PROPS;
    public static final ModConfigSpec.IntValue ROAMERS;
    /** Cabras y zorros árticos en las ciudades nevadas. */
    public static final ModConfigSpec.IntValue SNOW_FAUNA;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WALKERS, SPECIALS, SEWER, LAB, STRUCTURES;

    /** Zombies errantes: valor normal, y el que traían las versiones 1.0 a 2.1. */
    private static final int ROAMERS_NOW = 16, ROAMERS_OLD = 7;
    public static final ModConfigSpec.IntValue CABLE_MAX;
    /** Bandos de los supervivientes, probabilidad de base en una metrópolis y sus mobs. */
    public static final ModConfigSpec.DoubleValue PASSIVE, NEUTRAL, HOSTILE, BASE_CHANCE, MINE_BANDITS, MINE_TRAPS;
    /** Campamentos hostiles en las azoteas de cada metrópolis. */
    public static final ModConfigSpec.IntValue ROOFS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GUNNERS, UNARMED, ARMED;

    /** Sección [cuevas]: las dos vienen apagadas y se combinan como se quiera. */
    private static final ModConfigSpec.BooleanValue FEW_CAVES, CRYSTAL_CAVERNS;

    public static boolean fewCaves() { return SPEC.isLoaded() && FEW_CAVES.get(); }

    public static boolean caverns() { return SPEC.isLoaded() && CRYSTAL_CAVERNS.get(); }

    static {
        B.comment("Ciudades: tamaño y distancia. Solo afecta a chunks nuevos; no lo cambies a mitad de una partida.").push("ciudades");
        SPACING = B.comment("Bloques entre ciudades vecinas (media).").defineInRange("separacion", 6500, 1200, 12000);
        CHANCE = B.comment("Probabilidad de que haya ciudad en cada celda con terreno apto.").defineInRange("probabilidad", 0.9, 0, 1);
        MEGA = B.comment("De esas ciudades, cuántas son metrópolis; el resto son pueblos.").defineInRange("metropolis", 0.6, 0, 1);
        MIN_RADIUS = B.comment("Radio en bloques de las metrópolis, con los suburbios.").defineInRange("metropolis_radio_min", 520, 300, 1000);
        MAX_RADIUS = B.defineInRange("metropolis_radio_max", 800, 300, 1200);
        TOWN_MIN = B.comment("Radio en bloques de los pueblos.").defineInRange("pueblo_radio_min", 120, 90, 300);
        TOWN_MAX = B.defineInRange("pueblo_radio_max", 220, 90, 300);
        ROADS = B.comment("Carreteras largas entre ciudades.").define("carreteras", true);
        STRUCTURES = B.comment("Estructuras que sí pueden generarse bajo una ciudad.").defineListAllowEmpty("estructuras_permitidas",
                List.of("minecraft:stronghold"), () -> "", o -> o instanceof String);
        REVISION = B.comment("Lo usa el mod para actualizar los valores normales de un archivo antiguo sin tocar los cambiados a mano. No lo toques.").defineInRange("revision", 0, 0, 1000);
        B.pop().comment("Lo que hay lejos de las ciudades. Solo afecta a chunks nuevos.").push("afueras");
        POWER = B.comment("Tendido eléctrico abandonado junto a las carreteras y las vías.").define("tendido_electrico", true);
        PIPE_CHANCE = B.comment("Probabilidad de que de una planta industrial (refineria, depuradora o central) salga una tuberia hacia otra. 0 = ninguna.").defineInRange("tuberias_probabilidad", .7, 0, 1);
        PIPE_LENGTH = B.comment("Largo maximo en linea recta de una tuberia. Cuanto mayor, mas tarda en planearse.").defineInRange("tuberias_largo", 5000, 600, 12000);
        MAST_SPACING = B.comment("Bloques entre torres de comunicación vecinas (media).").defineInRange("torres_separacion", 2000, 400, 12000);
        MAST_CHANCE = B.comment("Probabilidad de que haya torre en cada celda con terreno apto. 0 = ninguna.").defineInRange("torres_probabilidad", .75, 0, 1);
        BUNKER_SPACING = B.comment("Bloques entre refugios subterraneos secretos vecinos (media).").defineInRange("refugios_separacion", 5600, 1000, 20000);
        BUNKER_CHANCE = B.comment("Probabilidad de que haya refugio en cada celda con una ladera apta. 0 = ninguno.").defineInRange("refugios_probabilidad", .7, 0, 1);
        MINE_CHANCE = B.comment("Pueblos con una mina a cielo abierto en las afueras, si el terreno lo permite. 0 = ninguno.").defineInRange("minas_probabilidad", .8, 0, 1);
        GALLERY_SPACING = B.comment("Bloques entre minas gigantes (las que sustituyen a las de Minecraft, en estructuras.mineshaft) vecinas (media).").defineInRange("galerias_separacion", 1100, 700, 20000);
        GALLERY_CHANCE = B.comment("Probabilidad de que haya mina gigante en cada celda con un sitio apto. Las de oro y las de una mina a cielo abierto no se sortean.").defineInRange("galerias_probabilidad", .85, 0, 1);
        GALLERY_CARTS = B.comment("Vagonetas en cada mina gigante, como mucho.").defineInRange("galerias_vagonetas", 40, 0, 120);
        FARM_SPACING = B.comment("Bloques entre casas de campo aisladas (media).").defineInRange("casas_separacion", 1600, 300, 12000);
        FARM_CHANCE = B.comment("Probabilidad de que haya casa de campo en cada celda con terreno apto. 0 = ninguna.").defineInRange("casas_probabilidad", .8, 0, 1);
        NUCLEAR = B.comment("Parte de las metrópolis que buscan sitio para una central nuclear abandonada en las afueras; no todas encuentran un llano. 0 = ninguna.").defineInRange("nucleares_probabilidad", .45, 0, 1);
        RADIATION = B.comment("Las zonas contaminadas de las centrales y toda Prípiat debilitan, y en lo peor envenenan. Un casco, el traje de buzo de Create o la leche ayudan.").define("radiacion", true);
        CONVOY_SPACING = B.comment("Bloques entre trenes abandonados en el campo (media).").defineInRange("trenes_perdidos_separacion", 2600, 600, 12000);
        CONVOY_CHANCE = B.comment("Probabilidad de que haya un tren abandonado en cada celda con terreno apto. 0 = ninguno.").defineInRange("trenes_perdidos_probabilidad", .7, 0, 1);
        B.pop().comment("Aspecto").push("aspecto");
        RUIN = B.comment("Cuánta destrucción (0 = casi intacta, 1 = normal, 2 = arrasada).").defineInRange("destruccion", 1.0, 0, 2);
        GREEN = B.comment("Cuánta vegetación invade la ciudad.").defineInRange("vegetacion", 1.0, 0, 2);
        ROOTS = B.comment("Parte de las ciudades invadidas por raíces gigantes y árboles enormes que revientan edificios. 0 = ninguna.").defineInRange("ciudades_invadidas", .16, 0, 1);
        B.pop().comment("Contenido").push("contenido");
        LOOT = B.comment("Cantidad de barriles con loot. Por encima de 1 solo hay mas en los edificios importados.").defineInRange("loot", 1.0, 0, 3);
        SPAWNERS = B.comment("Parte de los spawners de zombies que se ponen. Por encima de 1 apenas cambia.").defineInRange("spawners", 1.0, 0, 3);
        VEHICLES = B.comment("Vehiculos de Create Aeronautics ya ensamblados (vienen con el mod; se pueden anadir esquemas .nbt en config/fallencities/vehicles).").define("vehiculos", true);
        VEHICLE_RATE = B.comment("Proporcion de coches de la calle, y de plazas de bases militares, aeropuertos y puertos, que son vehiculos utilizables, enteros.").defineInRange("vehiculos_proporcion", .05, 0, 1);
        IV_VEHICLES = B.comment("Vehiculos de Immersive Vehicles abandonados (calles, aparcamientos, desguaces, aeropuertos, bases...). 1 = normal, 0 = ninguno. Cuestan rendimiento. Solo afecta a chunks nuevos.").defineInRange("vehiculos_iv", 1.0, 0, 3);
        IV_PROPS = B.comment("Senales, semaforos, farolas y objetos de los paquetes de Immersive Vehicles en calles y carreteras. 1 = normal, 0 = ninguno. Solo afecta a chunks nuevos.").defineInRange("senales_iv", 1.0, 0, 3);
        TRAINS = B.comment("Montar solos los trenes de Create que funcionan al acercarse un jugador.").define("trenes", true);
        ROTORS = B.comment("Poner a girar los molinos y aerogeneradores enteros al acercarse un jugador. Si no, se quedan como bloques quietos.").define("molinos", true);
        ROAMERS = B.comment("Zombies que deambulan cerca de cada jugador dentro de una ciudad, también de día. 0 = ninguno.").defineInRange("vagabundos", ROAMERS_NOW, 0, 40);
        SNOW_FAUNA = B.comment("Cabras y zorros articos en las ciudades nevadas: cuantos puede haber cerca de un jugador para que sigan llegando. 0 = ninguno, tampoco al generarlas.").defineInRange("fauna_nevada", 6, 0, 40);
        B.pop().comment("Mobs como 'mod:mob*peso'. Los de mods ausentes se ignoran.").push("mobs");
        WALKERS = list("caminantes", "minecraft:zombie*10", "minecraft:zombie_villager*4", "minecraft:husk*2", "spore:inf_human*2", "spore:inf_villager*1");
        SPECIALS = list("especiales", "minecraft:husk*2", "minecraft:zombie*2",
                "undead_revamp2:theheavy*2", "undead_revamp2:bomber*2", "undead_revamp2:thespitter*3", "undead_revamp2:thesmoker*2", "undead_revamp2:thebidy*3",
                "undead_revamp2:thehunter*2", "undead_revamp2:theswarmer*2", "undead_revamp2:clogger*1", "undead_revamp2:thelurker*1",
                "spore:knight*2", "spore:leaper*2", "spore:slasher*2", "spore:spitter*2", "spore:howler*1", "spore:bloater*1");
        SEWER = list("alcantarillas", "minecraft:zombie*5", "minecraft:drowned*3", "minecraft:cave_spider*1", "undead_revamp2:theskeeper*2", "undead_revamp2:sucker*2", "spore:inf_drowned*2", "spore:scamper*1");
        LAB = list("laboratorios", "minecraft:zombie*2", "minecraft:zombie_villager*2", "spore:inf_hazmat*4", "spore:inf_human*2", "undead_revamp2:theimmortal*1", "undead_revamp2:thebidy*2");
        B.pop();
        B.comment("Cables colgantes de adorno.").push("cables");
        CABLE_MAX = B.comment("Distancia máxima en bloques entre los dos conectores de un cable.").defineInRange("distancia_maxima", 96, 8, 160);
        B.pop();
        B.comment("Cada tipo de estructura: encenderla o apagarla y elegir los mobs de sus spawners. Solo afecta a chunks nuevos.").push("estructuras");
        for (Struct s : Struct.values()) s.define(B);
        B.pop();
        B.comment("Supervivientes de los campamentos (estructuras.survivor_camp) y de las bases en metropolis (estructuras.survivor_base).").push("supervivientes");
        PASSIVE = B.comment("Proporcion de grupos pasivos: nunca atacan a un jugador, huyen.").defineInRange("pasivos", .4, 0, 1);
        NEUTRAL = B.comment("Proporcion de grupos neutrales: si atacas a uno, responden todos.").defineInRange("neutrales", .3, 0, 1);
        HOSTILE = B.comment("Proporcion de grupos hostiles: atacan a los jugadores en cuanto los ven.").defineInRange("hostiles", .3, 0, 1);
        BASE_CHANCE = B.comment("Probabilidad de que una metropolis tenga un edificio grande ocupado por un grupo. Nunca hay mas de uno por ciudad.").defineInRange("base_probabilidad", .5, 0, 1);
        ROOFS = B.comment("Campamentos hostiles en las azoteas de cada metropolis: los edificios mas altos en los que cabe uno, hasta este numero. 0 = ninguno.").defineInRange("azoteas", 6, 0, 30);
        MINE_BANDITS = B.comment("Minas a cielo abierto ocupadas por un grupo hostil; en las demas hay infectados.").defineInRange("minas_ocupadas", .5, 0, 1);
        MINE_TRAPS = B.comment("Trampas de TNT en las minas a cielo abierto. 1 = lo normal, 2 = el doble, 0 = ninguna.").defineInRange("minas_trampas", 1.0, 0, 3);
        GUNNERS = B.comment("Mobs como 'mod:mob*peso'. Si alguno de estos existe se usa en los tres bandos; si no, los de las dos listas siguientes.").defineListAllowEmpty("mobs", List.of("tacznpcs:npc*1"), () -> "", o -> o instanceof String);
        UNARMED = B.comment("Sin esos mods: los pasivos.").defineListAllowEmpty("mobs_pasivos", List.of("minecraft:villager*4", "minecraft:wandering_trader*1"), () -> "", o -> o instanceof String);
        ARMED = B.comment("Sin esos mods: los neutrales y los hostiles.").defineListAllowEmpty("mobs_armados", List.of("minecraft:pillager*1"), () -> "", o -> o instanceof String);
        B.pop();

        B.comment("Cuevas. Solo afecta a chunks nuevos; cámbialo antes de crear el mundo o quedarán cortes entre zonas.").push("cuevas");
        FEW_CAVES = B.comment("Mundo macizo: sin cuevas, barrancos ni acuíferos de Minecraft (las menas siguen), y muy pocas cuevas largas, hondas y estrechas.").define("pocas_cuevas", false);
        CRYSTAL_CAVERNS = B.comment("Las cuevas de cristales pasan a ser cavernas gigantescas en lo hondo, con lagos de lava, cristales de amatista y cuarzo y vetas.").define("cavernas_de_cristal", false);
        B.pop();
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> list(String k, String... d) {
        return B.defineListAllowEmpty(k, List.of(d), () -> "", o -> o instanceof String);
    }

    public static final ModConfigSpec SPEC = B.build();

    private FCConfig() {}

    /**
     * Un archivo de la 2.1 o anterior guarda la separación y los errantes de entonces aunque nadie los eligiera. Si siguen siendo los normales de antes se
     * cambian una sola vez por los nuevos; cualquier otro valor lo puso alguien y se respeta, igual que un 2800 escrito después.
     */
    static void loaded(net.neoforged.fml.event.config.ModConfigEvent.Loading e) {
        if (e.getConfig().getSpec() != SPEC || REVISION.get() >= 4) return;
        if (REVISION.get() < 1 && SPACING.get() == OLD_SPACING) {
            SPACING.set(SPACING.getDefault());
            FallenCities.LOG.info("[FallenCities] separacion pasa de {} a {}: es el nuevo valor normal", OLD_SPACING, SPACING.getDefault());
        }
        if (REVISION.get() < 2 && ROAMERS.get() == ROAMERS_OLD) ROAMERS.set(ROAMERS_NOW);
        if (VEHICLE_RATE.get() == .22 || REVISION.get() < 2 && VEHICLE_RATE.get() == .8) VEHICLE_RATE.set(VEHICLE_RATE.getDefault()); // lo normal de la 2.2, y de las 2.0 y 2.1
        if (REVISION.get() < 4) { // la 2.10 separa mucho más las estructuras
            int[] before = {4200, 1100, 3600, 900, 1500};
            ModConfigSpec.IntValue[] gaps = {SPACING, MAST_SPACING, BUNKER_SPACING, FARM_SPACING, CONVOY_SPACING};
            for (int i = 0; i < gaps.length; i++) if (gaps[i].get() == before[i]) gaps[i].set(gaps[i].getDefault());
            for (Struct t : Struct.values()) t.widen();
        }
        REVISION.set(4);
        SPEC.save();
    }
}
