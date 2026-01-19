package ru.sotnichenko.lab3;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import ru.sotnichenko.lab3.impl.LockFreeQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Стресс-тесты для проверки корректности работы очередей в многопоточной среде.
 * Проверяют отсутствие race conditions, потерянных элементов и дубликатов.
 */
@DisplayName("Concurrency Stress Tests")
class ConcurrencyStressTest {

    private static final int THREAD_COUNT = 8;
    private static final int OPERATIONS_PER_THREAD = 10000;

    static Stream<ConcurrentQueue<Integer>> allImplementations() {
        return Stream.of(
                new SynchronizedQueue<>(),
                new LockFreeQueue<>()
        );
    }

    @Nested
    @DisplayName("Тесты производителей-потребителей")
    class ProducerConsumerTests {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Множество производителей, один потребитель")
        void manyProducersOneConsumer(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int producerCount = THREAD_COUNT;
            int itemsPerProducer = OPERATIONS_PER_THREAD;
            int totalItems = producerCount * itemsPerProducer;

            ExecutorService executor = Executors.newFixedThreadPool(producerCount + 1);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch producersDone = new CountDownLatch(producerCount);
            Set<Integer> consumed = ConcurrentHashMap.newKeySet();
            AtomicInteger consumedCount = new AtomicInteger(0);

            // Запускаем производителей
            for (int p = 0; p < producerCount; p++) {
                final int producerId = p;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        for (int i = 0; i < itemsPerProducer; i++) {
                            queue.enqueue(producerId * itemsPerProducer + i);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        producersDone.countDown();
                    }
                });
            }

