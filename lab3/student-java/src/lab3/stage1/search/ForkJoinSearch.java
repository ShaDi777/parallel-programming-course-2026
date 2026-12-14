package lab3.stage1.search;

import lab3.stage1.ThreadTime;
import lab3.stage1.routes.Piece;
import lab3.stage1.routes.RouteSearch;
import lab3.stage1.routes.SearchResult;

import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;

public final class ForkJoinSearch implements Search {
    private final RouteSearch search;
    private final List<Piece> pieces;
    private final long[] prefix;
    private final int threads;
    private final int taskSize;
    private final ThreadTime threadTime;

    public ForkJoinSearch(RouteSearch search, int threads, int taskSize, ThreadTime threadTime) {
        this.search = search;
        this.pieces = search.pieces();
        this.threads = threads;
        this.taskSize = taskSize;
        this.threadTime = threadTime;
        prefix = new long[pieces.size() + 1];
        for (int i = 0; i < pieces.size(); i++) {
            prefix[i + 1] = prefix[i] + pieces.get(i).size();
        }
    }

    @Override
    public SearchResult search() {
        SearchResult result = search.directRoutes();
        try (ForkJoinPool pool = new ForkJoinPool(threads)) {
            result.merge(pool.invoke(new PieceRange(0, pieces.size())));
        }
        return result;
    }

    private void walk(SearchResult result, Piece piece) {
        threadTime.measure(() -> search.walk(result, piece));
    }

    private final class PieceRange extends RecursiveTask<SearchResult> {
        private final int lo, hi;

        PieceRange(int lo, int hi) {
            this.lo = lo;
            this.hi = hi;
        }

        @Override
        protected SearchResult compute() {
            SearchResult result = new SearchResult();
            if (hi - lo == 1) {
                Piece piece = pieces.get(lo);
                if (piece.size() <= taskSize) {
                    walk(result, piece);
                } else {
                    result.merge(new SplitPiece(piece.first(), piece.start(), piece.end()).compute());
                }
                return result;
            }
            if (prefix[hi] - prefix[lo] <= taskSize) {
                for (int i = lo; i < hi; i++) {
                    walk(result, pieces.get(i));
                }
                return result;
            }
            int middle = (lo + hi) / 2;
            PieceRange right = new PieceRange(middle, hi);
            right.fork();
            SearchResult left = new PieceRange(lo, middle).compute();
            left.merge(right.join());
            return left;
        }
    }

    private final class SplitPiece extends RecursiveTask<SearchResult> {
        private final int first, start, end;

        SplitPiece(int first, int start, int end) {
            this.first = first;
            this.start = start;
            this.end = end;
        }

        @Override
        protected SearchResult compute() {
            if (end - start <= taskSize) {
                SearchResult result = new SearchResult();
                walk(result, new Piece(first, start, end));
                return result;
            }
            int middle = (start + end) / 2;
            SplitPiece right = new SplitPiece(first, middle, end);
            right.fork();
            SearchResult result = new SplitPiece(first, start, middle).compute();
            result.merge(right.join());
            return result;
        }
    }
}
