package com.fallencities.gen;

import com.fallencities.build.B;
import com.fallencities.build.Finish;
import com.fallencities.build.Inverted;
import com.fallencities.build.Vox;
import com.fallencities.plan.Landmarks;
import com.fallencities.util.Noise;
import com.fallencities.util.Rand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La ciudad de cabeza ({@link Inverted}): el hoyo que dejó en el suelo, con su rampa, sus calles y tuberías cortadas en el borde, la torre rota para subir
 * y, arriba, el trozo de ciudad colgado.
 */
final class InvertedGen {
    private record Built(Inverted city, Vox mast) {}

    private static final B.Mix RUBBLE = B.mix("stone*12,cobblestone*3,andesite*3,coarse_dirt,tuff"), BRICK = B.mix("stone_bricks*3,cracked_stone_bricks*2,mossy_stone_bricks,bricks"),
            ROAD = B.mix("gray_concrete*10,cyan_terracotta*2,cobbled_deepslate*2,tuff"), WRECK = B.mix("cobblestone*4,andesite*2,gray_concrete,light_gray_concrete,bricks");

    private final W w;
    private final Landmarks.Spot s;
    private final int g, floor;

    private InvertedGen(W w, Landmarks.Spot s, int floor) { this.w = w; this.s = s; g = s.g; this.floor = floor; }

    static void run(W w, Landmarks.Spot s, Outskirts.Land l) {
        if (s.dist(w.x0 + 8, w.z0 + 8) > 16) return; // nada sale del recinto
        int high = Inverted.ceiling(w.max, s.g), dig = Inverted.dig(w.min, s.g);
        Built b;
        synchronized (s) {
            if (!(s.cache instanceof Built)) {
                Inverted city = new Inverted(s.seed, s.theme, high - (s.g - dig) - 24);
                Inverted.Shaft up = city.shafts.get(0);
                int low = high - city.y0 + up.low();
                s.cache = new Built(city, Inverted.mast(s.seed, low - (s.g - dig), up.face()));
            }
            b = (Built) s.cache;
        }
        new InvertedGen(w, s, s.g - dig).ground(l, dig, b.city.shafts.get(0));
        Inverted.Shaft up = b.city.shafts.get(0);
        w.blit(b.city.v, s.x - Inverted.M, high - b.city.y0, s.z - Inverted.M, false);
        w.blit(b.mast, s.x + up.dx() - 5, s.g - dig, s.z + up.dz() - 5, false);
    }

    /** El hoyo y el borde, columna a columna. */
    private void ground(Outskirts.Land l, int dig, Inverted.Shaft up) {
        double gate = Math.atan2(s.front.getStepZ(), s.front.getStepX());
        boolean torn = false;
        for (int z = w.z0; z < w.z0 + 16; z++) for (int x = w.x0; x < w.x0 + 16; x++) {
            int dx = x - s.x, dz = z - s.z;
            if (Math.abs(dx) >= Inverted.M || Math.abs(dz) >= Inverted.M) continue;
            double r = Inverted.reach(s.seed, dx, dz);
            torn |= r < Inverted.R + 8;
            if (r < Inverted.R) hole(x, z, dx, dz, r, dig, gate, l.top(x, z), Math.hypot(dx - up.dx(), dz - up.dz()));
            else rim(x, z, dx, dz, r);
            sewer(x, z, dx, dz, r);
        }
        if (torn) CityGen.SKIP.set(CityGen.SKIP.get() | CityGen.WATER | CityGen.NATURE | CityGen.UNDER | BunkerGen.DEEP);
    }

    private void hole(int x, int z, int dx, int dz, double r, int dig, double gate, int was, double axis) {
        long seed = s.seed;
        int low = g - Inverted.depth(seed, dx, dz, dig), top = low;
        // la rampa: baja pegada a la pared desde donde llega la carretera, medio bloque por paso
        int half = 0;
        if (r > Inverted.R - 7) {
            double a = Math.atan2(dz, dx) - gate + .12;
            a -= Math.floor(a / (Math.PI * 2)) * Math.PI * 2;
            half = 2 * g - (int) Math.max(0, a * (Inverted.R - 4) - 16);
            if (Math.floorDiv(half, 2) > low) top = Math.floorDiv(half, 2); else half = 0;
        }
        for (int y = Math.max(was, g) + 4; y > top; y--) if (!w.get(x, y, z).isAir()) w.set(x, y, z, B.AIR);
        for (int y = low - 3; y < low; y++) seal(x, y, z);
        for (int y = low; y <= top; y++) w.set(x, y, z, y > top - 2 && half != 0 ? ROAD.at(seed, x, y, z) : RUBBLE.at(seed, x, y, z));
        if ((half & 1) != 0) w.set(x, top + 1, z, "cobblestone_slab");
        pipe(x, z, dx, dz, r, top);
        if (half != 0) return;
        if (axis < 5.5) { w.set(x, low, z, "water"); w.set(x, low - 1, z, "stone"); return; } // la poza del pie de la torre
        // trozos de calzada caídos, con su línea
        double slab = Noise.n2(seed ^ 0x6B, x / 6., z / 6.);
        if (slab > .76 && half == 0 && axis > 9) { w.set(x, low, z, slab > .815 && slab < .825 ? B.s("yellow_terracotta") : ROAD.at(seed, x, low, z)); return; }
        // escombro: montones de lo que se rompió al arrancarse
        double n = Noise.n2(seed ^ 0x61, x / 5., z / 5.), fine = Rand.at(seed ^ 0x62, x, z);
        if (axis < 9) return;
        int h = n > .62 ? (int) Math.ceil((n - .62) * 11 * (.6 + fine * .6)) : 0;
        for (int k = 1; k <= h; k++) w.set(x, low + k, z, k == h && fine < .3 ? B.s("cobblestone_slab") : WRECK.at(seed, x, low + k, z));
        if (h == 0 && fine < .03) w.set(x, low + 1, z, fine < .008 ? B.s("createdeco:industrial_iron_bars|iron_bars") : fine < .02 ? B.s("cobblestone_slab") : B.s("gray_concrete"));
        else if (fine > .9985) barrel(x, low + h + 1, z, fine > .9993 ? "industrial" : "trash");
    }

