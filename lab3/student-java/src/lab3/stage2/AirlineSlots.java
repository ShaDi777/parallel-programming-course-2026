package lab3.stage2;

import lab3.Kit;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;

final class AirlineSlots {
    private final Map<String, Semaphore> byAirline = new HashMap<>();

    AirlineSlots(Kit kit) {
        for (String airline : kit.limits().keySet()) {
            byAirline.put(airline, new Semaphore(kit.limit(airline), true));
        }
    }

    public Semaphore of(String airline) {
        return byAirline.get(airline);
    }
}
