package lab3.stage1.search;

import lab3.stage1.routes.SearchResult;

import java.util.concurrent.CountDownLatch;

public final class Ceiling implements Search {
    private final SequentialSearch sequential;
    private final CountDownLatch done;
    private volatile boolean started;
    private volatile SearchResult result;

    public Ceiling(SequentialSearch sequential, int threads) {
        this.sequential = sequential;
        this.done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            Thread.ofPlatform().start(this::wholeQueryAlone);
        }
    }

    @Override
    public SearchResult search() throws InterruptedException {
        started = true;
        done.await();
        return result;
    }

    private void wholeQueryAlone() {
        while (!started) {
            Thread.onSpinWait();
        }
        result = sequential.search();
        done.countDown();
    }
}
