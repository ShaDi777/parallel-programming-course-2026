package lab3.stage1.search;

import lab3.stage1.ThreadTime;
import lab3.stage1.routes.Piece;
import lab3.stage1.routes.RouteSearch;
import lab3.stage1.routes.SearchResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class PoolSearch implements Search {
    private final RouteSearch search;
    private final List<Piece> pieces;
    private final int threads;
    private final int firstFlightsPerTask;
    private final ThreadTime threadTime;

    public PoolSearch(RouteSearch search, int threads, int firstFlightsPerTask, ThreadTime threadTime) {
        this.search = search;
        this.pieces = search.pieces();
        this.threads = threads;
        this.firstFlightsPerTask = firstFlightsPerTask;
        this.threadTime = threadTime;
    }

    @Override
    public SearchResult search() throws InterruptedException, ExecutionException {
        SearchResult result = search.directRoutes();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<SearchResult>> tasks = new ArrayList<>();
            for (int start = 0; start < pieces.size(); start += firstFlightsPerTask) {
                int firstPiece = start;
                int lastPiece = Math.min(start + firstFlightsPerTask, pieces.size());
                tasks.add(pool.submit(() -> task(firstPiece, lastPiece)));
            }
            for (Future<SearchResult> task : tasks) {
                result.merge(task.get());
            }
        }
        return result;
    }

    private SearchResult task(int firstPiece, int lastPiece) {
        SearchResult result = new SearchResult();
        threadTime.measure(() -> {
            for (int i = firstPiece; i < lastPiece; i++) {
                search.walk(result, pieces.get(i));
            }
        });
        return result;
    }
}
