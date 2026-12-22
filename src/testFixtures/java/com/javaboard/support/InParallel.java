package com.javaboard.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Requests sent at the same moment (two browsers, a double press, a script). A test using it has "InParallel" in its
 * method name, which puts it in the data kind ({@code gradle/test-groups.properties}).
 */
public final class InParallel {

    private InParallel() {
    }

    public interface Task<T> {
        T run(int n) throws Exception;
    }

    /** Runs the task {@code count} times, all starting together, each with its number from 0; the answers in that order. */
    public static <T> List<T> run(int count, Task<T> task) throws Exception {
        var start = new CyclicBarrier(count);
        var pool = Executors.newFixedThreadPool(count);
        try {
            var running = new ArrayList<Future<T>>();
            for (int i = 0; i < count; i++) {
                int n = i;
                running.add(pool.submit(() -> {
                    start.await();
                    return task.run(n);
                }));
            }
            var answers = new ArrayList<T>();
            for (var each : running) {
                answers.add(each.get(60, TimeUnit.SECONDS));
            }
            return answers;
        } finally {
            pool.shutdownNow();
        }
    }
}
