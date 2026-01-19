# Лабораторная №3

## Описание

В качестве потокобезопасной структуры данных была выбрана **очередь (FIFO - First In First Out)**.
Это структура данных, которая работает по принципу "первым пришел - первым вышел", широко
используется в многопоточных приложениях для реализации паттерна producer-consumer.

Были реализованы два подхода:
- **V1: SynchronizedQueue** — базовая реализация с использованием synchronized
- **V2: LockFreeQueue** — lock-free реализация по алгоритму Michael-Scott на основе CAS-операций

## Как запускать

Для запуска бенчмарков нужно в папке проекта выполнить следующие команды:
```shell
mvn clean package
java -jar target/benchmarks.jar QueueBenchmark
```

Для запуска быстрого сравнения производительности:
```shell
mvn compile
mvn exec:java -Dexec.mainClass="ru.sotnichenko.lab3.benchmark.ThroughputComparison"
```

Для тестов запустить:
```shell
mvn test
```

Для проверки корректности с помощью Lincheck:
```shell
mvn test -Dtest=LincheckTest
```

## Проверка корректности (Lincheck)

Для проверки корректности многопоточной реализации используется **Lincheck**.
Lincheck автоматически генерирует сценарии выполнения и проверяет **linearizability** —
свойство, гарантирующее, что параллельные операции выглядят так, будто выполнялись последовательно.

**Что проверяет:**
- Linearizability операций enqueue/dequeue
- Отсутствие потерь данных и дубликатов
- FIFO порядок извлечения

**Результаты:**

```
[INFO] Running ru.sotnichenko.lab3.LincheckTest
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 16.81 s

lockFreeQueueTest:     PASSED (linearizable)
synchronizedQueueTest: PASSED (linearizable)
```

## Первая реализация (V1)

Первая реализация основана на стандартном `LinkedList` с синхронизацией через `synchronized`.
Все методы (`enqueue`, `dequeue`, `isEmpty`, `size`) защищены блокировкой на уровне объекта.

```java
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
```

Это простой и надежный подход, который работает корректно, но имеет проблемы с масштабированием
при высокой конкуренции между потоками.

Давайте посмотрим профиль по времени CPU:

![flamegraph_v1.png](./results/flamegraph_v1.png)

Здесь видны основные операции: `SynchronizedQueue.enqueue` и `SynchronizedQueue.dequeue`.
Flame graph показывает две широкие полосы — enqueue (слева) и dequeue (справа), что
указывает на примерно равное распределение времени между операциями добавления и извлечения.

Что у нас по методам?

![cpu_profiler_v1.png](./results/cpu_profiler_v1.png)

Есть несколько методов, которые выполняются достаточно долго:
- `SynchronizedQueue.dequeue` — 12,443 ms (61.7% от времени профилирования)
- `SynchronizedQueue.enqueue` — 8,787 ms (37.8% от времени профилирования)
- `LinkedList.add` — 2,414 ms (10.4%)
- Остальное время на вспомогательные операции

Что насчет памяти?

![memory_profiler_v1.png](./results/memory_profiler_v1.png)

Аллокации составляют около **4.9 GB** за время профилирования:
- `SynchronizedQueue.enqueue` — 3.41 GB (75.1%)
- `LinkedList.add` и `LinkedList.linkLast` — основные потребители памяти
- Создание узлов `LinkedList$Node` для каждого элемента

Что сразу бросается в глаза — при высокой конкуренции потоки блокируются, ожидая
освобождения монитора. Все операции последовательны из-за `synchronized`.

## Вторая реализация (V2)

Было изменено несколько вещей:

1) Реализован **lock-free алгоритм Michael-Scott** — классический алгоритм для
   конкурентных очередей без блокировок.

2) Использование **AtomicReference** для указателей:
```java
private final AtomicReference<Node<T>> head;
private final AtomicReference<Node<T>> tail;
```

3) **CAS-операции** (Compare-And-Set) для атомарных обновлений:
```java
if (curTail.next.compareAndSet(null, newNode)) {
    tail.compareAndSet(curTail, newNode);
    size.incrementAndGet();
    return;
}
```

4) **Helping mechanism** — потоки помогают друг другу завершать операции:
```java
// Если tail отстаёт, помогаем сдвинуть его вперёд
tail.compareAndSet(curTail, tailNext);
```

5) **Sentinel node** — фиктивный узел в начале очереди для упрощения алгоритма.

Давайте посмотрим, что стало с флеймграфом:

![flamegraph_v2.png](./results/flamegraph_v2.png)

Здесь видны операции без блокировок. Flame graph показывает более равномерное распределение
времени между `LockFreeQueue.enqueue` и `LockFreeQueue.dequeue`, а также заметны
CAS-операции (`AtomicReference.compareAndSet`).

