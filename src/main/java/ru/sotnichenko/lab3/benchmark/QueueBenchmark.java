package ru.sotnichenko.lab3.benchmark;

import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import ru.sotnichenko.lab3.ConcurrentQueue;
import ru.sotnichenko.lab3.impl.LockFreeQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

import java.util.concurrent.TimeUnit;

/**
 * JMH бенчмарки для сравнения производительности реализаций очереди.
 *
 * Измеряет:
 * - Пропускную способность (ops/sec) при разном количестве потоков
 * - Сравнение synchronized vs lock-free подходов
 * - Разные сценарии: только enqueue, только dequeue, смешанный
 */
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Benchmark)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 2)
@Fork(value = 2, jvmArgs = {"-Xms2G", "-Xmx2G"})
public class QueueBenchmark {

    @Param({"1", "2", "4", "8"})
    private int threads;

    @Param({"synchronized", "lockfree"})
    private String implementation;

    private ConcurrentQueue<Integer> queue;

    @Setup(Level.Trial)
    public void setup() {
        queue = switch (implementation) {
            case "synchronized" -> new SynchronizedQueue<>();
            case "lockfree" -> new LockFreeQueue<>();
            default -> throw new IllegalArgumentException("Unknown implementation: " + implementation);
        };
    }

    @Setup(Level.Iteration)
    public void prepareIteration() {
        // Очищаем очередь перед каждой итерацией
        while (queue.dequeue() != null) {
            // drain
        }
        // Предзаполняем для тестов dequeue
        for (int i = 0; i < 10000; i++) {
            queue.enqueue(i);
        }
    }

    /**
     * Бенчмарк: только операции enqueue.
     * Измеряет производительность добавления элементов.
     */
    @Benchmark
    @Group("enqueue_only")
    @GroupThreads(1)
    public void enqueueOnly(Blackhole bh) {
        queue.enqueue(42);
    }

    /**
     * Бенчмарк: только операции dequeue.
     * Измеряет производительность извлечения элементов.
     */
    @Benchmark
    @Group("dequeue_only")
    @GroupThreads(1)
    public void dequeueOnly(Blackhole bh) {
        Integer result = queue.dequeue();
        if (result == null) {
            // Если очередь опустела, добавляем элемент обратно
            queue.enqueue(42);
        }
        bh.consume(result);
    }

    /**
     * Бенчмарк: смешанные операции (50% enqueue, 50% dequeue).
     * Самый реалистичный сценарий для producer-consumer паттерна.
     */
    @Benchmark
    @Group("mixed")
    @GroupThreads(1)
    public void mixedProducer(Blackhole bh) {
        queue.enqueue(42);
    }

    @Benchmark
    @Group("mixed")
    @GroupThreads(1)
    public void mixedConsumer(Blackhole bh) {
        bh.consume(queue.dequeue());
    }

    public static void main(String[] args) throws RunnerException {
        Options opt = new OptionsBuilder()
                .include(QueueBenchmark.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
