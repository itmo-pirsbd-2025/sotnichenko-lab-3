package ru.sotnichenko.lab3.impl;

import ru.sotnichenko.lab3.ConcurrentQueue;

import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lock-Free очередь по алгоритму Michael-Scott .
 *
 * @param <T> тип элементов очереди
 */
public class LockFreeQueue<T> implements ConcurrentQueue<T> {

    /**
     * Узел односвязного списка.
     * Использует AtomicReference для lock-free обновления указателя next.
     */
    private static class Node<T> {
        final T value;
        final AtomicReference<Node<T>> next;

        Node(T value) {
            this.value = value;
            this.next = new AtomicReference<>(null);
        }
    }

    /** Указатель на голову очереди (sentinel node) */
    private final AtomicReference<Node<T>> head;

    /** Указатель на хвост очереди */
    private final AtomicReference<Node<T>> tail;

    /** Счётчик элементов */
    private final AtomicInteger size;

    /**
     * Создаёт пустую lock-free очередь.
     */
    public LockFreeQueue() {
        // Создаём sentinel node
        Node<T> sentinel = new Node<>(null);
        this.head = new AtomicReference<>(sentinel);
        this.tail = new AtomicReference<>(sentinel);
        this.size = new AtomicInteger(0);
    }

    /**
     * Добавляет элемент в конец очереди (enqueue).
     *
     * Алгоритм:
     * 1. Создаём новый узел
     * 2. В цикле пытаемся:
     *    a) Прочитать текущий tail и его next
     *    b) Если tail.next == null, пробуем CAS для добавления нового узла
     *    c) Если успешно - пробуем сдвинуть tail (необязательно успешно)
     *    d) Если tail.next != null, помогаем сдвинуть tail (другой поток отстал)
     *
     * @param item элемент для добавления
     * @throws NullPointerException если item == null
     */
    @Override
    public void enqueue(T item) {
        if (item == null) {
            throw new NullPointerException("Null элементы не допускаются");
        }

        Node<T> newNode = new Node<>(item);

        while (true) {
            Node<T> curTail = tail.get();
            Node<T> tailNext = curTail.next.get();

            // Проверяем, что tail не изменился
            if (curTail == tail.get()) {
                if (tailNext == null) {
                    // tail.next == null, tail действительно указывает на последний узел
                    // Пытаемся добавить новый узел после tail
                    if (curTail.next.compareAndSet(null, newNode)) {
                        // Успешно добавили узел!
                        // Пробуем сдвинуть tail на новый узел
                        // (если не получится - другой поток сделает это за нас)
                        tail.compareAndSet(curTail, newNode);
                        size.incrementAndGet();
                        return;
                    }
                    // CAS не удался - другой поток добавил узел, повторяем цикл
                } else {
                    // tail отстаёт, помогаем сдвинуть его вперёд
                    // Это важно для lock-free гарантии: мы помогаем другим потокам
                    tail.compareAndSet(curTail, tailNext);
                }
            }
            // Tail изменился, начинаем сначала
        }
    }

    /**
     * Извлекает элемент из начала очереди (dequeue).
     *
     * Алгоритм:
     * 1. В цикле пытаемся:
     *    a) Прочитать head, tail и head.next
     *    b) Если head == tail и head.next == null - очередь пуста
     *    c) Если head == tail и head.next != null - помогаем сдвинуть tail
     *    d) Если head != tail, пробуем CAS для сдвига head
     *
     * @return элемент из начала очереди или null, если очередь пуста
     */
    @Override
    public T dequeue() {
        while (true) {
            Node<T> curHead = head.get();
            Node<T> curTail = tail.get();
            Node<T> headNext = curHead.next.get();

            // Проверяем консистентность
            if (curHead == head.get()) {
                if (curHead == curTail) {
                    // head == tail: очередь пуста или tail отстаёт
                    if (headNext == null) {
                        // Очередь действительно пуста
                        return null;
                    }
                    // tail отстаёт, помогаем сдвинуть
                    tail.compareAndSet(curTail, headNext);
                } else {
                    // Очередь не пуста, читаем значение
                    T value = headNext.value;

                    // Пытаемся сдвинуть head на следующий узел
                    if (head.compareAndSet(curHead, headNext)) {
                        // Успешно! headNext становится новым sentinel
                        size.decrementAndGet();
                        return value;
                    }
                    // CAS не удался - другой поток извлёк элемент, повторяем
                }
            }
            // Head изменился, начинаем сначала
        }
    }

    /**
     * Проверяет, пуста ли очередь.
     */
    @Override
    public boolean isEmpty() {
        Node<T> curHead = head.get();
        return curHead.next.get() == null;
    }

    /**
     * Возвращает приблизительный размер очереди.
     */
    @Override
    public int size() {
        return Math.max(0, size.get());
    }

    @Override
    public String getName() {
        return "LockFreeQueue (Michael-Scott)";
    }
}
