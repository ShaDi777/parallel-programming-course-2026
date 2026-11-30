package lab3.stage1.routes;

import java.util.ArrayList;
import java.util.List;

public final class RouteSearch {
    private static final int MINUTES_PER_DAY = 1440;
    private static final int MIN_TRANSFER_TIME = 60;
    private static final int MAX_TRANSFER_TIME = 360;

    private final FlightIndex index;
    private final int from, to;
    private final int dayStart, dayEnd;
    private final int firstStart, firstEnd;

    public RouteSearch(FlightIndex index, String from, String to, int day) {
        this.index = index;
        this.from = index.airport(from);
        this.to = index.airport(to);
        dayStart = day * MINUTES_PER_DAY;
        dayEnd = (day + 1) * MINUTES_PER_DAY - 1;
        firstStart = index.leaving.firstNotEarlier(this.from, dayStart);
        firstEnd = index.leaving.firstLater(this.from, dayEnd);
    }

    public SearchResult directRoutes() {
        SearchResult result = new SearchResult();
        Flights between = index.between;
        int pair = index.pair(from, to);
        int start = between.firstNotEarlier(pair, dayStart);
        int end = between.firstLater(pair, dayEnd);
        for (int direct = start; direct < end; direct++) {
            result.found(between.price[direct], between.arr[direct] - between.dep[direct], between.id[direct]);
        }
        return result;
    }

    public List<Piece> pieces() {
        List<Piece> pieces = new ArrayList<>();
        Flights leaving = index.leaving;
        for (int first = firstStart; first < firstEnd; first++) {
            int transfer = leaving.to[first];
            if (transfer == from || transfer == to) {
                continue;
            }

            int landingTime = leaving.arr[first];
            pieces.add(new Piece(
                first,
                leaving.firstNotEarlier(transfer, landingTime + MIN_TRANSFER_TIME),
                leaving.firstLater(transfer, landingTime + MAX_TRANSFER_TIME)
            ));
        }
        return pieces;
    }

    public void walk(SearchResult result, Piece piece) {
        Flights leaving = index.leaving;
        Flights between = index.between;

        int[] leavingTo = leaving.to, leavingPrice = leaving.price, leavingId = leaving.id, leavingArr = leaving.arr;
        int[] thirdPrice = between.price, thirdArr = between.arr, thirdId = between.id;

        int first = piece.first();
        int transfer = leavingTo[first];
        int firstId = leavingId[first];
        int firstPrice = leavingPrice[first];
        int firstDep = leaving.dep[first];
        int start = piece.start(), end = piece.end();
        for (int second = start; second < end; second++) {
            int secondTo = leavingTo[second];
            if (secondTo == to) {
                result.found(
                    firstPrice + leavingPrice[second],
                    leaving.arr[second] - firstDep,
                    firstId,
                    leavingId[second]
                );
            } else if (secondTo != from && secondTo != transfer) {
                int secondArr = leavingArr[second];
                int secondId = leavingId[second];
                int priceSoFar = firstPrice + leavingPrice[second];
                int pair = index.pair(secondTo, to);
                int thirdStart = between.firstNotEarlier(pair, secondArr + MIN_TRANSFER_TIME);
                int thirdEnd = between.firstLater(pair, secondArr + MAX_TRANSFER_TIME);
                for (int third = thirdStart; third < thirdEnd; third++) {
                    result.found(
                        priceSoFar + thirdPrice[third],
                        thirdArr[third] - firstDep,
                        firstId,
                        secondId,
                        thirdId[third]
                    );
                }
            }
        }
    }
}
