package ru.sotnichenko.lab3.profiling;

import ru.sotnichenko.lab3.ConcurrentQueue;
import ru.sotnichenko.lab3.impl.LockFreeQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Класс для профилирования очередей в IntelliJ IDEA.
 */
public class ProfilingRunner {

    private static final int THREAD_COUNT = 8;
    private static final int DURATION_MS = 5000;

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Профилирование конкурентных очередей ===\n");

        // Прогрев JVM
        System.out.println("Прогрев JVM...");
        warmup();

        // Профилирование SynchronizedQueue
        System.out.println("\n--- Профилирование SynchronizedQueue ---");
        ConcurrentQueue<Integer> syncQueue = new SynchronizedQueue<>();
        long syncOps = profileQueue(syncQueue);
        System.out.println("SynchronizedQueue: " + syncOps + " операций");

        // Небольшая пауза между тестами
        Thread.sleep(1000);

        // Профилирование LockFreeQueue
        System.out.println("\n--- Профилирование LockFreeQueue ---");
        ConcurrentQueue<Integer> lockFreeQueue = new LockFreeQueue<>();
        long lockFreeOps = profileQueue(lockFreeQueue);
        System.out.println("LockFreeQueue: " + lockFreeOps + " операций");

        // Итоги
        System.out.println("\n=== Итоги ===");
        System.out.println("SynchronizedQueue: " + String.format("%,d", syncOps) + " ops");
        System.out.println("LockFreeQueue:     " + String.format("%,d", lockFreeOps) + " ops");
        System.out.println("Разница: " + String.format("%.2fx", (double) syncOps / lockFreeOps));
    }

    private static void warmup() throws InterruptedException {
        ConcurrentQueue<Integer> queue = new SynchronizedQueue<>();
        profileQueue(queue, 1000);
        queue = new LockFreeQueue<>();
        profileQueue(queue, 1000);
    }

    private static long profileQueue(ConcurrentQueue<Integer> queue) throws InterruptedException {
        return profileQueue(queue, DURATION_MS);
    }

    private static long profileQueue(ConcurrentQueue<Integer> queue, int durationMs) throws InterruptedException {
        AtomicLong totalOps = new AtomicLong(0);
        AtomicBoolean running = new AtomicBoolean(true);

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

        // Половина потоков - producers, половина - consumers
        int producers = THREAD_COUNT / 2;
        int consumers = THREAD_COUNT - producers;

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
        for (int i = 0; i < consumers; i++) {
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

        // Запускаем тест
        startLatch.countDown();
        Thread.sleep(durationMs);
        running.set(false);

        // Ждём завершения
        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdownNow();

        return totalOps.get();
    }
}
