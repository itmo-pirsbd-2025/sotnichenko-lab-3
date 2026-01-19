package ru.sotnichenko.lab3;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ru.sotnichenko.lab3.impl.LockFreeQueue;
import ru.sotnichenko.lab3.impl.SynchronizedQueue;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Юнит-тесты для проверки корректности реализаций ConcurrentQueue.
 */
@DisplayName("Concurrent Queue Tests")
class ConcurrentQueueTest {

    /**
     * Предоставляет все реализации очереди для параметризованных тестов.
     */
    static Stream<Arguments> allImplementations() {
        return Stream.of(
                Arguments.of("SynchronizedQueue", new SynchronizedQueue<Integer>()),
                Arguments.of("LockFreeQueue", new LockFreeQueue<Integer>())
        );
    }

    @Nested
    @DisplayName("Базовые операции")
    class BasicOperations {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Добавление и извлечение одного элемента")
        void enqueueAndDequeueSingle(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(42);
            assertEquals(42, queue.dequeue());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("FIFO порядок сохраняется")
        void fifoOrderPreserved(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(1);
            queue.enqueue(2);
            queue.enqueue(3);

            assertEquals(1, queue.dequeue());
            assertEquals(2, queue.dequeue());
            assertEquals(3, queue.dequeue());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Dequeue из пустой очереди возвращает null")
        void dequeueFromEmptyReturnsNull(String name, ConcurrentQueue<Integer> queue) {
            assertNull(queue.dequeue());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("isEmpty возвращает true для пустой очереди")
        void isEmptyOnEmptyQueue(String name, ConcurrentQueue<Integer> queue) {
            assertTrue(queue.isEmpty());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("isEmpty возвращает false после enqueue")
        void isEmptyAfterEnqueue(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(1);
            assertFalse(queue.isEmpty());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("isEmpty возвращает true после извлечения всех элементов")
        void isEmptyAfterDequeueAll(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(1);
            queue.enqueue(2);
            queue.dequeue();
            queue.dequeue();
            assertTrue(queue.isEmpty());
        }
    }

    @Nested
    @DisplayName("Тесты размера")
    class SizeTests {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Размер пустой очереди равен 0")
        void sizeOfEmptyQueue(String name, ConcurrentQueue<Integer> queue) {
            assertEquals(0, queue.size());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Размер увеличивается при enqueue")
        void sizeIncreasesOnEnqueue(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(1);
            assertEquals(1, queue.size());
            queue.enqueue(2);
            assertEquals(2, queue.size());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Размер уменьшается при dequeue")
        void sizeDecreasesOnDequeue(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(1);
            queue.enqueue(2);
            queue.dequeue();
            assertEquals(1, queue.size());
        }
    }

    @Nested
    @DisplayName("Граничные случаи")
    class EdgeCases {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Null элементы запрещены")
        void nullElementsNotAllowed(String name, ConcurrentQueue<Integer> queue) {
            assertThrows(NullPointerException.class, () -> queue.enqueue(null));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Множественные dequeue из пустой очереди")
        void multipleDequeueFromEmpty(String name, ConcurrentQueue<Integer> queue) {
            assertNull(queue.dequeue());
            assertNull(queue.dequeue());
            assertNull(queue.dequeue());
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("Чередование enqueue и dequeue")
        void interleavedOperations(String name, ConcurrentQueue<Integer> queue) {
            queue.enqueue(1);
            assertEquals(1, queue.dequeue());
            queue.enqueue(2);
            queue.enqueue(3);
            assertEquals(2, queue.dequeue());
            queue.enqueue(4);
            assertEquals(3, queue.dequeue());
            assertEquals(4, queue.dequeue());
            assertNull(queue.dequeue());
        }
    }

    @Nested
    @DisplayName("Масштабные тесты")
    class LargeScaleTests {

        @ParameterizedTest(name = "{0}")
        @MethodSource("ru.sotnichenko.lab3.ConcurrentQueueTest#allImplementations")
        @DisplayName("10000 элементов: FIFO порядок")
        void largeScaleFifo(String name, ConcurrentQueue<Integer> queue) {
            int count = 10000;

            for (int i = 0; i < count; i++) {
                queue.enqueue(i);
            }

            for (int i = 0; i < count; i++) {
                assertEquals(i, queue.dequeue());
            }

            assertTrue(queue.isEmpty());
        }

        @Test
        @DisplayName("Чередование с большим количеством операций - SynchronizedQueue")
        void largeScaleInterleavedSynchronized() {
            ConcurrentQueue<Integer> queue = new SynchronizedQueue<>();
            runInterleavedTest(queue);
        }

        @Test
        @DisplayName("Чередование с большим количеством операций - LockFreeQueue")
        void largeScaleInterleavedLockFree() {
            ConcurrentQueue<Integer> queue = new LockFreeQueue<>();
            runInterleavedTest(queue);
        }

        private void runInterleavedTest(ConcurrentQueue<Integer> queue) {
            int iterations = 5000;
            int totalEnqueued = 0;
            int totalDequeued = 0;

            // Чередуем enqueue и dequeue
            for (int i = 0; i < iterations; i++) {
                queue.enqueue(i);
                totalEnqueued++;
                queue.enqueue(i + iterations);
                totalEnqueued++;

                Integer val = queue.dequeue();
                assertNotNull(val);
                totalDequeued++;
            }

            // Извлекаем оставшиеся элементы
            while (queue.dequeue() != null) {
                totalDequeued++;
            }

            assertEquals(totalEnqueued, totalDequeued,
                    "Все добавленные элементы должны быть извлечены");
            assertTrue(queue.isEmpty());
        }
    }

    @Nested
    @DisplayName("Специфичные тесты для LockFreeQueue")
    class LockFreeSpecificTests {

        @Test
        @DisplayName("LockFreeQueue: корректное имя")
        void lockFreeQueueName() {
            LockFreeQueue<Integer> queue = new LockFreeQueue<>();
            assertEquals("LockFreeQueue (Michael-Scott)", queue.getName());
        }

        @Test
        @DisplayName("SynchronizedQueue: корректное имя")
        void synchronizedQueueName() {
            SynchronizedQueue<Integer> queue = new SynchronizedQueue<>();
            assertEquals("SynchronizedQueue", queue.getName());
        }
    }
}
