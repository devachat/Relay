package com.relay.utils;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/**
 * Centralized ExecutorService manager for background I/O, networking, crypto, and main-thread callbacks.
 */
public final class ThreadManager {

    private static final ExecutorService IO_EXECUTOR = Executors.newFixedThreadPool(4);
    private static final ExecutorService NETWORK_EXECUTOR = Executors.newCachedThreadPool();
    private static final ScheduledExecutorService SCHEDULED_EXECUTOR = Executors.newScheduledThreadPool(2);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private ThreadManager() {
    }

    public static ExecutorService io() {
        return IO_EXECUTOR;
    }

    public static ExecutorService network() {
        return NETWORK_EXECUTOR;
    }

    public static ScheduledExecutorService scheduled() {
        return SCHEDULED_EXECUTOR;
    }

    public static void runOnMain(Runnable runnable) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runnable.run();
        } else {
            MAIN_HANDLER.post(runnable);
        }
    }
}
