package com.fallencities.build;

import com.fallencities.util.Rand;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Módulos pequeños de la base submarina y su acceso desde la superficie. La capa G es el suelo de los túneles; lo de fuera queda sin definir, que es agua. */
public final class SeaPods {
    /** Lado, capas bajo el suelo y sobre él. Las bocas de los túneles van en el centro de cada lado. */
    public static final int S = 30, G = 10, H = 19;
    /** Pilares, {x, z, lado}: van en el volumen desde la capa 0 y siguen por debajo hasta el fondo. BELLY = capa más baja del casco respecto a G. */
    public static final int[][] LEGS = {{6, 6, 4}, {21, 6, 4}, {6, 21, 4}, {21, 21, 4}};
    public static final int BELLY = -4;
    public static final String LEG_MIX = "smooth_stone*6,andesite*3,stone*2,light_gray_concrete,prismarine";
    /** Lado del volumen del acceso: el tubo mide 5x5 y la boya, todo. */
    public static final int SHAFT = 13;
    private static final int C = 15;
    private static final String WALL = "light_gray_concrete*9,smooth_stone*4,andesite", ROOF = "smooth_quartz*2,diorite,light_gray_concrete*4,calcite*2", TRIM = "gray_concrete", FLOOR = "smooth_stone*5,polished_andesite*2",
            METAL = "createdeco:industrial_iron_hull|iron_block", GLASS = "light_blue_stained_glass*4,cyan_stained_glass";

    public enum Kind { GREENHOUSE, LAB, QUARTERS, DOCK, REACTOR, STORE, OBSERVATORY }

    private final Vox v = new Vox(S, G + H, S, G);
    private final Rand r;
    private final long s;
    private final Rooms m;
    private final boolean[] ports;
    /** Celdas del casco; las que tienen sus seis vecinas dentro son interior. */
    private final boolean[] hull = new boolean[S * S * (G + H)];

    /** ports: norte, este, sur y oeste; con boca de túnel o cerrado. */
    public static Vox make(Kind k, boolean[] ports, long seed, Theme th) { return new SeaPods(ports, seed).build(k); }

    private SeaPods(boolean[] ports, long seed) { this.ports = ports; r = new Rand(seed); s = r.next(); m = new Rooms(v, r.fork(3)); }

    /** Medio ancho del casco en cada capa (respecto a G), según una distancia al centro; negativo = nada. */
    private interface Shape { boolean in(double dx, int y, double dz); }

    private static double oct(double x, double z) { x = Math.abs(x); z = Math.abs(z); return Math.max(Math.max(x, z), (x + z) * .72); }

    private Vox build(Kind k) {
        for (int[] l : LEGS) {
            v.fill(l[0], 0, l[1], l[0] + l[2] - 1, G + BELLY, l[1] + l[2] - 1, B.mix(LEG_MIX), s);
            v.fill(l[0] - 1, G + BELLY - 1, l[1] - 1, l[0] + l[2], G + BELLY - 1, l[1] + l[2], B.mix(LEG_MIX), s);
        }
        boolean round = k == Kind.GREENHOUSE || k == Kind.OBSERVATORY || k == Kind.REACTOR;
        hull((x, y, z) -> {
            double d = round ? Math.hypot(x, z) : oct(x, z), R = y < BELLY ? -1 : y < 0 ? 12.5 + y * .9 : y < 6 ? 12.5 : 12.5 - (y - 5) * 1.6;
            return y <= 9 && d <= R;
        });
        shell(8);
        doors();
        return v;
    }

    /* ---------- casco ---------- */

    private static int i(int x, int y, int z) { return (y * S + z) * S + x; }

    private boolean at(int x, int y, int z) { return v.in(x, y, z) && hull[i(x, y, z)]; }

