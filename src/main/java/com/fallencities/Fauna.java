package com.fallencities;

import com.fallencities.plan.City;
import com.fallencities.util.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/** Cabras y zorros árticos de las ciudades nevadas: unos salen al generarlas (gen/FaunaGen) y otros van llegando mientras hay alguien, con tope. */
public final class Fauna {
    public static final String TAG = "fallencities_fauna";

    /** Datos de uno: cabra con sus dos cuernos o zorro blanco. */
    public static CompoundTag tag(boolean goat, Rand r) {
        CompoundTag t = new CompoundTag();
        if (goat) { t.putString("id", "minecraft:goat"); t.putBoolean("HasLeftHorn", true); t.putBoolean("HasRightHorn", true); }
        else { t.putString("id", "minecraft:fox"); t.putString("Type", "snow"); }
        ListTag l = new ListTag();
        l.add(StringTag.valueOf(TAG));
        t.put("Tags", l);
        ListTag rot = new ListTag();
        rot.add(net.minecraft.nbt.FloatTag.valueOf((float) r.d(0, 360))); rot.add(net.minecraft.nbt.FloatTag.valueOf(0));
        t.put("Rotation", rot);
        return t;
    }

    /** Una vez por segundo y jugador dentro de una ciudad; en el hilo del servidor, así que solo mira lo ya cargado. */
    static void tick(ServerLevel l, City c, ServerPlayer p) {
        int max = FCConfig.SNOW_FAUNA.get();
        if (max == 0 || l.random.nextInt(15) != 0 || !l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || l.getServer().getAverageTickTimeNanos() > 42_000_000L) return;
        if (l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(80, 48, 80), m -> m instanceof Goat || m instanceof Fox).size() >= max) return;
        for (int k = 0; k < 8; k++) {
            double a = l.random.nextDouble() * Math.PI * 2, r = 24 + l.random.nextDouble() * 28;
            if (spawn(l, c, (int) (p.getX() + Math.cos(a) * r), (int) (p.getZ() + Math.sin(a) * r), l.random.nextBoolean())) return;
        }
    }

    private static boolean spawn(ServerLevel l, City c, int x, int z, boolean goat) {
        if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null || c.dist(x, z) > 1.05) return false;
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - c.surf(x, z)) > 5) return false; // azoteas no
        BlockPos at = new BlockPos(x, y, z);
        Biome b = l.getBiome(at).value();
        if (!b.hasPrecipitation() || !b.coldEnoughToSnow(at) || !l.getFluidState(at).isEmpty() || !l.getFluidState(at.below()).isEmpty() || l.getNearestPlayer(x, y, z, 20, false) != null) return false;
        Entity e = EntityType.create(tag(goat, new Rand(l.random.nextLong())), l).orElse(null);
        if (!(e instanceof Mob m)) return false;
        m.moveTo(x + .5, y, z + .5, l.random.nextFloat() * 360, 0);
        if (!l.noCollision(m)) { m.discard(); return false; }
        l.addFreshEntity(m);
        return true;
    }

    private Fauna() {}
}
