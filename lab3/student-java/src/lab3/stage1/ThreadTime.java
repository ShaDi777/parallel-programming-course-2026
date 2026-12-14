package lab3.stage1;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

public final class ThreadTime {
    private final Map<Thread, LongAdder> nanos = new ConcurrentHashMap<>();

    public void measure(Runnable task) {
        long start = System.nanoTime();
        task.run();
        nanos.computeIfAbsent(Thread.currentThread(), thread -> new LongAdder()).add(System.nanoTime() - start);
    }

    public List<Map.Entry<Thread, Long>> busiestFirst() {
        return nanos.entrySet().stream()
                .map(entry -> Map.entry(entry.getKey(), entry.getValue().sum() / 1_000_000))
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .toList();
    }
}