            // Запускаем потребителя
            executor.submit(() -> {
                try {
                    startLatch.await();
                    while (consumedCount.get() < totalItems) {
                        Integer item = queue.dequeue();
                        if (item != null) {
                            consumed.add(item);
                            consumedCount.incrementAndGet();
                        } else if (producersDone.getCount() == 0) {
                            Thread.yield();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            startLatch.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));

            assertEquals(totalItems, consumed.size(), "Должны быть получены все уникальные элементы");
            for (int i = 0; i < totalItems; i++) {
                assertTrue(consumed.contains(i), "Элемент " + i + " должен быть получен");
            }
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Один производитель, множество потребителей")
        void oneProducerManyConsumers(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int consumerCount = THREAD_COUNT;
            int totalItems = consumerCount * OPERATIONS_PER_THREAD;

            ExecutorService executor = Executors.newFixedThreadPool(consumerCount + 1);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch producerDone = new CountDownLatch(1);
            Set<Integer> consumed = ConcurrentHashMap.newKeySet();

            // Запускаем производителя
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < totalItems; i++) {
                        queue.enqueue(i);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    producerDone.countDown();
                }
            });

            // Запускаем потребителей
            for (int c = 0; c < consumerCount; c++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        while (consumed.size() < totalItems) {
                            Integer item = queue.dequeue();
                            if (item != null) {
                                consumed.add(item);
                            } else if (producerDone.getCount() == 0 && queue.isEmpty()) {
                                break;
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }

            startLatch.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));

            assertEquals(totalItems, consumed.size(), "Все элементы должны быть получены");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Множество производителей и потребителей")
        void manyProducersManyConsumers(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int producerCount = THREAD_COUNT / 2;
            int consumerCount = THREAD_COUNT / 2;
            int itemsPerProducer = OPERATIONS_PER_THREAD;
            int totalItems = producerCount * itemsPerProducer;

            ExecutorService executor = Executors.newFixedThreadPool(producerCount + consumerCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch producersDone = new CountDownLatch(producerCount);
            Set<Integer> consumed = ConcurrentHashMap.newKeySet();

            // Запускаем производителей
            for (int p = 0; p < producerCount; p++) {
                final int producerId = p;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        for (int i = 0; i < itemsPerProducer; i++) {
                            queue.enqueue(producerId * itemsPerProducer + i);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        producersDone.countDown();
                    }
                });
            }

            // Запускаем потребителей
            for (int c = 0; c < consumerCount; c++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        while (true) {
                            Integer item = queue.dequeue();
                            if (item != null) {
                                consumed.add(item);
                            } else if (producersDone.getCount() == 0 && queue.isEmpty()) {
                                Thread.sleep(10);
                                if (queue.isEmpty()) {
                                    break;
                                }
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }

            startLatch.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));

            assertEquals(totalItems, consumed.size(),
                    "Все элементы должны быть получены (получено: " + consumed.size() + ")");
        }
    }

    @Nested
    @DisplayName("Тесты на состояние гонки")
    class RaceConditionTests {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Параллельные enqueue не теряют элементы")
        void parallelEnqueueNoLoss(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int threadCount = THREAD_COUNT;
            int itemsPerThread = OPERATIONS_PER_THREAD;
            int totalItems = threadCount * itemsPerThread;

            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);

            for (int t = 0; t < threadCount; t++) {
                final int threadId = t;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        for (int i = 0; i < itemsPerThread; i++) {
                            queue.enqueue(threadId * itemsPerThread + i);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            doneLatch.await();
            executor.shutdown();

            Set<Integer> extracted = new HashSet<>();
            Integer item;
            while ((item = queue.dequeue()) != null) {
                assertTrue(extracted.add(item), "Дубликат: " + item);
            }

            assertEquals(totalItems, extracted.size(), "Все элементы должны быть сохранены");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Параллельные dequeue не создают дубликаты")
        void parallelDequeueNoDuplicates(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int totalItems = THREAD_COUNT * OPERATIONS_PER_THREAD;

            for (int i = 0; i < totalItems; i++) {
                queue.enqueue(i);
            }

            ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
            CountDownLatch startLatch = new CountDownLatch(1);
            Set<Integer> extracted = ConcurrentHashMap.newKeySet();

            for (int t = 0; t < THREAD_COUNT; t++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        Integer item;
                        while ((item = queue.dequeue()) != null) {
                            extracted.add(item);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }

            startLatch.countDown();
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));

            assertEquals(totalItems, extracted.size(), "Все элементы должны быть извлечены ровно один раз");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Чередование enqueue/dequeue из разных потоков")
        void interleavedEnqueueDequeue(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int iterations = OPERATIONS_PER_THREAD;
            AtomicInteger enqueued = new AtomicInteger(0);
            AtomicInteger dequeued = new AtomicInteger(0);

            ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

            for (int t = 0; t < THREAD_COUNT; t++) {
                final boolean isProducer = t < THREAD_COUNT / 2;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        for (int i = 0; i < iterations; i++) {
                            if (isProducer) {
                                queue.enqueue(i);
                                enqueued.incrementAndGet();
                            } else {
                                if (queue.dequeue() != null) {
                                    dequeued.incrementAndGet();
                                }
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            doneLatch.await();
            executor.shutdown();

            while (queue.dequeue() != null) {
                dequeued.incrementAndGet();
            }

            assertEquals(enqueued.get(), dequeued.get(),
                    "Количество добавленных и извлечённых элементов должно совпадать");
        }
    }

    @Nested
    @DisplayName("Тесты стабильности")
    class StabilityTests {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrencyStressTest#allImplementations")
        @DisplayName("Длительная работа под нагрузкой")
        void longRunningStressTest(ConcurrentQueue<Integer> queue) throws InterruptedException {
            int durationMs = 2000;
            AtomicInteger produced = new AtomicInteger(0);
            AtomicInteger consumed = new AtomicInteger(0);
            AtomicBoolean running = new AtomicBoolean(true);

            ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);

            // Производители
            for (int t = 0; t < THREAD_COUNT / 2; t++) {
                executor.submit(() -> {
                    int localCount = 0;
                    while (running.get()) {
                        queue.enqueue(localCount++);
                        produced.incrementAndGet();
                    }
                });
            }

            // Потребители
            for (int t = 0; t < THREAD_COUNT / 2; t++) {
                executor.submit(() -> {
                    while (running.get() || !queue.isEmpty()) {
                        if (queue.dequeue() != null) {
                            consumed.incrementAndGet();
                        }
                    }
                });
            }

            Thread.sleep(durationMs);
            running.set(false);

            executor.shutdown();
            executor.awaitTermination(5, TimeUnit.SECONDS);

            // Извлекаем оставшиеся элементы
            while (queue.dequeue() != null) {
                consumed.incrementAndGet();
            }

            System.out.println(queue.getName() + ": produced=" + produced.get() +
                    ", consumed=" + consumed.get());

            assertEquals(produced.get(), consumed.get(),
                    "Все произведённые элементы должны быть потреблены");
        }
    }
}
