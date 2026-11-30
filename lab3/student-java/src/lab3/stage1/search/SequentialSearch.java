package lab3.stage1.search;

import lab3.stage1.routes.Piece;
import lab3.stage1.routes.RouteSearch;
import lab3.stage1.routes.SearchResult;

public final class SequentialSearch implements Search {
    private final RouteSearch search;

    public SequentialSearch(RouteSearch search) {
        this.search = search;
    }

    @Override
    public SearchResult search() {
        SearchResult result = search.directRoutes();
        for (Piece piece : search.pieces()) {
            search.walk(result, piece);
        }
        return result;
    }
}
