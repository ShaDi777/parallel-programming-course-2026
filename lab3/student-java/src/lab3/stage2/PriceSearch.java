package lab3.stage2;

import lab3.AirlineClient;
import lab3.Answer;
import lab3.Flight;
import lab3.PriceKey;
import lab3.PriceResult;
import lab3.Search;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

final class PriceSearch {
    private static final long STOP_BEFORE_DEADLINE = Duration.ofMillis(15).toNanos();
    private static final long ANSWER_BEFORE_DEADLINE = Duration.ofMillis(5).toNanos();

    private final Search search;
    private final AirlineClient client;
    private final AirlineSlots slots;
    private final Set<PriceKey> keys;
    private final long stopAt;
    private final Map<PriceKey, PriceResult> answers = new ConcurrentHashMap<>();
    private final AtomicInteger openRequests;
    private final AtomicBoolean finished = new AtomicBoolean();
    private final CompletableFuture<Answer> result = new CompletableFuture<>();

    PriceSearch(Search search, AirlineClient client, AirlineSlots slots) {
        this.search = search;
        this.client = client;
        this.slots = slots;
        this.keys = keys();
        openRequests = new AtomicInteger(keys.size());
        stopAt = search.deadlineNanos() - STOP_BEFORE_DEADLINE;
    }

    CompletableFuture<Answer> run(Executor threads, ScheduledExecutorService deadlines) {
        long answerIn = search.deadlineNanos() - ANSWER_BEFORE_DEADLINE - System.nanoTime();
        deadlines.schedule(this::finish, answerIn, TimeUnit.NANOSECONDS);
        for (PriceKey key : keys) {
            threads.execute(() -> askPrice(key));
        }
        return result;
    }

    private void askPrice(PriceKey key) {
        Semaphore places = slots.of(key.airline());
        try {
            while (timeLeft() > 0 && places.tryAcquire(timeLeft(), TimeUnit.NANOSECONDS)) {
                PriceResult answer;
                try {
                    answer = client.get(key, search.id(), Duration.ofNanos(timeLeft()));
                } finally {
                    places.release();
                }
                if (answer.ok()) {
                    answers.put(key, answer);
                }
                if (answer.kind() != PriceResult.Kind.ERR) {
                    return;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (openRequests.decrementAndGet() == 0) {
                finish();
            }
        }
    }

    private void finish() {
        if (finished.compareAndSet(false, true)) {
            result.complete(answer());
        }
    }

    private Answer answer() {
        List<Answer.RouteResult> routes = new ArrayList<>();
        for (Search.Route route : search.routes()) {
            routes.add(statusOf(route));
        }
        return Answer.of(search, routes);
    }

    private Answer.RouteResult statusOf(Search.Route route) {
        int sum = 0;
        boolean noAnswer = false;
        for (Flight flight : route.flights()) {
            PriceResult prices = answers.get(flight.priceKey());
            if (prices == null) {
                noAnswer = true;
            } else if (prices.priceOf(flight.id()) < 0) {
                return Answer.RouteResult.NO_SEATS;
            } else {
                sum += prices.priceOf(flight.id());
            }
        }
        return noAnswer ? Answer.RouteResult.UNPRICED : Answer.RouteResult.priced(sum);
    }

    private Set<PriceKey> keys() {
        Set<PriceKey> keys = new HashSet<>();
        for (Search.Route route : search.routes()) {
            for (Flight flight : route.flights()) {
                keys.add(flight.priceKey());
            }
        }
        return keys;
    }

    private long timeLeft() {
        return stopAt - System.nanoTime();
    }
}
