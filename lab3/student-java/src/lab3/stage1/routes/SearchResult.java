package lab3.stage1.routes;

import java.util.ArrayList;
import java.util.List;

public final class SearchResult {
    private static final int TOP_SIZE = 10;

    private long count;
    private final List<Route> top = new ArrayList<>();

    public long count() {
        return count;
    }

    public List<Route> top() {
        return List.copyOf(top);
    }

    public void found(int price, int duration, int first) {
        found(price, duration, first, -1, -1);
    }

    public void found(int price, int duration, int first, int second) {
        found(price, duration, first, second, -1);
    }

    public void found(int price, int duration, int first, int second, int third) {
        count++;
        if (top.size() < TOP_SIZE || price <= top.get(TOP_SIZE - 1).price()) {
            add(new Route(price, duration, first, second, third));
        }
    }

    public void merge(SearchResult other) {
        count += other.count;
        for (Route route : other.top) {
            add(route);
        }
    }

    private void add(Route route) {
        int at = top.size();
        while (at > 0 && route.compareTo(top.get(at - 1)) < 0) {
            at--;
        }
        if (at == TOP_SIZE) return;
        top.add(at, route);
        if (top.size() > TOP_SIZE) top.removeLast();
    }
}
