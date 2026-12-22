package com.fallencities.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongFunction;

/** Caché perezosa segura entre hilos: cada valor se calcula una sola vez sin bloquear a los demás. */
public final class Memo<T> {
    private final ConcurrentHashMap<Long, Cell<T>> map = new ConcurrentHashMap<>();
    private final LongFunction<T> make;

    public Memo(LongFunction<T> make) { this.make = make; }

    public T get(long key) {
        Cell<T> c = map.get(key);
        if (c == null) c = map.computeIfAbsent(key, k -> new Cell<>());
        if (c.done) return c.v;
        synchronized (c) {
            if (!c.done) { c.v = make.apply(key); c.done = true; }
            return c.v;
        }
    }

    /** El valor solo si ya está calculado; null si no. Nunca espera. */
    public T peek(long key) { Cell<T> c = map.get(key); return c != null && c.done ? c.v : null; }

    public boolean ready(long key) { Cell<T> c = map.get(key); return c != null && c.done; }

    public void drop(long key) { map.remove(key); }

    public int size() { return map.size(); }

    private static final class Cell<T> { volatile boolean done; T v; }

    public static long key(int a, int b) { return (long) a << 32 | b & 0xffffffffL; }

    public static int a(long k) { return (int) (k >> 32); }

    public static int b(long k) { return (int) k; }
}
