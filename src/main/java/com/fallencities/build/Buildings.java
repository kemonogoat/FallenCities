package com.fallencities.build;

import com.fallencities.FCConfig;
import com.fallencities.util.Rand;
import java.util.List;

/** Punto único de entrada: construye un edificio por tipo, ya desgastado y con vegetación. */
public final class Buildings {
    private Buildings() {}

    /** Tipos disponibles, para el catálogo y los comandos. */
    public static final List<String> ALL = List.of("office", "skyscraper", "flats", "hotel", "office_hurt", "office_cut", "skeleton", "leaning", "fallen", "toppled", "slumped", "snapped", "garden", "plaza", "statue", "shop", "house", "cabin", "farm", "trailers", "hospital", "school", "police", "fire",
            "church", "cemetery", "gas", "factory", "power", "warehouse", "containers", "camp", "checkpoint", "park", "parking", "mall", "library", "motel", "water_tower", "radio", "telecom", "crater", "ruin", "mill", "cinema", "plane", "heli", "bus_station", "courthouse", "greenhouse", "market", "substation");

    /** Sin techos que sostener, o con su propia estructura. */
    private static final java.util.Set<String> OPEN = java.util.Set.of("skeleton", "fallen", "toppled", "slumped", "snapped", "cemetery", "containers", "camp", "checkpoint", "park", "parking", "water_tower", "radio", "telecom", "crater", "ruin", "plane", "heli", "church", "house", "cabin", "greenhouse", "substation");

    /** Ya son ruina, o no tienen fachada que romper. */
    private static final java.util.Set<String> WHOLE = java.util.Set.of("fallen", "toppled", "slumped", "snapped", "cemetery", "containers", "camp", "checkpoint", "park", "water_tower", "radio", "telecom", "crater", "ruin", "plane", "heli", "greenhouse", "substation");

    /** height: plantas deseadas. El frente queda al norte (z=0). */
    public static Vox make(String type, int w, int d, int height, long seed, double decay, Theme th) {
        decay *= FCConfig.RUIN.get();
        if (type.startsWith("pack:")) return Pack.make(type.substring(5), seed, decay, th);
        if (type.startsWith("nbt:")) { Vox v = print(type.substring(4), seed, th); return v == null ? new Vox(1, 1, 1, 0) : v.split(); }
        if (type.startsWith("pri_")) return PripyatBuild.make(type, w, d, height, seed, decay, th);
        Rand r = new Rand(seed);
        if (type.equals("garden") || type.equals("plaza") || type.equals("statue")) { // cuidados: ni desgaste ni maleza
            Vox v = type.equals("garden") ? Parks.garden(r, w, d, th) : type.equals("plaza") ? Parks.plaza(r, w, d, th) : Statues.make(r, Math.min(w, d));
            Finish.connect(v);
            return v;
        }
        Vox v = switch (type) {
            case "office" -> Urban.tower(r, w, d, height, "office", 0, decay);
            case "flats" -> Urban.tower(r, w, d, height, "flat", 0, decay);
            case "hotel" -> Urban.tower(r, w, d, height, "hotel", 0, decay);
            case "office_hurt" -> Urban.tower(r, w, d, height, r.pick("office", "flat", "hotel"), 1, decay);
            case "office_cut" -> Urban.tower(r, w, d, height, r.pick("office", "flat"), 2, decay);
            case "skeleton" -> Urban.tower(r, w, d, height, "office", 3, decay);
            case "leaning" -> Urban.tower(r, w, d, height, r.pick("office", "flat"), 4, decay);
            case "fallen" -> Urban.fallen(r, w, d, decay);
            case "toppled", "slumped", "snapped" -> Toppled.make(r, w, d, type, decay);
            case "shop" -> Urban.shop(r, w, d, height, decay, r.pick(Urban.SHOPS));
            case "house" -> Homes.house(r, w, d, r.i(3), decay, th);
            case "cabin" -> Homes.house(r, w, d, 3, decay, th);
            case "farm" -> Homes.farm(r, w, d, decay, th);
            case "trailers" -> Homes.trailers(r, w, d, th);
            case "hospital" -> Civic.hospital(r, w, d, decay);
            case "school" -> Civic.school(r, w, d, decay, th);
            case "police" -> Civic.police(r, w, d, decay);
            case "fire" -> Civic.fire(r, w, d, decay);
            case "church" -> Civic.church(r, w, d, decay);
            case "cemetery" -> Civic.cemetery(r, w, d, th);
            case "gas" -> Civic.gas(r, w, d, decay);
            case "factory" -> Civic.factory(r, w, d, decay);
            case "power" -> Civic.power(r, w, d, decay);
            case "substation" -> Substation.building(r, w, d, th);
            case "warehouse" -> Civic.warehouse(r, w, d, decay);
            case "containers" -> Civic.containers(r, w, d);
            case "camp" -> Civic.camp(r, w, d, th);
            case "checkpoint" -> Civic.checkpoint(r, w, d);
            case "park" -> Civic.park(r, w, d, th);
            case "parking" -> Civic.parking(r, w, d, Math.max(2, Math.min(5, height)), decay);
            case "mall" -> Civic.mall(r, w, d, decay);
            case "library" -> r.chance(.65) ? Parks.library(r, w, d, decay) : Civic.library(r, w, d, decay);
            case "skyscraper" -> Skyline.make(r, w, d, height, decay);
            case "motel" -> Civic.motel(r, w, d, decay);
            case "water_tower" -> Civic.waterTower(r, w, d, th);
            case "radio" -> Civic.radio(r, w, d);
            case "telecom" -> Masts.telecom(r, w, d, decay, th);
            case "crater" -> Civic.crater(r, w, d);
            case "mill" -> Civic.mill(r, w, d, decay);
            case "cinema" -> Civic.cinema(r, w, d, decay);
            case "bus_station" -> Halls.busStation(r, w, d, decay);
            case "courthouse" -> Halls.courthouse(r, w, d, decay);
            case "greenhouse" -> Halls.greenhouse(r, w, d, decay, th);
            case "market" -> Halls.market(r, w, d, decay);
            case "plane" -> Wrecks.plane(r, w, d);
            case "heli" -> Wrecks.heli(r, w, d);
            default -> Civic.ruin(r, w, d, th);
        };
        if (!OPEN.contains(type)) Finish.pillars(v, r);
        if (!OPEN.contains(type)) Mobs.fill(v, r, Mobs.Kind.WALKERS);
        Finish.last(v, r, decay, th, !WHOLE.contains(type), .45 + decay * .7, type.equals("telecom") || type.equals("radio") ? 0 : (.55 + decay * .8) * FCConfig.GREEN.get());
        Energy.sweep(v);
        return v.split();
    }

