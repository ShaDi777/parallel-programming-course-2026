package lab3.stage1.routes;

import lab3.Schedule;

import java.io.IOException;
import java.nio.file.Path;

public final class FlightIndex {
    public final Flights leaving;
    public final Flights between;

    private final Schedule schedule;

    private FlightIndex(Schedule schedule) {
        this.schedule = schedule;
        int airports = schedule.nAirports;
        leaving = new Flights(schedule, airports, schedule::from);
        between = new Flights(schedule, airports * airports, flight -> pair(schedule.from(flight), schedule.to(flight)));
    }

    public static FlightIndex load(Path file) throws IOException {
        return new FlightIndex(Schedule.open(file));
    }

    public int airport(String code) {
        return schedule.airportId(code);
    }

    public int pair(int from, int to) {
        return from * schedule.nAirports + to;
    }
}
