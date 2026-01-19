package ru.sotnichenko.lab3.benchmark;

import ru.sotnichenko.lab3.ConcurrentQueue;
import ru.sotnichenko.lab3.impl.LockFreeQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Простой бенчмарк для сравнения производительности реализаций.
 * Можно запустить без JMH для быстрой проверки.
 *
 * Запуск: mvn exec:java -Dexec.mainClass="ru.sotnichenko.lab3.benchmark.ThroughputComparison"
 */
public class ThroughputComparison {

    private static final int WARMUP_ITERATIONS = 3;
    private static final int TEST_DURATION_MS = 3000;
    private static final int[] THREAD_COUNTS = {1, 2, 4, 8, 16};

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Сравнение производительности конкурентных очередей ===");
        System.out.println("Продолжительность каждого теста: " + TEST_DURATION_MS + " мс\n");

        ConcurrentQueue<Integer>[] queues = new ConcurrentQueue[]{
                new SynchronizedQueue<>(),
                new LockFreeQueue<>()
        };

        // Заголовок таблицы
        System.out.printf("%-35s", "Реализация");
        for (int threads : THREAD_COUNTS) {
            System.out.printf("%15s", threads + " поток(ов)");
        }
        System.out.println();
        System.out.println("-".repeat(35 + 15 * THREAD_COUNTS.length));

        for (ConcurrentQueue<Integer> queue : queues) {
            System.out.printf("%-35s", queue.getName());

            for (int threadCount : THREAD_COUNTS) {
                // Прогрев
                for (int w = 0; w < WARMUP_ITERATIONS; w++) {
                    runBenchmark(queue, threadCount, 500);
                }

                // Измерение
                long opsPerSec = runBenchmark(queue, threadCount, TEST_DURATION_MS);
                System.out.printf("%12d ops", opsPerSec);
            }
            System.out.println();
        }

        System.out.println("\n=== Тест на конкуренцию (producer-consumer) ===\n");

        System.out.printf("%-35s", "Реализация");
        for (int threads : THREAD_COUNTS) {
            System.out.printf("%15s", threads + " поток(ов)");
        }
        System.out.println();
        System.out.println("-".repeat(35 + 15 * THREAD_COUNTS.length));

        for (ConcurrentQueue<Integer> queue : queues) {
            System.out.printf("%-35s", queue.getName());

            for (int threadCount : THREAD_COUNTS) {
                // Прогрев
                for (int w = 0; w < WARMUP_ITERATIONS; w++) {
                    runProducerConsumerBenchmark(queue, threadCount, 500);
                }

                // Измерение
                long opsPerSec = runProducerConsumerBenchmark(queue, threadCount, TEST_DURATION_MS);
                System.out.printf("%12d ops", opsPerSec);
            }
            System.out.println();
        }
    }

    /**
     * Измеряет пропускную способность для смешанных операций enqueue/dequeue.
     */
    private static long runBenchmark(ConcurrentQueue<Integer> queue, int threadCount, int durationMs)
            throws InterruptedException {

        // Очищаем очередь
        while (queue.dequeue() != null) {
            // drain
        }

        AtomicLong operations = new AtomicLong(0);
        AtomicBoolean running = new AtomicBoolean(true);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int t = 0; t < threadCount; t++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    long localOps = 0;
                    int counter = 0;

                    while (running.get()) {
                        // Чередуем enqueue и dequeue
                        if ((counter & 1) == 0) {
                            queue.enqueue(counter);
                        } else {
                            queue.dequeue();
                        }
                        counter++;
                        localOps++;
                    }

                    operations.addAndGet(localOps);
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

        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdownNow();

        return operations.get() * 1000 / durationMs;
    }

    /**
     * Измеряет пропускную способность для паттерна producer-consumer.
     * Половина потоков - производители, половина - потребители.
     */
    private static long runProducerConsumerBenchmark(ConcurrentQueue<Integer> queue, int threadCount, int durationMs)
            throws InterruptedException {

        // Очищаем очередь
        while (queue.dequeue() != null) {
            // drain
        }

        int producers = Math.max(1, threadCount / 2);
        int consumers = Math.max(1, threadCount - producers);

        AtomicLong produced = new AtomicLong(0);
        AtomicLong consumed = new AtomicLong(0);
        AtomicBoolean running = new AtomicBoolean(true);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        // Производители
        for (int p = 0; p < producers; p++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    long localOps = 0;
                    int counter = 0;

                    while (running.get()) {
                        queue.enqueue(counter++);
                        localOps++;
                    }

                    produced.addAndGet(localOps);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // Потребители
        for (int c = 0; c < consumers; c++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    long localOps = 0;

                    while (running.get()) {
                        if (queue.dequeue() != null) {
                            localOps++;
                        }
                    }

                    consumed.addAndGet(localOps);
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

        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdownNow();

        // Возвращаем общее количество операций
        return (produced.get() + consumed.get()) * 1000 / durationMs;
    }
}
