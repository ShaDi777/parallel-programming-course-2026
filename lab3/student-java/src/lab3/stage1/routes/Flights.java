package lab3.stage1.routes;

import lab3.Schedule;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;

public final class Flights {
    private static final long MAX_FLIGHTS = 1L << 24;
    private static final long MAX_TIME = 1L << 14;

    public final int[] dep, arr, to, price, id;
    private final int[] start;

    public Flights(Schedule schedule, int groupCount, IntUnaryOperator groupOf) {
        long[] keys = new long[schedule.nFlights];
        for (int flight = 0; flight < keys.length; flight++) {
            keys[flight] = sortKey(groupOf.applyAsInt(flight), schedule.dep(flight), flight);
        }
        Arrays.parallelSort(keys);

        dep = new int[keys.length];
        arr = new int[keys.length];
        to = new int[keys.length];
        price = new int[keys.length];
        id = new int[keys.length];
        int[] count = new int[groupCount];
        for (int i = 0; i < keys.length; i++) {
            int flight = flightIn(keys[i]);
            count[groupIn(keys[i])]++;
            dep[i] = schedule.dep(flight);
            arr[i] = schedule.arr(flight);
            to[i] = schedule.to(flight);
            price[i] = schedule.price(flight);
            id[i] = flight;
        }

        start = new int[groupCount + 1];
        for (int group = 0; group < groupCount; group++) {
            start[group + 1] = start[group] + count[group];
        }
    }

    public int firstNotEarlier(int group, int time) {
        int low = start[group], high = start[group + 1];
        while (low < high) {
            int middle = (low + high) / 2;
            if (dep[middle] < time) low = middle + 1;
            else high = middle;
        }
        return low;
    }

    public int firstLater(int group, int time) {
        return firstNotEarlier(group, time + 1);
    }

    private static long sortKey(int group, int departure, int flight) {
        return ((long) group * MAX_TIME + departure) * MAX_FLIGHTS + flight;
    }

    private static int groupIn(long key) {
        return (int) (key / (MAX_TIME * MAX_FLIGHTS));
    }

    private static int flightIn(long key) {
        return (int) (key % MAX_FLIGHTS);
    }
}