![cpu_profiler_v2.png](./results/cpu_profiler_v2.png)

Основные методы:
- `LockFreeQueue.enqueue` — операции добавления с CAS
- `LockFreeQueue.dequeue` — операции извлечения с CAS
- `AtomicReference.compareAndSet` — атомарные операции
- Helping механизм для сдвига tail

### Сравнение V1 и V2

А вот по памяти:

![memory_profiler_v2.png](./results/memory_profiler_v2.png)

Потребление памяти составляет около **1.93 GB** — это **в 2.5 раза меньше**, чем у V1:
- `LockFreeQueue.enqueue` — 1.31 GB (66.7%)
- `LockFreeQueue$Node` — 685 MB (33.1%)
- `Integer.valueOf` — 434.68 MB (22.3%) — кэширование Integer объектов

Lock-free реализация оказалась более эффективной по памяти, так как меньше служебных
структур и нет overhead от синхронизации.

**Сравнение аллокаций:**

| Реализация | Общая аллокация | Улучшение |
|------------|----------------|-----------|
| SynchronizedQueue (V1) | 4.9 GB | - |
| LockFreeQueue (V2) | 1.93 GB | **в 2.5x меньше** |

Основные причины разницы:
- Более эффективное использование памяти в lock-free структуре
- Отсутствие overhead от блокировок и мониторов
- Оптимизация создания узлов

### Финальные бенчи

![benchmark_results.png](./results/benchmark_results.png)

Результаты бенчмарков оказались неожиданными:

**dequeue_only** — SynchronizedQueue выигрывает в **~2x**. При извлечении из очереди
synchronized показывает 99-107k ops/μs против 48-49k ops/μs у lock-free.

**enqueue_only** — SynchronizedQueue быстрее в **~1.3-1.4x**. При добавлении в очередь
synchronized держит 11-12k ops/μs против 8-9k ops/μs у lock-free.

**mixed** — LockFreeQueue выигрывает при 1, 2 и 8 потоках (до **1.5x**). Самый важный
сценарий producer-consumer, где одновременно работают enqueue и dequeue. Здесь lock-free
показывает преимущество: 53k ops/μs против 36k ops/μs при 1 и 8 потоках.

### Анализ результатов

Почему SynchronizedQueue быстрее на односторонних операциях:

1. **JVM оптимизации** — современные JVM очень хорошо оптимизируют synchronized при
   низкой конкуренции (biased locking, adaptive spinning).

2. **LinkedList очень быстр** для простых операций `add` и `poll` — просто добавить
   или удалить узел. Lock-free очереди требуют дополнительных CAS-операций и проверок.

3. **Overhead от CAS-операций** — при низкой конкуренции (1-4 потока) накладные расходы
   от многократных CAS-операций и helping mechanism могут превышать выгоду от отсутствия
   блокировок.

Но LockFreeQueue выигрывает там, где это важно:

1. **Producer-consumer паттерн** (mixed) — классический сценарий использования очередей,
   где одновременно работают производители и потребители. Здесь lock-free показывает
   своё преимущество.

2. **Memory эффективность** — LockFreeQueue использует **в 2.5 раза меньше памяти**,
   что критично для длительно работающих приложений.

## Выводы

1. **Выбор структуры данных зависит от сценария использования:**
   - Для **односторонних операций** (только enqueue или только dequeue) с малым
     количеством потоков — SynchronizedQueue проще и быстрее.
   - Для **producer-consumer паттерна** (одновременные enqueue/dequeue) — LockFreeQueue
     показывает лучшие результаты.

2. **JVM оптимизации имеют значение**: современные JVM очень хорошо оптимизируют
   synchronized при низкой конкуренции (biased locking). Lock-free алгоритмы выигрывают
   в реальных production сценариях с высокой конкуренцией.

3. **Memory эффективность**: LockFreeQueue использует **в 2.5 раза меньше памяти**,
   что критично для долгоживущих приложений и систем с высокой нагрузкой.

4. **Алгоритм Michael-Scott** остаётся эталонной реализацией конкурентной очереди,
   используется в `ConcurrentLinkedQueue` из Java стандартной библиотеки.

5. **Тестирование многопоточного кода** требует специальных подходов: стресс-тесты,
   проверки на race conditions, использование `CountDownLatch` для синхронизации старта.

6. **Профилирование важнее микробенчмарков**: несмотря на то, что SynchronizedQueue
   быстрее в JMH бенчмарках на односторонних операциях, профилирование показало, что
   она тратит больше памяти при длительной работе. В production окружении с длительными
   сессиями и сотнями тысяч операций эта разница станет критичной.
