package com.fallencities.build;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Plano de un recinto grande: el suelo se dibuja columna a columna y los edificios son piezas. Coordenadas (u, v) del plano, con el frente al norte (v = 0). */
public abstract class Plant {
    /** Pone un bloque a la altura h sobre el suelo del recinto. */
    public interface Put { void set(int h, BlockState s); }

    /** Edificio en el plano; w y d, ya girado */
    public record Item(int u, int v, int w, int d, Direction turn, Supplier<Vox> make) {}

    public final List<Item> items = new ArrayList<>();

    /** Una columna, sin la valla. Lo que pone tiene que verse igual girado. */
    public abstract void column(int u, int v, Put p);

    protected void add(int u, int v, int w, int d, Direction turn, Supplier<Vox> make) { items.add(new Item(u, v, w, d, turn, make)); }

    protected static boolean in(int u, int v, int u0, int v0, int u1, int v1) { return u >= u0 && u <= u1 && v >= v0 && v <= v1; }

    /** El recinto entero, con lo que tenga hasta low bloques bajo el suelo, para mirarlo sin mundo. */
    protected Vox whole(int w, int d, int low, int high) {
        Vox o = new Vox(w, low + high, d, low);
        for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) { int a = u, b = v; column(u, v, (h, t) -> o.set(a, low + h, b, t)); }
        for (Item i : items) { Vox x = i.make.get().facing(i.turn); o.paste(x, i.u, low - x.g, i.v); }
        Finish.connect(o);
        return o;
    }
}
