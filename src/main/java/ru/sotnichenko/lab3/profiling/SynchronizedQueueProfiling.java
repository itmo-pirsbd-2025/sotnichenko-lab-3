package ru.sotnichenko.lab3.profiling;

import ru.sotnichenko.lab3.ConcurrentQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Профилирование SynchronizedQueue (V1).
 */
public class SynchronizedQueueProfiling {

    private static final int THREAD_COUNT = 8;
    private static final int DURATION_MS = 10000; // 10 секунд для хорошего профиля

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Профилирование SynchronizedQueue (V1) ===\n");
        System.out.println("Потоков: " + THREAD_COUNT);
        System.out.println("Длительность: " + DURATION_MS + " мс\n");

        ConcurrentQueue<Integer> queue = new SynchronizedQueue<>();

        // Прогрев
        System.out.println("Прогрев JVM...");
        runProfiling(queue, 2000);

        // Основной тест
        System.out.println("Запуск профилирования...");
        long ops = runProfiling(queue, DURATION_MS);

        System.out.println("\n=== Результат ===");
        System.out.println("Операций: " + String.format("%,d", ops));
        System.out.println("Ops/sec:  " + String.format("%,d", ops * 1000 / DURATION_MS));
    }

    private static long runProfiling(ConcurrentQueue<Integer> queue, int durationMs)
            throws InterruptedException {

        AtomicLong totalOps = new AtomicLong(0);
        AtomicBoolean running = new AtomicBoolean(true);

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

        int producers = THREAD_COUNT / 2;

        // Producers
        for (int i = 0; i < producers; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    long ops = 0;
                    int counter = 0;
                    while (running.get()) {
                        queue.enqueue(counter++);
                        ops++;
                    }
                    totalOps.addAndGet(ops);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // Consumers
        for (int i = 0; i < THREAD_COUNT - producers; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    long ops = 0;
                    while (running.get()) {
                        if (queue.dequeue() != null) {
                            ops++;
                        }
                    }
                    totalOps.addAndGet(ops);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        Thread.sleep(durationMs);
        running.set(false);

        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdownNow();

        return totalOps.get();
    }
}
