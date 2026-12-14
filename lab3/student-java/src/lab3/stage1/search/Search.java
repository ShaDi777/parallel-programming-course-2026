package lab3.stage1.search;

import lab3.stage1.routes.SearchResult;

import java.util.concurrent.ExecutionException;

public interface Search {
    SearchResult search() throws InterruptedException, ExecutionException;
}
