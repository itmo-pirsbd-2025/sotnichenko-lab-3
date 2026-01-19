package ru.sotnichenko.lab3;

import org.jetbrains.kotlinx.lincheck.LinChecker;
import org.jetbrains.kotlinx.lincheck.annotations.Operation;
import org.jetbrains.kotlinx.lincheck.strategy.stress.StressOptions;
import org.junit.jupiter.api.Test;
import ru.sotnichenko.lab3.impl.LockFreeQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

/**
 * Lincheck тесты для проверки linearizability конкурентных очередей.
 */
public class LincheckTest {

    /**
     * Тест LockFreeQueue на linearizability.
     */
    @Test
    public void lockFreeQueueTest() {
        StressOptions options = new StressOptions()
                .iterations(50)
                .threads(3)
                .actorsPerThread(3);
        LinChecker.check(LockFreeQueueLincheckTest.class, options);
    }

    /**
     * Тест SynchronizedQueue на linearizability.
     */
    @Test
    public void synchronizedQueueTest() {
        StressOptions options = new StressOptions()
                .iterations(50)
                .threads(3)
                .actorsPerThread(3);
        LinChecker.check(SynchronizedQueueLincheckTest.class, options);
    }

    // Lincheck спецификация для LockFreeQueue
    public static class LockFreeQueueLincheckTest {
        private final LockFreeQueue<Integer> queue = new LockFreeQueue<>();

        @Operation
        public void enqueue(int value) {
            queue.enqueue(value);
        }

        @Operation
        public Integer dequeue() {
            return queue.dequeue();
        }
    }

    // Lincheck спецификация для SynchronizedQueue
    public static class SynchronizedQueueLincheckTest {
        private final SynchronizedQueue<Integer> queue = new SynchronizedQueue<>();

        @Operation
        public void enqueue(int value) {
            queue.enqueue(value);
        }

        @Operation
        public Integer dequeue() {
            return queue.dequeue();
        }

        @Operation
        public int size() {
            return queue.size();
        }

        @Operation
        public boolean isEmpty() {
            return queue.isEmpty();
        }
    }
}
