package com.fallencities.build;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bloques de Create Nuclear y Power Grid que decoran los lugares de energía, con su alternativa vanilla.
 * Todo está apagado: ni fluidos, ni mineral de uranio, ni cables (en Power Grid son entidades que consumen tick).
 * Los que llevan block entity (núcleo, carcasa, transformador, aisladores, mandos) se ponen con cuentagotas.
 */
public final class Energy {
    private Energy() {}

    // sin block entity: para hacer volumen
    public static final String COOLER = "createnuclear:reactor_cooler|waxed_oxidized_copper", GLASS = "createnuclear:reinforced_glass|tinted_glass",
            LEAD = "createnuclear:lead_block|polished_deepslate", SHIELD = "createnuclear:steel_block|iron_block",
            URANITE = "createnuclear:autunite|lime_terracotta", URANITE_PILLAR = "createnuclear:autunite_pillar|verdant_froglight", URANITE_CUT = "createnuclear:cut_autunite|lime_terracotta",
            CASING = "powergrid:conductive_casing|waxed_exposed_cut_copper", COPPER = "powergrid:copper_plating|waxed_cut_copper", WINDING = "powergrid:transformer_core|waxed_exposed_copper",
            COPPER_SLAB = "powergrid:copper_plating_slab|waxed_cut_copper_slab";
    /** Mezclas con cobre envejecido, para superficies grandes: la chapa sola parece recién puesta. */
    public static final String OLD_COPPER = COPPER + "*2,waxed_weathered_cut_copper*2,waxed_oxidized_cut_copper",
            OLD_COPPER_SLAB = COPPER_SLAB + "*2,waxed_weathered_cut_copper_slab*2,waxed_oxidized_cut_copper_slab";
    // con block entity
    public static final String REACTOR_CORE = "createnuclear:reactor_core|sea_lantern", REACTOR_CASING = "createnuclear:reactor_casing|iron_block";

    /** Carcasa de alternador: facing mira hacia fuera del eje y up dice si va por encima de él. */
    public static String stator(Direction facing, boolean up) { return "powergrid:generator_housing[facing=" + facing.getName() + ",up=" + up + "]|create:industrial_iron_block|green_terracotta"; }

    /** Aislador de pie sobre el bloque de debajo. */
    public static void insulator(Vox v, int x, int y, int z) { v.set(x, y, z, "powergrid:heavy_wire_connector[facing=down]|lightning_rod[facing=up]"); }

    /** Instrumento en la pared o sobre una mesa, mirando a f. */
    public static void device(Vox v, int x, int y, int z, String id, Direction f, String vanilla) { v.set(x, y, z, B.f(id + "[facing=north]|" + vanilla, f)); }

    /** Transformador mediano de Power Grid: dos bloques a lo largo del eje y dos de alto. */
    public static void transformer(Vox v, int x, int y, int z, Direction.Axis axis, int coils) {
        int dx = axis == Direction.Axis.X ? 1 : 0, dz = 1 - dx;
        for (int part = 0; part < 4; part++) {
            int far = part & 1, high = part >> 1;
            v.set(x + far * dx, y + high, z + far * dz, "powergrid:transformer_medium[axis=" + axis.getName() + ",part=" + part + ",coils=" + coils + "]|" + (high == 0 ? "iron_block" : "waxed_copper_block"));
        }
    }

    /**
     * Gira lo que Power Grid y Create Nuclear no giren por sí solos. El transformador mediano necesita además cambiar de mitad
     * cuando el giro invierte el sentido del eje.
     */
    static BlockState turned(BlockState s, BlockState o, Rotation r) {
        var id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if (!id.getNamespace().equals("powergrid") && !id.getNamespace().equals("createnuclear")) return o;
        if (id.getPath().equals("transformer_medium")) {
            int part = Integer.parseInt(value(s, "part"));
            Direction partner = r.rotate(Direction.fromAxisAndDirection(Direction.Axis.byName(value(s, "axis")), (part & 1) == 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE));
            return B.set(B.set(o, "axis", partner.getAxis().getName()), "part", String.valueOf((part & 2) | (partner.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1)));
        }
        Direction f = Direction.byName(value(s, "facing"));
        return f == null || f.getAxis() == Direction.Axis.Y || !value(o, "facing").equals(f.getName()) ? o : B.set(o, "facing", r.rotate(f).getName());
    }

    private static String value(BlockState s, String prop) {
        for (var p : s.getProperties()) if (p.getName().equals(prop)) return s.getValue(p).toString().toLowerCase(java.util.Locale.ROOT);
        return "";
    }

    /** Quita los transformadores a los que el desgaste o una explosión dejaron a medias, que sueltos no son válidos, y los aisladores que se quedaron sin base. */
    public static void sweep(Vox v) {
        java.util.List<int[]> loose = new java.util.ArrayList<>();
        for (int y = 0; y < v.sy; y++) for (int z = 0; z < v.sz; z++) for (int x = 0; x < v.sx; x++) {
            var s = v.get(x, y, z);
            if (s != null && y > 0 && B.key(s).equals("heavy_wire_connector") && value(s, "facing").equals("down")) { var under = v.get(x, y - 1, z); if (under == null || under.isAir()) loose.add(new int[]{x, y, z}); continue; }
            int part = part(v, x, y, z);
            if (part < 0) continue;
            boolean ax = v.get(x, y, z).toString().contains("axis=x");
            int far = part & 1, x0 = x - (ax ? far : 0), y0 = y - (part >> 1), z0 = z - (ax ? 0 : far);
            for (int k = 0; k < 4; k++) if (part(v, x0 + (ax ? k & 1 : 0), y0 + (k >> 1), z0 + (ax ? 0 : k & 1)) != k) { loose.add(new int[]{x, y, z}); break; }
        }
        for (int[] q : loose) v.set(q[0], q[1], q[2], B.AIR);
    }

    private static int part(Vox v, int x, int y, int z) {
        var s = v.get(x, y, z);
        if (s == null || !B.key(s).equals("transformer_medium")) return -1;
        for (var p : s.getProperties()) if (p.getName().equals("part")) return Integer.parseInt(s.getValue(p).toString());
        return -1;
    }
}