    /** Edificio de otro autor que llega como .nbt suelto, por su nombre. */
    private static Vox print(String name, long seed, Theme th) { return com.fallencities.Blueprints.vox(name, seed, th); }

    /** ¿Está ese .nbt? Sin él, el edificio no entra en el plano. */
    public static boolean printed(String name) { return com.fallencities.Blueprints.has(name); }

    /** Medidas mínimas (ancho, fondo) de cada tipo. */
    public static int[] min(String type) {
        return switch (type) {
            case "hospital" -> new int[]{30, 34};
            case "school" -> new int[]{30, 30};
            case "police" -> new int[]{22, 26};
            case "fire" -> new int[]{22, 22};
            case "church" -> new int[]{18, 30};
            case "cemetery" -> new int[]{22, 24};
            case "gas" -> new int[]{22, 22};
            case "factory" -> new int[]{28, 28};
            case "power" -> new int[]{38, 30};
            case "substation" -> new int[]{16, 16};
            case "warehouse" -> new int[]{22, 24};
            case "containers", "camp", "checkpoint" -> new int[]{22, 22};
            case "mall" -> new int[]{38, 34};
            case "parking" -> new int[]{24, 26};
            case "library" -> new int[]{24, 28};
            case "skyscraper" -> new int[]{30, 30};
            case "garden", "plaza" -> new int[]{28, 28};
            case "statue" -> new int[]{9, 9};
            case "motel" -> new int[]{25, 24};
            case "bus_station" -> new int[]{48, 48};
            case "courthouse", "greenhouse" -> new int[]{48, 32};
            case "market" -> new int[]{32, 48};
            case "plane" -> new int[]{28, 40};
            case "heli" -> new int[]{20, 20};
            case "cinema" -> new int[]{20, 28};
            case "farm" -> new int[]{28, 26};
            case "trailers" -> new int[]{28, 20};
            case "mill" -> new int[]{19, 18};
            case "fallen" -> new int[]{17, 32};
            case "toppled", "snapped" -> new int[]{25, 44};
            case "slumped" -> new int[]{25, 32};
            case "office", "flats", "hotel", "office_hurt", "office_cut", "skeleton", "leaning" -> new int[]{19, 21};
            case "park" -> new int[]{20, 20};
            case "house", "cabin" -> new int[]{15, 21};
            case "water_tower", "radio" -> new int[]{15, 15};
            case "telecom" -> new int[]{29, 24};
            case "crater" -> new int[]{16, 16};
            default -> new int[]{9, 14};
        };
    }
}
