package lab3.stage1.search;

import lab3.stage1.ThreadTime;
import lab3.stage1.routes.Piece;
import lab3.stage1.routes.RouteSearch;
import lab3.stage1.routes.SearchResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;

public final class ForkJoinSearch implements Search {
    private final RouteSearch search;
    private final List<Piece> pieces;
    private final int threads;
    private final int taskSize;
    private final ThreadTime threadTime;

    public ForkJoinSearch(RouteSearch search, int threads, int taskSize, ThreadTime threadTime) {
        this.search = search;
        this.pieces = search.pieces();
        this.threads = threads;
        this.taskSize = taskSize;
        this.threadTime = threadTime;
    }

    @Override
    public SearchResult search() {
        SearchResult result = search.directRoutes();
        try (ForkJoinPool pool = new ForkJoinPool(threads)) {
            result.merge(pool.invoke(new EveryPiece()));
        }
        return result;
    }

    private void walk(SearchResult result, Piece piece) {
        threadTime.measure(() -> search.walk(result, piece));
    }

    private final class EveryPiece extends RecursiveTask<SearchResult> {
        @Override
        protected SearchResult compute() {
            SearchResult result = new SearchResult();
            List<SecondFlights> tasks = new ArrayList<>();
            for (Piece piece : pieces) {
                SecondFlights task = new SecondFlights(piece);
                task.fork();
                tasks.add(task);
            }
            for (SecondFlights task : tasks) {
                result.merge(task.join());
            }
            return result;
        }
    }

    private final class SecondFlights extends RecursiveTask<SearchResult> {
        private final Piece piece;

        SecondFlights(Piece piece) {
            this.piece = piece;
        }

        @Override
        protected SearchResult compute() {
            if (piece.size() <= taskSize) {
                SearchResult result = new SearchResult();
                walk(result, piece);
                return result;
            }
            int middle = (piece.start() + piece.end()) / 2;
            SecondFlights right = new SecondFlights(new Piece(piece.first(), middle, piece.end()));
            right.fork();
            SearchResult result = new SecondFlights(new Piece(piece.first(), piece.start(), middle)).compute();
            result.merge(right.join());
            return result;
        }
    }
}
