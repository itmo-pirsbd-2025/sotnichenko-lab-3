package ru.sotnichenko.lab3.impl;

import ru.sotnichenko.lab3.ConcurrentQueue;

import java.util.LinkedList;
import java.util.Queue;

/**
 * Базовая реализация конкурентной очереди с использованием synchronized.
 *
 * @param <T> тип элементов очереди
 */
public class SynchronizedQueue<T> implements ConcurrentQueue<T> {

    private final Queue<T> queue = new LinkedList<>();

    @Override
    public synchronized void enqueue(T item) {
        if (item == null) {
            throw new NullPointerException("Null элементы не допускаются");
        }
        queue.add(item);
    }

    @Override
    public synchronized T dequeue() {
        return queue.poll();
    }

    @Override
    public synchronized boolean isEmpty() {
        return queue.isEmpty();
    }

    @Override
    public synchronized int size() {
        return queue.size();
    }

    @Override
    public String getName() {
        return "SynchronizedQueue";
    }
}
