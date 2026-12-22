package com.fallencities;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Create Deco no pide cargarse después de Create, así que NeoForge construye los dos a la vez y el arranque falla a ratos
 * ("Found unused register callbacks"). Aquí Create Deco espera a que Create termine.
 */
public final class LoadOrder {
    private static final CountDownLatch STARTED = new CountDownLatch(1), READY = new CountDownLatch(1);

    private LoadOrder() {}

    public static void createStarts() { STARTED.countDown(); }

    public static void createReady() { READY.countDown(); }

    public static void awaitCreate() {
        try {
            // con un solo hilo de carga Create no podría empezar mientras se espera: por eso el primer plazo es corto
            if (STARTED.await(3, TimeUnit.SECONDS)) READY.await(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
