package com.fallencities.dev;

import com.fallencities.build.*;
import com.fallencities.util.Rand;

/** Piezas de la ciudad desconocida sueltas, con tools/suelto.sh: «clase com.fallencities.dev.Flotante» (terrones) o «…Flotante$Cadenas» y después «mar foto». */
public final class Flotante {
    public static void go() {
        Vox v = new Vox(210, 130, 150, 2);
        v.fill(0, 0, 0, 209, 2, 149, "grass_block");
        Theme t = Theme.TEMPERATE;
        int[] room = {4, 4, 4, 4};
        put(v, 10, 60, 10, Adrift.make(Buildings.make("church", 32, 48, 1, 5, .4, t), room, 1, t, Adrift.Ground.YARD, Adrift.Pose.STRAIGHT, 0, true));
        put(v, 65, 50, 10, Adrift.make(Buildings.make("house", 16, 32, 1, 6, .4, t), room, 2, t, Adrift.Ground.YARD, Adrift.Pose.STRAIGHT, 0, true));
        put(v, 100, 60, 10, Adrift.make(Buildings.make("house", 32, 32, 1, 7, .4, t), room, 3, t, Adrift.Ground.YARD, Adrift.Pose.FLIPPED, 0, true));
        put(v, 150, 55, 10, Adrift.make(Buildings.make("shop", 32, 16, 2, 8, .4, t), room, 4, t, Adrift.Ground.YARD, Adrift.Pose.TILTED, .25, true));
        put(v, 20, 45, 90, Adrift.make(com.fallencities.gen.FloatGen.street(new Rand(9), t), room, 5, t, Adrift.Ground.ALL, Adrift.Pose.STRAIGHT, 0, true));
        put(v, 60, 45, 90, Adrift.make(Adrift.bridge(new Rand(10), 38), room, 6, t, Adrift.Ground.NONE, Adrift.Pose.STRAIGHT, 0, true));
        put(v, 95, 45, 90, Adrift.make(com.fallencities.gen.FloatGen.street(new Rand(12), t), room, 5, t, Adrift.Ground.ALL, Adrift.Pose.TILTED, -.28, false));
        put(v, 140, 50, 90, Adrift.make(Buildings.make("flats", 32, 32, 6, 11, .4, t), room, 7, t, Adrift.Ground.YARD, Adrift.Pose.STRAIGHT, 0, true));
        Mar.set(v);
    }

    static void put(Vox v, int x, int y, int z, Adrift a) { v.paste(a.v, x + a.ox, y + a.oy, z + a.oz); }

    public static final class Cadenas {
        public static void go() {
            Vox v = new Vox(150, 90, 150, 2);
            v.fill(0, 0, 0, 149, 2, 149, "grass_block");
            Chains.Put p = (x, y, z, s) -> v.set(x, y, z, s);
            int k = 0;
            for (Chains.Size s : Chains.Size.values()) {
                int x = 20 + k * 30;
                Chains.draw(Chains.hang(x, 70, 15, x, 3, 15, 0), s, k * .4, k, p); // a plomo
                Chains.draw(Chains.hang(x, 70, 40, x + 25, 3, 40, 0), s, .3, k + 9, p); // en un plano de la rejilla
                Chains.draw(Chains.hang(x, 70, 60, x + 24, 3, 100, 12), s, .5, k + 19, p); // en diagonal, floja
                Chains.draw(Chains.hang(x, 60, 125, x + 28, 56, 135, 8), s, .2, k + 29, p); // casi horizontal
                k++;
            }
            Mar.set(v);
        }
    }
}