    /** El borde: las calles que siguen hasta el filo y los cimientos de lo que había. */
    private void rim(int x, int z, int dx, int dz, double r) {
        long seed = s.seed;
        double fine = Rand.at(seed ^ 0x63, x, z), edge = r - Inverted.R;
        // la pared del hoyo no puede tener agua, lava ni nada que se caiga
        if (edge < 3) for (int y = floor - 3; y < g; y++) seal(x, y, z);
        int fx = s.front.getStepX(), fz = s.front.getStepZ();
        boolean way = Math.abs(dx * -fz + dz * fx) <= 4 && dx * fx + dz * fz > 0;
        int street = way ? Math.abs(dx * -fz + dz * fx) == 0 && Math.floorMod(dx * fx + dz * fz, 7) < 4 ? 3 : 1 : Inverted.street(dx, dz);
        if (r > Inverted.M + 2) return;
        boolean broken = edge < 4 && Noise.n2(seed ^ 0x64, x / 2.5, z / 2.5) > .5 + edge * .08;
        if (street > 0) {
            if (broken) { if (fine < .5) w.set(x, g, z, RUBBLE.at(seed, x, g, z)); else { w.set(x, g, z, B.AIR); w.set(x, g - 1, z, RUBBLE.at(seed, x, g, z)); } return; }
            w.set(x, g, z, street == 1 ? ROAD.at(seed, x, g, z) : street == 3 ? B.s("yellow_terracotta") : B.s("smooth_stone"));
            if (street == 2) w.set(x, g + 1, z, "smooth_stone_slab");
            return;
        }
        if (edge < 2) return;
        boolean wall = (Math.floorMod(dx, 11) == 0 || Math.floorMod(dz, 13) == 0) && Noise.n2(seed ^ 0x65, x / 8., z / 8.) > .52;
        if (wall) for (int k = 1, h = 1 + (int) (fine * 3.4); k <= h; k++) w.set(x, g + k, z, BRICK.at(seed, x, g + k, z));
        else if (Noise.n2(seed ^ 0x66, x / 6., z / 6.) > .45) {
            w.set(x, g, z, RUBBLE.at(seed, x, g, z));
            if (fine < .06) w.set(x, g + 1, z, fine < .02 ? B.s("cobblestone") : B.s("cobblestone_slab"));
            else if (fine > .997) barrel(x, g + 1, z, "home");
        }
    }

    /** Las tuberías cortadas que asoman de la pared. */
    private void pipe(int x, int z, int dx, int dz, double r, int top) {
        if (r < Inverted.R - 5) return;
        int a = Math.min(Math.abs(dx), Math.abs(dz)), k = a == 9 ? 0 : a == 15 ? 1 : a == 33 ? 2 : a == 47 ? 3 : -1;
        if (k < 0) return;
        int y = g - new int[]{3, 6, 4, 8}[k];
        if (y > top && r > Inverted.R - 1 - Rand.at(s.seed ^ 0x67, k, (dx > 0 ? 2 : 0) + (dz > 0 ? 1 : 0)) * 4) w.set(x, y, z, k == 1 ? "waxed_oxidized_copper" : k == 2 ? "waxed_exposed_cut_copper" : "waxed_weathered_cut_copper");
    }

    /** La alcantarilla de cada avenida, abierta en la pared: un túnel corto en el que meterse. */
    private void sewer(int x, int z, int dx, int dz, double r) {
        if (r < Inverted.R - 1.5 || r > Inverted.R + 11) return;
        int a = Math.abs(Math.abs(dx) - Inverted.AVE), b = Math.abs(Math.abs(dz) - Inverted.AVE), c = a <= 2 && Math.abs(dz) > Inverted.AVE + 4 ? a : b <= 2 && Math.abs(dx) > Inverted.AVE + 4 ? b : -1;
        if (c < 0) return;
        boolean end = r > Inverted.R + 10;
        for (int y = g - 9; y <= g - 5; y++) {
            boolean in = c < 2 && y > g - 9 && y < g - 5 && !end;
            if (r < Inverted.R) { if (!in && Rand.at(s.seed ^ 0x68, x, y, z) < .5) w.set(x, y, z, BRICK.at(s.seed, x, y, z)); }
            else w.set(x, y, z, in ? B.AIR : BRICK.at(s.seed, x, y, z));
        }
        if (c == 1 && r > Inverted.R + 8.5 && r < Inverted.R + 10 && Rand.at(s.seed ^ 0x69, x, z) < .5) barrel(x, g - 8, z, "sewer");
    }

    /** Deja roca donde hubiera un líquido, un hueco o algo suelto. */
    private void seal(int x, int y, int z) {
        BlockState o = w.get(x, y, z);
        if (o.isAir() || !o.getFluidState().isEmpty()) w.set(x, y, z, "stone");
        else if (o.getBlock() instanceof FallingBlock) w.set(x, y, z, Finish.firm(o));
    }

    private void barrel(int x, int y, int z, String table) {
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:barrel");
        t.putString("LootTable", "fallencities:chests/" + table);
        t.putLong("LootTableSeed", Rand.hash(s.seed ^ 0x6A, x, z, y));
        w.set(x, y, z, B.s("barrel[facing=up]"), t);
    }
}
