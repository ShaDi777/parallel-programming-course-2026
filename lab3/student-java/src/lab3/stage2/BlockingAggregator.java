package lab3.stage2;

import lab3.Aggregator;
import lab3.Answer;
import lab3.Kit;
import lab3.Search;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

public final class BlockingAggregator implements Aggregator {
    private final Kit kit;
    private final AirlineSlots slots;
    private final ExecutorService pool;
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor();

    public BlockingAggregator(Kit kit) {
        this.kit = kit;
        this.slots = new AirlineSlots(kit);
        pool = Executors.newFixedThreadPool(kit.intOption("pool", 200));
    }

    @Override
    public CompletableFuture<Answer> search(Search search) {
        return new PriceSearch(search, kit.client(), slots).run(pool, deadlines);
    }

    @Override
    public void close() {
        pool.shutdownNow();
        deadlines.shutdownNow();
    }
}
