package com.mogomarket.app;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One shared background pool for short I/O jobs; idle threads die after 30 seconds. */
final class AppExecutors {

    static final ThreadPoolExecutor IO = create(4);

    private AppExecutors() {}

    static ThreadPoolExecutor create(int threads) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), r -> {
                    Thread t = new Thread(r, "mm-io");
                    t.setDaemon(true);
                    return t;
                });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
}
