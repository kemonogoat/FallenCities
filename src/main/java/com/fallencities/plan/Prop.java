package com.fallencities.plan;

import net.minecraft.core.Direction;

/** Objeto suelto en calles y carreteras (coches, farolas, barricadas...). (x,z) = esquina mínima, ya girado. */
public record Prop(String type, int x, int z, int w, int d, Direction dir, int y, long seed) {
    public boolean touches(int cx0, int cz0) { return x <= cx0 + 15 && x + w > cx0 && z <= cz0 + 15 && z + d > cz0; }
}