    private void hull(Shape f) { for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) if (f.in(x - C, y - G, z - C)) hull[i(x, y, z)] = true; }

    /** ¿Interior del casco? Con sus seis vecinas dentro, así el aire nunca queda junto al agua. */
    private boolean inner(int x, int y, int z) { return y > G && at(x, y, z) && at(x - 1, y, z) && at(x + 1, y, z) && at(x, y, z - 1) && at(x, y, z + 1) && at(x, y + 1, z) && at(x, y - 1, z); }

    /** Pone el casco y vacía el interior; de roof (respecto a G) hacia arriba, con el tono claro de las cubiertas. */
    private void shell(int roof) {
        B.Mix wall = B.mix(WALL), top = B.mix(ROOF), floor = B.mix(FLOOR);
        for (int y = 0; y < G + H; y++) for (int z = 0; z < S; z++) for (int x = 0; x < S; x++) if (at(x, y, z)) v.set(x, y, z, inner(x, y, z) ? B.AIR : (y == G && at(x, y + 1, z) && inner(x, y + 1, z) ? floor : y >= G + roof || !at(x, y + 1, z) && y > G ? top : wall).at(s, x, y, z));
    }

    /** Bocas de túnel: vestíbulo de 5x5 hasta el borde de la caja, con marco. */
    private void doors() {
        for (int k = 0; k < 4; k++) if (ports[k]) {
            Direction d = Direction.from2DDataValue(k + 2 & 3), l = d.getClockWise();
            int n = d == Direction.NORTH || d == Direction.WEST ? C : S - 1 - C; // del centro al borde
            boolean open = false;
            for (int t = n; t >= 0 && !open; t--) {
                int x = C + d.getStepX() * t, z = C + d.getStepZ() * t;
                open = inner(x, G + 1, z) && inner(x, G + 3, z) && inner(x + l.getStepX(), G + 3, z + l.getStepZ()) && inner(x - l.getStepX(), G + 3, z - l.getStepZ());
                if (open) break;
                int wide = t > n - 2 ? 3 : 2;
                for (int i = -wide; i <= wide; i++) for (int h = -1; h <= wide + 2; h++) {
                    int a = x + l.getStepX() * i, c = z + l.getStepZ() * i;
                    boolean in = Math.abs(i) < 2 && h > 0 && h < 4;
                    if (!in && (Math.abs(i) == wide && (h == wide + 2 || h == -1) || at(a, G + h, c))) continue; // sin esquinas, y sin pisar el casco
                    v.set(a, G + h, c, in ? B.AIR : h == 0 && Math.abs(i) < 2 ? B.mix(FLOOR).at(s, a, h, c) : B.s(wide == 3 ? METAL : TRIM));
                }
            }
        }
    }

    /* ---------- acceso desde la superficie ---------- */

    /** Tubo de cristal con escala de mano y descansillos, del suelo de la sala central a la boya. depth = capas de agua sobre la capa G. */
    public static Vox shaft(int depth, long seed) {
        int n = SHAFT, c = n / 2, deck = depth + 1;
        Vox v = new Vox(n, deck + 18, n, 0);
        Rand r = new Rand(seed).fork(21);
        long s = r.next();
        Rooms m = new Rooms(v, r.fork(1));
        B.Mix glass = B.mix(GLASS), white = B.mix("white_concrete*7,light_gray_concrete,calcite"), yellow = B.mix("yellow_concrete*8,yellow_terracotta");
        BlockState metal = B.s(METAL);
        // tubo
        for (int y = 0; y <= deck; y++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            boolean in = Math.abs(a) < 2 && Math.abs(b) < 2, corner = Math.abs(a) == 2 && Math.abs(b) == 2, land = y == 0 || y == deck || y % 8 == 0 && deck - y > 4;
            BlockState q = in ? land ? a == 0 && b == 0 ? B.s("sea_lantern") : metal : B.AIR : corner || land || y % 8 == 4 || a == 0 && b == 2 ? metal : glass.at(s, a, y, b);
            v.set(c + a, y, c + b, q);
        }
        // salida a la sala central por tres lados
        for (int a = -1; a <= 1; a++) for (int y = 1; y <= 3; y++) { v.set(c + a, y, c - 2, B.AIR); v.set(c - 2, y, c + a, B.AIR); v.set(c + 2, y, c + a, B.AIR); }
        // casco de la boya, a franjas, y cubierta
        for (int y = depth - 3; y <= deck; y++) for (int a = -c; a <= c; a++) for (int b = -c; b <= c; b++) {
            double d = oct(a, b), R = y == depth - 3 ? 4 : y == depth - 2 ? 5 : 6;
            if (d > R || Math.abs(a) < 3 && Math.abs(b) < 3) continue;
            v.set(c + a, y, c + b, y == deck ? (d > 5 ? yellow : white).at(s, a, y, b) : (y == depth ? white : yellow).at(s, a, y, b));
        }
        // barandilla y escalas al agua a los dos lados
        for (int a = -c; a <= c; a++) for (int b = -c; b <= c; b++) if (oct(a, b) <= 6 && !(Math.abs(a) == 6 && Math.abs(b) < 2)) {
            BlockState q = B.s(Works.RAIL); boolean any = false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (oct(a + d.getStepX(), b + d.getStepZ()) > 6) { any = true; q = B.set(q, d.getName(), "true"); }
            if (any) v.set(c + a, deck + 1, c + b, q);
        }
        for (int e = -1; e <= 1; e += 2) for (int y = depth - 2; y <= deck; y++) { // en un entrante del casco
            v.set(c + e * 5, y, c, yellow.at(s, e, y, 0));
            v.set(c + e * 6, y, c, "ladder[facing=" + (e < 0 ? "west" : "east") + ",waterlogged=" + (y < depth) + "]");
        }
        // caseta: 7x7 con puerta al norte
        for (int y = deck + 1; y <= deck + 5; y++) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
            boolean in = Math.abs(a) < 3 && Math.abs(b) < 3, corner = Math.abs(a) == 3 && Math.abs(b) == 3;
            if (y == deck + 5) { v.set(c + a, y, c + b, in ? white.at(s, a, y, b) : yellow.at(s, a, y, b)); continue; }
            v.set(c + a, y, c + b, in ? B.AIR : corner ? metal : y == deck + 1 ? yellow.at(s, a, y, b) : y < deck + 4 && Math.abs(a) < 2 | Math.abs(b) < 2 && Math.abs(a) == 3 ? B.s("light_blue_stained_glass") : white.at(s, a, y, b));
        }
        for (int a = -1; a <= 1; a++) for (int y = deck + 1; y <= deck + 3; y++) v.set(c + a, y, c - 3, y == deck + 3 || a != 0 ? metal : B.AIR);
        v.set(c, deck + 4, c, "sea_lantern");
        m.loot(c - 2, deck + 1, c + 2, "seabase"); m.loot(c + 2, deck + 1, c + 2, "camp");
        // la escala, con su espinazo hasta por encima de la cubierta
        for (int y = 1; y <= deck + 2; y++) { v.set(c, y, c + 2, metal); v.set(c, y, c + 1, "ladder[facing=north]"); }
        // baliza
        for (int y = deck + 6; y <= deck + 14; y++) v.set(c, y, c, y % 4 < 2 ? "red_concrete" : "white_concrete");
        for (Direction d : Direction.Plane.HORIZONTAL) { v.set(c + d.getStepX(), deck + 12, c + d.getStepZ(), "sea_lantern"); v.set(c + d.getStepX(), deck + 13, c + d.getStepZ(), B.s("yellow_concrete")); v.set(c + d.getStepX(), deck + 6, c + d.getStepZ(), "yellow_concrete"); }
        v.set(c, deck + 15, c, "sea_lantern"); v.set(c, deck + 16, c, "lightning_rod");
        return v;
    }
}
