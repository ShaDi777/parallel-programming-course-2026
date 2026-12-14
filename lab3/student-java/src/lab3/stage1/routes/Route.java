package lab3.stage1.routes;

import java.util.Comparator;

public record Route(int price, int duration, int first, int second, int third) implements Comparable<Route> {
    @Override
    public int compareTo(Route other) {
        return Comparator.comparingInt(Route::price)
                         .thenComparingInt(Route::duration)
                         .thenComparingInt(Route::first)
                         .thenComparingInt(Route::second)
                         .thenComparingInt(Route::third)
                         .compare(this, other);
    }

    @Override
    public String toString() {
        String flights = first + (second < 0 ? "" : "-" + second + (third < 0 ? "" : "-" + third));
        return price + " " + duration + " " + flights;
    }
}
